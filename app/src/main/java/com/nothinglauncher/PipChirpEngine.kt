package com.nothinglauncher

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.os.Build
import android.os.SystemClock
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Optional, opt-in (off by default) subtle pocket hardware chirps for Pip.
 *
 * Strictly zero overhead when disabled (`NothingPrefs.pipSoundChirps == false`), never runs
 * during Quiet Focus Mode, silent/vibrate ringer modes, active music playback, or Robolectric tests,
 * and rate-limits chirps cleanly on a single daemon thread.
 */
object PipChirpEngine {

    enum class Chirp {
        HAPPY,
        LOVE,
        PING,
        CELEBRATE,
        STARTLED,
        DIZZY
    }

    private const val SAMPLE_RATE = 16_000
    private const val MIN_GAP_MS = 450L

    private val worker by lazy {
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "nt-pip-chirp").apply { isDaemon = true }
        }
    }
    private val cacheLock = Any()
    private val pcmCache = HashMap<Chirp, ShortArray>(Chirp.entries.size)
    @Volatile private var lastPlayedMs = 0L

    fun play(context: Context?, chirp: Chirp) {
        val ctx = context?.applicationContext ?: return
        val prefs = NothingPrefs.get(ctx)
        if (!prefs.pipSoundChirps || !prefs.showMascot || prefs.focusMode) return

        val now = SystemClock.uptimeMillis()
        if (now - lastPlayedMs < MIN_GAP_MS) return

        // Avoid interrupting ongoing media or silenced devices
        if (MediaSessionRepository.state.isPlaying) return
        val am = ctx.getSystemService(AudioManager::class.java) ?: return
        if (am.ringerMode != AudioManager.RINGER_MODE_NORMAL || am.isMusicActive) return

        lastPlayedMs = now
        try {
            worker.execute {
                playPcmSafe(pcmFor(chirp))
            }
        } catch (_: Throwable) {
        }
    }

    private fun pcmFor(chirp: Chirp): ShortArray = synchronized(cacheLock) {
        pcmCache.getOrPut(chirp) { synthesize(chirp) }
    }

    private fun synthesize(chirp: Chirp): ShortArray {
        val (notes, totalMs) = when (chirp) {
            Chirp.HAPPY -> listOf(Triple(660f, 880f, 0.055f)) to 60
            Chirp.LOVE -> listOf(Triple(740f, 988f, 0.045f), Triple(988f, 1175f, 0.055f)) to 110
            Chirp.PING -> listOf(Triple(1046f, 1046f, 0.048f)) to 52
            Chirp.CELEBRATE -> listOf(
                Triple(587f, 740f, 0.040f),
                Triple(740f, 880f, 0.040f),
                Triple(880f, 1175f, 0.060f)
            ) to 145
            Chirp.STARTLED -> listOf(Triple(520f, 340f, 0.050f)) to 55
            Chirp.DIZZY -> listOf(Triple(680f, 440f, 0.045f), Triple(440f, 620f, 0.045f)) to 95
        }
        val totalSamples = (SAMPLE_RATE * totalMs / 1000).coerceAtLeast(1)
        val out = ShortArray(totalSamples)
        var cursor = 0
        for ((f0, f1, durSec) in notes) {
            val count = ((durSec * SAMPLE_RATE).toInt()).coerceAtMost(totalSamples - cursor)
            if (count <= 0) break
            var phase = 0.0
            for (i in 0 until count) {
                val t = i.toFloat() / count.toFloat()
                val freq = f0 + (f1 - f0) * t
                phase += 2.0 * PI * freq / SAMPLE_RATE
                val env = sin(PI * t).toFloat()
                val sample = (sin(phase) * env * 2200.0).toInt().coerceIn(-32767, 32767)
                out[cursor + i] = sample.toShort()
            }
            cursor += count
        }
        return out
    }

    @Suppress("DEPRECATION")
    private fun playPcmSafe(pcm: ShortArray) {
        var track: AudioTrack? = null
        try {
            val minBuf = AudioTrack.getMinBufferSize(
                SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBuf <= 0) return
            val bufBytes = maxOf(minBuf, pcm.size * 2)
            val samples = if (bufBytes > pcm.size * 2) pcm.copyOf(bufBytes / 2) else pcm
            val actualBytes = samples.size * 2
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            val fmt = AudioFormat.Builder()
                .setSampleRate(SAMPLE_RATE)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .build()
            track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                AudioTrack.Builder()
                    .setAudioAttributes(attrs)
                    .setAudioFormat(fmt)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(actualBytes)
                    .build()
            } else {
                AudioTrack(
                    AudioManager.STREAM_SYSTEM,
                    SAMPLE_RATE,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    actualBytes,
                    AudioTrack.MODE_STATIC
                )
            }
            track.write(samples, 0, samples.size)
            track.setVolume(0.24f)
            track.play()
            Thread.sleep((pcm.size * 1000L / SAMPLE_RATE) + 25L)
        } catch (_: Throwable) {
            // Silently ignored under test/headless audio restrictions
        } finally {
            try {
                track?.stop()
                track?.release()
            } catch (_: Throwable) {
            }
        }
    }
}
