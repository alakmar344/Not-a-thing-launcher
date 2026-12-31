package com.nothinglauncher.core.design

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable

/**
 * Fix #1 — Honest Nothing OS 5 "Lucent Paper & Obsidian" surface drawable for views sitting
 * directly over live/static wallpapers (Home dock, Search pill, Home widgets, secondary cards).
 *
 * **Zero `RenderEffect`:** On Android, `View.setRenderEffect()` blurs a view's *own* icons/text,
 * not the wallpaper behind it. Instead, this drawable renders crisp translucent satin layering
 * driven by the user's **Frost / Readability slider (`0%–100%`, default `70%`)**, a subtle
 * `0.6dp` optical rim, and a quiet top sheen — guaranteeing legible AA contrast over busy
 * wallpapers at 0 GPU blur cost on every Android 12–16 device.
 */
class LucentSurfaceDrawable(
    private val cornerRadiusPx: Float,
    private val darkMode: Boolean,
    private val density: Float,
    private val frostPct: Int = DesignTokens.DEFAULT_FROST_PCT,
    private val tintColor: Int = Color.TRANSPARENT,
    private val look: Look = Look.LUCENT,
    private val topOnlyCorners: Boolean = false,
) : Drawable() {

    enum class Look { CLASSIC, LUCENT, ADAPTIVE }

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (0.6f * density).coerceAtLeast(1f)
    }

    private val rect = RectF()
    private val rimRect = RectF()
    private val arcRect = RectF()
    private val path = Path()
    private val topRimPath = Path()
    private val radii = FloatArray(8)
    private var effectiveRadius = cornerRadiusPx

    /** Effective surface fill alpha (`0..255`) derived from look preset and Frost slider. */
    val resolvedAlpha: Int
        get() = computeSurfaceAlpha(look, frostPct, darkMode)

    companion object {
        /**
         * Pure formula mapping `(look, frostPct, darkMode)` → surface alpha (`0..255`).
         * `CLASSIC` stays solidly crisp; `LUCENT` smoothly varies across translucent satin to
         * near-solid porcelain/obsidian; `ADAPTIVE` shifts slightly richer for wallpaper tinting.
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
        val w = bounds.width()
        val h = bounds.height()
        if (w <= 0 || h <= 0) {
            path.reset()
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
        topRimPath.reset()
        if (topOnlyCorners) {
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
        } else {
            path.addRoundRect(rect, effectiveRadius, effectiveRadius, Path.Direction.CW)
        }

        val alpha = resolvedAlpha
        val rawBase = if (darkMode) DesignTokens.OBSIDIAN_SURFACE else DesignTokens.PAPER_SURFACE
        val baseColor = if (look == Look.ADAPTIVE && Color.alpha(tintColor) > 0) {
            DesignTokens.blendArgb(rawBase, (tintColor and 0x00FFFFFF) or 0xFF000000.toInt(), if (darkMode) 0.16f else 0.10f)
        } else {
            rawBase
        }
        val topAlpha = (alpha + if (look == Look.LUCENT) 10 else 4).coerceAtMost(255)
        val botAlpha = (alpha - if (look == Look.LUCENT) 8 else 2).coerceAtLeast(0)
        val topColor = (baseColor and 0x00FFFFFF) or (topAlpha shl 24)
        val botColor = (baseColor and 0x00FFFFFF) or (botAlpha shl 24)
        bodyPaint.shader = LinearGradient(l, t, l, b, topColor, botColor, Shader.TileMode.CLAMP)

        val sheenAlpha = when {
            look == Look.CLASSIC -> 0x08
            darkMode -> 0x10
            else -> 0x26
        }
        val sheenBottom = t + (h * 0.34f).coerceAtLeast(1f)
        sheenPaint.shader = LinearGradient(
            l, t, l, sheenBottom,
            Color.argb(sheenAlpha, 255, 255, 255),
            0x00FFFFFF,
            Shader.TileMode.CLAMP
        )

        val rimTop = if (darkMode) 0x26FFFFFF else 0x48FFFFFF
        val rimBot = if (darkMode) 0x0DFFFFFF else 0x1A141517
        rimPaint.shader = LinearGradient(l, t, l, b, rimTop, rimBot, Shader.TileMode.CLAMP)
    }

    override fun draw(canvas: Canvas) {
        if (path.isEmpty) return
        canvas.drawPath(path, bodyPaint)
        if (look != Look.CLASSIC) {
            val save = canvas.save()
            canvas.clipPath(path)
            canvas.drawRect(rect.left, rect.top, rect.right, rect.top + rect.height() * 0.34f, sheenPaint)
            canvas.restoreToCount(save)
        }
        if (topOnlyCorners) {
            canvas.drawPath(topRimPath, rimPaint)
        } else {
            val r = (effectiveRadius - rimPaint.strokeWidth * 0.5f).coerceAtLeast(0f)
            canvas.drawRoundRect(rimRect, r, r, rimPaint)
        }
    }

    override fun getOutline(outline: Outline) {
        if (!rect.isEmpty) {
            outline.setRoundRect(bounds, effectiveRadius)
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
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
