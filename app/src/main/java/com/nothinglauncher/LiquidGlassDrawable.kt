package com.nothinglauncher

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Allocation-free optical surface implementing Quiet Luxury iOS-grade Liquid Glass:
 * borderless smoked translucent body + clipped upper catchlight + directional top rim +
 * touch-hotspot specular bloom on interactive presses + clean hardware Outline clipping.
 */
class LiquidGlassDrawable(
    private val cornerRadiusPx: Float,
    private val darkMode: Boolean,
    private val rimWidthPx: Float,
    private val style: Style = Style.CARD,
    private val accentStrokeColor: Int = 0
) : Drawable() {

    enum class Style { CARD, PILL, DOCK, SHEET, ICON, TILE_FLAT }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val hotspotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
        strokeWidth = rimWidthPx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val selectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.style = Paint.Style.STROKE
    }

    private var hotspotX = -1f
    private var hotspotY = -1f
    private var pressed = false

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
    private var hotspotShader: RadialGradient? = null
    private var hotspotShaderRadius = -1f
    private val hotspotMatrix = Matrix()

    internal fun matchesConfig(radiusPx: Float, darkMode: Boolean, style: Style): Boolean =
        this.darkMode == darkMode && this.style == style && kotlin.math.abs(this.cornerRadiusPx - radiusPx) < 0.5f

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

        val sheenH = (h * 0.42f).coerceIn(10f, maxOf(effectiveRadius * 1.4f, h * 0.42f))
        sheenRect.set(l, t, r, (t + sheenH).coerceAtMost(b))

        if (w != lastW || h != lastH) {
            lastW = w
            lastH = h
            rebuildShaders(l, t, r, b, sheenRect.bottom)
        }
    }

    private fun rebuildShaders(l: Float, t: Float, r: Float, b: Float, sheenBottom: Float) {
        val bodyColors = when (style) {
            Style.SHEET -> if (darkMode) {
                intArrayOf(0xF81E212B.toInt(), 0xF8171921.toInt(), 0xFC12141B.toInt())
            } else {
                intArrayOf(0xFCFCFBFA.toInt(), 0xF7F5F3EE.toInt(), 0xF5ECEAE2.toInt())
            }
            Style.DOCK -> if (darkMode) {
                intArrayOf(0xDE242937.toInt(), 0xCC191C25.toInt(), 0xC013151C.toInt())
            } else {
                intArrayOf(0xF2FFFFFF.toInt(), 0xE2FAF8F3.toInt(), 0xD4EDEAE0.toInt())
            }
            Style.PILL -> if (darkMode) {
                intArrayOf(0xE6292E3C.toInt(), 0xD61D212B.toInt(), 0xCA161921.toInt())
            } else {
                intArrayOf(0xF6FFFFFF.toInt(), 0xE8F4F2EC.toInt(), 0xDCEAE7DF.toInt())
            }
            Style.ICON -> if (darkMode) {
                intArrayOf(0xEA292E3B.toInt(), 0xD81E212B.toInt(), 0xCC161820.toInt())
            } else {
                intArrayOf(0xFAFFFFFF.toInt(), 0xEAF3F1EA.toInt(), 0xDCE9E6DD.toInt())
            }
            Style.TILE_FLAT,
            Style.CARD -> if (darkMode) {
                intArrayOf(0xE8262A36.toInt(), 0xDC1C1F29.toInt(), 0xD215171F.toInt())
            } else {
                intArrayOf(0xF8FFFFFF.toInt(), 0xEEF6F5F0.toInt(), 0xE4EAE8DF.toInt())
            }
        }
        bodyPaint.shader = LinearGradient(
            l, t, l, b,
            bodyColors, floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        val sheenStart = when (style) {
            Style.TILE_FLAT -> 0x00FFFFFF
            else -> if (darkMode) 0x20FFFFFF else 0x50FFFFFF
        }
        sheenPaint.shader = LinearGradient(
            l, t, l + (r - l) * 0.14f, sheenBottom.coerceAtLeast(t + 1f),
            sheenStart, 0x00FFFFFF,
            Shader.TileMode.CLAMP
        )

        val rimColors = if (darkMode) {
            intArrayOf(0x42FFFFFF, 0x1AFFFFFF, 0x0AFFFFFF)
        } else {
            intArrayOf(0xBEFFFFFF.toInt(), 0x52D2CFC6, 0x22000000)
        }
        rimPaint.shader = LinearGradient(l, t, r, b, rimColors, floatArrayOf(0f, 0.38f, 1f), Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        if (cardRect.isEmpty || shapePath.isEmpty) return

        canvas.drawPath(shapePath, bodyPaint)

        // Strict clip to shapePath eliminates shoulder/corner sheen protrusion completely.
        val save = canvas.save()
        canvas.clipPath(shapePath)
        canvas.drawRect(sheenRect, sheenPaint)
        if (pressed) {
            val cx = if (hotspotX >= 0f) hotspotX else cardRect.centerX()
            val cy = if (hotspotY >= 0f) hotspotY else cardRect.centerY()
            val rad = (maxOf(cardRect.width(), cardRect.height()) * 0.65f).coerceAtLeast(1f)
            val shader = hotspotShader?.takeIf { kotlin.math.abs(hotspotShaderRadius - rad) < 1f }
                ?: RadialGradient(
                    0f, 0f, rad,
                    if (darkMode) 0x22FFFFFF else 0x33FFFFFF,
                    0x00FFFFFF,
                    Shader.TileMode.CLAMP
                ).also {
                    hotspotShader = it
                    hotspotShaderRadius = rad
                }
            hotspotMatrix.setTranslate(cx, cy)
            shader.setLocalMatrix(hotspotMatrix)
            hotspotPaint.shader = shader
            canvas.drawRect(cardRect, hotspotPaint)
        }
        canvas.restoreToCount(save)

        if (style == Style.SHEET) {
            canvas.drawPath(sheetRimPath, rimPaint)
        } else {
            val rimRadius = (effectiveRadius - rimWidthPx * 0.5f).coerceAtLeast(0f)
            canvas.drawRoundRect(rimRect, rimRadius, rimRadius, rimPaint)
            if (accentStrokeColor != 0) {
                val selW = (rimWidthPx * 2.1f).coerceAtLeast(1.5f)
                selectionPaint.strokeWidth = selW
                selectionPaint.color = (accentStrokeColor and 0x00FFFFFF) or 0xCC000000.toInt()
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

    override fun isStateful(): Boolean = style == Style.PILL || style == Style.CARD || style == Style.DOCK

    override fun onStateChange(state: IntArray): Boolean {
        val nextPressed = state.contains(android.R.attr.state_pressed)
        if (nextPressed == pressed) return false
        pressed = nextPressed
        invalidateSelf()
        return true
    }

    override fun setHotspot(x: Float, y: Float) {
        hotspotX = x
        hotspotY = y
        if (pressed) invalidateSelf()
    }

    override fun getOutline(outline: Outline) {
        if (style == Style.SHEET) {
            super.getOutline(outline)
            return
        }
        if (!bounds.isEmpty) {
            outline.setRoundRect(bounds, effectiveRadius)
        }
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        sheenPaint.alpha = alpha
        hotspotPaint.alpha = alpha
        rimPaint.alpha = alpha
        selectionPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        sheenPaint.colorFilter = colorFilter
        hotspotPaint.colorFilter = colorFilter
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
            return LiquidGlassDrawable(radiusPx, darkMode, (0.80f * d).coerceAtLeast(1f), Style.CARD, accentStrokeColor)
        }

        fun forDock(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float = 28f * context.resources.displayMetrics.density
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (0.85f * d).coerceAtLeast(1f), Style.DOCK)
        }

        fun forPill(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float = 28f * context.resources.displayMetrics.density
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (0.75f * d).coerceAtLeast(1f), Style.PILL)
        }

        fun forSheet(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float = 32f * context.resources.displayMetrics.density
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (0.85f * d).coerceAtLeast(1f), Style.SHEET)
        }

        fun forIconDisc(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (0.65f * d).coerceAtLeast(1f), Style.ICON)
        }
    }
}
