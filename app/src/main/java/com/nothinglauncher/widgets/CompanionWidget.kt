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
import com.nothinglauncher.DeskHudActivity
import com.nothinglauncher.FocusTimerRepository
import com.nothinglauncher.MascotView
import com.nothinglauncher.MediaSessionRepository
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.WeatherRepository
import com.nothinglauncher.perf.HomeSurfaceVisibility
import java.util.Calendar

/**
 * 16th custom widget: "Pip Companion" — live mood & ambient status companion
 * reacting softly to Focus Timer, battery charging, media playback, habits, weather, and night hours.
 */
class CompanionWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_companion
    override val descriptionRes = R.string.element_companion_sub
    override val previewRes = R.drawable.preview_widget_companion
    override val spanX = 4
    override val spanY = 2
    override val minSpanX = 2
    override val minSpanY = 1

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val prefs = NothingPrefs.get(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_companion, host, false)
        val mascot = root.findViewById<MascotView>(R.id.companionMascot)
        val titleTv = root.findViewById<TextView>(R.id.companionTitle)
        val statusTv = root.findViewById<TextView>(R.id.companionStatus)
        val moodPill = root.findViewById<TextView>(R.id.companionMoodPill)

        var manualOverrideMood: MascotView.Mood? = null
        var batteryLevel = -1
        var batteryCharging = false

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
            val weather = WeatherRepository.cached(prefs)
            val habitDone = HabitMatrixWidget.isDoneToday(prefs)
            val streak = HabitMatrixWidget.computeStreak(prefs.habitDates)
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val isLate = prefs.nightDimDots && (hour >= 22 || hour < 7)

            val autoMood = when {
                timer.running -> MascotView.Mood.FOCUS
                batteryCharging -> MascotView.Mood.CHARGING
                media.hasSession && media.isPlaying -> MascotView.Mood.JAMMING
                isLate -> MascotView.Mood.SLEEPY
                habitDone -> MascotView.Mood.HAPPY
                else -> MascotView.Mood.CALM
            }
            val effectiveMood = manualOverrideMood ?: autoMood

            val status = when {
                timer.running -> ctx.getString(R.string.nt_companion_focus, timer.display)
                batteryCharging && batteryLevel >= 0 -> ctx.getString(R.string.nt_companion_charging, batteryLevel)
                media.hasSession && media.isPlaying && media.title.isNotBlank() ->
                    ctx.getString(R.string.nt_companion_jamming, media.title)
                habitDone && streak > 0 -> ctx.getString(R.string.nt_companion_habit_done, streak)
                weather != null -> ctx.getString(R.string.nt_companion_weather, weather.temperature, weather.condition)
                isLate -> ctx.getString(R.string.nt_companion_sleepy)
                else -> ctx.getString(R.string.nt_companion_calm)
            }
            return effectiveMood to status
        }

        fun moodLabel(mood: MascotView.Mood): String = when (mood) {
            MascotView.Mood.CALM -> "Calm"
            MascotView.Mood.HAPPY -> "Happy"
            MascotView.Mood.CURIOUS -> "Curious"
            MascotView.Mood.FOCUS -> "Focus"
            MascotView.Mood.SLEEPY -> "Sleepy"
            MascotView.Mood.JAMMING -> "Vibing"
            MascotView.Mood.CHARGING -> "Charging"
            MascotView.Mood.GUARDIAN -> "Guarded"
        }

        fun bind() {
            AccentTheme.applyWidgetSurface(root, ctx, "companion", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "companion", defaultLight = false)
            titleTv.setTextColor(sc.textPrimary)
            statusTv.setTextColor(sc.textSecondary)
            moodPill.setTextColor(sc.textSecondary)

            mascot.syncFromPrefs(ctx)
            mascot.applySurfaceColors(sc)
            val (resolvedMood, status) = resolveMoodAndStatus()
            mascot.mood = resolvedMood
            statusTv.text = status
            moodPill.text = moodLabel(resolvedMood)
        }

        val batteryReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                readBatteryFromIntent(intent)
                if (root.isAttachedToWindow) bind()
            }
        }
        var batteryRegistered = false
        fun syncBatteryReceiver() {
            val want = root.isAttachedToWindow &&
                root.windowVisibility == View.VISIBLE &&
                root.isShown &&
                HomeSurfaceVisibility.isHostVisible(root)
            if (want && !batteryRegistered) {
                try {
                    val sticky = ContextCompat.registerReceiver(
                        ctx,
                        batteryReceiver,
                        IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                        ContextCompat.RECEIVER_NOT_EXPORTED
                    )
                    readBatteryFromIntent(sticky)
                    batteryRegistered = true
                } catch (_: Throwable) {}
            } else if (!want && batteryRegistered) {
                try { ctx.unregisterReceiver(batteryReceiver) } catch (_: Throwable) {}
                batteryRegistered = false
            }
        }

        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            if (root.isAttachedToWindow) bind()
        }
        val themeListener: () -> Unit = { if (root.isAttachedToWindow) bind() }
        val timerListener: () -> Unit = { if (root.isAttachedToWindow) bind() }
        val mediaListener: (MediaSessionRepository.State) -> Unit = { if (root.isAttachedToWindow) bind() }
        val weatherListener: (WeatherRepository.Weather?) -> Unit = { if (root.isAttachedToWindow) bind() }
        val visibilityListener = {
            syncBatteryReceiver()
            if (root.isAttachedToWindow) bind()
        }

        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                prefs.addListener(prefListener)
                AccentTheme.addThemeListener(themeListener)
                FocusTimerRepository.addListener(timerListener)
                MediaSessionRepository.addListener(mediaListener)
                WeatherRepository.addListener(prefs, weatherListener)
                HomeSurfaceVisibility.addListener(visibilityListener)
                syncBatteryReceiver()
                bind()
            }

            override fun onViewDetachedFromWindow(v: View) {
                HomeSurfaceVisibility.removeListener(visibilityListener)
                prefs.removeListener(prefListener)
                AccentTheme.removeThemeListener(themeListener)
                FocusTimerRepository.removeListener(timerListener)
                MediaSessionRepository.removeListener(mediaListener)
                WeatherRepository.removeListener(weatherListener)
                if (batteryRegistered) {
                    try { ctx.unregisterReceiver(batteryReceiver) } catch (_: Throwable) {}
                    batteryRegistered = false
                }
            }
        })

        val cycleMoods = listOf(
            MascotView.Mood.CALM,
            MascotView.Mood.HAPPY,
            MascotView.Mood.CURIOUS,
            MascotView.Mood.FOCUS,
            MascotView.Mood.SLEEPY
        )
        val reactAndCycle = {
            val current = mascot.mood
            val nextIdx = (cycleMoods.indexOf(current) + 1) % cycleMoods.size
            manualOverrideMood = if (manualOverrideMood != null && nextIdx == 0) null else cycleMoods[nextIdx]
            mascot.reactTap()
            bind()
        }
        mascot.onMascotTap = {
            val current = mascot.mood
            val nextIdx = (cycleMoods.indexOf(current) + 1) % cycleMoods.size
            manualOverrideMood = if (manualOverrideMood != null && nextIdx == 0) null else cycleMoods[nextIdx]
            bind()
        }
        moodPill.setOnClickListener {
            Tactile.tick(it)
            reactAndCycle()
        }
        root.setOnClickListener {
            Tactile.tick(it)
            DeskHudActivity.launch(ctx)
        }

        bind()
        return root
    }
}
