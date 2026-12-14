package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import java.util.Calendar
import java.util.Locale

/**
 * Serene 365-dot year progress matrix (`4×2`, surface key `year_dots`):
 * elapsed days in crisp ink/light, today highlighted with Signal Red / Accent dot.
 */
class YearDotsWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.nt_year_widget_label
    override val descriptionRes = R.string.nt_year_widget_desc
    override val previewRes = R.drawable.preview_widget_year_dots
    override val spanX = 4
    override val spanY = 2
    override val minSpanX = 3
    override val minSpanY = 2

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_year_dots, host, false)
        val prefs = NothingPrefs.get(ctx)
        val headerTitle = root.findViewById<TextView>(R.id.yearTitle)
        val headerSub = root.findViewById<TextView>(R.id.yearSub)
        val dots = root.findViewById<YearDotsCanvasView>(R.id.yearMatrix)
        var showRemaining = false

        fun bind() {
            AccentTheme.applyWidgetSurface(root, ctx, "year_dots", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "year_dots", defaultLight = false)
            val accent = AccentTheme.accentColor(ctx)
            val p = yearProgress(Calendar.getInstance())
            headerTitle.setTextColor(sc.textPrimary)
            headerSub.setTextColor(sc.textSecondary)
            headerTitle.text = if (showRemaining) {
                "${p.totalDays - p.dayOfYear} days left"
            } else {
                "Day ${p.dayOfYear} / ${p.totalDays}"
            }
            headerSub.text = "${p.percent}%"
            dots.applyColors(sc.onDot, sc.offDot, accent)
            dots.setProgress(p.dayOfYear, p.totalDays)
        }

        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            if (root.isAttachedToWindow) bind()
        }
        val themeListener: () -> Unit = {
            if (root.isAttachedToWindow) bind()
        }
        val dateReceiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) = bind()
        }
        var receiverRegistered = false
        fun syncReceiver() {
            val want = root.isAttachedToWindow &&
                root.windowVisibility == View.VISIBLE &&
                root.isShown &&
                com.nothinglauncher.perf.HomeSurfaceVisibility.isHostVisible(root)
            if (want && !receiverRegistered) {
                ContextCompat.registerReceiver(
                    ctx,
                    dateReceiver,
                    IntentFilter().apply {
                        addAction(Intent.ACTION_DATE_CHANGED)
                        addAction(Intent.ACTION_TIMEZONE_CHANGED)
                    },
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                receiverRegistered = true
                bind()
            } else if (!want && receiverRegistered) {
                try { ctx.unregisterReceiver(dateReceiver) } catch (_: IllegalArgumentException) {}
                receiverRegistered = false
            }
        }
        val visibilityListener = { syncReceiver() }
        root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                prefs.addListener(prefListener)
                AccentTheme.addThemeListener(themeListener)
                com.nothinglauncher.perf.HomeSurfaceVisibility.addListener(visibilityListener)
                syncReceiver()
                bind()
            }

            override fun onViewDetachedFromWindow(v: View) {
                com.nothinglauncher.perf.HomeSurfaceVisibility.removeListener(visibilityListener)
                prefs.removeListener(prefListener)
                AccentTheme.removeThemeListener(themeListener)
                if (receiverRegistered) {
                    try { ctx.unregisterReceiver(dateReceiver) } catch (_: IllegalArgumentException) {}
                    receiverRegistered = false
                }
            }
        })
        root.setOnClickListener {
            Tactile.tick(it)
            showRemaining = !showRemaining
            bind()
        }
        bind()
        return root
    }

    data class YearProgress(val dayOfYear: Int, val totalDays: Int, val percent: Int)

    companion object {
        @VisibleForTesting
        fun yearProgress(cal: Calendar): YearProgress {
            val total = cal.getActualMaximum(Calendar.DAY_OF_YEAR).coerceIn(365, 366)
            val day = cal.get(Calendar.DAY_OF_YEAR).coerceIn(1, total)
            val pct = ((day * 100f) / total).toInt().coerceIn(0, 100)
            return YearProgress(day, total, pct)
        }
    }
}

class YearDotsCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private var dayOfYear = 180
    private var totalDays = 365
    private var onDotColor = 0xFFF4F4F2.toInt()
    private var offDotColor = 0xFF28282E.toInt()
    private var accentColor = 0xFFD71921.toInt()

    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val todayPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    fun setProgress(day: Int, total: Int) {
        dayOfYear = day.coerceAtLeast(1)
        totalDays = total.coerceIn(365, 366)
        invalidate()
    }

    fun applyColors(onDot: Int, offDot: Int, accent: Int) {
        onDotColor = onDot
        offDotColor = offDot
        accentColor = accent
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = (width - paddingLeft - paddingRight).toFloat()
        val h = (height - paddingTop - paddingBottom).toFloat()
        if (w <= 0f || h <= 0f) return

        val cols = 29
        val rows = (totalDays + cols - 1) / cols
        val pitchX = w / cols
        val pitchY = h / rows
        val pitch = minOf(pitchX, pitchY)
        val gridW = pitch * cols
        val gridH = pitch * rows
        val startX = paddingLeft + (w - gridW) * 0.5f + pitch * 0.5f
        val startY = paddingTop + (h - gridH) * 0.5f + pitch * 0.5f
        val r = (pitch * 0.29f).coerceAtLeast(1.4f)
        val rToday = r * 1.42f

        onPaint.color = onDotColor
        offPaint.color = offDotColor
        todayPaint.color = accentColor

        for (i in 0 until totalDays) {
            val col = i % cols
            val row = i / cols
            val cx = startX + col * pitch
            val cy = startY + row * pitch
            val dayNum = i + 1
            when {
                dayNum < dayOfYear -> canvas.drawCircle(cx, cy, r, onPaint)
                dayNum == dayOfYear -> canvas.drawCircle(cx, cy, rToday, todayPaint)
                else -> canvas.drawCircle(cx, cy, r * 0.85f, offPaint)
            }
        }
    }
}
