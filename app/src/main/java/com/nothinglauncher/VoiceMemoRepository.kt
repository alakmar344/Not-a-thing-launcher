package com.nothinglauncher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Local Voice-to-Dot Memo recorder & player stored inside `filesDir/voice_memos/`.
 * Strictly opt-in (`RECORD_AUDIO` requested only when the user taps Record), and cleanly releases
 * recorder/player resources on pause/stop.
 */
object VoiceMemoRepository {

    data class Memo(val file: File, val name: String, val createdAtMs: Long, val label: String)

    private const val MAX_RECORD_MS = 10 * 60 * 1000
    private const val MAX_RECORD_BYTES = 16L * 1024L * 1024L

    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val memoFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d · HH:mm", Locale.US)

    @Volatile private var recorder: MediaRecorder? = null
    @Volatile private var recordingFile: File? = null
    @Volatile private var player: MediaPlayer? = null
    @Volatile private var playingPath: String? = null
    private val listeners = CopyOnWriteArraySet<() -> Unit>()

    val isRecording: Boolean get() = recorder != null
    val activePlayingPath: String? get() = playingPath

    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }
    private fun notifyListeners() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listeners.forEach { it() }
        } else {
            mainHandler.post { listeners.forEach { it() } }
        }
    }

    fun hasRecordPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

    private fun memoDir(context: Context): File = File(context.filesDir, "voice_memos").apply { mkdirs() }

    private fun isSafeMemoFile(file: File, expectedDir: File? = null): Boolean {
        return try {
            val canonical = file.canonicalFile
            val parent = canonical.parentFile ?: return false
            if (expectedDir != null) {
                parent == expectedDir.canonicalFile && canonical.name.endsWith(".m4a") && !canonical.name.contains("..")
            } else {
                parent.name == "voice_memos" && canonical.name.endsWith(".m4a") && !canonical.name.contains("..") &&
                    !file.name.contains("..") && file.name.endsWith(".m4a")
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun listMemos(context: Context): List<Memo> {
        val dir = memoDir(context)
        val activeRec = recordingFile
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".m4a") } ?: return emptyList()
        val zone = ZoneId.systemDefault()
        val fmt = memoFormatter.withLocale(Locale.getDefault())
        return files.mapNotNull { f ->
            if (activeRec != null && f.absolutePath == activeRec.absolutePath) return@mapNotNull null
            if (f.length() <= 0L) {
                try { f.delete() } catch (_: Throwable) {}
                return@mapNotNull null
            }
            val ts = f.lastModified()
            val lbl = fmt.format(Instant.ofEpochMilli(ts).atZone(zone)).uppercase(Locale.getDefault())
            Memo(f, f.nameWithoutExtension, ts, lbl)
        }.sortedByDescending { it.createdAtMs }
    }

    fun startRecording(context: Context): Boolean {
        if (!hasRecordPermission(context)) return false
        val started = synchronized(lock) {
            stopPlaybackLocked()
            stopRecordingLocked()
            val suffix = UUID.randomUUID().toString().take(8)
            val file = File(memoDir(context), "MEMO_${System.currentTimeMillis()}_$suffix.m4a")
            var r: MediaRecorder? = null
            try {
                @Suppress("DEPRECATION")
                r = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else MediaRecorder()
                r.setAudioSource(MediaRecorder.AudioSource.MIC)
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setAudioEncodingBitRate(64_000)
                r.setAudioSamplingRate(22_050)
                r.setMaxDuration(MAX_RECORD_MS)
                r.setMaxFileSize(MAX_RECORD_BYTES)
                r.setOnInfoListener { mr, what, _ ->
                    if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED ||
                        what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED
                    ) {
                        synchronized(lock) {
                            if (recorder === mr) stopRecordingLocked()
                        }
                        notifyListeners()
                    }
                }
                r.setOnErrorListener { mr, _, _ ->
                    synchronized(lock) {
                        if (recorder === mr) stopRecordingLocked()
                    }
                    notifyListeners()
                }
                r.setOutputFile(file.absolutePath)
                r.prepare()
                r.start()
                recorder = r
                recordingFile = file
                true
            } catch (_: Throwable) {
                try { r?.release() } catch (_: Throwable) {}
                try { file.delete() } catch (_: Throwable) {}
                recorder = null
                recordingFile = null
                false
            }
        }
        if (started) notifyListeners()
        return started
    }

    fun stopRecording(): File? {
        val out = synchronized(lock) { stopRecordingLocked() }
        notifyListeners()
        return out
    }

    private fun stopRecordingLocked(): File? {
        val r = recorder ?: return null
        val file = recordingFile
        recorder = null
        recordingFile = null
        try {
            r.stop()
        } catch (_: Throwable) {
            try { file?.delete() } catch (_: Throwable) {}
        } finally {
            try { r.release() } catch (_: Throwable) {}
        }
        return file?.takeIf { it.exists() && it.length() > 0 }
    }

    /** Normalized microphone level 0..1 while recording. */
    fun amplitude01(): Float = synchronized(lock) {
        val r = recorder ?: return 0f
        try {
            (r.maxAmplitude / 16000f).coerceIn(0.08f, 1f)
        } catch (_: Throwable) {
            0.2f
        }
    }

    fun togglePlayback(memo: Memo, context: Context? = null): Boolean {
        val expectedDir = context?.let { File(it.filesDir, "voice_memos") }
        val playing = synchronized(lock) {
            if (!isSafeMemoFile(memo.file, expectedDir)) return@synchronized false
            if (playingPath == memo.file.absolutePath) {
                stopPlaybackLocked()
                false
            } else {
                stopRecordingLocked()
                stopPlaybackLocked()
                var p: MediaPlayer? = null
                try {
                    p = MediaPlayer()
                    p.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    p.setDataSource(memo.file.canonicalPath)
                    val self = p
                    p.setOnCompletionListener {
                        val changed = synchronized(lock) {
                            if (player === self) stopPlaybackLocked() else false
                        }
                        if (changed) notifyListeners()
                    }
                    p.setOnErrorListener { _, _, _ ->
                        val changed = synchronized(lock) {
                            if (player === self) stopPlaybackLocked() else false
                        }
                        if (changed) notifyListeners()
                        true
                    }
                    player = p
                    playingPath = memo.file.absolutePath
                    p.setOnPreparedListener { mp ->
                        val shouldStart = synchronized(lock) { player === mp }
                        if (shouldStart) {
                            try {
                                mp.start()
                            } catch (_: Throwable) {
                                synchronized(lock) { if (player === mp) stopPlaybackLocked() }
                                notifyListeners()
                            }
                        }
                    }
                    p.prepareAsync()
                    true
                } catch (_: Throwable) {
                    try { p?.release() } catch (_: Throwable) {}
                    stopPlaybackLocked()
                    false
                }
            }
        }
        notifyListeners()
        return playing
    }

    fun deleteMemo(memo: Memo, context: Context? = null) {
        val expectedDir = context?.let { File(it.filesDir, "voice_memos") }
        synchronized(lock) {
            if (recordingFile?.absolutePath == memo.file.absolutePath) return@synchronized
            if (!isSafeMemoFile(memo.file, expectedDir)) return@synchronized
            if (playingPath == memo.file.absolutePath) stopPlaybackLocked()
            try { memo.file.delete() } catch (_: Throwable) {}
        }
        notifyListeners()
    }

    fun stopPlayback() {
        val changed = synchronized(lock) { stopPlaybackLocked() }
        if (changed) notifyListeners()
    }

    private fun stopPlaybackLocked(): Boolean {
        val p = player ?: run {
            playingPath = null
            return false
        }
        player = null
        playingPath = null
        try { p.stop() } catch (_: Throwable) {}
        try { p.release() } catch (_: Throwable) {}
        return true
    }

    fun releaseAll() {
        synchronized(lock) {
            stopRecordingLocked()
            stopPlaybackLocked()
        }
        notifyListeners()
    }
}
