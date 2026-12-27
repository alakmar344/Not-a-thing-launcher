package com.nothinglauncher.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.mindful.FocusModes
import com.nothinglauncher.perf.VisualTier
import java.util.EnumMap
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * Unified zero-asset Studio Audio & Haptics Engine for Not a Thing v26.
 *
 * Consolidates `TactileAudio` and `PipChirpEngine` onto ONE single lightweight daemon thread
 * with pooled static [AudioTrack] buffers, proper `onTrimMemory()` release, and calm etiquette
 * gating:
 * - Respects `RINGER_MODE_SILENT` and `RINGER_MODE_VIBRATE`
 * - Respects `ultraEcoMode` (zero audio wakeups)
 * - Softens/mutes decorative chirps and clicks inside `ZEN` / `NIGHT` / `DEEP_WORK` / `focusMode`
 * - Eliminates per-chirp `AudioTrack` allocation + `Thread.sleep()` churn
 */
object TactileEngine {

    enum class Cue(val minGapMs: Long, val defaultVolume: Float, val exemptFromFocusMute: Boolean = false) {
        TICK(24L, 0.36f),
        CONFIRM(36L, 0.44f),
        MODE_SHIFT(70L, 0.48f, exemptFromFocusMute = true),
        HABIT_DONE(120L, 0.42f, exemptFromFocusMute = true),
        SHEET_OPEN(80L, 0.30f),
        FOCUS_BELL(600L, 0.55f, exemptFromFocusMute = true),
        PIP_HAPPY(450L, 0.24f),
        PIP_LOVE(450L, 0.24f),
        PIP_PING(450L, 0.22f),
        PIP_CELEBRATE(450L, 0.26f),
        PIP_STARTLED(450L, 0.22f),
        PIP_DIZZY(450L, 0.22f)
    }

    private const val SAMPLE_RATE = 22_050

    @Volatile
    private var workerInitialized = false

    private val worker by lazy {
        workerInitialized = true
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "nt-tactile-engine").apply {
                isDaemon = true
                priority = Thread.MAX_PRIORITY - 2
            }
        }
    }

    private val rateLock = Any()
    private val audioLock = Any()
    private val pcmCache = EnumMap<Cue, ShortArray>(Cue::class.java)
    private val trackCache = object : LinkedHashMap<Cue, AudioTrack>(8, 0.75f, true) {}
    private val lastPlayedMs = EnumMap<Cue, Long>(Cue::class.java)
    private const val MAX_POOLED_TRACKS = 6

    /** Pure policy check separated for deterministic unit testing. */
    fun shouldPlayAudio(
        cue: Cue,
        tactileSound: Boolean,
        pipChirps: Boolean,
        focusMode: Boolean,
        ultraEco: Boolean,
        muteWhispersInMode: Boolean,
        ringerMode: Int = AudioManager.RINGER_MODE_NORMAL,
        musicActive: Boolean = false
    ): Boolean {
        if (ultraEco) return false
        if (ringerMode != AudioManager.RINGER_MODE_NORMAL) return false
        val isPip = cue.name.startsWith("PIP_")
        if (isPip) {
            if (!pipChirps || musicActive) return false
            if (focusMode || muteWhispersInMode) return false
            return true
        }
        if (!tactileSound) return false
        if (!cue.exemptFromFocusMute && (focusMode || muteWhispersInMode)) return false
        return true
    }

    fun play(context: Context?, cue: Cue, previewForce: Boolean = false) {
        val ctx = context?.applicationContext ?: return
        val prefs = NothingPrefs.get(ctx)
        val isPip = cue.name.startsWith("PIP_")
        if (!previewForce) {
            if (prefs.ultraEcoMode) return
            if (isPip && (!prefs.showMascot || !prefs.pipSoundChirps || prefs.focusMode || FocusModes.shouldMuteWhispers(prefs))) return
            if (!isPip && (!prefs.tactileSound || (!cue.exemptFromFocusMute && (prefs.focusMode || FocusModes.shouldMuteWhispers(prefs))))) return
        }
        val am = try {
            ctx.getSystemService(AudioManager::class.java)
        } catch (_: Throwable) {
            null
        }
        val ringer = am?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        val music = if (isPip && !previewForce) {
            try {
                am?.isMusicActive == true || com.nothinglauncher.MediaSessionRepository.state.isPlaying
            } catch (_: Throwable) {
                false
            }
        } else {
            false
        }
        val allowed = if (previewForce) {
            ringer == AudioManager.RINGER_MODE_NORMAL
        } else {
            shouldPlayAudio(
                cue = cue,
                tactileSound = prefs.tactileSound,
                pipChirps = prefs.pipSoundChirps,
                focusMode = prefs.focusMode,
                ultraEco = prefs.ultraEcoMode,
                muteWhispersInMode = FocusModes.shouldMuteWhispers(prefs),
                ringerMode = ringer,
                musicActive = music
            )
        }
        if (!allowed) return

        val now = SystemClock.uptimeMillis()
        synchronized(rateLock) {
            val prev = lastPlayedMs[cue] ?: 0L
            if (now - prev < cue.minGapMs) return
            lastPlayedMs[cue] = now
        }
        try {
            worker.execute { playInternal(cue) }
        } catch (_: Throwable) {
        }
    }

    fun hapticTick(view: View) {
        if (!NothingPrefs.get(view.context).ultraEcoMode) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
        play(view.context, Cue.TICK)
    }

    fun hapticConfirm(view: View, cue: Cue = Cue.CONFIRM) {
        if (!NothingPrefs.get(view.context).ultraEcoMode) {
            val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.CONFIRM
            } else {
                HapticFeedbackConstants.KEYBOARD_TAP
            }
            view.performHapticFeedback(flag)
        }
        play(view.context, cue)
    }

    fun hapticReject(view: View) {
        if (!NothingPrefs.get(view.context).ultraEcoMode) {
            val flag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                HapticFeedbackConstants.REJECT
            } else {
                HapticFeedbackConstants.LONG_PRESS
            }
            view.performHapticFeedback(flag)
        }
    }

    /** Releases all pooled AudioTracks on memory trim or when tactile sound is disabled. */
    fun trimMemory() {
        if (!workerInitialized) return
        try {
            worker.execute {
                synchronized(audioLock) {
                    for (track in trackCache.values) {
                        try {
                            track.stop()
                            track.release()
                        } catch (_: Throwable) {
                        }
                    }
                    trackCache.clear()
                }
            }
        } catch (_: Throwable) {
        }
    }

    internal fun <K> pickLruEvictionKey(cache: LinkedHashMap<K, *>, maxEntries: Int): K? {
        if (cache.size < maxEntries) return null
        return cache.entries.firstOrNull()?.key
    }

    private fun playInternal(cue: Cue) {
        synchronized(audioLock) {
            try {
                val minBytes = AudioTrack.getMinBufferSize(
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBytes <= 0) return
                val minFrames = ((minBytes + 1) / 2).coerceAtLeast(88)
                val track = trackCache[cue]?.takeIf { it.state == AudioTrack.STATE_INITIALIZED } ?: run {
                    val data = pcmCache.getOrPut(cue) { synthesize(cue, minFrames) }.let {
                        if (it.size >= minFrames) it else synthesize(cue, minFrames).also { upgraded -> pcmCache[cue] = upgraded }
                    }
                    val created = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(data.size * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                    if (created.state != AudioTrack.STATE_INITIALIZED) {
                        created.release()
                        return
                    }
                    created.write(data, 0, data.size)
                    created.setVolume(cue.defaultVolume)
                    // True LRU eviction: access-ordered LinkedHashMap keeps frequently used cues like TICK warm.
                    pickLruEvictionKey(trackCache, MAX_POOLED_TRACKS)?.let { evictKey ->
                        trackCache.remove(evictKey)?.let { evicted ->
                            try { evicted.stop() } catch (_: Throwable) {}
                            try { evicted.release() } catch (_: Throwable) {}
                        }
                    }
                    trackCache[cue] = created
                    created
                }
                track.stop()
                track.reloadStaticData()
                track.play()
            } catch (_: Throwable) {
                trackCache.remove(cue)?.let {
                    try { it.release() } catch (_: Throwable) {}
                }
            }
        }
    }

    private fun synthesize(cue: Cue, minFrames: Int): ShortArray {
        return when (cue) {
            Cue.TICK -> buildRelay(minFrames, 88, 1950.0, 4200.0, 1150.0, 12000.0)
            Cue.CONFIRM -> buildMultiTone(
                minFrames,
                listOf(Triple(520f, 680f, 0.022f), Triple(780f, 920f, 0.028f)),
                amp = 8500.0
            )
            Cue.MODE_SHIFT -> buildRelay(minFrames, 1200, 320.0, 640.0, 42.0, 9000.0)
            Cue.HABIT_DONE -> buildMultiTone(
                minFrames,
                listOf(Triple(587f, 587f, 0.040f), Triple(880f, 1046f, 0.065f)),
                amp = 7600.0
            )
            Cue.SHEET_OPEN -> buildRelay(minFrames, 420, 260.0, 520.0, 140.0, 6500.0)
            Cue.FOCUS_BELL -> buildBell(minFrames)
            Cue.PIP_HAPPY -> buildMultiTone(minFrames, listOf(Triple(660f, 880f, 0.055f)), amp = 6800.0)
            Cue.PIP_LOVE -> buildMultiTone(minFrames, listOf(Triple(740f, 988f, 0.045f), Triple(988f, 1175f, 0.055f)), amp = 6800.0)
            Cue.PIP_PING -> buildMultiTone(minFrames, listOf(Triple(1046f, 1046f, 0.048f)), amp = 6200.0)
            Cue.PIP_CELEBRATE -> buildMultiTone(
                minFrames,
                listOf(Triple(587f, 740f, 0.040f), Triple(740f, 880f, 0.040f), Triple(880f, 1175f, 0.060f)),
                amp = 7200.0
            )
            Cue.PIP_STARTLED -> buildMultiTone(minFrames, listOf(Triple(520f, 340f, 0.050f)), amp = 6400.0)
            Cue.PIP_DIZZY -> buildMultiTone(minFrames, listOf(Triple(680f, 440f, 0.045f), Triple(440f, 620f, 0.045f)), amp = 6400.0)
        }
    }

    private fun buildRelay(
        minFrames: Int,
        samples: Int,
        f1: Double,
        f2: Double,
        decay: Double,
        amp: Double
    ): ShortArray {
        val len = maxOf(samples, minFrames)
        val buf = ShortArray(len)
        for (i in 0 until minOf(samples, len)) {
            val t = i / SAMPLE_RATE.toDouble()
            val env = exp(-t * decay)
            val tone = sin(2.0 * PI * f1 * t) * 0.65 + sin(2.0 * PI * f2 * t) * 0.35
            buf[i] = (tone * env * amp).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return buf
    }

    private fun buildBell(minFrames: Int): ShortArray {
        val samples = (SAMPLE_RATE * 0.42f).toInt()
        val len = maxOf(samples, minFrames)
        val buf = ShortArray(len)
        for (i in 0 until samples) {
            val t = i / SAMPLE_RATE.toDouble()
            val attack = (t / 0.008).coerceAtMost(1.0)
            val env = attack * exp(-t * 7.5)
            // Warm harmonic singing-bowl overtones
            val tone = sin(2.0 * PI * 528.0 * t) * 0.62 +
                sin(2.0 * PI * 1056.0 * t) * 0.24 +
                sin(2.0 * PI * 1584.0 * t) * 0.14
            buf[i] = (tone * env * 9500.0).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        return buf
    }

    private fun buildMultiTone(
        minFrames: Int,
        notes: List<Triple<Float, Float, Float>>,
        amp: Double
    ): ShortArray {
        val total = notes.sumOf { (it.third * SAMPLE_RATE).toInt() }.coerceAtLeast(1)
        val len = maxOf(total, minFrames)
        val out = ShortArray(len)
        var cursor = 0
        for ((f0, f1, durSec) in notes) {
            val count = (durSec * SAMPLE_RATE).toInt().coerceAtMost(len - cursor)
            if (count <= 0) break
            var phase = 0.0
            for (i in 0 until count) {
                val u = i.toFloat() / count.toFloat()
                val freq = f0 + (f1 - f0) * u
                phase += 2.0 * PI * freq / SAMPLE_RATE
                val env = sin(PI * u)
                out[cursor + i] = (sin(phase) * env * amp)
                    .toInt()
                    .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                    .toShort()
            }
            cursor += count
        }
        return out
    }
}
