package com.nothinglauncher.widgets

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.SharedPreferences
import android.graphics.drawable.GradientDrawable
import android.text.format.DateFormat
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.DecelerateInterpolator
import android.widget.LinearLayout
import android.widget.TextView
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.BatteryDotsView
import com.nothinglauncher.DotMatrixClockView
import com.nothinglauncher.FocusTimerRepository
import com.nothinglauncher.Intents
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.WeatherRepository
import com.nothinglauncher.perf.VisualTier
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

/**
 * Swipeable Bento Stack widget (`4×2`, surface key `bento_stack`) matching Concept 2:
 * vertical swipe or right-edge indicator tap smoothly cycles Clock, Weather, Battery, Focus, and Year.
 */
class BentoStackWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.nt_bento_widget_label
    override val descriptionRes = R.string.nt_bento_widget_desc
    override val previewRes = R.drawable.preview_widget_bento_stack
    override val spanX = 4
    override val spanY = 2
    override val minSpanX = 4
    override val minSpanY = 2

    @SuppressLint("ClickableViewAccessibility")
    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val prefs = NothingPrefs.get(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_bento_stack, host, false)
        val stage = root.findViewById<View>(R.id.bentoStage)
        val kicker = root.findViewById<TextView>(R.id.bentoKicker)
        val headline = root.findViewById<TextView>(R.id.bentoHeadline)
        val sub = root.findViewById<TextView>(R.id.bentoSub)
        val editorialClock = root.findViewById<com.nothinglauncher.EditorialClockView?>(R.id.bentoEditorialClock)
        val clock = root.findViewById<DotMatrixClockView>(R.id.bentoClock)
        val yearCanvas = root.findViewById<YearDotsCanvasView>(R.id.bentoYearCanvas)
        val battery = root.findViewById<BatteryDotsView>(R.id.bentoBattery)
        val dotsRail = root.findViewById<LinearLayout>(R.id.bentoIndicatorRail)

        fun pages(): List<String> = prefs.bentoStackPages.ifEmpty { NothingPrefs.DEFAULT_BENTO_PAGES }

        fun currentPageKey(): String {
            val pList = pages()
            return pList[prefs.bentoStackPage.coerceIn(0, pList.lastIndex)]
        }

        fun updateIndicatorRail(activeIdx: Int, count: Int, accent: Int, offColor: Int) {
            val d = ctx.resources.displayMetrics.density
            dotsRail.removeAllViews()
            for (i in 0 until count) {
                val active = i == activeIdx
                val dot = View(ctx).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = 4f * d
                        setColor(if (active) accent else offColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        (4 * d).toInt().coerceAtLeast(3),
                        (if (active) 14 * d else 5 * d).toInt().coerceAtLeast(3)
                    ).apply { if (i > 0) topMargin = (5 * d).toInt() }
                }
                dotsRail.addView(dot)
            }
        }

        fun bind(animateDir: Int = 0) {
            AccentTheme.applyWidgetSurface(root, ctx, "bento_stack", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "bento_stack", defaultLight = false)
            val accent = AccentTheme.accentColor(ctx)
            val pageList = pages()
            val idx = prefs.bentoStackPage.coerceIn(0, pageList.lastIndex)
            val pageKey = pageList[idx]

            kicker.setTextColor(sc.textSecondary)
            headline.setTextColor(sc.textPrimary)
            sub.setTextColor(sc.textSecondary)
            editorialClock?.textColor = sc.onDot
            editorialClock?.accentColor = accent
            clock.dotColor = sc.onDot
            clock.offColor = sc.offDot
            clock.accentColor = accent
            yearCanvas.applyColors(sc.onDot, sc.offDot, accent)
            battery.accentColor = accent
            battery.applySurfaceColors(sc)

            editorialClock?.visibility = View.GONE
            clock.visibility = View.GONE
            yearCanvas.visibility = View.GONE
            battery.visibility = View.GONE
            headline.visibility = View.VISIBLE

            when (pageKey) {
                "CLOCK" -> {
                    kicker.setText(R.string.local_time)
                    headline.visibility = View.GONE
                    if (prefs.clockFaceMode == 4) {
                        clock.visibility = View.VISIBLE
                        clock.tick()
                    } else if (editorialClock != null) {
                        editorialClock.visibility = View.VISIBLE
                        editorialClock.tick()
                    } else {
                        clock.visibility = View.VISIBLE
                        clock.tick()
                    }
                    val now = Calendar.getInstance()
                    sub.text = DateFormat.format(
                        DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMd"),
                        now
                    )
                }
                "WEATHER" -> {
                    val w = WeatherRepository.cached(prefs)
                    kicker.text = w?.city ?: ctx.getString(R.string.element_weather)
                    headline.text = if (w != null) "${w.temperature}°" else "--°"
                    sub.text = w?.condition?.lowercase(Locale.getDefault())?.replaceFirstChar { it.titlecase() }
                        ?: ctx.getString(R.string.weather_loading)
                }
                "BATTERY" -> {
                    kicker.setText(R.string.battery)
                    headline.visibility = View.GONE
                    battery.visibility = View.VISIBLE
                    sub.text = if (battery.charging) "Charging" else "Battery level"
                }
                "FOCUS" -> {
                    val snap = FocusTimerRepository.snapshot(ctx)
                    kicker.setText(if (snap.running) R.string.timer_running else R.string.timer_label)
                    headline.text = snap.display
                    sub.text = if (snap.running) "Tap to pause" else "Tap to start focus"
                }
                else -> {
                    val yp = YearDotsWidget.yearProgress(Calendar.getInstance())
                    kicker.setText(R.string.nt_year_widget_label)
                    headline.text = "${yp.percent}%"
                    sub.text = String.format(Locale.US, "%d / %d", yp.dayOfYear, yp.totalDays)
                    yearCanvas.visibility = View.VISIBLE
                    yearCanvas.setProgress(yp.dayOfYear, yp.totalDays)
                }
            }

            updateIndicatorRail(idx, pageList.size, accent, sc.offDot)

            if (animateDir != 0 && VisualTier.motionAllowed(ctx)) {
                val offset = 16f * ctx.resources.displayMetrics.density * animateDir
                stage.animate().cancel()
                stage.alpha = 0f
                stage.translationY = offset
                stage.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setDuration(180L)
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            } else {
                stage.alpha = 1f
                stage.translationY = 0f
            }
        }

        fun stepPage(delta: Int) {
            val count = pages().size.coerceAtLeast(1)
            val next = (prefs.bentoStackPage + delta + count) % count
            prefs.bentoStackPage = next
            Tactile.tick(root)
            bind(if (delta >= 0) 1 else -1)
        }

        val slop = ViewConfiguration.get(ctx).scaledTouchSlop.toFloat()
        var downY = 0f
        var downX = 0f
        var swiped = false
        root.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downY = ev.y
                    downX = ev.x
                    swiped = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = ev.y - downY
                    val dx = ev.x - downX
                    if (!swiped && abs(dy) > slop && abs(dy) > abs(dx) * 1.15f) {
                        swiped = true
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        stepPage(if (dy < 0f) 1 else -1)
                        true
                    } else {
                        false
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    if (!swiped) false else true
                }
                else -> false
            }
        }

        root.setOnClickListener {
            when (currentPageKey()) {
                "CLOCK" -> Intents.openAlarms(it.context, it)
                "WEATHER" -> {
                    Tactile.tick(it)
                    WeatherRepository.refresh(ctx, prefs, force = true) { if (root.isAttachedToWindow) bind() }
                }
                "BATTERY" -> Intents.openBatterySettings(it.context, it)
                "FOCUS" -> {
                    Tactile.confirm(it)
                    FocusTimerRepository.toggleStartPause(ctx)
                    bind()
                }
                else -> stepPage(1)
            }
        }
        dotsRail.setOnClickListener { stepPage(1) }

        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                NothingPrefs.K_ACCENT_PALETTE,
                NothingPrefs.K_FOCUS_MODE,
                NothingPrefs.K_WIDGET_SURFACES,
                NothingPrefs.K_HOME_MODE,
                NothingPrefs.K_AUTO_SCHEDULE_MODES,
                NothingPrefs.K_ULTRA_ECO,
                "show_seconds",
                "v13_clock_face",
                "v17_bento_pages" -> if (root.isAttachedToWindow) bind()
            }
        }
        val themeListener: () -> Unit = { if (root.isAttachedToWindow) bind() }
        val weatherListener: (WeatherRepository.Weather?) -> Unit = { if (root.isAttachedToWindow) bind() }
        val timerListener: () -> Unit = { if (root.isAttachedToWindow) bind() }

        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                prefs.addListener(prefListener)
                AccentTheme.addThemeListener(themeListener)
                WeatherRepository.addListener(prefs, weatherListener)
                FocusTimerRepository.addListener(timerListener)
                bind()
            }

            override fun onViewDetachedFromWindow(v: View) {
                prefs.removeListener(prefListener)
                AccentTheme.removeThemeListener(themeListener)
                WeatherRepository.removeListener(weatherListener)
                FocusTimerRepository.removeListener(timerListener)
            }
        })

        bind()
        return root
    }

    companion object {
        fun cycleDirection(prefs: NothingPrefs, delta: Int): Int {
            val list = prefs.bentoStackPages.ifEmpty { NothingPrefs.DEFAULT_BENTO_PAGES }
            val next = (prefs.bentoStackPage + delta + list.size) % list.size
            prefs.bentoStackPage = next
            return next
        }
    }
}
