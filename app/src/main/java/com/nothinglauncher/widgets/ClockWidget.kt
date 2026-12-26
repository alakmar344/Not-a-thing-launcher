package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.SharedPreferences
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.AnalogDotClockView
import com.nothinglauncher.DotMatrixClockView
import com.nothinglauncher.DotMatrixView
import com.nothinglauncher.EditorialClockView
import com.nothinglauncher.Intents
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.SecondsTickerView
import com.nothinglauncher.Tactile
import com.nothinglauncher.WordClockFormatter
import com.nothinglauncher.perf.VisualTier
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Multi-face Signature Clock element:
 * - `0` (Default v18): Clean Editorial typographic numerals + crimson micro-dot colon
 * - `4`: Classic Dot-Matrix LED clock
 * - `1`: Precision Analog dial
 * - `2`: Word clock
 * - `3`: World timezone clock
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
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_clock, host, false)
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
            AccentTheme.tintDot(liveDot, ctx)
            clockLabel.setTextColor(sc.textSecondary)
            meridiem.setTextColor(sc.textPrimary)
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

        val wordHandler = android.os.Handler(android.os.Looper.getMainLooper())
        var wordTicking = false
        lateinit var bindDate: (Calendar) -> Unit
        val wordTicker = object : Runnable {
            override fun run() {
                if (!wordTicking) return
                if (root.isAttachedToWindow && prefs.clockFaceMode == 2 &&
                    com.nothinglauncher.perf.HomeSurfaceVisibility.isActive(root)
                ) {
                    bindDate(Calendar.getInstance())
                    val now = System.currentTimeMillis()
                    wordHandler.postDelayed(this, (60_000L - now % 60_000L).coerceAtLeast(1_000L))
                } else {
                    wordTicking = false
                }
            }
        }
        fun syncWordTicker() {
            val want = root.isAttachedToWindow && prefs.clockFaceMode == 2 &&
                com.nothinglauncher.perf.HomeSurfaceVisibility.isActive(root)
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
                        (ctx.getSystemService(Context.ALARM_SERVICE) as? android.app.AlarmManager)?.nextAlarmClock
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
                com.nothinglauncher.perf.HomeSurfaceVisibility.addListener(visibilityListener)
                bindDate(Calendar.getInstance())
                prefs.addListener(listener)
            }

            override fun onViewDetachedFromWindow(v: View) {
                com.nothinglauncher.perf.HomeSurfaceVisibility.removeListener(visibilityListener)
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
            prefs.clockFaceMode = when (prefs.clockFaceMode) {
                0 -> 4
                4 -> 1
                1 -> 2
                2 -> 3
                else -> 0
            }
            bindDate(Calendar.getInstance())
        }
        root.setOnClickListener { Intents.openAlarms(it.context, it) }
        return root
    }
}
