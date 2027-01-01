package com.nothinglauncher.widgets

import android.app.AlarmManager
import android.appwidget.AppWidgetHostView
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.AnalogDotClockView
import com.nothinglauncher.DotMatrixClockView
import com.nothinglauncher.DotMatrixView
import com.nothinglauncher.EditorialClockView
import com.nothinglauncher.FocusTimerRepository
import com.nothinglauncher.Intents
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.SecondsTickerView
import com.nothinglauncher.Tactile
import com.nothinglauncher.WeatherRepository
import com.nothinglauncher.WordClockFormatter
import com.nothinglauncher.core.SystemEventHub
import com.nothinglauncher.perf.HomeSurfaceVisibility
import com.nothinglauncher.perf.VisualTier
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * v28.0 Home Hero & multi-face Signature Clock widget:
 * - Default mode (`clockFrameless = true`, surface = `DEFAULT`, face `0` or `4`):
 *   renders [R.layout.widget_hero_glance] — bare typography printed directly on canvas/wallpaper
 *   with zero card box, single `Sat, Dec 26 · W52` line, crisp tabular clock, and quiet inline
 *   `• 78% · 21° Clear` telemetry (alarm/timer appear inline only when active).
 * - Boxed mode (explicit surface preset, Analog/Word/World face, or `clockFrameless = false`):
 *   renders [R.layout.widget_clock] with full face switching.
 */
class ClockWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_clock
    override val descriptionRes = R.string.element_clock_sub
    override val previewRes = R.drawable.preview_widget_clock
    override val spanX = 4
    override val spanY = 2
    override val minSpanX = 3
    override val minSpanY = 2

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val prefs = NothingPrefs.get(ctx)
        val container = FrameLayout(ctx)
        var currentModeIsHero: Boolean? = null

        fun wantsHero(): Boolean =
            prefs.clockFrameless &&
                prefs.widgetSurface("clock") == AccentTheme.WidgetSurface.DEFAULT &&
                (prefs.clockFaceMode == 0 || prefs.clockFaceMode == 4)

        fun mount() {
            val useHero = wantsHero()
            val isSwitch = currentModeIsHero != null && currentModeIsHero != useHero
            if (currentModeIsHero == useHero && container.childCount > 0) return
            currentModeIsHero = useHero
            container.removeAllViews()
            val child = if (useHero) {
                createHeroView(ctx, container)
            } else {
                createBoxedView(ctx, container)
            }
            container.addView(
                child,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT
                )
            )
            if (isSwitch) {
                val offset = 10f * ctx.resources.displayMetrics.density
                com.nothinglauncher.core.design.SpringMotion.slideInY(child, offset)
            }
        }

        val switcherListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                NothingPrefs.K_CLOCK_FRAMELESS,
                NothingPrefs.K_WIDGET_SURFACES,
                NothingPrefs.K_CLOCK_FACE -> {
                    container.post {
                        if (container.isAttachedToWindow) mount()
                    }
                }
            }
        }
        container.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                mount()
                prefs.addListener(switcherListener)
            }

            override fun onViewDetachedFromWindow(v: View) {
                prefs.removeListener(switcherListener)
            }
        })
        mount()
        return container
    }

    private fun createHeroView(ctx: Context, parent: FrameLayout): View {
        val appCtx = ctx.applicationContext ?: ctx
        val prefs = NothingPrefs.get(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_hero_glance, parent, false)
        val dateView = root.findViewById<TextView>(R.id.heroDate)
        val clockView = root.findViewById<TextView>(R.id.heroClock)
        val dotClock = root.findViewById<DotMatrixClockView>(R.id.heroDotClock)
        val accentDot = root.findViewById<View>(R.id.heroAccentDot)
        val batteryView = root.findViewById<TextView>(R.id.heroBattery)
        val weatherSep = root.findViewById<View>(R.id.heroWeatherSep)
        val weatherView = root.findViewById<TextView>(R.id.heroWeather)
        val activeSep = root.findViewById<View>(R.id.heroActiveCueSep)
        val activeCue = root.findViewById<TextView>(R.id.heroActiveCue)

        var latestBattery: SystemEventHub.BatterySnapshot? = SystemEventHub.readBatterySticky(ctx)
        var latestWeather: WeatherRepository.Weather? = WeatherRepository.cached(prefs)
        val handler = Handler(Looper.getMainLooper())
        var ticking = false

        fun bindClockAndMeta(cal: Calendar = Calendar.getInstance()) {
            AccentTheme.tintDot(accentDot, ctx)
            val isMatrix = prefs.clockFaceMode == 4
            clockView.isVisible = !isMatrix
            dotClock.isVisible = isMatrix
            if (isMatrix) {
                dotClock.dotColor = ContextCompat.getColor(ctx, R.color.dot_on)
                dotClock.offColor = ContextCompat.getColor(ctx, R.color.dot_off)
                dotClock.accentColor = AccentTheme.accentColor(ctx)
                dotClock.blinkColon = prefs.showSeconds
                dotClock.tick()
            } else {
                val pattern = if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm"
                clockView.text = DateFormat.format(pattern, cal)
            }
            val dateStr = DateFormat.format("EEE, MMM d", cal).toString()
            dateView.text = "$dateStr · W${com.nothinglauncher.core.DateWeekUtils.isoWeekNumber(cal)}"

            val bat = latestBattery
            if (bat != null) {
                batteryView.isVisible = true
                batteryView.text = if (bat.charging) {
                    ctx.getString(R.string.nt_hero_charging_fmt, bat.levelPct)
                } else {
                    ctx.getString(R.string.nt_hero_battery_fmt, bat.levelPct)
                }
            } else {
                batteryView.isVisible = false
            }

            val w = latestWeather
            if (w != null) {
                weatherSep.isVisible = batteryView.isVisible
                weatherView.isVisible = true
                val prettyCond = w.condition.trim()
                    .lowercase(java.util.Locale.getDefault())
                    .replaceFirstChar { it.titlecase(java.util.Locale.getDefault()) }
                weatherView.text = "${w.temperature}° $prettyCond"
            } else {
                weatherSep.isVisible = false
                weatherView.isVisible = false
            }

            val timerSnap = FocusTimerRepository.snapshot(ctx)
            val alarm = try {
                (ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.nextAlarmClock
            } catch (_: Throwable) {
                null
            }
            val cueText = when {
                timerSnap.running -> ctx.getString(R.string.nt_hero_focus_fmt, timerSnap.display)
                alarm != null -> {
                    val p = if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm a"
                    ctx.getString(R.string.nt_hero_alarm_fmt, DateFormat.format(p, alarm.triggerTime))
                }
                else -> null
            }
            if (cueText != null) {
                activeSep.isVisible = batteryView.isVisible || weatherView.isVisible
                activeCue.isVisible = true
                activeCue.text = cueText
            } else {
                activeSep.isVisible = false
                activeCue.isVisible = false
            }
        }

        val minuteTicker = object : Runnable {
            override fun run() {
                if (!ticking) return
                if (root.isAttachedToWindow && HomeSurfaceVisibility.isActive(root)) {
                    bindClockAndMeta(Calendar.getInstance())
                    val now = System.currentTimeMillis()
                    handler.postDelayed(this, (60_000L - now % 60_000L).coerceAtLeast(1_000L))
                } else {
                    ticking = false
                }
            }
        }

        fun syncTicker() {
            val want = root.isAttachedToWindow && HomeSurfaceVisibility.isActive(root)
            if (want && !ticking) {
                ticking = true
                val now = System.currentTimeMillis()
                handler.postDelayed(minuteTicker, (60_000L - now % 60_000L).coerceAtLeast(1_000L))
            } else if (!want && ticking) {
                ticking = false
                handler.removeCallbacks(minuteTicker)
            }
        }

        var unsubBattery: (() -> Unit)? = null
        var unsubRollover: (() -> Unit)? = null
        var alarmReceiverRegistered = false
        var observersActive = false
        val alarmReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (root.isAttachedToWindow) bindClockAndMeta()
            }
        }
        val weatherListener: (WeatherRepository.Weather?) -> Unit = { w ->
            latestWeather = w
            if (root.isAttachedToWindow) bindClockAndMeta()
        }
        val timerListener: () -> Unit = {
            if (root.isAttachedToWindow) root.post { if (root.isAttachedToWindow) bindClockAndMeta() }
        }
        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                NothingPrefs.K_ACCENT_PALETTE,
                NothingPrefs.K_FOCUS_MODE,
                NothingPrefs.K_HOME_MODE,
                NothingPrefs.K_AUTO_SCHEDULE_MODES,
                NothingPrefs.K_ULTRA_ECO,
                "show_seconds",
                "v13_clock_face" -> if (root.isAttachedToWindow) bindClockAndMeta()
            }
        }

        fun detachDynamicObservers() {
            if (!observersActive) return
            observersActive = false
            unsubBattery?.invoke()
            unsubBattery = null
            unsubRollover?.invoke()
            unsubRollover = null
            if (alarmReceiverRegistered) {
                try { appCtx.unregisterReceiver(alarmReceiver) } catch (_: Throwable) {}
                alarmReceiverRegistered = false
            }
            WeatherRepository.removeListener(weatherListener)
        }

        fun syncActiveObservers() {
            val want = root.isAttachedToWindow && HomeSurfaceVisibility.isActive(root)
            if (want && !observersActive) {
                observersActive = true
                unsubBattery?.invoke()
                unsubBattery = SystemEventHub.subscribeBattery(appCtx) { snap ->
                    latestBattery = snap
                    if (root.isAttachedToWindow) root.post { if (root.isAttachedToWindow) bindClockAndMeta() }
                }
                unsubRollover?.invoke()
                unsubRollover = SystemEventHub.subscribeRollover(appCtx) {
                    if (root.isAttachedToWindow) root.post { if (root.isAttachedToWindow) bindClockAndMeta() }
                }
                if (!alarmReceiverRegistered) {
                    try {
                        appCtx.registerReceiver(
                            alarmReceiver,
                            IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
                        )
                        alarmReceiverRegistered = true
                    } catch (_: Throwable) {
                    }
                }
                latestWeather = WeatherRepository.addListener(prefs, weatherListener)
                bindClockAndMeta()
            } else if (!want && observersActive) {
                detachDynamicObservers()
            }
            syncTicker()
        }

        val visListener = { syncActiveObservers() }

        var stateSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                HomeSurfaceVisibility.addListener(visListener)
                FocusTimerRepository.addListener(timerListener)
                prefs.addListener(prefListener)
                stateSub?.unsubscribe()
                stateSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
                    com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
                    com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
                    com.nothinglauncher.core.LauncherStateStore.Topic.SURFACE,
                    com.nothinglauncher.core.LauncherStateStore.Topic.MODE,
                    com.nothinglauncher.core.LauncherStateStore.Topic.FONT,
                    com.nothinglauncher.core.LauncherStateStore.Topic.CORNER,
                    com.nothinglauncher.core.LauncherStateStore.Topic.DENSITY,
                    com.nothinglauncher.core.LauncherStateStore.Topic.DESK,
                    com.nothinglauncher.core.LauncherStateStore.Topic.ECO,
                ) {
                    if (root.isAttachedToWindow) root.post { if (root.isAttachedToWindow) bindClockAndMeta() }
                }
                bindClockAndMeta()
                syncActiveObservers()
            }

            override fun onViewDetachedFromWindow(v: View) {
                stateSub?.unsubscribe()
                stateSub = null
                HomeSurfaceVisibility.removeListener(visListener)
                ticking = false
                handler.removeCallbacks(minuteTicker)
                detachDynamicObservers()
                FocusTimerRepository.removeListener(timerListener)
                prefs.removeListener(prefListener)
            }
        })

        Tactile.press(dateView, 0.96f)
        dateView.setOnClickListener {
            Tactile.tick(it)
            Intents.openCalendar(it.context, it)
        }
        Tactile.press(clockView, 0.97f)
        clockView.setOnClickListener {
            Tactile.tick(it)
            Intents.openAlarms(it.context, it)
        }
        Tactile.press(dotClock, 0.97f)
        dotClock.setOnClickListener {
            Tactile.tick(it)
            Intents.openAlarms(it.context, it)
        }
        Tactile.press(batteryView, 0.96f)
        batteryView.setOnClickListener {
            Tactile.tick(it)
            Intents.openBatterySettings(it.context, it)
        }
        Tactile.press(weatherView, 0.96f)
        weatherView.setOnClickListener {
            Tactile.tick(it)
            WeatherRepository.refresh(it.context, prefs) { }
        }
        Tactile.press(activeCue, 0.96f)
        activeCue.setOnClickListener {
            Tactile.tick(it)
            if (FocusTimerRepository.snapshot(ctx).running) {
                com.nothinglauncher.DeskHudActivity.launch(it.context)
            } else {
                Intents.openAlarms(it.context, it)
            }
        }
        Tactile.press(root, 0.985f)
        root.setOnClickListener {
            Tactile.tick(it)
            Intents.openAlarms(it.context, it)
        }

        bindClockAndMeta()
        return root
    }

    internal fun createBoxedView(ctx: Context, parent: FrameLayout): View {
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_clock, parent, false)
        val prefs = NothingPrefs.get(ctx)
        val liveDot = root.findViewById<View>(R.id.liveDot)
        val clockLabel = root.findViewById<TextView>(R.id.clockLabel)
        val editorial = root.findViewById<EditorialClockView?>(R.id.clockEditorial)
        val clock = root.findViewById<DotMatrixClockView>(R.id.clock)
        val analog = root.findViewById<AnalogDotClockView>(R.id.clockAnalog)
        val word = root.findViewById<DotMatrixView>(R.id.clockWord)
        val date = root.findViewById<TextView>(R.id.clockDate)
        val meridiem = root.findViewById<TextView>(R.id.clockMeridiem)
        val ticker = root.findViewById<SecondsTickerView>(R.id.secondsTicker)

        val fx = VisualTier.effects(ctx)
        clock.glow = clock.glow && fx.dotGlow
        word.glow = word.glow && fx.dotGlow
        clock.powerOnEnabled = fx.clockPowerOn

        fun refreshAccentAndFace() {
            AccentTheme.applyWidgetSurface(root, ctx, "clock", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "clock", defaultLight = false)
            val accent = AccentTheme.accentColorFor(ctx, sc)
            AccentTheme.tintDot(liveDot, ctx, sc)
            clockLabel.setTextColor(sc.textSecondary)
            AccentTheme.applySurfacePill(meridiem, sc, active = false)
            date.setTextColor(sc.textSecondary)
            editorial?.textColor = sc.onDot
            editorial?.accentColor = accent
            clock.dotColor = sc.onDot
            clock.offColor = sc.offDot
            clock.accentColor = accent
            analog.accentColor = accent
            analog.applySurfaceColors(sc)
            word.dotColor = sc.onDot
            word.offColor = sc.offDot
            word.accentColor = accent
            ticker.accentColor = accent
            ticker.applySurfaceColors(sc)

            val mode = prefs.clockFaceMode
            val showSec = prefs.showSeconds
            clock.timeZone = if (mode == 3) TimeZone.getTimeZone(prefs.worldClockZoneId) else null
            editorial?.timeZone = null
            editorial?.blinkColon = showSec
            clock.blinkColon = showSec
            analog.showSeconds = showSec
            editorial?.isVisible = mode == 0
            clock.isVisible = mode == 3 || mode == 4
            analog.isVisible = mode == 1
            word.isVisible = mode == 2
            ticker.isVisible = mode == 4 && showSec
            liveDot.isVisible = true
            clockLabel.visibility = if (mode == 0) View.GONE else View.VISIBLE
        }

        val wordHandler = Handler(Looper.getMainLooper())
        var wordTicking = false
        lateinit var bindDate: (Calendar) -> Unit
        val wordTicker = object : Runnable {
            override fun run() {
                if (!wordTicking) return
                if (root.isAttachedToWindow && prefs.clockFaceMode == 2 && HomeSurfaceVisibility.isActive(root)) {
                    bindDate(Calendar.getInstance())
                    val now = System.currentTimeMillis()
                    wordHandler.postDelayed(this, (60_000L - now % 60_000L).coerceAtLeast(1_000L))
                } else {
                    wordTicking = false
                }
            }
        }
        fun syncWordTicker() {
            val want = root.isAttachedToWindow && prefs.clockFaceMode == 2 && HomeSurfaceVisibility.isActive(root)
            if (want && !wordTicking) {
                wordTicking = true
                val now = System.currentTimeMillis()
                wordHandler.postDelayed(wordTicker, (60_000L - now % 60_000L).coerceAtLeast(1_000L))
            } else if (!want && wordTicking) {
                wordTicking = false
                wordHandler.removeCallbacks(wordTicker)
            }
        }

        bindDate = { cal: Calendar ->
            refreshAccentAndFace()
            val mode = prefs.clockFaceMode
            when (mode) {
                0 -> {
                    val alarm = try {
                        (ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.nextAlarmClock
                    } catch (_: Throwable) {
                        null
                    }
                    if (alarm != null) {
                        val pattern = if (DateFormat.is24HourFormat(ctx)) "EEE HH:mm" else "EEE h:mm a"
                        clockLabel.text = ctx.getString(R.string.nt_desk_alarm_fmt, DateFormat.format(pattern, alarm.triggerTime))
                        clockLabel.isVisible = true
                    } else {
                        clockLabel.text = ""
                        clockLabel.isVisible = false
                    }
                    date.text = DateFormat.format(
                        DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), cal
                    )
                    meridiem.text = if (DateFormat.is24HourFormat(ctx)) {
                        ctx.getString(R.string.format_24h)
                    } else {
                        DateFormat.format("a", cal).toString()
                    }
                }
                4 -> {
                    clockLabel.setText(R.string.clock_mode_matrix)
                    date.text = DateFormat.format(
                        DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), cal
                    )
                    meridiem.text = ctx.getString(R.string.nt_chip_matrix)
                }
                1 -> {
                    clockLabel.setText(R.string.clock_mode_analog)
                    meridiem.text = ctx.getString(R.string.clock_mode_analog_short)
                    date.text = DateFormat.format(
                        DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), cal
                    )
                }
                2 -> {
                    clockLabel.setText(R.string.clock_mode_word)
                    meridiem.text = ctx.getString(R.string.clock_mode_word_short)
                    val (l1, l2) = WordClockFormatter.format(cal)
                    word.text = "$l1\n$l2"
                    date.text = DateFormat.format(
                        DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM"), cal
                    )
                }
                else -> {
                    val tz = TimeZone.getTimeZone(prefs.worldClockZoneId)
                    val localCal = Calendar.getInstance()
                    val worldCal = Calendar.getInstance(tz)
                    val localStr = DateFormat.format(
                        if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm a",
                        localCal
                    ).toString()
                    val cityTag = tz.id.substringAfterLast('/').replace('_', ' ')
                    clockLabel.text = "$cityTag · Local $localStr"
                    meridiem.text = ctx.getString(R.string.clock_mode_world_short)
                    val fmt = java.text.SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).apply {
                        timeZone = tz
                    }
                    date.text = fmt.format(worldCal.time)
                }
            }
            syncWordTicker()
        }

        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                NothingPrefs.K_ACCENT_PALETTE,
                NothingPrefs.K_FOCUS_MODE,
                NothingPrefs.K_WIDGET_SURFACES,
                NothingPrefs.K_HOME_MODE,
                NothingPrefs.K_AUTO_SCHEDULE_MODES,
                NothingPrefs.K_ULTRA_ECO,
                "show_seconds",
                "v13_clock_face",
                "v13_world_zone" -> bindDate(Calendar.getInstance())
            }
        }
        val visibilityListener = { syncWordTicker() }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                HomeSurfaceVisibility.addListener(visibilityListener)
                if (clock.previewTime == null && editorial?.previewTime == null) {
                    bindDate(Calendar.getInstance())
                }
                prefs.addListener(listener)
            }

            override fun onViewDetachedFromWindow(v: View) {
                HomeSurfaceVisibility.removeListener(visibilityListener)
                wordTicking = false
                wordHandler.removeCallbacks(wordTicker)
                prefs.removeListener(listener)
            }
        })

        editorial?.onMinuteChanged = bindDate
        clock.onMinuteChanged = bindDate
        analog.onMinuteChanged = bindDate
        bindDate(Calendar.getInstance())
        editorial?.tick()
        clock.tick()

        meridiem.setOnClickListener {
            Tactile.tick(it)
            showFacePickerSheet(ctx) { bindDate(Calendar.getInstance()) }
        }
        Tactile.press(meridiem, 0.94f)
        Tactile.press(root, 0.985f)
        root.setOnClickListener {
            Tactile.tick(it)
            Intents.openAlarms(it.context, it)
        }
        return root
    }

    companion object {
        /** Discoverable Lucent sheet listing all 5 clock faces plus the Frameless Hero toggle. */
        fun showFacePickerSheet(ctx: Context, onChanged: (() -> Unit)? = null) {
            val prefs = NothingPrefs.get(ctx)
            val d = ctx.resources.displayMetrics.density
            fun dp(v: Int) = (v * d).toInt()
            val isNight = com.nothinglauncher.LucentSurfaces.isNight(ctx)
            val sheet = android.widget.LinearLayout(ctx).apply {
                orientation = android.widget.LinearLayout.VERTICAL
                setPadding(dp(18), dp(14), dp(18), dp(18))
                background = com.nothinglauncher.LucentSurfaces.forSheet(ctx, darkMode = isNight, radiusPx = 28f * d)
            }
            sheet.addView(TextView(ctx).apply {
                setText(R.string.nt_clock_pick_face)
                textSize = 18f
                setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                com.nothinglauncher.core.FontHelper.applySelected(this)
                setPadding(0, 0, 0, dp(10))
            })
            val dlg = com.nothinglauncher.Sheets.create(ctx, sheet)
            val faces = listOf(
                0 to R.string.clock_mode_editorial,
                4 to R.string.clock_mode_matrix,
                1 to R.string.clock_mode_analog,
                2 to R.string.clock_mode_word,
                3 to R.string.clock_mode_world_short
            )
            val current = prefs.clockFaceMode
            faces.forEach { (mode, labelRes) ->
                val active = mode == current
                val row = TextView(ctx).apply {
                    setText(labelRes)
                    textSize = 14.5f
                    setPadding(dp(16), dp(12), dp(16), dp(12))
                    setTextColor(
                        ContextCompat.getColor(
                            ctx,
                            if (active) R.color.pill_active_text else R.color.text_primary
                        )
                    )
                    setBackgroundResource(if (active) R.drawable.bg_tile_active else R.drawable.bg_tile_dark)
                    com.nothinglauncher.core.FontHelper.applySelected(this)
                    isClickable = true
                    isFocusable = true
                    Tactile.press(this, 0.97f)
                    setOnClickListener { v ->
                        Tactile.confirm(v)
                        prefs.clockFaceMode = mode
                        onChanged?.invoke()
                        dlg.dismiss()
                    }
                }
                sheet.addView(
                    row,
                    android.widget.LinearLayout.LayoutParams(
                        android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                        android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(8) }
                )
            }
            com.nothinglauncher.SettingsUi.switchRow(
                com.nothinglauncher.SettingsUi.card(sheet),
                ctx.getString(R.string.nt_clock_frameless_toggle),
                ctx.getString(R.string.nt_setting_clock_frameless_sub),
                prefs.clockFrameless
            ) { checked ->
                prefs.clockFrameless = checked
                onChanged?.invoke()
            }
            com.nothinglauncher.Sheets.showSafely(ctx, dlg)
        }
    }
}
