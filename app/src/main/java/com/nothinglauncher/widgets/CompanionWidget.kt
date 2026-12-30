package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.BatteryManager
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DayRolloverWatcher
import com.nothinglauncher.EssentialChecklist
import com.nothinglauncher.FocusSoundEngine
import com.nothinglauncher.FocusTimerRepository
import com.nothinglauncher.MascotView
import com.nothinglauncher.MediaSessionRepository
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipCompanionSheet
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.WeatherRepository
import com.nothinglauncher.perf.HomeSurfaceVisibility
import java.util.Calendar

/**
 * 16th home element (v22+): Pocket Companion ("Pip") interactive bento widget.
 *
 * Displays custom companion name, real-time mood & helpful status (next Today task, habit streak,
 * active timer, now playing media, battery), quick one-tap primary action, and opens the full
 * Pip Companion Hub or multi-day Habit History sheet.
 */
class CompanionWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_companion
    override val descriptionRes = R.string.element_companion_sub
    override val previewRes = R.drawable.preview_widget_companion
    override val spanX = 4
    override val spanY = 1
    override val minSpanX = 2
    override val minSpanY = 1

    private enum class QuickAction {
        TOGGLE_TIMER,
        LOG_HABIT,
        COMPLETE_TASK,
        CYCLE_SOUND
    }

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val prefs = NothingPrefs.get(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_companion, host, false)
        val mascot = root.findViewById<MascotView>(R.id.companionMascot)
        val titleTv = root.findViewById<TextView>(R.id.companionTitle)
        val statusTv = root.findViewById<TextView>(R.id.companionStatus)
        val moodPill = root.findViewById<TextView>(R.id.companionMoodPill)
        val actionPill = root.findViewById<TextView?>(R.id.companionActionPill)

        var manualOverrideMood: MascotView.Mood? = null
        var reactionWhisper: String? = null
        var batteryLevel = -1
        var batteryCharging = false
        var activeQuickAction = QuickAction.TOGGLE_TIMER
        var pendingTaskEntry: EssentialChecklist.Entry? = null

        fun readBatteryFromIntent(intent: Intent?) {
            if (intent == null) return
            val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val st = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            if (lvl >= 0 && scale > 0) batteryLevel = (lvl * 100 / scale).coerceIn(0, 100)
            batteryCharging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
        }

        fun resolveMoodAndStatus(): Pair<MascotView.Mood, String> {
            val timer = FocusTimerRepository.snapshot(ctx)
            val media = MediaSessionRepository.state
            val soundPlaying = FocusSoundEngine.isPlaying()
            val weather = WeatherRepository.cached(prefs)
            val habitDone = HabitMatrixWidget.isDoneToday(prefs)
            val habitTitle = HabitMatrixWidget.formattedHabitTitle(prefs)
            val streak = HabitMatrixWidget.computeStreak(prefs.habitDates)
            val nextTask = EssentialChecklist.nextPending(prefs.essentialNote)
            pendingTaskEntry = nextTask
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val isLate = prefs.nightDimDots && (hour >= 22 || hour < 7)

            val autoMood = when {
                timer.running || prefs.focusMode -> MascotView.Mood.FOCUS
                batteryCharging -> MascotView.Mood.CHARGING
                (media.hasSession && media.isPlaying) || soundPlaying -> MascotView.Mood.JAMMING
                nextTask != null && hour in 7..21 -> MascotView.Mood.HELPING
                isLate -> MascotView.Mood.SLEEPY
                habitDone -> MascotView.Mood.HAPPY
                else -> MascotView.Mood.CALM
            }
            val effectiveMood = manualOverrideMood ?: autoMood

            val status = reactionWhisper ?: when {
                timer.running -> ctx.getString(R.string.nt_companion_focus, timer.display)
                batteryCharging && batteryLevel >= 0 -> ctx.getString(R.string.nt_companion_charging, batteryLevel)
                media.hasSession && media.isPlaying && media.title.isNotBlank() ->
                    ctx.getString(R.string.nt_companion_jamming, media.title)
                !habitDone && streak > 0 ->
                    "$habitTitle · ${streak}d streak ready"
                nextTask != null ->
                    "Next: ${nextTask.text}"
                !habitDone ->
                    "Ready to log $habitTitle today"
                habitDone && streak > 0 ->
                    "$habitTitle · ${streak}d streak ✓"
                weather != null -> ctx.getString(R.string.nt_companion_weather, weather.temperature, weather.condition)
                isLate -> ctx.getString(R.string.nt_companion_sleepy)
                else -> ctx.getString(R.string.nt_companion_calm)
            }
            return effectiveMood to status
        }

        val appCtx = ctx.applicationContext ?: ctx
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var focusTicking = false
        var clearWhisperRunnable: Runnable? = null

        fun cancelWhisper() {
            clearWhisperRunnable?.let { root.removeCallbacks(it) }
            clearWhisperRunnable = null
        }

        fun resolveQuickAction(): Pair<QuickAction, String> {
            val timer = FocusTimerRepository.snapshot(ctx)
            val habitDone = HabitMatrixWidget.isDoneToday(prefs)
            val nextTask = pendingTaskEntry
            return when {
                timer.running -> QuickAction.TOGGLE_TIMER to ctx.getString(R.string.nt_pip_pause_chip)
                !habitDone -> QuickAction.LOG_HABIT to ctx.getString(R.string.nt_companion_action_log)
                nextTask != null -> QuickAction.COMPLETE_TASK to ctx.getString(R.string.nt_pip_done_chip)
                FocusSoundEngine.isPlaying() ->
                    QuickAction.CYCLE_SOUND to ctx.getString(FocusSoundEngine.current.labelRes)
                else -> QuickAction.TOGGLE_TIMER to "${timer.durationMinutes.coerceAtLeast(5)}m"
            }
        }

        lateinit var bind: () -> Unit
        val focusTicker = object : Runnable {
            override fun run() {
                if (!focusTicking) return
                val timer = FocusTimerRepository.snapshot(ctx)
                if (root.isAttachedToWindow &&
                    HomeSurfaceVisibility.isActive(root) &&
                    timer.running
                ) {
                    bind()
                    handler.postDelayed(this, FocusTimerRepository.nextTickDelayMs(ctx))
                } else {
                    focusTicking = false
                }
            }
        }
        fun syncFocusTicker() {
            val want = root.isAttachedToWindow &&
                HomeSurfaceVisibility.isActive(root) &&
                FocusTimerRepository.snapshot(ctx).running
            if (want && !focusTicking) {
                focusTicking = true
                handler.postDelayed(focusTicker, FocusTimerRepository.nextTickDelayMs(ctx))
            } else if (!want && focusTicking) {
                focusTicking = false
                handler.removeCallbacks(focusTicker)
            }
        }

        bind = {
            AccentTheme.applyWidgetSurface(root, ctx, "companion", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "companion", defaultLight = false)
            titleTv.text = prefs.pipName
            titleTv.setTextColor(sc.textPrimary)
            statusTv.setTextColor(sc.textSecondary)
            AccentTheme.applySurfacePill(moodPill, sc, active = false)
            moodPill.setTextColor(sc.textSecondary)
            actionPill?.let {
                AccentTheme.applySurfacePill(it, sc, active = false)
                it.setTextColor(AccentTheme.accentColorFor(ctx, sc))
            }

            mascot.visibility = if (prefs.showMascot) View.VISIBLE else View.GONE
            val (resolvedMood, status) = resolveMoodAndStatus()
            if (prefs.showMascot) {
                mascot.syncFromPrefs(ctx)
                mascot.applySurfaceColors(sc.textPrimary)
                mascot.mood = resolvedMood
            }
            statusTv.text = status
            moodPill.text = PipCompanionSheet.moodLabel(resolvedMood)

            val (qa, qaLabel) = resolveQuickAction()
            activeQuickAction = qa
            actionPill?.text = qaLabel
            syncFocusTicker()
        }

        val batteryReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                readBatteryFromIntent(intent)
                if (root.isAttachedToWindow) bind()
            }
        }
        var batteryRegistered = false
        fun syncBatteryReceiver() {
            val want = HomeSurfaceVisibility.isActive(root)
            if (want && !batteryRegistered) {
                try {
                    val sticky = appCtx.registerReceiver(
                        batteryReceiver,
                        IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                    )
                    readBatteryFromIntent(sticky)
                    batteryRegistered = true
                } catch (_: Throwable) {}
            } else if (!want && batteryRegistered) {
                try { appCtx.unregisterReceiver(batteryReceiver) } catch (_: Throwable) {}
                batteryRegistered = false
            }
        }

        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                NothingPrefs.K_ACCENT_PALETTE,
                NothingPrefs.K_FOCUS_MODE,
                NothingPrefs.K_WIDGET_SURFACES,
                NothingPrefs.K_NIGHT_DIM,
                NothingPrefs.K_SHOW_MASCOT,
                NothingPrefs.K_PIP_FINISH,
                NothingPrefs.K_PIP_FLAIR,
                NothingPrefs.K_PIP_PINNED_MOOD,
                NothingPrefs.K_PIP_NAME,
                NothingPrefs.K_PIP_AMBIENT,
                NothingPrefs.K_ICON_SHAPE,
                NothingPrefs.K_HOME_MODE,
                NothingPrefs.K_AUTO_SCHEDULE_MODES,
                NothingPrefs.K_ULTRA_ECO,
                "v13_habit_dates",
                "v13_habit_title",
                "v13_essential_note" -> if (root.isAttachedToWindow) bind()
            }
        }
        val themeListener: () -> Unit = { if (root.isAttachedToWindow) bind() }
        val timerListener: () -> Unit = { if (root.isAttachedToWindow) bind() }
        val mediaListener: (MediaSessionRepository.State) -> Unit = { if (root.isAttachedToWindow) bind() }
        val weatherListener: (WeatherRepository.Weather?) -> Unit = { if (root.isAttachedToWindow) bind() }
        val soundListener: (FocusSoundEngine.Profile) -> Unit = { if (root.isAttachedToWindow) bind() }
        val visibilityListener = {
            syncBatteryReceiver()
            syncFocusTicker()
            if (root.isAttachedToWindow) bind()
        }

        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                PipInteractions.register(mascot, PipInteractions.Scope.WIDGET)
                prefs.addListener(prefListener)
                AccentTheme.addThemeListener(themeListener)
                FocusTimerRepository.addListener(timerListener)
                MediaSessionRepository.addListener(mediaListener)
                WeatherRepository.addListener(prefs, weatherListener)
                FocusSoundEngine.addListener(soundListener)
                HomeSurfaceVisibility.addListener(visibilityListener)
                syncBatteryReceiver()
                bind()
            }

            override fun onViewDetachedFromWindow(v: View) {
                cancelWhisper()
                focusTicking = false
                handler.removeCallbacks(focusTicker)
                PipInteractions.unregister(mascot)
                HomeSurfaceVisibility.removeListener(visibilityListener)
                prefs.removeListener(prefListener)
                AccentTheme.removeThemeListener(themeListener)
                FocusTimerRepository.removeListener(timerListener)
                MediaSessionRepository.removeListener(mediaListener)
                WeatherRepository.removeListener(weatherListener)
                FocusSoundEngine.removeListener(soundListener)
                if (batteryRegistered) {
                    try { appCtx.unregisterReceiver(batteryReceiver) } catch (_: Throwable) {}
                    batteryRegistered = false
                }
            }
        })
        DayRolloverWatcher.attach(root) { bind() }

        val cycleMoods = listOf(
            MascotView.Mood.CALM,
            MascotView.Mood.HAPPY,
            MascotView.Mood.HELPING,
            MascotView.Mood.EXCITED,
            MascotView.Mood.CURIOUS,
            MascotView.Mood.SMART,
            MascotView.Mood.FOCUS,
            MascotView.Mood.SLEEPY
        )
        val reactAndCycle = {
            cancelWhisper()
            reactionWhisper = null
            val current = mascot.mood
            val nextIdx = (cycleMoods.indexOf(current) + 1) % cycleMoods.size
            manualOverrideMood = if (manualOverrideMood != null && nextIdx == 0) null else cycleMoods[nextIdx]
            mascot.reactTap()
            bind()
        }
        mascot.onMascotReaction = { r ->
            reactionWhisper = when (r) {
                MascotView.Reaction.PET_BLISS -> ctx.getString(R.string.nt_pip_whisper_pet)
                MascotView.Reaction.FLING_DIZZY -> ctx.getString(R.string.nt_pip_whisper_dizzy)
                MascotView.Reaction.DOUBLE_TAP_LOVE -> ctx.getString(R.string.nt_pip_whisper_love)
                else -> null
            }
            cancelWhisper()
            if (reactionWhisper != null) {
                statusTv.text = reactionWhisper
                val runnable = Runnable {
                    clearWhisperRunnable = null
                    if (root.isAttachedToWindow) {
                        reactionWhisper = null
                        bind()
                    }
                }
                clearWhisperRunnable = runnable
                root.postDelayed(runnable, 1500L)
            }
        }
        mascot.onMascotTap = {
            reactionWhisper = null
            val current = mascot.mood
            val nextIdx = (cycleMoods.indexOf(current) + 1) % cycleMoods.size
            manualOverrideMood = if (manualOverrideMood != null && nextIdx == 0) null else cycleMoods[nextIdx]
            bind()
        }
        mascot.onMascotLongPress = {
            PipCompanionSheet.show(ctx)
        }
        mascot.onMascotDoubleTap = {
            PipCompanionSheet.show(ctx)
        }
        moodPill.setOnClickListener {
            Tactile.tick(it)
            reactAndCycle()
        }
        actionPill?.setOnClickListener {
            Tactile.confirm(it)
            reactionWhisper = null
            when (activeQuickAction) {
                QuickAction.TOGGLE_TIMER -> {
                    val st = FocusTimerRepository.snapshot(ctx)
                    if (!st.running && st.finished) FocusTimerRepository.setPresetMinutes(ctx, 25)
                    FocusTimerRepository.toggleStartPause(ctx)
                    mascot.reactNod()
                }
                QuickAction.LOG_HABIT -> {
                    val added = HabitMatrixWidget.toggleToday(prefs)
                    if (added) {
                        mascot.reactCelebrate()
                        PipInteractions.notifyCelebrate()
                    } else {
                        mascot.reactNod()
                    }
                }
                QuickAction.COMPLETE_TASK -> {
                    val entry = pendingTaskEntry
                    if (entry != null) {
                        prefs.essentialNote = EssentialChecklist.toggleLine(prefs.essentialNote, entry.lineIndex)
                        mascot.reactCelebrate()
                        PipInteractions.notifyCelebrate()
                    }
                }
                QuickAction.CYCLE_SOUND -> {
                    val next = FocusSoundEngine.cycle()
                    if (next != FocusSoundEngine.Profile.OFF) prefs.soundscapePreset = next.ordinal
                    mascot.reactTap()
                }
            }
            bind()
        }
        actionPill?.setOnLongClickListener {
            Tactile.tick(it)
            HabitMatrixWidget.showHistorySheet(ctx) { bind() }
            true
        }
        root.setOnClickListener {
            Tactile.tick(it)
            PipCompanionSheet.show(ctx)
        }

        bind()
        return root
    }
}
