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
 * Allocation-free Warm Executive Stationery surface drawable:
 * calm satin tonal elevation with whisper-subtle edge definition, replacing harsh beveled glass
 * outlines so cards, docks, pills, and sheets read serenely in both Porcelain and Charcoal modes.
 */
class LiquidGlassDrawable(
    private val cornerRadiusPx: Float,
    private val darkMode: Boolean,
    private val rimWidthPx: Float,
    private val style: Style = Style.CARD,
    private val accentStrokeColor: Int = 0,
    private val squircle: Boolean = false,
    private val frostOverrideAlpha: Int = -1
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
    private val rimPath = Path()
    private val sheetRimPath = Path()
    private val cornerRadii = FloatArray(8)

    private var lastL = Int.MIN_VALUE
    private var lastT = Int.MIN_VALUE
    private var lastW = -1
    private var lastH = -1
    private var appliedFrostPct = com.nothinglauncher.core.data.BootPrefs.snapshot.frostLevelPct
    private var appliedLook: com.nothinglauncher.core.data.BootPrefs.LookPreset? =
        com.nothinglauncher.core.data.BootPrefs.snapshot.lookPreset
    private var effectiveRadius = cornerRadiusPx
    private var hotspotShader: RadialGradient? = null
    private var hotspotShaderRadius = -1f
    private val hotspotMatrix = Matrix()

    internal fun matchesConfig(
        radiusPx: Float,
        darkMode: Boolean,
        style: Style,
        accentStrokeColor: Int = 0,
        squircle: Boolean = false
    ): Boolean {
        val snap = com.nothinglauncher.core.data.BootPrefs.snapshot
        return this.darkMode == darkMode &&
            this.style == style &&
            this.accentStrokeColor == accentStrokeColor &&
            this.squircle == squircle &&
            this.appliedFrostPct == snap.frostLevelPct &&
            this.appliedLook == snap.lookPreset &&
            kotlin.math.abs(this.cornerRadiusPx - radiusPx) < 0.5f
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) {
            lastL = bounds.left
            lastT = bounds.top
            lastW = w
            lastH = h
            shapePath.reset()
            rimPath.reset()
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
        rimPath.reset()
        if (style == Style.SHEET) {
            cornerRadii[0] = effectiveRadius; cornerRadii[1] = effectiveRadius
            cornerRadii[2] = effectiveRadius; cornerRadii[3] = effectiveRadius
            cornerRadii[4] = 0f; cornerRadii[5] = 0f
            cornerRadii[6] = 0f; cornerRadii[7] = 0f
            shapePath.addRoundRect(cardRect, cornerRadii, Path.Direction.CW)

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
        } else if (squircle) {
            OpticalShapes.buildSquirclePath(shapePath, l, t, r, b, arcScratch = arcRect)
            OpticalShapes.buildSquirclePath(
                rimPath,
                rimRect.left,
                rimRect.top,
                rimRect.right,
                rimRect.bottom,
                arcScratch = arcRect
            )
        } else {
            shapePath.addRoundRect(cardRect, effectiveRadius, effectiveRadius, Path.Direction.CW)
        }

        val maxSheen = maxOf(effectiveRadius * 1.1f, h * 0.28f).coerceAtMost(h.toFloat())
        val sheenH = (h * 0.28f).coerceIn(minOf(8f, maxSheen), maxSheen)
        sheenRect.set(l, t, r, (t + sheenH).coerceAtMost(b))

        val snap = com.nothinglauncher.core.data.BootPrefs.snapshot
        if (bounds.left != lastL || bounds.top != lastT || w != lastW || h != lastH ||
            appliedFrostPct != snap.frostLevelPct || appliedLook != snap.lookPreset
        ) {
            lastL = bounds.left
            lastT = bounds.top
            lastW = w
            lastH = h
            appliedFrostPct = snap.frostLevelPct
            appliedLook = snap.lookPreset
            rebuildShaders(l, t, r, b, sheenRect.bottom)
        }
    }

    private fun rebuildShaders(l: Float, t: Float, r: Float, b: Float, sheenBottom: Float) {
        val snap = com.nothinglauncher.core.data.BootPrefs.snapshot
        appliedFrostPct = snap.frostLevelPct
        appliedLook = snap.lookPreset
        val look = when (snap.lookPreset) {
            com.nothinglauncher.core.data.BootPrefs.LookPreset.CLASSIC -> com.nothinglauncher.core.design.LucentSurfaceDrawable.Look.CLASSIC
            com.nothinglauncher.core.data.BootPrefs.LookPreset.LUCENT -> com.nothinglauncher.core.design.LucentSurfaceDrawable.Look.LUCENT
            com.nothinglauncher.core.data.BootPrefs.LookPreset.ADAPTIVE -> com.nothinglauncher.core.design.LucentSurfaceDrawable.Look.ADAPTIVE
        }
        val frostAlpha = com.nothinglauncher.core.design.LucentSurfaceDrawable.computeSurfaceAlpha(
            look,
            snap.frostLevelPct,
            darkMode
        )
        fun withAlpha(rgb: Int, a: Int): Int = (rgb and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)
        val bodyColors = when (style) {
            Style.SHEET -> {
                // Keep sheets strongly legible when cross-window blur is disabled (satin fallback).
                val sheetBaseAlpha = if (frostOverrideAlpha in 0..255) frostOverrideAlpha else if (darkMode) 0xF5 else 0xFA
                if (darkMode) {
                    intArrayOf(
                        withAlpha(0x15181E, sheetBaseAlpha),
                        withAlpha(0x111318, sheetBaseAlpha),
                        withAlpha(0x0D0F14, (sheetBaseAlpha + 6).coerceAtMost(255))
                    )
                } else {
                    intArrayOf(
                        withAlpha(0xFFFFFF, sheetBaseAlpha),
                        withAlpha(0xFCFBFA, sheetBaseAlpha),
                        withAlpha(0xF8F7F3, (sheetBaseAlpha + 4).coerceAtMost(255))
                    )
                }
            }
            Style.DOCK -> if (darkMode) {
                intArrayOf(
                    withAlpha(0x181B22, (frostAlpha + 8).coerceAtMost(255)),
                    withAlpha(0x13151B, frostAlpha),
                    withAlpha(0x0E1015, (frostAlpha - 6).coerceAtLeast(96))
                )
            } else {
                intArrayOf(
                    withAlpha(0xFFFFFF, (frostAlpha + 10).coerceAtMost(255)),
                    withAlpha(0xFCFBFA, frostAlpha),
                    withAlpha(0xF6F4EF, (frostAlpha - 8).coerceAtLeast(108))
                )
            }
            Style.PILL -> if (darkMode) {
                intArrayOf(
                    withAlpha(0x1B1E25, (frostAlpha + 14).coerceAtMost(255)),
                    withAlpha(0x15181E, (frostAlpha + 6).coerceAtMost(255)),
                    withAlpha(0x111318, frostAlpha)
                )
            } else {
                intArrayOf(
                    withAlpha(0xFFFFFF, (frostAlpha + 14).coerceAtMost(255)),
                    withAlpha(0xFCFBFA, (frostAlpha + 6).coerceAtMost(255)),
                    withAlpha(0xF7F6F2, frostAlpha)
                )
            }
            Style.ICON -> {
                val iconAlpha = (frostAlpha + 36).coerceIn(170, 250)
                if (darkMode) {
                    intArrayOf(
                        withAlpha(0x1D2028, (iconAlpha + 6).coerceAtMost(255)),
                        withAlpha(0x171A20, iconAlpha),
                        withAlpha(0x13151A, (iconAlpha - 4).coerceAtLeast(165))
                    )
                } else {
                    intArrayOf(
                        withAlpha(0xFFFFFF, (iconAlpha + 8).coerceAtMost(255)),
                        withAlpha(0xF3F1EC, iconAlpha),
                        withAlpha(0xECEAE4, (iconAlpha - 6).coerceAtLeast(168))
                    )
                }
            }
            Style.TILE_FLAT,
            Style.CARD -> if (darkMode) {
                intArrayOf(
                    withAlpha(0x161920, (frostAlpha + 16).coerceAtMost(255)),
                    withAlpha(0x13151A, (frostAlpha + 12).coerceAtMost(255)),
                    withAlpha(0x101217, (frostAlpha + 8).coerceAtMost(255))
                )
            } else {
                intArrayOf(
                    withAlpha(0xFFFFFF, (frostAlpha + 16).coerceAtMost(255)),
                    withAlpha(0xFEFEFD, (frostAlpha + 12).coerceAtMost(255)),
                    withAlpha(0xFAF9F6, (frostAlpha + 8).coerceAtMost(255))
                )
            }
        }
        bodyPaint.shader = LinearGradient(
            l, t, l, b,
            bodyColors, floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        // Quiet architectural satin top sheen instead of harsh glossy plastic diagonal streaks.
        val sheenStart = when (style) {
            Style.TILE_FLAT -> 0x00FFFFFF
            else -> if (darkMode) 0x0AFFFFFF else 0x1EFFFFFF
        }
        sheenPaint.shader = LinearGradient(
            l, t, l, sheenBottom.coerceAtLeast(t + 1f),
            sheenStart, 0x00FFFFFF,
            Shader.TileMode.CLAMP
        )

        // Whisper-subtle edge definition: eliminates the Linux/wireframe box-border feel.
        val rimColors = if (darkMode) {
            intArrayOf(0x1CFFFFFF, 0x0CFFFFFF, 0x05FFFFFF)
        } else {
            intArrayOf(0x20FFFFFF, 0x101A1E28, 0x161A1E28)
        }
        rimPaint.shader = LinearGradient(l, t, l, b, rimColors, floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        if (cardRect.isEmpty || shapePath.isEmpty) return
        val snap = com.nothinglauncher.core.data.BootPrefs.snapshot
        if (appliedFrostPct != snap.frostLevelPct || appliedLook != snap.lookPreset) {
            rebuildShaders(cardRect.left, cardRect.top, cardRect.right, cardRect.bottom, sheenRect.bottom)
        }

        canvas.drawPath(shapePath, bodyPaint)

        val save = canvas.save()
        canvas.clipPath(shapePath)
        canvas.drawRect(sheenRect, sheenPaint)
        if (pressed) {
            val cx = if (hotspotX >= 0f) hotspotX else cardRect.centerX()
            val cy = if (hotspotY >= 0f) hotspotY else cardRect.centerY()
            val rad = (maxOf(cardRect.width(), cardRect.height()) * 0.62f).coerceAtLeast(1f)
            val shader = hotspotShader?.takeIf { kotlin.math.abs(hotspotShaderRadius - rad) < 1f }
                ?: RadialGradient(
                    0f, 0f, rad,
                    if (darkMode) 0x18FFFFFF else 0x141A1E28,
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
        } else if (squircle) {
            canvas.drawPath(rimPath, rimPaint)
            if (accentStrokeColor != 0) {
                val selW = (rimWidthPx * 2.4f).coerceAtLeast(1.8f)
                selectionPaint.strokeWidth = selW
                selectionPaint.color = (accentStrokeColor and 0x00FFFFFF) or 0xD8000000.toInt()
                selectionPaint.strokeCap = Paint.Cap.ROUND
                selectionPaint.strokeJoin = Paint.Join.ROUND
                canvas.drawPath(rimPath, selectionPaint)
            }
        } else {
            val rimRadius = (effectiveRadius - rimWidthPx * 0.5f).coerceAtLeast(0f)
            canvas.drawRoundRect(rimRect, rimRadius, rimRadius, rimPaint)
            if (accentStrokeColor != 0) {
                val selW = (rimWidthPx * 2.4f).coerceAtLeast(1.8f)
                selectionPaint.strokeWidth = selW
                selectionPaint.color = (accentStrokeColor and 0x00FFFFFF) or 0xD8000000.toInt()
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
            return LiquidGlassDrawable(radiusPx, darkMode, (0.55f * d).coerceAtLeast(1f), Style.CARD, accentStrokeColor)
        }

        fun forDock(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float = 26f * context.resources.displayMetrics.density
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (0.55f * d).coerceAtLeast(1f), Style.DOCK)
        }

        fun forPill(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float = 26f * context.resources.displayMetrics.density,
            accentStrokeColor: Int = 0
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(radiusPx, darkMode, (0.55f * d).coerceAtLeast(1f), Style.PILL, accentStrokeColor)
        }

        fun forSheet(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float = 28f * context.resources.displayMetrics.density,
            blurActive: Boolean = false
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            // When Window.setBackgroundBlurRadius() is live, open up translucent glass;
            // otherwise hold a high-readability satin fallback so text stays razor sharp.
            val sheetAlpha = if (blurActive) {
                if (darkMode) 0xCC else 0xD8
            } else {
                if (darkMode) 0xF6 else 0xFC
            }
            return LiquidGlassDrawable(
                radiusPx,
                darkMode,
                (0.6f * d).coerceAtLeast(1f),
                Style.SHEET,
                frostOverrideAlpha = sheetAlpha
            )
        }

        fun forIconDisc(
            context: Context,
            darkMode: Boolean = isNight(context),
            radiusPx: Float,
            squircle: Boolean = false
        ): LiquidGlassDrawable {
            val d = context.resources.displayMetrics.density
            return LiquidGlassDrawable(
                radiusPx,
                darkMode,
                (0.45f * d).coerceAtLeast(1f),
                Style.ICON,
                squircle = squircle
            )
        }
    }
}
