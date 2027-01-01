package com.nothinglauncher.core.design

import android.graphics.Bitmap
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Custom **Hue (`0°–360°`) + Intensity (`0%–100%`)** color engine calibrated with `ColorUtils` HSL
 * + WCAG 2.1 AA contrast solving against Paper (`#F4F3EF`), raised Paper (`#ECEAE4`),
 * Obsidian (`#111214`), raised Obsidian (`#1A1D23`), and AMOLED (`#000000`).
 */
object HctColorEngine {

    data class DerivedScheme(
        val hueDeg: Float,
        val intensityPct: Int,
        val accentLight: Int,
        val accentDark: Int,
        val containerLight: Int,
        val containerDark: Int,
        val iconTintLight: Int,
        val iconTintDark: Int,
    )

    /** Normalizes hue into `[0f, 360f)`, safely mapping non-finite input to `3f` (Signal Red). */
    fun normalizeHue(hueDeg: Float): Float {
        if (!hueDeg.isFinite()) return 3f
        var h = hueDeg % 360f
        if (h < 0f) h += 360f
        return h
    }

    /** Derives a contrast-safe accent/container/icon-tint scheme from [hueDeg] & [intensityPct]. */
    fun derive(hueDeg: Float, intensityPct: Int = 65): DerivedScheme {
        val h = normalizeHue(hueDeg)
        val intensity = intensityPct.coerceIn(0, 100)
        val sat = (intensity / 100f) * 0.72f

        val rawLight = ColorUtils.HSLToColor(floatArrayOf(h, sat.coerceAtLeast(0.06f), 0.35f))
        val rawDark = ColorUtils.HSLToColor(floatArrayOf(h, (sat * 0.92f).coerceAtLeast(0.06f), 0.74f))

        // Calibrate against raised surfaces too so chips/cards/widgets always clear 4.5:1.
        val lightOnPaper = DesignTokens.ensureReadableText(rawLight, DesignTokens.PAPER_SURFACE, DesignTokens.MIN_CONTRAST_AA)
        val accentLight = DesignTokens.ensureReadableText(lightOnPaper, DesignTokens.PAPER_RAISED, DesignTokens.MIN_CONTRAST_AA)

        val darkOnObsidian = DesignTokens.ensureReadableText(rawDark, DesignTokens.OBSIDIAN_SURFACE, DesignTokens.MIN_CONTRAST_AA)
        val accentDark = DesignTokens.ensureReadableText(darkOnObsidian, DesignTokens.OBSIDIAN_RAISED, DesignTokens.MIN_CONTRAST_AA)

        val containerLight = ColorUtils.HSLToColor(floatArrayOf(h, (sat * 0.48f), 0.91f))
        val containerDark = ColorUtils.HSLToColor(floatArrayOf(h, (sat * 0.42f), 0.21f))

        val iconTintLight = ColorUtils.HSLToColor(floatArrayOf(h, (sat * 0.55f).coerceAtLeast(0.04f), 0.28f))
        val iconTintDark = ColorUtils.HSLToColor(floatArrayOf(h, (sat * 0.50f).coerceAtLeast(0.04f), 0.84f))

        return DerivedScheme(
            hueDeg = h,
            intensityPct = intensity,
            accentLight = accentLight,
            accentDark = accentDark,
            containerLight = containerLight,
            containerDark = containerDark,
            iconTintLight = iconTintLight,
            iconTintDark = iconTintDark,
        )
    }

    /** Extracts a wallpaper-derived dominant hue using `androidx.palette:palette-ktx`. */
    fun extractHueFromBitmap(bitmap: Bitmap): Float {
        val palette = Palette.from(bitmap).maximumColorCount(12).generate()
        val swatch = palette.vibrantSwatch
            ?: palette.mutedSwatch
            ?: palette.dominantSwatch
            ?: return 218f
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(swatch.rgb, hsl)
        return normalizeHue(hsl[0])
    }

    /** Extracts hue (`0°–360°`) directly from an ARGB color integer. */
    fun hueOf(argb: Int): Float {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(argb, hsl)
        return normalizeHue(hsl[0])
    }

    /** Returns a friendly tonal wheel descriptor (useful for TalkBack & Pixel Lab subtitles). */
    fun describeHue(hueDeg: Float): String {
        val h = normalizeHue(hueDeg).roundToInt()
        val name = when (h) {
            in 0..19, in 345..360 -> "Signal Red"
            in 20..44 -> "Terracotta"
            in 45..74 -> "Amber"
            in 75..154 -> "Phosphor"
            in 155..199 -> "Teal"
            in 200..244 -> "Cobalt"
            in 245..294 -> "Indigo"
            else -> "Plum"
        }
        return "$name ($h°)"
    }

    /** Circular hue interpolation guaranteed free of NaN. */
    fun circularHueBlend(aDeg: Float, bDeg: Float, t: Float): Float {
        val aRad = Math.toRadians(normalizeHue(aDeg).toDouble())
        val bRad = Math.toRadians(normalizeHue(bDeg).toDouble())
        val f = t.coerceIn(0f, 1f).toDouble()
        val x = cos(aRad) * (1.0 - f) + cos(bRad) * f
        val y = sin(aRad) * (1.0 - f) + sin(bRad) * f
        return normalizeHue(Math.toDegrees(kotlin.math.atan2(y, x)).toFloat())
    }
}
