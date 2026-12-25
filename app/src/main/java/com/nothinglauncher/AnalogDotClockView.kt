package com.nothinglauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * 60-dot bezel analog clock with dot-interpolated hour, minute, and accent second hands.
 * Lifecycle-gated via [onVisibilityAggregated] so it never ticks off-screen.
 */
class AnalogDotClockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.dot_on) }
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.dot_off) }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.accent_brand) }

    var accentColor: Int
        get() = accentPaint.color
        set(value) { accentPaint.color = value; invalidate() }

    fun applySurfaceColors(sc: AccentTheme.SurfaceColors) {
        onPaint.color = sc.onDot
        offPaint.color = sc.offDot
        invalidate()
    }

    var onMinuteChanged: ((Calendar) -> Unit)? = null
    private var lastMinuteStamp = -1L

    private var running = false
    private val ticker = object : Runnable {
        override fun run() {
            cal.timeZone = java.util.TimeZone.getDefault()
            cal.timeInMillis = System.currentTimeMillis()
            val stamp = cal.timeInMillis / 60_000L
            if (stamp != lastMinuteStamp) {
                lastMinuteStamp = stamp
                onMinuteChanged?.invoke(cal)
            }
            invalidate()
            if (running) {
                val now = System.currentTimeMillis()
                val tickSec = showSeconds && com.nothinglauncher.perf.VisualTier.motionAllowed(context)
                val delay = if (tickSec) 1000L - now % 1000L else 60_000L - now % 60_000L
                postDelayed(this, delay.coerceAtLeast(100L))
            }
        }
    }

    private val cal = Calendar.getInstance()
    private val bezelX = FloatArray(12)
    private val bezelY = FloatArray(12)
    private val tickX = FloatArray(60)
    private val tickY = FloatArray(60)
    private val hubHaloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.4f * density
        color = ContextCompat.getColor(context, R.color.dot_on)
    }
    private var geomW = -1
    private var geomH = -1
    private var geomCx = 0f
    private var geomCy = 0f
    private var geomRadius = 0f

    private fun ensureGeometry() {
        if (geomW == width && geomH == height) return
        geomW = width
        geomH = height
        val availW = width - paddingLeft - paddingRight
        val availH = height - paddingTop - paddingBottom
        val size = min(availW, availH).toFloat()
        if (size <= 0f) {
            geomRadius = 0f
            return
        }
        val cx = paddingLeft + availW / 2f
        val cy = paddingTop + availH / 2f
        val radius = size / 2f - 4f * density
        geomCx = cx
        geomCy = cy
        geomRadius = radius
        for (i in 0 until 12) {
            bezelX[i] = cx + radius * COS_12[i]
            bezelY[i] = cy + radius * SIN_12[i]
        }
        for (i in 0 until 60) {
            tickX[i] = cx + radius * COS_60[i]
            tickY[i] = cy + radius * SIN_60[i]
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        ensureGeometry()
        val radius = geomRadius
        if (radius <= 0f) return
        val cx = geomCx
        val cy = geomCy
        val majorR = 2.4f * density
        val minorR = 1.45f * density
        val tickR = 0.85f * density

        hubHaloPaint.color = onPaint.color

        // 60-dot peripheral precision minute/second ticks
        for (i in 0 until 60) {
            if (i % 5 != 0) {
                canvas.drawCircle(tickX[i], tickY[i], tickR, offPaint)
            }
        }

        // 12-hour bezel markers with cardinal emphasis
        for (i in 0 until 12) {
            val cardinal = i % 3 == 0
            canvas.drawCircle(
                bezelX[i],
                bezelY[i],
                if (cardinal) majorR else minorR,
                if (cardinal) (if (i == 0) accentPaint else onPaint) else offPaint
            )
        }

        cal.timeZone = java.util.TimeZone.getDefault()
        cal.timeInMillis = System.currentTimeMillis()
        val sec = cal.get(Calendar.SECOND)
        val min = cal.get(Calendar.MINUTE) + sec / 60f
        val hr = (cal.get(Calendar.HOUR) % 12) + min / 60f

        drawDotHand(canvas, cx, cy, radius, cos(hr * 30.0 * DEG_TO_RAD - HALF_PI).toFloat(), sin(hr * 30.0 * DEG_TO_RAD - HALF_PI).toFloat(), 0.54f, 4, 2.2f * density, onPaint)
        drawDotHand(canvas, cx, cy, radius, cos(min * 6.0 * DEG_TO_RAD - HALF_PI).toFloat(), sin(min * 6.0 * DEG_TO_RAD - HALF_PI).toFloat(), 0.78f, 6, 1.8f * density, onPaint)
        if (showSeconds && com.nothinglauncher.perf.VisualTier.motionAllowed(context)) {
            drawDotHand(canvas, cx, cy, radius, COS_60[sec], SIN_60[sec], 0.86f, 7, 1.25f * density, accentPaint)
        }
        canvas.drawCircle(cx, cy, 4.4f * density, hubHaloPaint)
        canvas.drawCircle(cx, cy, 2.8f * density, accentPaint)
    }

    var showSeconds: Boolean = true
        set(value) {
            if (field == value) return
            field = value
            if (running) {
                removeCallbacks(ticker)
                post(ticker)
            }
            invalidate()
        }

    private val visibilityListener = { updateRunning() }

    private fun drawDotHand(
        canvas: Canvas, cx: Float, cy: Float, radius: Float,
        cosA: Float, sinA: Float, lengthFraction: Float, dots: Int, dotRadiusPx: Float, paint: Paint
    ) {
        val step = radius * lengthFraction / dots
        var dist = step
        for (s in 1..dots) {
            canvas.drawCircle(cx + dist * cosA, cy + dist * sinA, dotRadiusPx, paint)
            dist += step
        }
    }

    private companion object {
        const val DEG_TO_RAD = Math.PI / 180.0
        const val HALF_PI = Math.PI / 2.0
        val COS_12 = FloatArray(12) { i -> cos(Math.toRadians(-90.0 + i * 30.0)).toFloat() }
        val SIN_12 = FloatArray(12) { i -> sin(Math.toRadians(-90.0 + i * 30.0)).toFloat() }
        val COS_60 = FloatArray(60) { i -> cos(Math.toRadians(-90.0 + i * 6.0)).toFloat() }
        val SIN_60 = FloatArray(60) { i -> sin(Math.toRadians(-90.0 + i * 6.0)).toFloat() }
    }

    private fun updateRunning() {
        val shouldRun = com.nothinglauncher.perf.HomeSurfaceVisibility.isActive(this)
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
        running = false
        removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); updateRunning() }
    override fun onVisibilityChanged(changedView: View, visibility: Int) { super.onVisibilityChanged(changedView, visibility); updateRunning() }
    override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); updateRunning() }
}
