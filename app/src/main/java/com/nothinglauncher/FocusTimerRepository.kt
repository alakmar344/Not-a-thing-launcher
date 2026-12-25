package com.nothinglauncher

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.Locale
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Shared state machine for the Focus Pomodoro Timer & Stopwatch across Essential Space and
 * [com.nothinglauncher.widgets.FocusTimerWidget]. Persists timestamps and daily session tallies
 * in [NothingPrefs] so state survives activity recreation with zero background services or wakeups.
 */
object FocusTimerRepository {

    data class State(
        val isStopwatch: Boolean,
        val running: Boolean,
        val display: String,
        val progress01: Float,
        val finished: Boolean,
        val durationMinutes: Int,
        val completedToday: Int = 0,
        val focusMinutesToday: Int = 0
    )

    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val sessionLock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var autoSoundStartedByTimer = false

    init {
        FocusSoundEngine.setManualSwitchListener { autoSoundStartedByTimer = false }
    }

    fun todayKey(nowMs: Long = System.currentTimeMillis()): String =
        com.nothinglauncher.core.SystemEventHub.dayKey(nowMs)

    fun todayStats(context: Context, nowMs: Long = System.currentTimeMillis()): Pair<Int, Int> {
        val p = NothingPrefs.get(context)
        val today = todayKey(nowMs)
        return if (p.focusSessionsDate == today) {
            p.focusSessionsCount to p.focusMinutesToday
        } else {
            0 to 0
        }
    }

    private fun recordCompletedSession(p: NothingPrefs, minutes: Int, nowMs: Long) {
        val today = todayKey(nowMs)
        if (p.focusSessionsDate != today) {
            p.focusSessionsDate = today
            p.focusSessionsCount = 1
            p.focusMinutesToday = minutes
        } else {
            p.focusSessionsCount = p.focusSessionsCount + 1
            p.focusMinutesToday = p.focusMinutesToday + minutes
        }
    }

    private fun startAutoSoundIfEnabled(context: Context, p: NothingPrefs) {
        if (!p.focusAutoSound) return
        val profile = when (p.soundscapePreset) {
            2 -> FocusSoundEngine.Profile.RAIN
            3 -> FocusSoundEngine.Profile.GAMMA_40HZ
            else -> FocusSoundEngine.Profile.BROWN
        }
        FocusSoundEngine.setContext(context)
        FocusSoundEngine.setProfile(profile, fromTimer = true)
        autoSoundStartedByTimer = true
    }

    private fun stopAutoSoundIfOwned() {
        if (autoSoundStartedByTimer) {
            autoSoundStartedByTimer = false
            FocusSoundEngine.stop()
        }
    }

    fun addListener(listener: () -> Unit) { listeners += listener }
    fun removeListener(listener: () -> Unit) { listeners -= listener }
    private fun notifyListeners() {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            listeners.forEach { it() }
        } else {
            mainHandler.post { listeners.forEach { it() } }
        }
    }

    fun snapshot(context: Context, nowMs: Long = System.currentTimeMillis()): State {
        val p = NothingPrefs.get(context)
        if (p.timerStopwatchMode) {
            val elapsed = if (p.timerRunning && p.stopwatchStartMs > 0L) {
                p.stopwatchAccumMs + (nowMs - p.stopwatchStartMs).coerceAtLeast(0L)
            } else {
                p.stopwatchAccumMs
            }
            val sec = (elapsed / 1000L).toInt()
            val mins = sec / 60
            val secs = sec % 60
            val text = String.format(Locale.US, "%02d:%02d", mins.coerceAtMost(999), secs)
            val progress = ((sec % 60) / 60f)
            val (sessions, focusMins) = todayStats(context, nowMs)
            return State(true, p.timerRunning, text, progress, false, 0, sessions, focusMins)
        }

        val duration = p.timerDurationMs.coerceAtLeast(60_000L)
        val rem: Long
        var justCompleted = false
        synchronized(sessionLock) {
            rem = if (p.timerRunning) {
                (p.timerEndAtMs - nowMs).coerceIn(0L, duration)
            } else {
                p.timerRemainingMs.coerceIn(0L, duration)
            }
            if (p.timerRunning && rem == 0L) {
                p.timerRunning = false
                p.timerRemainingMs = 0L
                val sessionMins = (duration / 60_000L).toInt().coerceAtLeast(1)
                recordCompletedSession(p, sessionMins, nowMs)
                stopAutoSoundIfOwned()
                justCompleted = true
            }
        }
        if (justCompleted) {
            com.nothinglauncher.core.TactileEngine.play(context, com.nothinglauncher.core.TactileEngine.Cue.FOCUS_BELL)
            if (Looper.myLooper() == Looper.getMainLooper()) {
                PipInteractions.notifyCelebrate()
                listeners.forEach { it() }
            } else {
                mainHandler.post {
                    PipInteractions.notifyCelebrate()
                    listeners.forEach { it() }
                }
            }
        }
        val totalSec = ((rem + 999L) / 1000L).toInt()
        val mins = totalSec / 60
        val secs = totalSec % 60
        val text = String.format(Locale.US, "%02d:%02d", mins.coerceAtMost(999), secs)
        val progress = (rem.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
        val (sessions, focusMins) = todayStats(context, nowMs)
        return State(
            isStopwatch = false,
            running = p.timerRunning,
            display = text,
            progress01 = progress,
            finished = rem == 0L,
            durationMinutes = (duration / 60_000L).toInt(),
            completedToday = sessions,
            focusMinutesToday = focusMins
        )
    }

    /**
     * Delay until the next visible second transition so running timers/stopwatches tick once per
     * second aligned to boundary instead of polling multiple times per second.
     */
    fun nextTickDelayMs(context: Context, nowMs: Long = System.currentTimeMillis()): Long {
        val p = NothingPrefs.get(context)
        if (!p.timerRunning) return 1000L
        return if (p.timerStopwatchMode) {
            val elapsed = if (p.stopwatchStartMs > 0L) {
                p.stopwatchAccumMs + (nowMs - p.stopwatchStartMs).coerceAtLeast(0L)
            } else {
                p.stopwatchAccumMs
            }
            ((1000L - (elapsed % 1000L)) + 16L).coerceIn(200L, 1020L)
        } else {
            val rem = (p.timerEndAtMs - nowMs).coerceAtLeast(0L)
            if (rem == 0L) 200L
            else {
                val mod = rem % 1000L
                ((if (mod == 0L) 1000L else mod) + 16L).coerceIn(200L, 1020L)
            }
        }
    }

    fun toggleStartPause(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val p = NothingPrefs.get(context)
        var startSound = false
        synchronized(sessionLock) {
            if (p.timerStopwatchMode) {
                if (p.timerRunning) {
                    val add = if (p.stopwatchStartMs > 0L) (nowMs - p.stopwatchStartMs).coerceAtLeast(0L) else 0L
                    p.stopwatchAccumMs += add
                    p.stopwatchStartMs = 0L
                    p.timerRunning = false
                    stopAutoSoundIfOwned()
                } else {
                    p.stopwatchStartMs = nowMs
                    p.timerRunning = true
                }
            } else {
                if (p.timerRunning) {
                    p.timerRemainingMs = (p.timerEndAtMs - nowMs).coerceIn(0L, p.timerDurationMs.coerceAtLeast(60_000L))
                    p.timerRunning = false
                    stopAutoSoundIfOwned()
                } else {
                    val base = if (p.timerRemainingMs <= 0L) p.timerDurationMs else p.timerRemainingMs
                    p.timerRemainingMs = base
                    p.timerEndAtMs = nowMs + base
                    p.timerRunning = true
                    startSound = true
                }
            }
        }
        if (startSound) startAutoSoundIfEnabled(context, p)
        notifyListeners()
    }

    fun reset(context: Context) {
        val p = NothingPrefs.get(context)
        synchronized(sessionLock) {
            p.timerRunning = false
            stopAutoSoundIfOwned()
            if (p.timerStopwatchMode) {
                p.stopwatchAccumMs = 0L
                p.stopwatchStartMs = 0L
            } else {
                p.timerRemainingMs = p.timerDurationMs
                p.timerEndAtMs = 0L
            }
        }
        notifyListeners()
    }

    private fun applyPresetMinutes(p: NothingPrefs, minutes: Int) {
        synchronized(sessionLock) {
            p.timerStopwatchMode = false
            p.timerRunning = false
            stopAutoSoundIfOwned()
            p.timerDurationMs = minutes.coerceIn(1, 180) * 60_000L
            p.timerRemainingMs = p.timerDurationMs
            p.timerEndAtMs = 0L
        }
        notifyListeners()
    }

    fun setPresetMinutes(context: Context, minutes: Int) {
        applyPresetMinutes(NothingPrefs.get(context), minutes)
    }

    fun cyclePresetOrAdd(context: Context) {
        val p = NothingPrefs.get(context)
        if (p.timerStopwatchMode) {
            reset(context)
            return
        }
        val currentMin = (p.timerDurationMs / 60_000L).toInt()
        val nextMin = when {
            currentMin < 10 -> 10
            currentMin < 15 -> 15
            currentMin < 25 -> 25
            currentMin < 45 -> 45
            else -> 5
        }
        applyPresetMinutes(p, nextMin)
    }

    fun toggleMode(context: Context) {
        val p = NothingPrefs.get(context)
        synchronized(sessionLock) {
            p.timerRunning = false
            stopAutoSoundIfOwned()
            p.timerStopwatchMode = !p.timerStopwatchMode
            if (!p.timerStopwatchMode && p.timerRemainingMs <= 0L) {
                p.timerRemainingMs = p.timerDurationMs
            }
        }
        notifyListeners()
    }
}
