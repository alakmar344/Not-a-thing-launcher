package com.nothinglauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.format.DateFormat
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.min

/**
 * Quiet Luxury typographic hero clock (Concept 1):
 * clean geometric sans numerals ("10" "09") separated by a precision crimson/accent micro-dot colon.
 */
class EditorialClockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr), com.nothinglauncher.core.FontHelper.FontAware {

    override fun onFontFamilyChanged(family: com.nothinglauncher.core.data.BootPrefs.FontFamily) {
        digitPaint.typeface = try {
            com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM)
        } catch (_: Exception) { null }
        invalidate()
    }

    var timeZone: TimeZone? = null
        set(value) {
            if (field?.id != value?.id) {
                field = value
                cal = Calendar.getInstance(value ?: TimeZone.getDefault())
                lastKey = -1
                tick()
            }
        }

    var previewTime: Pair<Int, Int>? = null
        set(value) {
            field = value
            tick()
            updateRunning()
        }

    var onMinuteChanged: ((Calendar) -> Unit)? = null

    var textColor: Int = ContextCompat.getColor(context, R.color.dot_on)
        set(value) {
            field = value
            digitPaint.color = value
            invalidate()
        }

    var accentColor: Int = ContextCompat.getColor(context, R.color.accent_brand)
        set(value) {
            field = value
            dotPaint.color = value
            glowPaint.color = value
            glowPaint.alpha = 0x1A
            invalidate()
        }

    var blinkColon: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            tick()
            if (running) {
                removeCallbacks(ticker)
                post(ticker)
            }
        }

    private val density = resources.displayMetrics.density
    private val digitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = textColor
        typeface = try {
            com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM)
        } catch (_: Exception) {
            null
        }
        fontFeatureSettings = "tnum"
        letterSpacing = -0.04f
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentColor
        alpha = 0x22
    }

    private var cal: Calendar = Calendar.getInstance()
    private var hourStr = "10"
    private var minStr = "09"
    private var cachedHourStr = ""
    private var cachedMinStr = ""
    private var cachedTextSize = -1f
    private var cachedTypeface: android.graphics.Typeface? = null
    private var cachedHourW = 0f
    private var cachedMinW = 0f
    private var colonVisible = true
    private var lastKey = -1
    private val visibilityListener = { updateRunning() }
    private var lastMinuteStamp = -1L
    private var running = false

    private val ticker = object : Runnable {
        override fun run() {
            tick()
            if (running) {
                val now = System.currentTimeMillis()
                val delay = if (blinkColon && com.nothinglauncher.perf.VisualTier.motionAllowed(context)) {
                    1000L - now % 1000L
                } else {
                    60_000L - now % 60_000L
                }
                postDelayed(this, delay)
            }
        }
    }

    init {
        tick()
    }

    fun tick() {
        val c = cal
        if (timeZone == null) {
            c.timeZone = TimeZone.getDefault()
        }
        val preview = previewTime
        if (preview != null) {
            c.timeInMillis = System.currentTimeMillis()
            c.set(Calendar.HOUR_OF_DAY, preview.first)
            c.set(Calendar.MINUTE, preview.second)
            c.set(Calendar.SECOND, 0)
        } else {
            c.timeInMillis = System.currentTimeMillis()
        }
        val is24 = try { DateFormat.is24HourFormat(context) } catch (_: Exception) { true }
        val hour = c.get(Calendar.HOUR_OF_DAY)
        val minute = c.get(Calendar.MINUTE)
        val key = (hour * 60 + minute) * 2 + if (is24) 1 else 0
        if (key != lastKey) {
            lastKey = key
            val h = if (is24) hour else if (hour % 12 == 0) 12 else hour % 12
            hourStr = if (is24 && h < 10) "0$h" else h.toString()
            minStr = if (minute < 10) "0$minute" else minute.toString()
            contentDescription = "$hourStr:$minStr"
            invalidate()
        }
        val canBlink = blinkColon && com.nothinglauncher.perf.VisualTier.motionAllowed(context)
        val nextColon = !canBlink || preview != null || c.get(Calendar.SECOND) % 2 == 0
        if (nextColon != colonVisible) {
            colonVisible = nextColon
            invalidate()
        }
        val stamp = c.timeInMillis / 60_000L
        if (stamp != lastMinuteStamp) {
            lastMinuteStamp = stamp
            onMinuteChanged?.invoke(c)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = (width - paddingLeft - paddingRight).toFloat()
        val h = (height - paddingTop - paddingBottom).toFloat()
        if (w <= 0f || h <= 0f) return

        val textSize = min(h * 0.90f, w * 0.35f).coerceAtLeast(32f * density)
        digitPaint.textSize = textSize

        val tf = digitPaint.typeface
        if (cachedHourStr != hourStr || cachedMinStr != minStr || cachedTextSize != textSize || cachedTypeface !== tf) {
            cachedHourStr = hourStr
            cachedMinStr = minStr
            cachedTextSize = textSize
            cachedTypeface = tf
            cachedHourW = digitPaint.measureText(hourStr)
            cachedMinW = digitPaint.measureText(minStr)
        }
        val hw = cachedHourW
        val mw = cachedMinW
        val dotR = (textSize * 0.056f).coerceIn(2.4f * density, 4.6f * density)
        val colonGap = textSize * 0.24f
        val totalW = hw + colonGap + mw

        val startX = paddingLeft + ((w - totalW) * 0.5f).coerceAtLeast(0f)
        val baselineY = paddingTop + h * 0.5f - (digitPaint.ascent() + digitPaint.descent()) * 0.5f

        canvas.drawText(hourStr, startX, baselineY, digitPaint)

        val colonCx = startX + hw + colonGap * 0.5f
        val visualCenterY = baselineY + (digitPaint.ascent() + digitPaint.descent()) * 0.5f
        val sepY = textSize * 0.145f
        if (colonVisible) {
            glowPaint.alpha = 52
            canvas.drawCircle(colonCx, visualCenterY - sepY, dotR * 2.0f, glowPaint)
            canvas.drawCircle(colonCx, visualCenterY + sepY, dotR * 2.0f, glowPaint)
            dotPaint.alpha = 248
        } else {
            dotPaint.alpha = 0x56
        }
        canvas.drawCircle(colonCx, visualCenterY - sepY, dotR, dotPaint)
        canvas.drawCircle(colonCx, visualCenterY + sepY, dotR, dotPaint)

        canvas.drawText(minStr, startX + hw + colonGap, baselineY, digitPaint)
    }

    private fun updateRunning() {
        val shouldRun = previewTime == null && com.nothinglauncher.perf.HomeSurfaceVisibility.isActive(this)
        if (shouldRun == running) return
        running = shouldRun
        removeCallbacks(ticker)
        if (running) post(ticker)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        com.nothinglauncher.perf.HomeSurfaceVisibility.addListener(visibilityListener)
        updateRunning()
    }

    override fun onDetachedFromWindow() {
        com.nothinglauncher.perf.HomeSurfaceVisibility.removeListener(visibilityListener)
        super.onDetachedFromWindow()
        running = false
        removeCallbacks(ticker)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateRunning()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateRunning()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        updateRunning()
    }
}
