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
    override val autoPressTiles = false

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
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        var focusTicking = false
        var minuteTicking = false
        var surfaceVisible = false

        fun pages(): List<String> = prefs.bentoStackPages.ifEmpty { NothingPrefs.DEFAULT_BENTO_PAGES }

        fun currentPageKey(): String {
            val pList = pages()
            return pList[prefs.bentoStackPage.coerceIn(0, pList.lastIndex)]
        }

        fun updateIndicatorRail(activeIdx: Int, count: Int, accent: Int, offColor: Int) {
            val d = ctx.resources.displayMetrics.density
            while (dotsRail.childCount > count) dotsRail.removeViewAt(dotsRail.childCount - 1)
            while (dotsRail.childCount < count) {
                val idx = dotsRail.childCount
                val dot = View(ctx).apply {
                    background = GradientDrawable().apply { cornerRadius = 4f * d }
                    layoutParams = LinearLayout.LayoutParams(
                        (4 * d).toInt().coerceAtLeast(3),
                        (5 * d).toInt().coerceAtLeast(3)
                    ).apply { if (idx > 0) topMargin = (5 * d).toInt() }
                }
                dotsRail.addView(dot)
            }
            for (i in 0 until count) {
                val active = i == activeIdx
                val dot = dotsRail.getChildAt(i)
                (dot.background as? GradientDrawable)?.setColor(if (active) accent else offColor)
                val lp = dot.layoutParams as LinearLayout.LayoutParams
                val targetH = (if (active) 14 * d else 5 * d).toInt().coerceAtLeast(3)
                if (lp.height != targetH) {
                    lp.height = targetH
                    dot.layoutParams = lp
                }
            }
        }

        lateinit var bind: (Int) -> Unit
        val focusTicker = object : Runnable {
            override fun run() {
                if (!focusTicking) return
                val snap = FocusTimerRepository.snapshot(ctx)
                if (root.isAttachedToWindow && surfaceVisible && currentPageKey() == "FOCUS" && snap.running) {
                    bind(0)
                    handler.postDelayed(this, FocusTimerRepository.nextTickDelayMs(ctx))
                } else {
                    focusTicking = false
                }
            }
        }
        val minuteTicker = object : Runnable {
            override fun run() {
                if (!minuteTicking) return
                if (root.isAttachedToWindow && surfaceVisible && currentPageKey() == "CLOCK") {
                    bind(0)
                    val now = System.currentTimeMillis()
                    handler.postDelayed(this, (60_000L - now % 60_000L).coerceAtLeast(1_000L))
                } else {
                    minuteTicking = false
                }
            }
        }

        fun syncTickers() {
            val page = currentPageKey()
            val wantFocus = surfaceVisible && root.isAttachedToWindow && page == "FOCUS" &&
                FocusTimerRepository.snapshot(ctx).running
            if (wantFocus && !focusTicking) {
                focusTicking = true
                handler.post(focusTicker)
            } else if (!wantFocus && focusTicking) {
                focusTicking = false
                handler.removeCallbacks(focusTicker)
            }
            val wantMinute = surfaceVisible && root.isAttachedToWindow && page == "CLOCK"
            if (wantMinute && !minuteTicking) {
                minuteTicking = true
                val now = System.currentTimeMillis()
                handler.postDelayed(minuteTicker, (60_000L - now % 60_000L).coerceAtLeast(1_000L))
            } else if (!wantMinute && minuteTicking) {
                minuteTicking = false
                handler.removeCallbacks(minuteTicker)
            }
        }

        bind = { animateDir: Int ->
            AccentTheme.applyWidgetSurface(root, ctx, "bento_stack", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "bento_stack", defaultLight = false)
            val accent = AccentTheme.accentColorFor(ctx, sc)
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
                    val mode = prefs.clockFaceMode
                    val tz = if (mode == 3) java.util.TimeZone.getTimeZone(prefs.worldClockZoneId) else java.util.TimeZone.getDefault()
                    val now = Calendar.getInstance(tz)
                    when (mode) {
                        1 -> {
                            kicker.setText(R.string.clock_mode_analog)
                            val fmt = if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm a"
                            headline.text = java.text.SimpleDateFormat(fmt, Locale.getDefault()).apply { timeZone = tz }.format(now.time)
                        }
                        2 -> {
                            kicker.setText(R.string.clock_mode_word)
                            val (l1, l2) = com.nothinglauncher.WordClockFormatter.format(now)
                            headline.text = "$l1 $l2"
                        }
                        3 -> {
                            kicker.text = tz.id.substringAfterLast('/').replace('_', ' ').uppercase(Locale.US)
                            headline.visibility = View.GONE
                            clock.timeZone = tz
                            clock.blinkColon = prefs.showSeconds
                            clock.visibility = View.VISIBLE
                            clock.tick()
                        }
                        4 -> {
                            kicker.setText(R.string.clock_mode_matrix)
                            headline.visibility = View.GONE
                            clock.timeZone = null
                            clock.blinkColon = prefs.showSeconds
                            clock.visibility = View.VISIBLE
                            clock.tick()
                        }
                        else -> {
                            kicker.setText(R.string.local_time)
                            headline.visibility = View.GONE
                            if (editorialClock != null) {
                                editorialClock.blinkColon = prefs.showSeconds
                                editorialClock.visibility = View.VISIBLE
                                editorialClock.tick()
                            } else {
                                clock.timeZone = null
                                clock.visibility = View.VISIBLE
                                clock.tick()
                            }
                        }
                    }
                    val dateFmt = java.text.SimpleDateFormat(
                        DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEMMMd"),
                        Locale.getDefault()
                    ).apply { timeZone = tz }
                    sub.text = dateFmt.format(now.time)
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
                    sub.setText(if (battery.charging) R.string.charging else R.string.battery_widget)
                }
                "FOCUS" -> {
                    val snap = FocusTimerRepository.snapshot(ctx)
                    kicker.setText(if (snap.running) R.string.timer_running else R.string.timer_label)
                    headline.text = snap.display
                    sub.text = ctx.getString(if (snap.running) R.string.nt_bento_tap_pause else R.string.nt_bento_tap_start)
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
                com.nothinglauncher.core.design.SpringMotion.springTo(
                    stage,
                    androidx.dynamicanimation.animation.DynamicAnimation.ALPHA,
                    1f,
                    com.nothinglauncher.core.design.SpringMotion.CALM_STIFFNESS,
                    com.nothinglauncher.core.design.SpringMotion.CALM_DAMPING
                )
                com.nothinglauncher.core.design.SpringMotion.springTo(
                    stage,
                    androidx.dynamicanimation.animation.DynamicAnimation.TRANSLATION_Y,
                    0f,
                    com.nothinglauncher.core.design.SpringMotion.SHEET_STIFFNESS,
                    com.nothinglauncher.core.design.SpringMotion.SHEET_DAMPING
                )
            } else {
                stage.animate().cancel()
                stage.alpha = 1f
                stage.translationY = 0f
            }
            syncTickers()
        }

        fun stepPage(delta: Int) {
            val count = pages().size.coerceAtLeast(1)
            val next = (prefs.bentoStackPage + delta + count) % count
            prefs.bentoStackPage = next
            Tactile.tick(root)
            bind(if (delta >= 0) 1 else -1)
        }

        battery.onStateChanged = { _, _ ->
            if (root.isAttachedToWindow && currentPageKey() == "BATTERY") bind(0)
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
                        swiped
                    }
                }
                MotionEvent.ACTION_UP -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    val handled = swiped
                    swiped = false
                    handled
                }
                MotionEvent.ACTION_CANCEL -> {
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    swiped = false
                    false
                }
                else -> false
            }
        }

        root.setOnClickListener {
            when (currentPageKey()) {
                "CLOCK" -> Intents.openAlarms(it.context, it)
                "WEATHER" -> {
                    Tactile.tick(it)
                    WeatherRepository.refresh(ctx, prefs, force = true) { if (root.isAttachedToWindow) bind(0) }
                }
                "BATTERY" -> Intents.openBatterySettings(it.context, it)
                "FOCUS" -> {
                    Tactile.confirm(it)
                    FocusTimerRepository.toggleStartPause(ctx)
                    bind(0)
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
                NothingPrefs.K_BENTO_PAGE,
                "show_seconds",
                "v13_clock_face",
                "v13_world_zone",
                "v17_bento_pages" -> if (root.isAttachedToWindow) bind(0)
            }
        }
        val themeListener: () -> Unit = { if (root.isAttachedToWindow) bind(0) }
        val weatherListener: (WeatherRepository.Weather?) -> Unit = { if (root.isAttachedToWindow) bind(0) }
        val timerListener: () -> Unit = { if (root.isAttachedToWindow) bind(0) }

        val wrapper = object : LifecycleFrameLayout(ctx, { visible ->
            surfaceVisible = visible
            if (visible) {
                if (currentPageKey() == "WEATHER") {
                    WeatherRepository.refresh(ctx, prefs, force = false) { if (root.isAttachedToWindow) bind(0) }
                }
                bind(0)
            } else {
                syncTickers()
            }
        }) {
            override fun canScrollVertically(direction: Int): Boolean = true
        }.apply {
            addView(root)
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    prefs.addListener(prefListener)
                    AccentTheme.addThemeListener(themeListener)
                    WeatherRepository.addListener(prefs, weatherListener)
                    FocusTimerRepository.addListener(timerListener)
                    if (currentPageKey() == "WEATHER") {
                        WeatherRepository.refresh(ctx, prefs, force = false) { if (root.isAttachedToWindow) bind(0) }
                    }
                    bind(0)
                }

                override fun onViewDetachedFromWindow(v: View) {
                    surfaceVisible = false
                    focusTicking = false
                    minuteTicking = false
                    handler.removeCallbacks(focusTicker)
                    handler.removeCallbacks(minuteTicker)
                    stage.animate().cancel()
                    prefs.removeListener(prefListener)
                    AccentTheme.removeThemeListener(themeListener)
                    WeatherRepository.removeListener(weatherListener)
                    FocusTimerRepository.removeListener(timerListener)
                }
            })
        }
        com.nothinglauncher.DayRolloverWatcher.attach(root) { bind(0) }

        bind(0)
        return wrapper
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
