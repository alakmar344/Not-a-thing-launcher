package com.nothinglauncher

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * Zero-asset procedural ambient soundscape generator (`BROWN`, `RAIN`, `40HZ`) for deep work.
 * Streams softly into [AudioTrack] only when explicitly toggled on, stopping cleanly on pause/off.
 */
object FocusSoundEngine {

    enum class Profile(val labelRes: Int) {
        OFF(R.string.nt_sound_off),
        BROWN(R.string.nt_sound_brown),
        RAIN(R.string.nt_sound_rain),
        GAMMA_40HZ(R.string.nt_sound_40hz)
    }

    private const val SAMPLE_RATE = 22050
    private val listeners = CopyOnWriteArraySet<(Profile) -> Unit>()
    private val sessionGen = AtomicLong(0L)

    @Volatile
    var current: Profile = Profile.OFF
        private set

    @Volatile
    private var playing = false

    @Volatile
    private var liveLevel = 0f

    @Volatile
    var bandLow: Float = 0f
        private set

    @Volatile
    var bandMid: Float = 0f
        private set

    @Volatile
    var bandHigh: Float = 0f
        private set

    @Volatile
    var gain: Float = 0.70f
        private set

    @Volatile
    private var duckFactor: Float = 1.0f

    private val mainHandler = android.os.Handler(android.os.Looper.getMainLooper())

    private fun notifyProfileListeners(profile: Profile) {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            listeners.forEach { it(profile) }
        } else {
            mainHandler.post { listeners.forEach { it(profile) } }
        }
    }

    fun setMasterGain(value: Float) {
        gain = value.coerceIn(0.25f, 1.0f)
    }

    fun cycleGain(): Float {
        val next = when {
            gain < 0.50f -> 0.70f
            gain < 0.85f -> 1.00f
            else -> 0.35f
        }
        gain = next
        return next
    }

    private val stateLock = Any()
    private var worker: Thread? = null
    @Volatile private var audioCtx: android.content.Context? = null
    private var audioFocusReq: android.media.AudioFocusRequest? = null
    private var noisyUnsub: (() -> Unit)? = null
    @Volatile private var onManualSwitch: (() -> Unit)? = null

    fun setContext(context: android.content.Context) {
        audioCtx = context.applicationContext ?: context
    }

    internal fun setManualSwitchListener(listener: (() -> Unit)?) {
        onManualSwitch = listener
    }

    fun isPlaying(): Boolean = current != Profile.OFF && playing

    fun level01(): Float = if (current == Profile.OFF) 0f else liveLevel

    fun addListener(listener: (Profile) -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: (Profile) -> Unit) {
        listeners -= listener
    }

    fun cycle(): Profile {
        val next = when (current) {
            Profile.OFF -> Profile.BROWN
            Profile.BROWN -> Profile.RAIN
            Profile.RAIN -> Profile.GAMMA_40HZ
            Profile.GAMMA_40HZ -> Profile.OFF
        }
        setProfile(next, fromTimer = false)
        return next
    }

    @JvmOverloads
    fun setProfile(profile: Profile, fromTimer: Boolean = false) {
        val changed: Boolean
        synchronized(stateLock) {
            if (profile == current) return
            current = profile
            changed = true
            if (profile == Profile.OFF) {
                stopInternal()
            } else {
                startInternal()
            }
        }
        if (changed) {
            if (!fromTimer) onManualSwitch?.invoke()
            notifyProfileListeners(profile)
        }
    }

    fun stop() {
        val shouldNotify: Boolean
        synchronized(stateLock) {
            if (current == Profile.OFF && !playing && worker == null) return
            current = Profile.OFF
            stopInternal()
            shouldNotify = true
        }
        if (shouldNotify) {
            notifyProfileListeners(Profile.OFF)
        }
    }

    private val focusChangeListener = android.media.AudioManager.OnAudioFocusChangeListener { focus ->
        when (focus) {
            android.media.AudioManager.AUDIOFOCUS_LOSS,
            android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> stop()
            android.media.AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> duckFactor = 0.40f
            android.media.AudioManager.AUDIOFOCUS_GAIN -> duckFactor = 1.0f
        }
    }

    private fun attachAudioGuards(): Boolean {
        val ctx = audioCtx ?: return true
        if (noisyUnsub == null) {
            noisyUnsub = com.nothinglauncher.core.SystemEventHub.subscribeAudioNoisy(ctx) { stop() }
        }
        return try {
            val am = ctx.getSystemService(android.media.AudioManager::class.java) ?: return true
            val req = android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(focusChangeListener, mainHandler)
                .build()
            audioFocusReq = req
            val res = am.requestAudioFocus(req)
            if (res == android.media.AudioManager.AUDIOFOCUS_REQUEST_FAILED) {
                releaseAudioGuards()
                false
            } else true
        } catch (_: Throwable) {
            true
        }
    }

    private fun releaseAudioGuards() {
        noisyUnsub?.invoke()
        noisyUnsub = null
        duckFactor = 1.0f
        val req = audioFocusReq
        audioFocusReq = null
        if (req != null) {
            try {
                audioCtx?.getSystemService(android.media.AudioManager::class.java)?.abandonAudioFocusRequest(req)
            } catch (_: Throwable) {
            }
        }
    }

    private fun startInternal() {
        val existing = worker
        if (playing && existing?.isAlive == true) {
            // Live profile transition: streamLoop detects profile change and resets SynthState cleanly.
            return
        }
        if (!attachAudioGuards()) {
            current = Profile.OFF
            playing = false
            return
        }
        val session = sessionGen.incrementAndGet()
        playing = true
        val t = Thread({ streamLoop(session) }, "nothing-focus-sound").apply {
            isDaemon = true
            priority = Thread.MIN_PRIORITY + 1
        }
        worker = t
        t.start()
    }

    private fun stopInternal() {
        sessionGen.incrementAndGet()
        playing = false
        liveLevel = 0f
        bandLow = 0f
        bandMid = 0f
        bandHigh = 0f
        releaseAudioGuards()
        worker?.interrupt()
        worker = null
    }

    private fun abortSession(session: Long) {
        val notified = synchronized(stateLock) {
            if (session != sessionGen.get()) return
            current = Profile.OFF
            stopInternal()
            true
        }
        if (notified) notifyProfileListeners(Profile.OFF)
    }

    private fun isSessionActive(session: Long): Boolean =
        playing && current != Profile.OFF && session == sessionGen.get()

    private fun updateBandTelemetry(profile: Profile, level: Float) {
        liveLevel = level
        when (profile) {
            Profile.BROWN -> {
                bandLow = (level * 0.95f).coerceIn(0f, 1f)
                bandMid = (level * 0.52f).coerceIn(0f, 1f)
                bandHigh = (level * 0.22f).coerceIn(0f, 1f)
            }
            Profile.RAIN -> {
                bandLow = (level * 0.58f).coerceIn(0f, 1f)
                bandMid = (level * 0.85f).coerceIn(0f, 1f)
                bandHigh = (level * 0.92f).coerceIn(0f, 1f)
            }
            Profile.GAMMA_40HZ -> {
                bandLow = (level * 0.45f).coerceIn(0f, 1f)
                bandMid = (level * 0.96f).coerceIn(0f, 1f)
                bandHigh = (level * 0.42f).coerceIn(0f, 1f)
            }
            Profile.OFF -> {
                bandLow = 0f
                bandMid = 0f
                bandHigh = 0f
            }
        }
    }

    private fun clearTelemetry(session: Long) {
        if (session == sessionGen.get()) {
            liveLevel = 0f
            bandLow = 0f
            bandMid = 0f
            bandHigh = 0f
        }
    }

    // AudioManager.AUDIO_SESSION_ID_GENERATE is 0, which Lint flags against the >=1 session ID range annotation.
    @android.annotation.SuppressLint("Range")
    private fun streamLoop(session: Long) {
        val minBuf = try {
            AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_STEREO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        } catch (_: Throwable) {
            -1
        }
        if (minBuf <= 0) {
            // Headless / JVM environment fallback
            var tick = 0
            while (isSessionActive(session)) {
                val base = (0.38f + 0.14f * sin(tick++ * 0.6)).toFloat() * gain * duckFactor
                updateBandTelemetry(current, base.coerceIn(0.15f, 1f))
                try { Thread.sleep(120L) } catch (_: InterruptedException) { break }
            }
            clearTelemetry(session)
            return
        }

        val track = try {
            val frames = 1024
            val bytes = maxOf(minBuf, frames * 4)
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bytes)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setSessionId(AudioManager.AUDIO_SESSION_ID_GENERATE)
                .build()
        } catch (_: Throwable) {
            abortSession(session)
            return
        }

        if (track.state != AudioTrack.STATE_INITIALIZED) {
            try { track.release() } catch (_: Throwable) {}
            abortSession(session)
            return
        }

        try {
            track.play()
        } catch (_: Throwable) {
            try { track.release() } catch (_: Throwable) {}
            abortSession(session)
            return
        }

        var state = SynthState()
        val buf = ShortArray(1024 * 2)
        val result = StreamFrameResult()
        var envelope = 0f
        var lastProfile = current
        var failed = false
        while (isSessionActive(session)) {
            val activeProfile = current
            if (activeProfile != lastProfile) {
                lastProfile = activeProfile
                state = SynthState()
                envelope = 0f
            }
            fillBuffer(activeProfile, state, buf, 1024, envelope, result)
            envelope = result.envelope
            val g = gain * duckFactor
            if (g < 0.995f) {
                for (k in 0 until buf.size) {
                    buf[k] = (buf[k] * g).toInt().toShort()
                }
            }
            val peak = result.peak * g
            if (!isSessionActive(session)) break
            updateBandTelemetry(activeProfile, (peak * 2.2f).coerceIn(0.15f, 1f))
            val written = try {
                track.write(buf, 0, buf.size)
            } catch (_: Throwable) {
                -1
            }
            if (written < 0) {
                failed = true
                break
            }
        }

        clearTelemetry(session)
        try { track.pause() } catch (_: Throwable) {}
        try { track.flush() } catch (_: Throwable) {}
        try { track.release() } catch (_: Throwable) {}
        if (failed) abortSession(session)
    }

    internal class SynthState {
        var rng = 0x5EEDC0DE
        var brownL = 0f
        var brownR = 0f
        var dropEnvL = 0f
        var dropEnvR = 0f
        var phaseL = 0.0
        var phaseR = 0.0

        fun nextSigned(): Float {
            rng = rng * 1664525 + 1013904223
            return ((rng shr 16) and 0xFFFF) / 32768f - 1f
        }
    }

    private const val TWO_PI = 2.0 * PI
    private const val GAMMA_L_STEP = TWO_PI * 180.0 / SAMPLE_RATE
    private const val GAMMA_R_STEP = TWO_PI * 220.0 / SAMPLE_RATE

    /**
     * Fills interleaved stereo [buf] without allocating per-sample [Pair] objects.
     * Writes final envelope and peak into [outResult].
     */
    internal class StreamFrameResult(var envelope: Float = 0f, var peak: Float = 0f)

    internal fun fillBuffer(
        profile: Profile,
        state: SynthState,
        buf: ShortArray,
        frames: Int,
        envelopeStart: Float,
        outResult: StreamFrameResult
    ) {
        var envelope = envelopeStart
        var peak = 0f
        if (profile == Profile.OFF) {
            java.util.Arrays.fill(buf, 0, frames * 2, 0.toShort())
            outResult.envelope = (envelope + 0.002f * frames).coerceAtMost(1f)
            outResult.peak = 0f
            return
        }
        for (i in 0 until frames) {
            envelope = (envelope + 0.002f).coerceAtMost(1f)
            val n1 = state.nextSigned()
            val n2 = state.nextSigned()
            var l: Float
            var r: Float
            when (profile) {
                Profile.OFF -> {
                    l = 0f
                    r = 0f
                }
                Profile.BROWN -> {
                    state.brownL = (state.brownL + 0.025f * n1) / 1.025f
                    state.brownR = (state.brownR + 0.025f * n2) / 1.025f
                    l = state.brownL * 0.48f
                    r = state.brownR * 0.48f
                }
                Profile.RAIN -> {
                    state.brownL = (state.brownL + 0.045f * n1) / 1.045f
                    state.brownR = (state.brownR + 0.045f * n2) / 1.045f
                    if (abs(n1) > 0.992f) state.dropEnvL = 0.28f else state.dropEnvL *= 0.985f
                    if (abs(n2) > 0.992f) state.dropEnvR = 0.28f else state.dropEnvR *= 0.985f
                    l = state.brownL * 0.34f + n1 * 0.055f + n1 * state.dropEnvL
                    r = state.brownR * 0.34f + n2 * 0.055f + n2 * state.dropEnvR
                }
                Profile.GAMMA_40HZ -> {
                    state.brownL = (state.brownL + 0.02f * n1) / 1.02f
                    state.brownR = (state.brownR + 0.02f * n2) / 1.02f
                    state.phaseL = (state.phaseL + GAMMA_L_STEP) % TWO_PI
                    state.phaseR = (state.phaseR + GAMMA_R_STEP) % TWO_PI
                    l = sin(state.phaseL).toFloat() * 0.14f + state.brownL * 0.22f
                    r = sin(state.phaseR).toFloat() * 0.14f + state.brownR * 0.22f
                }
            }
            val sl = (l * envelope).coerceIn(-0.95f, 0.95f)
            val sr = (r * envelope).coerceIn(-0.95f, 0.95f)
            buf[i * 2] = (sl * 32767f).toInt().toShort()
            buf[i * 2 + 1] = (sr * 32767f).toInt().toShort()
            val al = abs(sl)
            val ar = abs(sr)
            val m = if (al > ar) al else ar
            if (m > peak) peak = m
        }
        outResult.envelope = envelope
        outResult.peak = peak
    }

    internal fun synthesizeSample(profile: Profile, state: SynthState): Pair<Float, Float> {
        val n1 = state.nextSigned()
        val n2 = state.nextSigned()
        return when (profile) {
            Profile.OFF -> 0f to 0f
            Profile.BROWN -> {
                state.brownL = (state.brownL + 0.025f * n1) / 1.025f
                state.brownR = (state.brownR + 0.025f * n2) / 1.025f
                (state.brownL * 0.48f) to (state.brownR * 0.48f)
            }
            Profile.RAIN -> {
                state.brownL = (state.brownL + 0.045f * n1) / 1.045f
                state.brownR = (state.brownR + 0.045f * n2) / 1.045f
                if (abs(n1) > 0.992f) state.dropEnvL = 0.28f else state.dropEnvL *= 0.985f
                if (abs(n2) > 0.992f) state.dropEnvR = 0.28f else state.dropEnvR *= 0.985f
                val shimmerL = n1 * 0.055f + n1 * state.dropEnvL
                val shimmerR = n2 * 0.055f + n2 * state.dropEnvR
                (state.brownL * 0.34f + shimmerL) to (state.brownR * 0.34f + shimmerR)
            }
            Profile.GAMMA_40HZ -> {
                state.brownL = (state.brownL + 0.02f * n1) / 1.02f
                state.brownR = (state.brownR + 0.02f * n2) / 1.02f
                state.phaseL = (state.phaseL + GAMMA_L_STEP) % TWO_PI
                state.phaseR = (state.phaseR + GAMMA_R_STEP) % TWO_PI
                val carrierL = sin(state.phaseL).toFloat() * 0.14f
                val carrierR = sin(state.phaseR).toFloat() * 0.14f
                (carrierL + state.brownL * 0.22f) to (carrierR + state.brownR * 0.22f)
            }
        }
    }
}
