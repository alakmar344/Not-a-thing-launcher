package com.nothinglauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Reusable 40-dot circular gauge used by Timer, Vitals, and Compass/Steps widgets.
 * Supports progress arcs, dot-matrix center readout, subtitle label, and optional azimuth heading dot.
 */
class DotRingGaugeView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs), com.nothinglauncher.core.FontHelper.FontAware {

    private val density = resources.displayMetrics.density
    private val dotCount = 40

    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.dot_on) }
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.dot_off) }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.accent_brand) }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_brand)
        alpha = 36
    }
    private val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dot_on)
        textAlign = Paint.Align.CENTER
        typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (_: Exception) { null }
        fontFeatureSettings = "tnum"
        letterSpacing = -0.02f
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10.5f, resources.displayMetrics)
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.01f
        typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (_: Exception) { null }
    }

    override fun onFontFamilyChanged(family: com.nothinglauncher.core.data.BootPrefs.FontFamily) {
        val med = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (_: Exception) { null }
        centerPaint.typeface = med
        labelPaint.typeface = med
        invalidate()
    }

    var progress01: Float = 0f
        set(value) {
            val safe = if (value.isFinite()) value else 0f
            val v = safe.coerceIn(0f, 1f)
            if (v != field) { field = v; invalidate() }
        }

    var centerText: String = "00"
        set(value) { if (value != field) { field = value; invalidate() } }

    var subtitle: String = ""
        set(value) { if (value != field) { field = value; drawnSubSource = null; invalidate() } }

    /** Non-null azimuth angle (0..360 deg, 0=North) switches the ring into a compass dial. */
    var compassDegrees: Float? = null
        set(value) {
            val safe = value?.takeIf { it.isFinite() }
            if (safe != field) { field = safe; invalidate() }
        }

    var highlightActive: Boolean = false
        set(value) { if (value != field) { field = value; invalidate() } }

    var accentColor: Int
        get() = accentPaint.color
        set(value) {
            accentPaint.color = value
            haloPaint.color = value
            haloPaint.alpha = 36
            invalidate()
        }

    fun applySurfaceColors(sc: AccentTheme.SurfaceColors) {
        onPaint.color = sc.onDot
        offPaint.color = sc.offDot
        centerPaint.color = sc.onDot
        labelPaint.color = sc.textSecondary
        invalidate()
    }

    private val ringX = FloatArray(DOT_COUNT)
    private val ringY = FloatArray(DOT_COUNT)
    private val innerPipX = FloatArray(4)
    private val innerPipY = FloatArray(4)
    private var geomW = -1
    private var geomH = -1
    private var geomCx = 0f
    private var geomCy = 0f
    private var geomDotR = 0f
    private var geomRingR = 0f
    private var drawnSubSource: String? = null
    private var drawnSubMaxW = -1f
    private var drawnSubtitle = ""

    private fun ensureGeometry() {
        if (geomW == width && geomH == height) return
        geomW = width
        geomH = height
        val availW = width - paddingLeft - paddingRight
        val availH = height - paddingTop - paddingBottom
        val size = min(availW, availH).toFloat()
        if (size <= 0f) {
            geomRingR = 0f
            return
        }
        val cx = paddingLeft + availW / 2f
        val cy = paddingTop + availH / 2f
        val dotR = size * 0.021f
        val ringR = size / 2f - dotR * 1.8f
        geomCx = cx
        geomCy = cy
        geomDotR = dotR
        geomRingR = ringR
        for (i in 0 until DOT_COUNT) {
            ringX[i] = cx + ringR * COS_40[i]
            ringY[i] = cy + ringR * SIN_40[i]
        }
        val pipR = (ringR - dotR * 2.9f).coerceAtLeast(1f)
        for (c in 0 until 4) {
            val idx = c * 10
            innerPipX[c] = cx + pipR * COS_40[idx]
            innerPipY[c] = cy + pipR * SIN_40[idx]
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        ensureGeometry()
        val ringR = geomRingR
        if (ringR <= 0f) return
        val cx = geomCx
        val cy = geomCy
        val dotR = geomDotR
        val heading = compassDegrees

        if (heading != null) {
            val northIdx = (((-heading % 360f + 360f) % 360f) / 360f * dotCount).roundToInt() % dotCount
            val northR = dotR * 1.5f
            val otherR = dotR * 0.72f
            for (i in 0 until dotCount) {
                val isNorth = i == northIdx
                val isCardinal = i % 10 == 0
                val p = when {
                    isNorth -> accentPaint
                    isCardinal -> onPaint
                    else -> offPaint
                }
                canvas.drawCircle(ringX[i], ringY[i], if (isNorth) northR else if (isCardinal) dotR else otherR, p)
            }
        } else {
            val litCount = (progress01 * dotCount).roundToInt()
            val activePaint = if (highlightActive) accentPaint else onPaint
            val leadR = dotR * 1.32f
            val offR = dotR * 0.76f
            val pipDotR = dotR * 0.45f
            for (c in 0 until 4) {
                canvas.drawCircle(innerPipX[c], innerPipY[c], pipDotR, if (c == 0 && highlightActive) accentPaint else offPaint)
            }
            for (i in 0 until dotCount) {
                val lit = i < litCount
                val isLead = highlightActive && litCount > 0 && i == litCount - 1
                if (isLead) {
                    canvas.drawCircle(ringX[i], ringY[i], leadR * 1.6f, haloPaint)
                }
                canvas.drawCircle(
                    ringX[i], ringY[i],
                    if (isLead) leadR else if (lit) dotR else offR,
                    if (isLead) accentPaint else if (lit) activePaint else offPaint
                )
            }
        }

        centerPaint.color = onPaint.color
        centerPaint.textSize = (ringR * if (centerText.length >= 5) 0.44f else 0.56f).coerceIn(13f * density, 28f * density)
        val hasSub = subtitle.isNotBlank()
        val textCenterY = cy - (centerPaint.ascent() + centerPaint.descent()) * 0.5f - (if (hasSub) 5f * density else 0f)
        canvas.drawText(centerText, cx, textCenterY, centerPaint)
        if (hasSub) {
            val maxSubW = (ringR * 1.48f).coerceAtLeast(1f)
            if (drawnSubSource != subtitle || drawnSubMaxW != maxSubW) {
                val fit = labelPaint.breakText(subtitle, true, maxSubW, null)
                drawnSubtitle = if (fit < subtitle.length && fit > 1) subtitle.substring(0, fit - 1) + "\u2026" else subtitle
                drawnSubSource = subtitle
                drawnSubMaxW = maxSubW
            }
            canvas.drawText(drawnSubtitle, cx, textCenterY + 14f * density, labelPaint)
        }
    }

    private companion object {
        const val DOT_COUNT = 40
        val COS_40 = FloatArray(DOT_COUNT) { i -> cos(Math.toRadians(-90.0 + i * 360.0 / DOT_COUNT)).toFloat() }
        val SIN_40 = FloatArray(DOT_COUNT) { i -> sin(Math.toRadians(-90.0 + i * 360.0 / DOT_COUNT)).toFloat() }
    }
}
