package com.nothinglauncher

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationManagerCompat
import com.android.launcher3.notification.NotificationListener
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors

/**
 * Live media session bridge with background Bayer-halftone album-art quantization and output route detection.
 */
object MediaSessionRepository {

    data class State(
        val permissionGranted: Boolean = false,
        val hasSession: Boolean = false,
        val isPlaying: Boolean = false,
        val title: String = "",
        val artist: String = "",
        val packageName: String = "",
        val durationMs: Long = 0L,
        val positionMs: Long = 0L,
        val outputRoute: String = "",
        val artHalftone: ByteArray? = null,
        val artBitmap: Bitmap? = null,
        val artAccentColor: Int = 0
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is State) return false
            return permissionGranted == other.permissionGranted &&
                hasSession == other.hasSession &&
                isPlaying == other.isPlaying &&
                title == other.title &&
                artist == other.artist &&
                packageName == other.packageName &&
                durationMs == other.durationMs &&
                outputRoute == other.outputRoute &&
                artAccentColor == other.artAccentColor &&
                artBitmap === other.artBitmap &&
                ((artHalftone == null && other.artHalftone == null) ||
                    (artHalftone != null && other.artHalftone != null && artHalftone.contentEquals(other.artHalftone)))
        }

        override fun hashCode(): Int {
            var res = permissionGranted.hashCode()
            res = 31 * res + hasSession.hashCode()
            res = 31 * res + isPlaying.hashCode()
            res = 31 * res + title.hashCode()
            res = 31 * res + artist.hashCode()
            res = 31 * res + packageName.hashCode()
            res = 31 * res + durationMs.hashCode()
            res = 31 * res + outputRoute.hashCode()
            res = 31 * res + artAccentColor
            res = 31 * res + (artHalftone?.contentHashCode() ?: 0)
            return res
        }
    }

    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "nt-media-halftone").apply { isDaemon = true }
    }
    private val listeners = CopyOnWriteArraySet<(State) -> Unit>()

    @Volatile private var appContext: Context? = null
    @Volatile private var manager: MediaSessionManager? = null
    @Volatile private var controller: MediaController? = null
    @Volatile private var started = false
    @Volatile private var managerListenerRegistered = false
    @Volatile private var current = State()
    @Volatile private var lastArtKey = ""
    @Volatile private var lastHalftone: ByteArray? = null
    @Volatile private var lastArtBitmap: Bitmap? = null
    @Volatile private var lastArtAccent: Int = 0
    private val stateLock = Any()

    private val sessionCallback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
        override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
        override fun onSessionDestroyed() {
            main.post { refresh() }
        }
    }

    private val sessionsChanged = MediaSessionManager.OnActiveSessionsChangedListener { sessions ->
        main.post { attachBestController(sessions.orEmpty()) }
    }

    private fun listenerComponent(context: Context): ComponentName =
        ComponentName(context, NotificationListener::class.java)

    fun hasNotificationAccess(context: Context): Boolean =
        com.nothinglauncher.core.LauncherBridge.hasNotificationAccess(context)

    fun trimCaches() {
        synchronized(stateLock) {
            lastArtKey = ""
            lastHalftone = null
            lastArtBitmap = null
            lastArtAccent = 0
            current = current.copy(artHalftone = null, artBitmap = null)
        }
    }

    val state: State get() = current

    fun addListener(listener: (State) -> Unit): State {
        listeners += listener
        main.post { if (listener in listeners) listener(current) }
        return current
    }

    fun removeListener(listener: (State) -> Unit) {
        listeners -= listener
    }

    fun start(context: Context) {
        appContext = context.applicationContext
        val ctx = appContext ?: return
        if (!started) {
            started = true
            ensureHiddenAppsObserver()
            manager = try {
                ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
            } catch (_: Throwable) {
                null
            }
        }
        paused = false
        registerManagerListener(ctx)
        if (!hasNotificationAccess(ctx)) {
            update(State(permissionGranted = false))
            return
        }
        refresh()
    }

    @Volatile private var paused = false
    @Volatile private var hiddenSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null

    private fun ensureHiddenAppsObserver() {
        if (hiddenSub != null) return
        hiddenSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
            com.nothinglauncher.core.LauncherStateStore.Topic.HIDDEN_APPS
        ) {
            if (started && !paused) {
                main.post { if (started && !paused) refresh() }
            }
        }
    }

    fun stop() {
        val ctx = appContext
        started = false
        paused = false
        hiddenSub?.unsubscribe()
        hiddenSub = null
        unregisterManagerListener()
        detachController()
        synchronized(stateLock) {
            lastArtKey = ""
            lastHalftone = null
            lastArtBitmap = null
            lastArtAccent = 0
        }
        update(State(permissionGranted = ctx != null && hasNotificationAccess(ctx)))
    }

    /** Detaches active session callbacks while the host UI is stopped to eliminate background wakeups. */
    fun pause() {
        paused = true
        unregisterManagerListener()
        detachController()
    }

    /** Re-attaches session callbacks when the host returns to foreground if previously started. */
    fun resume(context: Context) {
        if (listeners.isEmpty()) return
        paused = false
        if (!started) {
            start(context)
        } else {
            appContext = context.applicationContext
            refresh()
        }
    }

    fun refresh() {
        if (paused) return
        val ctx = appContext ?: return
        registerManagerListener(ctx)
        if (!hasNotificationAccess(ctx)) {
            detachController()
            unregisterManagerListener()
            update(State(permissionGranted = false))
            return
        }
        val m = manager ?: return
        val sessions = try {
            m.getActiveSessions(listenerComponent(ctx))
        } catch (_: Exception) {
            null
        }
        if (sessions == null) {
            detachController()
            unregisterManagerListener()
            update(State(permissionGranted = false))
        } else {
            attachBestController(sessions)
        }
    }

    private fun attachBestController(sessions: List<MediaController>) {
        val hiddenPkgs = appContext?.let { NothingPrefs.get(it).hiddenPackages } ?: emptySet()
        val visibleSessions = if (hiddenPkgs.isEmpty()) {
            sessions
        } else {
            sessions.filter { it.packageName !in hiddenPkgs }
        }
        val best = visibleSessions.firstOrNull {
            it.playbackState?.state == PlaybackState.STATE_PLAYING
        } ?: visibleSessions.firstOrNull()
        val previous = controller
        if (previous?.sessionToken == best?.sessionToken) {
            publish()
            return
        }
        detachController()
        controller = best
        try {
            best?.registerCallback(sessionCallback, main)
        } catch (_: Exception) {
            controller = null
        }
        publish()
    }

    private fun detachController() {
        val c = controller ?: return
        controller = null
        try {
            c.unregisterCallback(sessionCallback)
        } catch (_: Exception) {
        }
    }

    private fun unregisterManagerListener() {
        if (!managerListenerRegistered) return
        managerListenerRegistered = false
        try {
            manager?.removeOnActiveSessionsChangedListener(sessionsChanged)
        } catch (_: Exception) {
        }
    }

    private fun registerManagerListener(ctx: Context) {
        if (managerListenerRegistered || !hasNotificationAccess(ctx)) return
        val m = manager ?: return
        try {
            m.addOnActiveSessionsChangedListener(sessionsChanged, listenerComponent(ctx), main)
            managerListenerRegistered = true
        } catch (_: Exception) {
        }
    }

    private fun detectRoute(): String {
        val ctx = appContext ?: return ""
        return try {
            val am = ctx.getSystemService(AudioManager::class.java) ?: return ""
            val devices = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val bt = devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it.type == AudioDeviceInfo.TYPE_HEARING_AID
            }
            if (bt != null) bt.productName?.toString()?.trim()?.uppercase()?.take(14)?.ifBlank { "BT AUDIO" } ?: "BT AUDIO"
            else if (devices.any { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }) "HEADSET"
            else "SPEAKER"
        } catch (_: Throwable) {
            ""
        }
    }

    private fun publish() {
        val ctx = appContext
        val hiddenPkgs = ctx?.let { NothingPrefs.get(it).hiddenPackages } ?: emptySet()
        val c = controller
        if (c == null || c.packageName in hiddenPkgs) {
            if (c != null) detachController()
            synchronized(stateLock) {
                lastArtKey = ""
                lastHalftone = null
                lastArtBitmap = null
                lastArtAccent = 0
            }
            update(State(permissionGranted = ctx != null && hasNotificationAccess(ctx)))
            return
        }
        val metadata = try { c.metadata } catch (_: Throwable) { null }
        val title = try {
            metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
                ?: ""
        } catch (_: Throwable) { "" }
        val artist = try {
            metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
                ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
                ?: ""
        } catch (_: Throwable) { "" }
        val duration = try { metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L } catch (_: Throwable) { 0L }
        val pos = try { c.playbackState?.position?.coerceAtLeast(0L) ?: 0L } catch (_: Throwable) { 0L }
        val playing = isActivelyPlaying(c)
        val artKey = "${c.packageName}|$title|$artist"

        val artBmp = try {
            metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        } catch (_: Throwable) { null }
        val shouldDecodeArt = synchronized(stateLock) {
            if (artKey != lastArtKey) {
                lastArtKey = artKey
                lastHalftone = null
                lastArtBitmap = null
                lastArtAccent = 0
                true
            } else false
        }
        if (shouldDecodeArt && artBmp != null && !artBmp.isRecycled) {
            worker.execute {
                val matrix = try { MediaArtHalftone.quantize(artBmp) } catch (_: Throwable) { null }
                val thumb = try {
                    if (artBmp.isRecycled) null
                    else {
                        val src = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
                            artBmp.config == Bitmap.Config.HARDWARE
                        ) {
                            artBmp.copy(Bitmap.Config.ARGB_8888, false)
                        } else artBmp
                        try {
                            src?.let { Bitmap.createScaledBitmap(it, 96, 96, true) }
                        } finally {
                            if (src != null && src !== artBmp && !src.isRecycled) {
                                src.recycle()
                            }
                        }
                    }
                } catch (_: Throwable) { null }
                val sampledColor = try { thumb?.let { extractVibrantColor(it) } ?: 0 } catch (_: Throwable) { 0 }
                main.post {
                    val snapshot = synchronized(stateLock) {
                        if (paused || !started || lastArtKey != artKey) {
                            if (lastArtKey == artKey) lastArtKey = ""
                            return@post
                        }
                        lastHalftone = matrix
                        lastArtBitmap = thumb
                        lastArtAccent = sampledColor
                        current.copy(
                            artHalftone = matrix,
                            artBitmap = thumb,
                            artAccentColor = sampledColor
                        ).also { current = it }
                    }
                    listeners.forEach { it(snapshot) }
                }
            }
        }

        val (snapHalftone, snapBitmap, snapAccent) = synchronized(stateLock) {
            Triple(lastHalftone, lastArtBitmap, lastArtAccent)
        }
        update(
            State(
                permissionGranted = true,
                hasSession = true,
                isPlaying = playing,
                title = title,
                artist = artist,
                packageName = c.packageName,
                durationMs = duration,
                positionMs = pos,
                outputRoute = detectRoute(),
                artHalftone = snapHalftone,
                artBitmap = snapBitmap,
                artAccentColor = snapAccent
            )
        )
    }

    private fun extractVibrantColor(bmp: Bitmap): Int {
        if (bmp.isRecycled) return 0
        val readable = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            bmp.config == Bitmap.Config.HARDWARE
        ) {
            bmp.copy(Bitmap.Config.ARGB_8888, false) ?: return 0
        } else bmp
        try {
            val hsv = FloatArray(3)
            var best = 0
            var bestScore = -1f
            val step = 12
            for (y in 8 until readable.height step step) {
                for (x in 8 until readable.width step step) {
                    val p = readable.getPixel(x, y)
                    if (Color.alpha(p) < 200) continue
                    Color.colorToHSV(p, hsv)
                    val sat = hsv[1]
                    val lum = hsv[2]
                    val score = sat * 1.6f + if (lum in 0.25f..0.85f) 0.4f else 0f
                    if (sat >= 0.22f && score > bestScore) {
                        bestScore = score
                        best = p
                    }
                }
            }
            if (best == 0) return 0
            Color.colorToHSV(best, hsv)
            hsv[1] = hsv[1].coerceIn(0.4f, 0.8f)
            hsv[2] = hsv[2].coerceIn(0.5f, 0.85f)
            return Color.HSVToColor(0xFF, hsv)
        } finally {
            if (readable !== bmp) readable.recycle()
        }
    }

    private fun update(state: State) {
        synchronized(stateLock) {
            if (state == current) return
            current = state
        }
        main.post {
            val latest = synchronized(stateLock) { current }
            listeners.forEach { it(latest) }
        }
    }

    private fun isActivelyPlaying(c: MediaController): Boolean {
        val state = try { c.playbackState?.state } catch (_: Exception) { null }
        return state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING ||
            state == PlaybackState.STATE_CONNECTING
    }

    private fun activeVisibleController(): MediaController? {
        val c = controller ?: return null
        val hiddenPkgs = appContext?.let { NothingPrefs.get(it).hiddenPackages } ?: emptySet()
        if (c.packageName in hiddenPkgs) {
            detachController()
            refresh()
            return null
        }
        return c
    }

    fun playPause() {
        val c = activeVisibleController() ?: return
        try {
            if (isActivelyPlaying(c)) c.transportControls.pause() else c.transportControls.play()
        } catch (_: Exception) {
            refresh()
        }
    }

    fun next() {
        val c = activeVisibleController() ?: return
        try { c.transportControls.skipToNext() } catch (_: Exception) { refresh() }
    }

    fun previous() {
        val c = activeVisibleController() ?: return
        try { c.transportControls.skipToPrevious() } catch (_: Exception) { refresh() }
    }
}
