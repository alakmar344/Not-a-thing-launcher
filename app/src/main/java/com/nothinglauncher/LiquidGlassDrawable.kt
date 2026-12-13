package com.nothinglauncher

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Allocation-free optical surface implementing Not a Thing's subtle Liquid Glass aesthetic:
 * calm smoked translucency paired with a top catchlight sheen and a 1dp directional
 * specular rim stroke (top-left light source -> bottom-right falloff).
 *
 * Works crisply across Android 8–17 without expensive shader blurs or extreme distortion.
 */
class LiquidGlassDrawable(
    private val cornerRadiusPx: Float,
    private val darkMode: Boolean,
    private val rimWidthPx: Float,
    private val style: Style = Style.CARD
) : Drawable() {

    enum class Style { CARD, PILL, SHEET, ICON }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        strokeWidth = rimWidthPx
    }

    private val cardRect = RectF()
    private val rimRect = RectF()
    private val sheenRect = RectF()
    private val shapePath = Path()
    private val sheenPath = Path()
    private val cornerRadii = FloatArray(8)
    private val sheenCornerRadii = FloatArray(8)

    private var lastW = -1
    private var lastH = -1

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) {
            lastW = w
            lastH = h
            return
        }

        val l = bounds.left.toFloat()
        val t = bounds.top.toFloat()
        val r = bounds.right.toFloat()
        val b = bounds.bottom.toFloat()
        val halfStroke = rimWidthPx * 0.5f

        cardRect.set(l, t, r, b)
        rimRect.set(l + halfStroke, t + halfStroke, r - halfStroke, b - halfStroke)

        val effectiveRadius = if (style == Style.PILL || style == Style.ICON) {
            minOf(cornerRadiusPx, h * 0.5f, w * 0.5f)
        } else {
            minOf(cornerRadiusPx, h * 0.5f, w * 0.5f)
        }

        if (style == Style.SHEET) {
            cornerRadii[0] = effectiveRadius; cornerRadii[1] = effectiveRadius
            cornerRadii[2] = effectiveRadius; cornerRadii[3] = effectiveRadius
            cornerRadii[4] = 0f; cornerRadii[5] = 0f
            cornerRadii[6] = 0f; cornerRadii[7] = 0f
            shapePath.reset()
            shapePath.addRoundRect(cardRect, cornerRadii, Path.Direction.CW)
        }

        val sheenH = (h * 0.16f).coerceIn(10f, effectiveRadius * 1.4f)
        sheenRect.set(l + rimWidthPx, t + rimWidthPx, r - rimWidthPx, (t + sheenH).coerceAtMost(b))
        val innerR = (effectiveRadius - rimWidthPx).coerceAtLeast(0f)
        sheenCornerRadii[0] = innerR; sheenCornerRadii[1] = innerR
        sheenCornerRadii[2] = innerR; sheenCornerRadii[3] = innerR
        sheenCornerRadii[4] = 0f; sheenCornerRadii[5] = 0f
        sheenCornerRadii[6] = 0f; sheenCornerRadii[7] = 0f
        sheenPath.reset()
        sheenPath.addRoundRect(sheenRect, sheenCornerRadii, Path.Direction.CW)

        if (w != lastW || h != lastH) {
            lastW = w
            lastH = h
            rebuildShaders(l, t, r, b, sheenRect.bottom)
        }
    }

    private fun rebuildShaders(l: Float, t: Float, r: Float, b: Float, sheenBottom: Float) {
        val (topColor, bottomColor) = when (style) {
            Style.SHEET -> if (darkMode) 0xEB18181E.toInt() to 0xF50E0E12.toInt()
            else 0xF7FFFFFF.toInt() to 0xEEF3F1EC.toInt()
            Style.PILL -> if (darkMode) 0xCC1E1E24.toInt() to 0xAD111116.toInt()
            else 0xE6FFFFFF.toInt() to 0xCCF0EDE6.toInt()
            Style.ICON -> if (darkMode) 0xBA24242C.toInt() to 0x99121217.toInt()
            else 0xE8FFFFFF.toInt() to 0xC8EDEAE3.toInt()
            Style.CARD -> if (darkMode) 0xB81D1D23.toInt() to 0x96101014.toInt()
            else 0xDEFFFFFF.toInt() to 0xB8EFECE6.toInt()
        }
        bodyPaint.shader = LinearGradient(l, t, l, b, topColor, bottomColor, Shader.TileMode.CLAMP)

        val sheenStart = if (darkMode) 0x16FFFFFF else 0x42FFFFFF
        sheenPaint.shader = LinearGradient(l, t, l, sheenBottom.coerceAtLeast(t + 1f), sheenStart, 0x00FFFFFF, Shader.TileMode.CLAMP)

        val rimColors = if (darkMode) {
            intArrayOf(0x40FFFFFF, 0x1BFFFFFF, 0x0CFFFFFF)
        } else {
            intArrayOf(0xD4FFFFFF.toInt(), 0x6BD4D2CC, 0x3AC0BEB8)
        }
        val rimPositions = floatArrayOf(0f, 0.40f, 1f)
        rimPaint.shader = LinearGradient(l, t, r, b, rimColors, rimPositions, Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        if (cardRect.isEmpty) return
        val effectiveRadius = minOf(cornerRadiusPx, cardRect.height() * 0.5f, cardRect.width() * 0.5f)
        if (style == Style.SHEET) {
            canvas.drawPath(shapePath, bodyPaint)
            canvas.drawPath(sheenPath, sheenPaint)
            canvas.drawRoundRect(rimRect, effectiveRadius, effectiveRadius, rimPaint)
        } else {
            canvas.drawRoundRect(cardRect, effectiveRadius, effectiveRadius, bodyPaint)
            canvas.drawPath(sheenPath, sheenPaint)
            val rimRadius = (effectiveRadius - rimWidthPx * 0.5f).coerceAtLeast(0f)
            canvas.drawRoundRect(rimRect, rimRadius, rimRadius, rimPaint)
        }
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        sheenPaint.alpha = alpha
        rimPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        sheenPaint.colorFilter = colorFilter
        rimPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

    companion object {
        fun isNight(context: Context): Boolean {
            val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            return mode == Configuration.UI_MODE_NIGHT_YES
        }

        fun forCard(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float = context.resources.getDimension(R.dimen.tile_radius)
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (1f * d).coerceAtLeast(1f), Style.CARD)
        }

        fun forPill(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float = 28f * context.resources.displayMetrics.density
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (1f * d).coerceAtLeast(1f), Style.PILL)
        }

        fun forSheet(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float = 32f * context.resources.displayMetrics.density
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (1f * d).coerceAtLeast(1f), Style.SHEET)
        }

        fun forIconDisc(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (1f * d).coerceAtLeast(1f), Style.ICON)
        }
    }
}
