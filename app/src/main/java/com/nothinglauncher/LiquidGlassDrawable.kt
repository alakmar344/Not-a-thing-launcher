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
 * Allocation-free optical surface implementing v18's Quiet Luxury Liquid Glass aesthetic:
 * smoked translucent body + upper catchlight sheen (strictly clipped inside the body silhouette so
 * zero pixels protrude past rounded corners) + directional specular rim stroke.
 */
class LiquidGlassDrawable(
    private val cornerRadiusPx: Float,
    private val darkMode: Boolean,
    private val rimWidthPx: Float,
    private val style: Style = Style.CARD,
    private val accentStrokeColor: Int = 0
) : Drawable() {

    enum class Style { CARD, PILL, SHEET, ICON, TILE_FLAT }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        strokeWidth = rimWidthPx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
    }

    private val cardRect = RectF()
    private val rimRect = RectF()
    private val sheenRect = RectF()
    private val arcRect = RectF()
    private val shapePath = Path()
    private val sheetRimPath = Path()
    private val cornerRadii = FloatArray(8)

    private var lastW = -1
    private var lastH = -1
    private var effectiveRadius = cornerRadiusPx

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) {
            lastW = w
            lastH = h
            shapePath.reset()
            return
        }

        val l = bounds.left.toFloat()
        val t = bounds.top.toFloat()
        val r = bounds.right.toFloat()
        val b = bounds.bottom.toFloat()
        val halfStroke = rimWidthPx * 0.5f

        cardRect.set(l, t, r, b)
        rimRect.set(l + halfStroke, t + halfStroke, r - halfStroke, b - halfStroke)
        effectiveRadius = minOf(cornerRadiusPx, h * 0.5f, w * 0.5f)

        shapePath.reset()
        if (style == Style.SHEET) {
            cornerRadii[0] = effectiveRadius; cornerRadii[1] = effectiveRadius
            cornerRadii[2] = effectiveRadius; cornerRadii[3] = effectiveRadius
            cornerRadii[4] = 0f; cornerRadii[5] = 0f
            cornerRadii[6] = 0f; cornerRadii[7] = 0f
            shapePath.addRoundRect(cardRect, cornerRadii, Path.Direction.CW)

            // Open-bottom rim path: traces only left edge -> top-left arc -> top edge -> top-right arc -> right edge.
            val rIn = (effectiveRadius - halfStroke).coerceAtLeast(1f)
            sheetRimPath.reset()
            sheetRimPath.moveTo(rimRect.left, rimRect.bottom)
            sheetRimPath.lineTo(rimRect.left, rimRect.top + rIn)
            arcRect.set(rimRect.left, rimRect.top, rimRect.left + rIn * 2f, rimRect.top + rIn * 2f)
            sheetRimPath.arcTo(arcRect, 180f, 90f, false)
            sheetRimPath.lineTo(rimRect.right - rIn, rimRect.top)
            arcRect.set(rimRect.right - rIn * 2f, rimRect.top, rimRect.right, rimRect.top + rIn * 2f)
            sheetRimPath.arcTo(arcRect, 270f, 90f, false)
            sheetRimPath.lineTo(rimRect.right, rimRect.bottom)
        } else {
            shapePath.addRoundRect(cardRect, effectiveRadius, effectiveRadius, Path.Direction.CW)
        }

        val sheenH = (h * 0.34f).coerceIn(10f, maxOf(effectiveRadius * 1.4f, h * 0.36f))
        sheenRect.set(l, t, r, (t + sheenH).coerceAtMost(b))

        if (w != lastW || h != lastH) {
            lastW = w
            lastH = h
            rebuildShaders(l, t, r, b, sheenRect.bottom)
        }
    }

    private fun rebuildShaders(l: Float, t: Float, r: Float, b: Float, sheenBottom: Float) {
        val (topColor, bottomColor) = when (style) {
            Style.SHEET -> if (darkMode) 0xEB151519.toInt() to 0xF70A0A0D.toInt()
            else 0xFAFFFFFF.toInt() to 0xF2F3F1EB.toInt()
            Style.PILL -> if (darkMode) 0xD11B1B21.toInt() to 0xB5101015.toInt()
            else 0xEBFFFFFF.toInt() to 0xD6EFECE4.toInt()
            Style.ICON -> if (darkMode) 0xC222222A.toInt() to 0xA6111116.toInt()
            else 0xECFFFFFF.toInt() to 0xCEEBE7DE.toInt()
            Style.TILE_FLAT,
            Style.CARD -> if (darkMode) 0xC419191F.toInt() to 0xA80F0F13.toInt()
            else 0xE6FFFFFF.toInt() to 0xC9EEEBE3.toInt()
        }
        bodyPaint.shader = LinearGradient(l, t, l, b, topColor, bottomColor, Shader.TileMode.CLAMP)

        val sheenStart = when (style) {
            Style.TILE_FLAT -> 0x00FFFFFF
            else -> if (darkMode) 0x1AFFFFFF else 0x4EFFFFFF
        }
        sheenPaint.shader = LinearGradient(
            l, t, l, sheenBottom.coerceAtLeast(t + 1f),
            sheenStart, 0x00FFFFFF,
            Shader.TileMode.CLAMP
        )

        val rimColors = if (darkMode) {
            intArrayOf(0x46FFFFFF, 0x1DFFFFFF, 0x0EFFFFFF)
        } else {
            intArrayOf(0xDCFFFFFF.toInt(), 0x7AD5D2CA, 0x42BFBCB2)
        }
        rimPaint.shader = LinearGradient(l, t, r, b, rimColors, floatArrayOf(0f, 0.40f, 1f), Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        if (cardRect.isEmpty || shapePath.isEmpty) return

        canvas.drawPath(shapePath, bodyPaint)

        // Strict clip to shapePath eliminates shoulder/corner sheen protrusion completely.
        val save = canvas.save()
        canvas.clipPath(shapePath)
        canvas.drawRect(sheenRect, sheenPaint)
        canvas.restoreToCount(save)

        if (style == Style.SHEET) {
            canvas.drawPath(sheetRimPath, rimPaint)
        } else {
            val rimRadius = (effectiveRadius - rimWidthPx * 0.5f).coerceAtLeast(0f)
            canvas.drawRoundRect(rimRect, rimRadius, rimRadius, rimPaint)
            if (accentStrokeColor != 0) {
                val selW = (rimWidthPx * 1.9f).coerceAtLeast(2f)
                selectionPaint.strokeWidth = selW
                selectionPaint.color = accentStrokeColor
                val halfSel = selW * 0.5f
                arcRect.set(
                    cardRect.left + halfSel,
                    cardRect.top + halfSel,
                    cardRect.right - halfSel,
                    cardRect.bottom - halfSel
                )
                val selR = (effectiveRadius - halfSel).coerceAtLeast(0f)
                canvas.drawRoundRect(arcRect, selR, selR, selectionPaint)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        sheenPaint.alpha = alpha
        rimPaint.alpha = alpha
        selectionPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        sheenPaint.colorFilter = colorFilter
        rimPaint.colorFilter = colorFilter
        selectionPaint.colorFilter = colorFilter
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
            radiusPx: Float = context.resources.getDimension(R.dimen.tile_radius),
            accentStrokeColor: Int = 0
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (0.95f * d).coerceAtLeast(1f), Style.CARD, accentStrokeColor)
        }

        fun forPill(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float = 28f * context.resources.displayMetrics.density
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (0.95f * d).coerceAtLeast(1f), Style.PILL)
        }

        fun forSheet(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float = 30f * context.resources.displayMetrics.density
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
            return LiquidGlassDrawable(radiusPx, darkMode, (0.9f * d).coerceAtLeast(1f), Style.ICON)
        }
    }
}
