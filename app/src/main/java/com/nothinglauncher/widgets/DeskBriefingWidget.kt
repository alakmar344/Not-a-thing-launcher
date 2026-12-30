package com.nothinglauncher.widgets

import android.app.AlarmManager
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DeskHudActivity
import com.nothinglauncher.FocusTimerRepository
import com.nothinglauncher.HardwareControlRepository
import com.nothinglauncher.MascotView
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.WeatherRepository
import java.util.Calendar
import java.util.Locale

/**
 * 12th dot-matrix home element: live Desk Briefing & 1-tap Glyph Desk HUD launcher.
 * Surfaces next calendar event, alarm, cached weather, and opens [DeskHudActivity].
 */
class DeskBriefingWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_desk
    override val descriptionRes = R.string.element_desk_sub
    override val previewRes = R.drawable.preview_widget_desk
    override val spanX = 4
    override val spanY = 2
    override val minSpanX = 2
    override val minSpanY = 2

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val prefs = NothingPrefs.get(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_desk_briefing, host, false)
        val dot = root.findViewById<View>(R.id.deskWidgetDot)
        val label = root.findViewById<TextView>(R.id.deskWidgetLabel)
        val mascot = root.findViewById<MascotView?>(R.id.deskWidgetMascot)
        val weatherTv = root.findViewById<TextView>(R.id.deskWidgetWeather)
        val headline = root.findViewById<TextView>(R.id.deskWidgetHeadline)
        val sub = root.findViewById<TextView>(R.id.deskWidgetSub)
        val launchBtn = root.findViewById<TextView>(R.id.deskWidgetLaunch)
        val timerBtn = root.findViewById<TextView>(R.id.deskWidgetTimerBtn)

        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var timerTicking = false
        var cachedEvStr: String? = null
        var calendarQueryGen = 0

        fun bindTimerPill() {
            val st = FocusTimerRepository.snapshot(ctx)
            val sc = AccentTheme.surfaceColors(ctx, "desk", defaultLight = false)
            timerBtn.text = if (st.running) "▶ ${st.display}" else st.display
            AccentTheme.applySurfacePill(timerBtn, sc, active = false)
            if (st.running) timerBtn.setTextColor(AccentTheme.accentColorFor(ctx, sc))
        }

        val timerTicker = object : Runnable {
            override fun run() {
                if (!timerTicking) return
                val st = FocusTimerRepository.snapshot(ctx)
                if (root.isAttachedToWindow &&
                    com.nothinglauncher.perf.HomeSurfaceVisibility.isActive(root) &&
                    st.running
                ) {
                    bindTimerPill()
                    handler.postDelayed(this, FocusTimerRepository.nextTickDelayMs(ctx))
                } else {
                    timerTicking = false
                }
            }
        }
        fun syncTimerTicker() {
            val want = root.isAttachedToWindow &&
                com.nothinglauncher.perf.HomeSurfaceVisibility.isActive(root) &&
                FocusTimerRepository.snapshot(ctx).running
            if (want && !timerTicking) {
                timerTicking = true
                handler.postDelayed(timerTicker, FocusTimerRepository.nextTickDelayMs(ctx))
            } else if (!want && timerTicking) {
                timerTicking = false
                handler.removeCallbacks(timerTicker)
            }
        }

        fun updateSubLine() {
            val alarm = (ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.nextAlarmClock
            val alarmStr = alarm?.let {
                val p = if (DateFormat.is24HourFormat(ctx)) "EEE HH:mm" else "EEE h:mm a"
                ctx.getString(R.string.nt_desk_alarm_fmt, DateFormat.format(p, it.triggerTime))
            }
            sub.text = listOfNotNull(cachedEvStr, alarmStr).joinToString(" · ")
                .ifEmpty { ctx.getString(R.string.nt_desk_subtitle) }
        }

        fun bind() {
            AccentTheme.applyWidgetSurface(root, ctx, "desk", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "desk", defaultLight = false)
            AccentTheme.tintDot(dot, ctx)
            label.setTextColor(sc.textSecondary)
            headline.setTextColor(sc.textPrimary)
            sub.setTextColor(sc.textSecondary)

            val cal = Calendar.getInstance()
            val h = cal.get(Calendar.HOUR_OF_DAY)
            mascot?.let { m ->
                val show = prefs.showMascot
                m.isVisible = show
                if (show) {
                    m.syncFromPrefs(ctx)
                    m.applySurfaceColors(sc.textPrimary)
                    m.mood = when {
                        prefs.focusMode -> MascotView.Mood.FOCUS
                        h >= 22 || h < 6 -> MascotView.Mood.SLEEPY
                        h < 12 -> MascotView.Mood.HAPPY
                        else -> MascotView.Mood.CALM
                    }
                }
            }
            headline.setText(
                when {
                    h < 12 -> R.string.greeting_morning
                    h < 17 -> R.string.greeting_afternoon
                    else -> R.string.greeting_evening
                }
            )
            val w = WeatherRepository.cached(prefs)
            weatherTv.text = if (w != null) "${w.temperature}\u00B0 ${w.city}" else ""
            weatherTv.setTextColor(sc.textPrimary)

            updateSubLine()
            val gen = ++calendarQueryGen
            val appCtx = ctx.applicationContext ?: ctx
            com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                val ev = HardwareControlRepository.queryNextCalendarEvent(appCtx)
                val evStr = ev?.let { "${it.timeLabel} · ${it.title}" }
                root.post {
                    if (root.isAttachedToWindow && gen == calendarQueryGen) {
                        cachedEvStr = evStr
                        updateSubLine()
                    }
                }
            }
            bindTimerPill()
            syncTimerTicker()
        }

        val weatherListener: (WeatherRepository.Weather?) -> Unit = {
            if (root.isAttachedToWindow) bind()
        }
        val timerListener: () -> Unit = {
            if (root.isAttachedToWindow) {
                bindTimerPill()
                syncTimerTicker()
            }
        }
        var stateSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null
        val wrapper = LifecycleFrameLayout(ctx) { visible ->
            if (visible) bind() else syncTimerTicker()
        }.apply {
            addView(root)
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    mascot?.let { PipInteractions.register(it, PipInteractions.Scope.WIDGET) }
                    WeatherRepository.addListener(prefs, weatherListener)
                    FocusTimerRepository.addListener(timerListener)
                    stateSub?.unsubscribe()
                    stateSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
                        com.nothinglauncher.core.LauncherStateStore.Topic.WEATHER,
                        com.nothinglauncher.core.LauncherStateStore.Topic.TIMER,
                        com.nothinglauncher.core.LauncherStateStore.Topic.PIP,
                        com.nothinglauncher.core.LauncherStateStore.Topic.MODE,
                        com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
                        com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
                        com.nothinglauncher.core.LauncherStateStore.Topic.SURFACE
                    ) {
                        if (root.isAttachedToWindow) root.post { if (root.isAttachedToWindow) bind() }
                    }
                    bind()
                }

                override fun onViewDetachedFromWindow(v: View) {
                    calendarQueryGen++
                    timerTicking = false
                    handler.removeCallbacks(timerTicker)
                    mascot?.let { PipInteractions.unregister(it) }
                    WeatherRepository.removeListener(weatherListener)
                    FocusTimerRepository.removeListener(timerListener)
                    stateSub?.unsubscribe()
                    stateSub = null
                }
            })
        }
        com.nothinglauncher.DayRolloverWatcher.attach(root) { bind() }

        val openDesk = View.OnClickListener {
            Tactile.confirm(it)
            DeskHudActivity.launch(ctx)
        }
        root.setOnClickListener(openDesk)
        launchBtn.setOnClickListener(openDesk)
        timerBtn.setOnClickListener {
            Tactile.tick(it)
            FocusTimerRepository.toggleStartPause(ctx)
            bindTimerPill()
            syncTimerTicker()
        }
        bind()
        return wrapper
    }
}
