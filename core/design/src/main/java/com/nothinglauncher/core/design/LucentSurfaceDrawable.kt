package com.nothinglauncher.core.design

import android.graphics.Canvas
import android.graphics.Color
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
import kotlin.math.abs

/**
 * Unified Not a Thing v1.5 "Lucent Paper, Obsidian & AMOLED" surface drawable.
 *
 * Single allocation-free engine driving dock, search pill, widgets, folders, smart clusters,
 * popups, and sheets with:
 * - Zero `RenderEffect` on surfaces directly over live/static wallpapers
 * - True `AMOLED_BLACK` (`#000000`) stops when `amoled = true`
 * - Live runtime refresh of `frostPct`, `look`, `tintColor`, and optional `amoled`
 * - Concentric corner radius updates via [updateCornerRadiusPx]
 * - Tactile pressed radial hotspot, optional G2 squircle geometry, and optical hairline rim
 */
class LucentSurfaceDrawable(
    private var cornerRadiusPx: Float,
    private val darkMode: Boolean,
    private val density: Float,
    private val frostPct: Int = -1,
    private val tintColor: Int = Color.TRANSPARENT,
    private val look: Look? = null,
    private val topOnlyCorners: Boolean = false,
    private val style: Style = Style.CARD,
    private val rimWidthPx: Float = defaultRimWidthPx(style, density),
    private val accentStrokeColor: Int = 0,
    private val squircle: Boolean = false,
    private val frostOverrideAlpha: Int = -1,
    private val dynamicRuntime: Boolean = (look == null || frostPct < 0),
    private val amoled: Boolean = false,
    private val tintProvider: (() -> Int)? = null,
    private val amoledProvider: (() -> Boolean)? = null,
    private val squirclePathBuilder: ((Path, Float, Float, Float, Float, RectF) -> Unit)? = null,
) : Drawable() {

    enum class Look { CLASSIC, LUCENT, ADAPTIVE }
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
    private var hotspotShader: RadialGradient? = null
    private var hotspotShaderRadius = -1f
    private val hotspotMatrix = Matrix()

    private val rect = RectF()
    private val rimRect = RectF()
    private val sheenRect = RectF()
    private val arcRect = RectF()
    private val path = Path()
    private val rimPath = Path()
    private val topRimPath = Path()
    private val radii = FloatArray(8)
    private var effectiveRadius = cornerRadiusPx

    private var lastL = Int.MIN_VALUE
    private var lastT = Int.MIN_VALUE
    private var lastW = -1
    private var lastH = -1
    private var appliedFrostPct = resolveFrostPct()
    private var appliedLook = resolveLook()
    private var appliedTint = resolveTint()
    private var appliedAmoled = resolveAmoled()

    private val effectiveTopOnly: Boolean
        get() = topOnlyCorners || style == Style.SHEET

    private fun resolveLook(): Look =
        look ?: if (dynamicRuntime) SurfaceRuntime.lookMode() else Look.LUCENT

    private fun resolveFrostPct(): Int =
        if (frostPct >= 0) frostPct.coerceIn(0, 100) else SurfaceRuntime.frostPct()

    private fun resolveTint(): Int =
        if (dynamicRuntime && tintProvider != null) tintProvider.invoke() else tintColor

    private fun resolveAmoled(): Boolean =
        darkMode && (if (dynamicRuntime && amoledProvider != null) amoledProvider.invoke() else amoled)

    /** Effective surface fill alpha (`0..255`) derived from look preset and Frost slider. */
    val resolvedAlpha: Int
        get() = if (frostOverrideAlpha in 0..255) {
            frostOverrideAlpha
        } else {
            computeSurfaceAlpha(resolveLook(), resolveFrostPct(), darkMode)
        }

    /** Effective opaque base surface RGB after optional `AMOLED` and `Look.ADAPTIVE` wallpaper tinting. */
    fun resolveBaseColor(): Int {
        val raw = when {
            resolveAmoled() -> DesignTokens.AMOLED_BLACK
            darkMode -> DesignTokens.OBSIDIAN_SURFACE
            else -> DesignTokens.PAPER_SURFACE
        }
        return tintBase(raw, resolveLook(), resolveTint(), resolveAmoled())
    }

    /** Updates corner radius dynamically (e.g. when CornerLanguage changes) and rebuilds paths. */
    fun updateCornerRadiusPx(nextRadiusPx: Float) {
        if (abs(nextRadiusPx - cornerRadiusPx) < 0.5f) return
        cornerRadiusPx = nextRadiusPx
        rebuildPaths(bounds)
        invalidateSelf()
    }

    fun matchesConfig(
        radiusPx: Float,
        darkMode: Boolean,
        style: Style,
        accentStrokeColor: Int = 0,
        squircle: Boolean = false,
        tintColor: Int = resolveTint(),
        amoled: Boolean = resolveAmoled(),
    ): Boolean {
        val curFrost = resolveFrostPct()
        val curLook = resolveLook()
        val curAmoled = darkMode && amoled
        return this.darkMode == darkMode &&
            this.appliedAmoled == curAmoled &&
            this.style == style &&
            this.accentStrokeColor == accentStrokeColor &&
            this.squircle == squircle &&
            this.appliedFrostPct == curFrost &&
            this.appliedLook == curLook &&
            this.appliedTint == tintColor &&
            abs(this.cornerRadiusPx - radiusPx) < 0.5f
    }

    companion object {
        private fun defaultRimWidthPx(style: Style, density: Float): Float = when (style) {
            Style.ICON -> (DesignTokens.STROKE_ICON_DP * density).coerceAtLeast(1f)
            Style.SHEET -> (DesignTokens.STROKE_SHEET_DP * density).coerceAtLeast(1f)
            else -> (DesignTokens.STROKE_HAIRLINE_DP * density).coerceAtLeast(1f)
        }

        /**
         * Pure formula mapping `(look, frostPct, darkMode)` → surface alpha (`0..255`).
         */
        fun computeSurfaceAlpha(look: Look, frostPct: Int, darkMode: Boolean): Int {
            val f = frostPct.coerceIn(0, 100) / 100f
            return when (look) {
                Look.CLASSIC -> if (darkMode) (225 + (30 * f)).toInt() else (235 + (20 * f)).toInt()
                Look.LUCENT -> if (darkMode) (108 + (136 * f)).toInt() else (120 + (126 * f)).toInt()
                Look.ADAPTIVE -> if (darkMode) (132 + (116 * f)).toInt() else (142 + (108 * f)).toInt()
            }.coerceIn(0, 255)
        }

        /** Computes opaque worst-case tint backing used to verify WCAG AA text contrast. */
        fun effectiveTextColor(darkMode: Boolean, frostPct: Int, preferred: Int, backdropEstimate: Int): Int {
            val base = if (darkMode) DesignTokens.OBSIDIAN_SURFACE else DesignTokens.PAPER_SURFACE
            val alpha = computeSurfaceAlpha(Look.LUCENT, frostPct, darkMode)
            val surface = (base and 0x00FFFFFF) or (alpha shl 24)
            val composited = DesignTokens.compositeOver(surface, backdropEstimate)
            return DesignTokens.ensureReadableText(preferred, composited)
        }
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        rebuildPaths(bounds)
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) return
        val curFrost = resolveFrostPct()
        val curLook = resolveLook()
        val curTint = resolveTint()
        val curAmoled = resolveAmoled()
        if (bounds.left != lastL || bounds.top != lastT || w != lastW || h != lastH ||
            appliedFrostPct != curFrost || appliedLook != curLook ||
            appliedTint != curTint || appliedAmoled != curAmoled
        ) {
            lastL = bounds.left
            lastT = bounds.top
            lastW = w
            lastH = h
            rebuildShaders(rect.left, rect.top, rect.right, rect.bottom, sheenRect.bottom, curLook, curFrost, curTint, curAmoled)
        }
    }

    private fun rebuildPaths(bounds: Rect) {
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) {
            lastL = bounds.left
            lastT = bounds.top
            lastW = w
            lastH = h
            path.reset()
            rimPath.reset()
            topRimPath.reset()
            return
        }
        val l = bounds.left.toFloat()
        val t = bounds.top.toFloat()
        val r = bounds.right.toFloat()
        val b = bounds.bottom.toFloat()
        val half = rimPaint.strokeWidth * 0.5f

        rect.set(l, t, r, b)
        rimRect.set(l + half, t + half, r - half, b - half)
        effectiveRadius = minOf(cornerRadiusPx, w * 0.5f, h * 0.5f)

        path.reset()
        rimPath.reset()
        topRimPath.reset()
        if (effectiveTopOnly) {
            radii[0] = effectiveRadius; radii[1] = effectiveRadius
            radii[2] = effectiveRadius; radii[3] = effectiveRadius
            radii[4] = 0f; radii[5] = 0f
            radii[6] = 0f; radii[7] = 0f
            path.addRoundRect(rect, radii, Path.Direction.CW)

            val rIn = (effectiveRadius - half).coerceAtLeast(1f)
            topRimPath.moveTo(rimRect.left, rimRect.bottom)
            topRimPath.lineTo(rimRect.left, rimRect.top + rIn)
            arcRect.set(rimRect.left, rimRect.top, rimRect.left + rIn * 2f, rimRect.top + rIn * 2f)
            topRimPath.arcTo(arcRect, 180f, 90f, false)
            topRimPath.lineTo(rimRect.right - rIn, rimRect.top)
            arcRect.set(rimRect.right - rIn * 2f, rimRect.top, rimRect.right, rimRect.top + rIn * 2f)
            topRimPath.arcTo(arcRect, 270f, 90f, false)
            topRimPath.lineTo(rimRect.right, rimRect.bottom)
        } else if (squircle && squirclePathBuilder != null) {
            squirclePathBuilder.invoke(path, l, t, r, b, arcRect)
            squirclePathBuilder.invoke(rimPath, rimRect.left, rimRect.top, rimRect.right, rimRect.bottom, arcRect)
        } else {
            path.addRoundRect(rect, effectiveRadius, effectiveRadius, Path.Direction.CW)
        }

        val sheenFraction = if (style == Style.CARD && look != null) 0.34f else 0.30f
        val maxSheen = maxOf(effectiveRadius * 1.1f, h * sheenFraction).coerceAtMost(h.toFloat())
        val sheenH = (h * sheenFraction).coerceIn(minOf(8f, maxSheen), maxSheen)
        sheenRect.set(l, t, r, (t + sheenH).coerceAtMost(b))
    }

    private fun withAlpha(rgb: Int, a: Int): Int = (rgb and 0x00FFFFFF) or (a.coerceIn(0, 255) shl 24)

    private fun tintBase(rawBase: Int, curLook: Look, curTint: Int, curAmoled: Boolean): Int =
        if (curLook == Look.ADAPTIVE && Color.alpha(curTint) > 0) {
            val weight = if (curAmoled) 0.08f else if (darkMode) 0.16f else 0.10f
            DesignTokens.blendArgb(rawBase, (curTint and 0x00FFFFFF) or 0xFF000000.toInt(), weight)
        } else {
            rawBase
        }

    private fun rebuildShaders(
        l: Float,
        t: Float,
        r: Float,
        b: Float,
        sheenBottom: Float,
        curLook: Look,
        curFrost: Int,
        curTint: Int,
        curAmoled: Boolean,
    ) {
        appliedFrostPct = curFrost
        appliedLook = curLook
        appliedTint = curTint
        appliedAmoled = curAmoled

        val alpha = if (frostOverrideAlpha in 0..255) {
            frostOverrideAlpha
        } else {
            computeSurfaceAlpha(curLook, curFrost, darkMode)
        }
        val baseDark = tintBase(
            if (curAmoled) DesignTokens.AMOLED_RAISED else DesignTokens.OBSIDIAN_SURFACE,
            curLook, curTint, curAmoled
        )
        val baseLight = tintBase(DesignTokens.PAPER_SURFACE, curLook, curTint, curAmoled)
        val baseColor = if (darkMode) baseDark else baseLight

        val bodyColors = when (style) {
            Style.SHEET -> {
                val top = tintBase(
                    when {
                        curAmoled -> DesignTokens.AMOLED_RAISED
                        darkMode -> DesignTokens.OBSIDIAN_TOP
                        else -> Color.WHITE
                    }, curLook, curTint, curAmoled
                )
                val bot = tintBase(
                    when {
                        curAmoled -> DesignTokens.AMOLED_BLACK
                        darkMode -> DesignTokens.OBSIDIAN_BOT
                        else -> DesignTokens.PAPER_SURFACE
                    }, curLook, curTint, curAmoled
                )
                intArrayOf(
                    withAlpha(top, alpha),
                    withAlpha(baseColor, alpha),
                    withAlpha(bot, (alpha + 5).coerceAtMost(255))
                )
            }
            Style.DOCK -> {
                val top = tintBase(
                    when {
                        curAmoled -> DesignTokens.AMOLED_RAISED
                        darkMode -> DesignTokens.OBSIDIAN_TOP
                        else -> Color.WHITE
                    }, curLook, curTint, curAmoled
                )
                val bot = tintBase(
                    when {
                        curAmoled -> DesignTokens.AMOLED_BLACK
                        darkMode -> DesignTokens.OBSIDIAN_BOT
                        else -> DesignTokens.PAPER_DOCK_BOT
                    }, curLook, curTint, curAmoled
                )
                intArrayOf(
                    withAlpha(top, (alpha + 10).coerceAtMost(255)),
                    withAlpha(baseColor, alpha),
                    withAlpha(bot, (alpha - 6).coerceAtLeast(if (darkMode) 96 else 108))
                )
            }
            Style.PILL -> {
                val top = tintBase(
                    when {
                        curAmoled -> DesignTokens.AMOLED_RAISED
                        darkMode -> DesignTokens.OBSIDIAN_RAISED
                        else -> Color.WHITE
                    }, curLook, curTint, curAmoled
                )
                val bot = tintBase(
                    when {
                        curAmoled -> DesignTokens.AMOLED_SHEET
                        darkMode -> DesignTokens.OBSIDIAN_SHEET
                        else -> DesignTokens.PAPER_SURFACE
                    }, curLook, curTint, curAmoled
                )
                intArrayOf(
                    withAlpha(top, (alpha + 14).coerceAtMost(255)),
                    withAlpha(baseColor, (alpha + 6).coerceAtMost(255)),
                    withAlpha(bot, alpha)
                )
            }
            Style.ICON -> {
                val iconAlpha = (alpha + 36).coerceIn(170, 250)
                val top = tintBase(
                    when {
                        curAmoled -> DesignTokens.AMOLED_RAISED
                        darkMode -> DesignTokens.OBSIDIAN_RAISED
                        else -> Color.WHITE
                    }, curLook, curTint, curAmoled
                )
                val bot = tintBase(
                    when {
                        curAmoled -> DesignTokens.AMOLED_BLACK
                        darkMode -> DesignTokens.OBSIDIAN_SHEET
                        else -> DesignTokens.PAPER_RAISED
                    }, curLook, curTint, curAmoled
                )
                intArrayOf(
                    withAlpha(top, (iconAlpha + 6).coerceAtMost(255)),
                    withAlpha(baseColor, iconAlpha),
                    withAlpha(bot, (iconAlpha - 6).coerceAtLeast(165))
                )
            }
            Style.TILE_FLAT,
            Style.CARD -> {
                val topA = (alpha + if (curLook == Look.LUCENT) 12 else 6).coerceAtMost(255)
                val midA = (alpha + 6).coerceAtMost(255)
                val botA = (alpha - if (curLook == Look.LUCENT) 6 else 2).coerceAtLeast(0)
                val top = tintBase(
                    when {
                        curAmoled -> DesignTokens.AMOLED_RAISED
                        darkMode -> DesignTokens.OBSIDIAN_TOP
                        else -> Color.WHITE
                    }, curLook, curTint, curAmoled
                )
                val bot = tintBase(
                    when {
                        curAmoled -> DesignTokens.AMOLED_BLACK
                        darkMode -> DesignTokens.OBSIDIAN_BOT
                        else -> DesignTokens.PAPER_SURFACE
                    }, curLook, curTint, curAmoled
                )
                intArrayOf(
                    withAlpha(top, topA),
                    withAlpha(baseColor, midA),
                    withAlpha(bot, botA)
                )
            }
        }
        bodyPaint.shader = LinearGradient(
            l, t, l, b,
            bodyColors, floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        val sheenAlpha = when {
            style == Style.TILE_FLAT -> 0x00
            curLook == Look.CLASSIC -> 0x08
            curAmoled -> 0x0C
            darkMode -> 0x10
            else -> 0x26
        }
        sheenPaint.shader = LinearGradient(
            l, t, l, sheenBottom.coerceAtLeast(t + 1f),
            Color.argb(sheenAlpha, 255, 255, 255),
            0x00FFFFFF,
            Shader.TileMode.CLAMP
        )

        val rimColors = when {
            curAmoled -> intArrayOf(0x3CFFFFFF, 0x1AFFFFFF, 0x12FFFFFF)
            darkMode -> intArrayOf(0x34FFFFFF, 0x16FFFFFF, 0x0CFFFFFF)
            else -> intArrayOf(0x66FFFFFF, 0x1C141517, 0x1E141517)
        }
        rimPaint.shader = LinearGradient(l, t, l, b, rimColors, floatArrayOf(0f, 0.42f, 1f), Shader.TileMode.CLAMP)
    }

    private val grainPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val contourPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    override fun draw(canvas: Canvas) {
        if (path.isEmpty) return
        if (dynamicRuntime) {
            val curFrost = resolveFrostPct()
            val curLook = resolveLook()
            val curTint = resolveTint()
            val curAmoled = resolveAmoled()
            if (appliedFrostPct != curFrost || appliedLook != curLook ||
                appliedTint != curTint || appliedAmoled != curAmoled
            ) {
                rebuildShaders(rect.left, rect.top, rect.right, rect.bottom, sheenRect.bottom, curLook, curFrost, curTint, curAmoled)
            }
        }
        canvas.drawPath(path, bodyPaint)
        if (appliedLook != Look.CLASSIC && style != Style.TILE_FLAT) {
            val contour = if (!appliedAmoled) {
                val strength = if (style == Style.ICON) 0.55f else 0.85f
                val tint = if (darkMode) Color.WHITE else Color.rgb(255, 252, 245)
                LucentGlassShader.contourShader(
                    width = rect.width(),
                    height = rect.height(),
                    radius = effectiveRadius,
                    strength = strength,
                    tintColor = tint,
                    originX = rect.left,
                    originY = rect.top,
                )
            } else {
                null
            }
            if (effectiveTopOnly) {
                canvas.drawPath(path, sheenPaint)
                if (contour != null) {
                    contourPaint.shader = contour
                    canvas.drawPath(path, contourPaint)
                }
                if (darkMode) {
                    val grain = LucentGlassShader.grainShader()
                    if (grain != null) {
                        grainPaint.shader = grain
                        grainPaint.alpha = if (appliedAmoled) 18 else 26
                        canvas.drawPath(path, grainPaint)
                    }
                }
                if (pressed) {
                    val save = canvas.save()
                    canvas.clipPath(path)
                    drawHotspot(canvas, 0x1AFFFFFF, 0x14141517)
                    canvas.restoreToCount(save)
                }
            } else if (!squircle) {
                // Avoid expensive stencil clipPath pass on rounded-rect capsules/cards.
                canvas.drawRoundRect(rect, effectiveRadius, effectiveRadius, sheenPaint)
                if (contour != null) {
                    contourPaint.shader = contour
                    canvas.drawRoundRect(rect, effectiveRadius, effectiveRadius, contourPaint)
                }
                if (darkMode) {
                    val grain = LucentGlassShader.grainShader()
                    if (grain != null) {
                        grainPaint.shader = grain
                        grainPaint.alpha = if (appliedAmoled) 18 else 26
                        canvas.drawRoundRect(rect, effectiveRadius, effectiveRadius, grainPaint)
                    }
                }
                if (pressed) drawHotspot(canvas, 0x1AFFFFFF, 0x14141517)
            } else {
                val save = canvas.save()
                canvas.clipPath(path)
                canvas.drawRect(sheenRect, sheenPaint)
                if (contour != null) {
                    contourPaint.shader = contour
                    canvas.drawRect(rect, contourPaint)
                }
                if (pressed) drawHotspot(canvas, 0x1AFFFFFF, 0x14141517)
                canvas.restoreToCount(save)
            }
        } else if (pressed) {
            if (!squircle) {
                drawHotspot(canvas, 0x18FFFFFF, 0x12141517)
            } else {
                val save = canvas.save()
                canvas.clipPath(path)
                drawHotspot(canvas, 0x18FFFFFF, 0x12141517)
                canvas.restoreToCount(save)
            }
        }

        if (effectiveTopOnly) {
            canvas.drawPath(topRimPath, rimPaint)
        } else if (squircle && !rimPath.isEmpty) {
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
            val r = (effectiveRadius - rimPaint.strokeWidth * 0.5f).coerceAtLeast(0f)
            canvas.drawRoundRect(rimRect, r, r, rimPaint)
            if (accentStrokeColor != 0) {
                val selW = (rimWidthPx * 2.4f).coerceAtLeast(1.8f)
                selectionPaint.strokeWidth = selW
                selectionPaint.color = (accentStrokeColor and 0x00FFFFFF) or 0xD8000000.toInt()
                val halfSel = selW * 0.5f
                arcRect.set(
                    rect.left + halfSel,
                    rect.top + halfSel,
                    rect.right - halfSel,
                    rect.bottom - halfSel
                )
                val selR = (effectiveRadius - halfSel).coerceAtLeast(0f)
                canvas.drawRoundRect(arcRect, selR, selR, selectionPaint)
            }
        }
    }

    private fun drawHotspot(canvas: Canvas, darkAlphaColor: Int, lightAlphaColor: Int) {
        val cx = if (hotspotX >= 0f) hotspotX else rect.centerX()
        val cy = if (hotspotY >= 0f) hotspotY else rect.centerY()
        val rad = (maxOf(rect.width(), rect.height()) * 0.62f).coerceAtLeast(1f)
        val shader = hotspotShader?.takeIf { abs(hotspotShaderRadius - rad) < 1f }
            ?: RadialGradient(
                0f, 0f, rad,
                if (darkMode) darkAlphaColor else lightAlphaColor,
                0x00FFFFFF,
                Shader.TileMode.CLAMP
            ).also {
                hotspotShader = it
                hotspotShaderRadius = rad
            }
        hotspotMatrix.setTranslate(cx, cy)
        shader.setLocalMatrix(hotspotMatrix)
        hotspotPaint.shader = shader
        canvas.drawRect(rect, hotspotPaint)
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
        if (effectiveTopOnly) {
            super.getOutline(outline)
            return
        }
        if (!rect.isEmpty) {
            outline.setRoundRect(bounds, effectiveRadius)
        }
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        sheenPaint.alpha = alpha
        contourPaint.alpha = alpha
        hotspotPaint.alpha = alpha
        rimPaint.alpha = alpha
        selectionPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        sheenPaint.colorFilter = colorFilter
        contourPaint.colorFilter = colorFilter
        hotspotPaint.colorFilter = colorFilter
        rimPaint.colorFilter = colorFilter
        selectionPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
