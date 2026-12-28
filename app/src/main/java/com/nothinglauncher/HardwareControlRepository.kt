package com.nothinglauncher

import android.Manifest
import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.provider.CalendarContract
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.lang.ref.WeakReference
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Unified hardware control + device telemetry bridge for Dock Space and Quick Controls.
 * Every query degrades gracefully on emulators, Robolectric, and permission-restricted setups.
 */
object HardwareControlRepository {

    data class SystemVitals(
        val freeStorageGb: Float,
        val totalStorageGb: Float,
        val storageUsedPct: Int,
        val availRamGb: Float,
        val totalRamGb: Float,
        val ramUsedPct: Int,
        val screenTimeMinutesToday: Int?
    )

    data class CalendarSnippet(val title: String, val timeLabel: String)

    data class BatteryTelemetry(
        val levelPct: Int,
        val charging: Boolean,
        val tempCelsius: Float,
        val powerSaveMode: Boolean
    )

    @Volatile var torchOn: Boolean = false
        private set

    @Volatile var hasFlash: Boolean = false
        private set

    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var backCameraId: String? = null
    private var torchRegistered = false
    private val torchListeners = CopyOnWriteArraySet<(Boolean) -> Unit>()

    private fun notifyTorchListeners(enabled: Boolean) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            torchListeners.forEach { it(enabled) }
        } else {
            mainHandler.post { torchListeners.forEach { it(enabled) } }
        }
    }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == backCameraId) {
                torchOn = enabled
                notifyTorchListeners(enabled)
            }
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == backCameraId) {
                torchOn = false
                notifyTorchListeners(false)
            }
        }
    }

    private val torchLock = Any()
    private var torchAppCtx: Context? = null

    private fun resolveBackCameraId(app: Context): String? {
        backCameraId?.let { return it }
        return try {
            val cm = app.getSystemService(CameraManager::class.java) ?: return null
            var found: String? = null
            for (id in cm.cameraIdList) {
                val chars = cm.getCameraCharacteristics(id)
                val flash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                if (flash && (facing == CameraCharacteristics.LENS_FACING_BACK || found == null)) {
                    found = id
                    hasFlash = true
                    if (facing == CameraCharacteristics.LENS_FACING_BACK) break
                }
            }
            backCameraId = found
            found
        } catch (_: Throwable) {
            hasFlash = false
            null
        }
    }

    fun initTorch(context: Context) {
        val app = context.applicationContext ?: context
        synchronized(torchLock) {
            if (torchRegistered) return
            val id = resolveBackCameraId(app)
            if (id != null && hasFlash) {
                try {
                    val cm = app.getSystemService(CameraManager::class.java) ?: return
                    cm.registerTorchCallback(torchCallback, mainHandler)
                    torchAppCtx = app
                    torchRegistered = true
                } catch (_: Throwable) {
                    hasFlash = false
                }
            }
        }
    }

    private fun releaseTorchIfIdle() {
        synchronized(torchLock) {
            if (!torchRegistered || torchListeners.isNotEmpty()) return
            torchRegistered = false
            try {
                torchAppCtx?.getSystemService(CameraManager::class.java)?.unregisterTorchCallback(torchCallback)
            } catch (_: Throwable) {
            }
            torchAppCtx = null
        }
    }

    fun addTorchListener(context: Context, listener: (Boolean) -> Unit) {
        val app = context.applicationContext ?: context
        synchronized(torchLock) {
            torchListeners += listener
            if (!torchRegistered) {
                val id = resolveBackCameraId(app)
                if (id != null && hasFlash) {
                    try {
                        app.getSystemService(CameraManager::class.java)
                            ?.registerTorchCallback(torchCallback, mainHandler)
                        torchAppCtx = app
                        torchRegistered = true
                    } catch (_: Throwable) {
                        hasFlash = false
                    }
                }
            }
        }
        val state = torchOn
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listener(state)
        } else {
            mainHandler.post { if (listener in torchListeners) listener(torchOn) }
        }
    }

    fun removeTorchListener(listener: (Boolean) -> Unit) {
        synchronized(torchLock) {
            torchListeners -= listener
            if (torchRegistered && torchListeners.isEmpty()) {
                torchRegistered = false
                try {
                    torchAppCtx?.getSystemService(CameraManager::class.java)
                        ?.unregisterTorchCallback(torchCallback)
                } catch (_: Throwable) {
                }
                torchAppCtx = null
            }
        }
    }

    fun toggleTorch(context: Context): Boolean {
        val app = context.applicationContext ?: context
        val id = synchronized(torchLock) { resolveBackCameraId(app) } ?: return false
        return try {
            val cm = app.getSystemService(CameraManager::class.java) ?: return false
            val next = !torchOn
            cm.setTorchMode(id, next)
            torchOn = next
            notifyTorchListeners(next)
            true
        } catch (_: Throwable) {
            false
        }
    }

    fun ringerMode(context: Context): Int = try {
        context.getSystemService(AudioManager::class.java)?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
    } catch (_: Throwable) {
        AudioManager.RINGER_MODE_NORMAL
    }

    fun cycleRingerOrOpenSettings(context: Context): Int {
        val am = context.getSystemService(AudioManager::class.java) ?: return AudioManager.RINGER_MODE_NORMAL
        val current = ringerMode(context)
        val next = when (current) {
            AudioManager.RINGER_MODE_NORMAL -> AudioManager.RINGER_MODE_VIBRATE
            AudioManager.RINGER_MODE_VIBRATE -> AudioManager.RINGER_MODE_SILENT
            else -> AudioManager.RINGER_MODE_NORMAL
        }
        return try {
            am.ringerMode = next
            am.ringerMode
        } catch (_: SecurityException) {
            if (next == AudioManager.RINGER_MODE_SILENT) {
                return try {
                    am.ringerMode = AudioManager.RINGER_MODE_NORMAL
                    am.ringerMode
                } catch (_: SecurityException) {
                    Intents.start(context, Intent(Settings.ACTION_SOUND_SETTINGS))
                    current
                }
            }
            Intents.start(context, Intent(Settings.ACTION_SOUND_SETTINGS))
            current
        }
    }

    private const val VITALS_CACHE_MS = 5_000L
    private const val BATTERY_CACHE_MS = 5_000L
    private const val SCREEN_TIME_CACHE_MS = 45_000L
    private const val CALENDAR_CACHE_MS = 30_000L

    private val cacheLock = Any()
    private val midnightCal = Calendar.getInstance()
    private var vitalsCtxRef: WeakReference<Context>? = null
    private var vitalsAtMs: Long = -1L
    private var cachedVitals: SystemVitals? = null
    private var batteryCtxRef: WeakReference<Context>? = null
    private var batteryAtMs: Long = -1L
    private var cachedBattery: BatteryTelemetry? = null
    private var screenTimeCtxRef: WeakReference<Context>? = null
    private var screenTimeAtMs: Long = -1L
    private var cachedScreenMins: Int? = null
    private var calCtxRef: WeakReference<Context>? = null
    private var calAtMs: Long = -1L
    private var cachedCalendar: CalendarSnippet? = null

    fun clearCaches() {
        synchronized(cacheLock) {
            vitalsCtxRef = null
            vitalsAtMs = -1L
            cachedVitals = null
            batteryCtxRef = null
            batteryAtMs = -1L
            cachedBattery = null
            screenTimeCtxRef = null
            screenTimeAtMs = -1L
            cachedScreenMins = null
            calCtxRef = null
            calAtMs = -1L
            cachedCalendar = null
        }
    }

    fun readVitals(context: Context, force: Boolean = false): SystemVitals {
        val appCtx = context.applicationContext ?: context
        val nowMs = SystemClock.elapsedRealtime()
        if (!force) {
            synchronized(cacheLock) {
                val prev = cachedVitals
                if (prev != null && vitalsCtxRef?.get() === appCtx && nowMs - vitalsAtMs in 0 until VITALS_CACHE_MS) {
                    return prev
                }
            }
        }
        var freeGb = 0f
        var totalGb = 0f
        var storagePct = 0
        try {
            val stat = StatFs(Environment.getDataDirectory().path)
            val total = stat.totalBytes.coerceAtLeast(1L)
            val avail = stat.availableBytes.coerceAtLeast(0L)
            val gib = 1024f * 1024f * 1024f
            freeGb = avail / gib
            totalGb = total / gib
            storagePct = (((total - avail).toDouble() / total.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } catch (_: Throwable) {}

        var availRam = 0f
        var totalRam = 0f
        var ramPct = 0
        try {
            val am = appCtx.getSystemService(ActivityManager::class.java)
            val info = ActivityManager.MemoryInfo()
            am?.getMemoryInfo(info)
            if (info.totalMem > 0) {
                val gib = 1024f * 1024f * 1024f
                availRam = info.availMem / gib
                totalRam = info.totalMem / gib
                ramPct = (((info.totalMem - info.availMem).toDouble() / info.totalMem.toDouble()) * 100.0)
                    .toInt().coerceIn(0, 100)
            }
        } catch (_: Throwable) {}

        val screenMins = readScreenTimeMinutes(appCtx, force = force)
        val result = SystemVitals(freeGb, totalGb, storagePct, availRam, totalRam, ramPct, screenMins)
        synchronized(cacheLock) {
            vitalsCtxRef = WeakReference(appCtx)
            vitalsAtMs = SystemClock.elapsedRealtime()
            cachedVitals = result
        }
        return result
    }

    fun readBattery(context: Context, force: Boolean = false): BatteryTelemetry {
        val appCtx = context.applicationContext ?: context
        val nowMs = SystemClock.elapsedRealtime()
        if (!force) {
            synchronized(cacheLock) {
                val prev = cachedBattery
                if (prev != null && batteryCtxRef?.get() === appCtx && nowMs - batteryAtMs in 0 until BATTERY_CACHE_MS) {
                    return prev
                }
            }
        }
        var pct = -1
        var charging = false
        var tempC = 0f
        try {
            val intent = appCtx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent != null) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                if (level >= 0) pct = ((level * 100f) / scale).toInt().coerceIn(0, 100)
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
                val tenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
                if (tenths != 0) tempC = tenths / 10f
            } else {
                val bm = appCtx.getSystemService(BatteryManager::class.java)
                val cap = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
                if (cap in 0..100) pct = cap
            }
        } catch (_: Throwable) {}

        val powerSave = try {
            appCtx.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
        } catch (_: Throwable) {
            false
        }
        val result = BatteryTelemetry(pct, charging, tempC, powerSave)
        synchronized(cacheLock) {
            batteryCtxRef = WeakReference(appCtx)
            batteryAtMs = SystemClock.elapsedRealtime()
            cachedBattery = result
        }
        return result
    }

    fun hasUsageAccess(context: Context): Boolean =
        com.nothinglauncher.core.LauncherBridge.hasUsageAccess(context)

    fun readScreenTimeMinutes(context: Context, force: Boolean = false): Int? {
        if (!hasUsageAccess(context)) {
            synchronized(cacheLock) {
                screenTimeCtxRef = null
                cachedScreenMins = null
            }
            return null
        }
        val appCtx = context.applicationContext ?: context
        val nowMs = SystemClock.elapsedRealtime()
        if (!force) {
            synchronized(cacheLock) {
                if (screenTimeCtxRef?.get() === appCtx && nowMs - screenTimeAtMs in 0 until SCREEN_TIME_CACHE_MS) {
                    return cachedScreenMins
                }
            }
        }
        val mins = try {
            val usm = appCtx.getSystemService(UsageStatsManager::class.java) ?: return null
            val now = System.currentTimeMillis()
            val midnightMs = synchronized(cacheLock) {
                midnightCal.timeZone = java.util.TimeZone.getDefault()
                midnightCal.timeInMillis = now
                midnightCal.set(Calendar.HOUR_OF_DAY, 0)
                midnightCal.set(Calendar.MINUTE, 0)
                midnightCal.set(Calendar.SECOND, 0)
                midnightCal.set(Calendar.MILLISECOND, 0)
                midnightCal.timeInMillis
            }
            val prefs = NothingPrefs.get(appCtx)
            val hidden = prefs.hiddenPackages
            val selfPkg = appCtx.packageName
            val events = usm.queryEvents(midnightMs, now)
            if (events == null) {
                0
            } else {
                val activeStarts = HashMap<String, Long>()
                val event = android.app.usage.UsageEvents.Event()
                var totalMs = 0L
                while (events.hasNextEvent()) {
                    events.getNextEvent(event)
                    val pkg = event.packageName ?: continue
                    if (pkg == selfPkg || pkg in hidden) continue
                    val key = "$pkg/${event.className.orEmpty()}"
                    val ts = event.timeStamp.coerceIn(midnightMs, now)
                    when (event.eventType) {
                        android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED -> {
                            activeStarts[key] = ts
                        }
                        android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED,
                        android.app.usage.UsageEvents.Event.ACTIVITY_STOPPED -> {
                            val start = activeStarts.remove(key) ?: continue
                            if (ts > start) totalMs += (ts - start)
                        }
                    }
                }
                for (start in activeStarts.values) {
                    if (now > start) totalMs += (now - start)
                }
                (totalMs / 60_000L).toInt().coerceAtLeast(0)
            }
        } catch (_: Throwable) {
            null
        }
        synchronized(cacheLock) {
            screenTimeCtxRef = WeakReference(appCtx)
            screenTimeAtMs = SystemClock.elapsedRealtime()
            cachedScreenMins = mins
        }
        return mins
    }

    fun hasCalendarAccess(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun queryNextCalendarEvent(context: Context, force: Boolean = false): CalendarSnippet? {
        if (!hasCalendarAccess(context)) return null
        val appCtx = context.applicationContext ?: context
        val nowMs = SystemClock.elapsedRealtime()
        if (!force) {
            synchronized(cacheLock) {
                if (calCtxRef?.get() === appCtx && nowMs - calAtMs in 0 until CALENDAR_CACHE_MS) {
                    return cachedCalendar
                }
            }
        }
        val snippet = try {
            val now = System.currentTimeMillis()
            val end = now + 48L * 3600_000L
            val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().apply {
                android.content.ContentUris.appendId(this, now)
                android.content.ContentUris.appendId(this, end)
            }.build()
            val projection = arrayOf(
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.ALL_DAY
            )
            var found: CalendarSnippet? = null
            appCtx.contentResolver.query(
                uri, projection,
                "${CalendarContract.Instances.VISIBLE} = 1", null,
                "${CalendarContract.Instances.BEGIN} ASC"
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val title = cursor.getString(0)?.trim().orEmpty()
                    if (title.isEmpty()) continue
                    val begin = cursor.getLong(1)
                    val allDay = cursor.getInt(2) == 1
                    val label = if (allDay) "ALL DAY"
                    else DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(begin))
                    found = CalendarSnippet(title, label)
                    break
                }
            }
            found
        } catch (_: Throwable) {
            null
        }
        synchronized(cacheLock) {
            calCtxRef = WeakReference(appCtx)
            calAtMs = SystemClock.elapsedRealtime()
            cachedCalendar = snippet
        }
        return snippet
    }
}
