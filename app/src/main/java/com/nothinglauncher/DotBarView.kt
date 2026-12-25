package com.nothinglauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Allocation-free segmented LED dot-matrix telemetry bar (Storage, RAM, Focus goal, Battery).
 * Geometry is precomputed whenever dimensions or [dotCount] change so [onDraw] emits raw circles
 * with zero per-frame allocations.
 */
class DotBarView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dot_off)
    }
    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dot_on)
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_brand)
    }

    var dotCount: Int = 16
        set(value) {
            val clamped = value.coerceIn(4, 32)
            if (clamped != field) {
                field = clamped
                geomW = -1
                invalidate()
            }
        }

    var progress01: Float = 0f
        set(value) {
            val safe = if (value.isFinite()) value else 0f
            val v = safe.coerceIn(0f, 1f)
            if (v != field) {
                field = v
                invalidate()
            }
        }

    var warningThreshold01: Float = 0.85f
        set(value) {
            val safe = if (value.isFinite()) value else 0.85f
            val v = safe.coerceIn(0f, 1f)
            if (v != field) {
                field = v
                invalidate()
            }
        }

    var accentColor: Int
        get() = accentPaint.color
        set(value) {
            accentPaint.color = value
            invalidate()
        }

    fun applySurfaceColors(sc: AccentTheme.SurfaceColors) {
        onPaint.color = sc.onDot
        offPaint.color = sc.offDot
        invalidate()
    }

    private var geomW = -1
    private var geomH = -1
    private var dotX = FloatArray(0)
    private var geomCy = 0f
    private var geomR = 0f
    private var geomOffR = 0f

    private fun ensureGeometry() {
        if (geomW == width && geomH == height && dotX.size == dotCount) return
        geomW = width
        geomH = height
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val availH = (height - paddingTop - paddingBottom).toFloat()
        if (availW <= 0f || availH <= 0f) {
            dotX = FloatArray(0)
            return
        }
        val n = dotCount
        val pitch = availW / n
        geomR = min(pitch * 0.34f, availH * 0.38f).coerceAtLeast(1.2f * density)
        geomOffR = geomR * 0.62f
        geomCy = paddingTop + availH / 2f
        val arr = FloatArray(n)
        for (i in 0 until n) {
            arr[i] = paddingLeft + (i + 0.5f) * pitch
        }
        dotX = arr
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize((160 * density).toInt(), widthMeasureSpec),
            resolveSize((14 * density).toInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        ensureGeometry()
        val xs = dotX
        val n = xs.size
        if (n == 0) return
        val cy = geomCy
        val r = geomR
        val offR = geomOffR
        val litCount = (progress01 * n).roundToInt().coerceIn(0, n)
        val peak = progress01 >= warningThreshold01
        val leadR = r * 1.18f

        for (i in 0 until n) {
            val x = xs[i]
            when {
                i >= litCount -> canvas.drawCircle(x, cy, offR, offPaint)
                peak -> canvas.drawCircle(x, cy, r, accentPaint)
                i == litCount - 1 -> canvas.drawCircle(x, cy, leadR, accentPaint)
                else -> canvas.drawCircle(x, cy, r, onPaint)
            }
        }
    }
}
