package com.nothinglauncher.core.design

import android.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Lucent Paper & Obsidian V0 design constants and pure WCAG AA contrast helpers.
 */
object DesignTokens {

    /** Default Frost/Readability slider position (`70%` satin opacity floor over wallpaper). */
    const val DEFAULT_FROST_PCT = 70

    /** Minimum text contrast ratio (WCAG 2.1 AA normal text). */
    const val MIN_CONTRAST_AA = 4.5

    /** Minimum large-text / UI control contrast ratio. */
    const val MIN_CONTRAST_AA_LARGE = 3.0

    /** Neutral paper and obsidian reference surfaces. */
    const val PAPER_SURFACE = 0xFFF4F3EF.toInt()
    const val PAPER_INK = 0xFF141517.toInt()
    const val OBSIDIAN_SURFACE = 0xFF111214.toInt()
    const val OBSIDIAN_INK = 0xFFF2F2F0.toInt()
    const val AMOLED_BLACK = 0xFF000000.toInt()

    /** Signal red default brand accent (Nothing heritage). */
    const val SIGNAL_RED_LIGHT = 0xFFC41926.toInt()
    const val SIGNAL_RED_DARK = 0xFFFF525C.toInt()

    /** Relative luminance per WCAG 2.1. */
    fun relativeLuminance(color: Int): Double {
        fun channel(c: Int): Double {
            val s = c / 255.0
            return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(Color.red(color)) +
            0.7152 * channel(Color.green(color)) +
            0.0722 * channel(Color.blue(color))
    }

    /** Contrast ratio between [foreground] and opaque [background] (range `1.0..21.0`). */
    fun contrastRatio(foreground: Int, background: Int): Double {
        val fg = compositeOver(foreground, background)
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(background)
        val hi = max(l1, l2)
        val lo = min(l1, l2)
        return (hi + 0.05) / (lo + 0.05)
    }

    /** Alpha-composites [fg] over opaque [bg]. */
    fun compositeOver(fg: Int, bg: Int): Int {
        val a = Color.alpha(fg) / 255.0
        val inv = 1.0 - a
        val r = (Color.red(fg) * a + Color.red(bg) * inv).toInt().coerceIn(0, 255)
        val g = (Color.green(fg) * a + Color.green(bg) * inv).toInt().coerceIn(0, 255)
        val b = (Color.blue(fg) * a + Color.blue(bg) * inv).toInt().coerceIn(0, 255)
        return Color.rgb(r, g, b)
    }

    /** Blends [from] toward [to] by [t] in `0f..1f`. */
    fun blendArgb(from: Int, to: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val inv = 1f - f
        val a = (Color.alpha(from) * inv + Color.alpha(to) * f).toInt().coerceIn(0, 255)
        val r = (Color.red(from) * inv + Color.red(to) * f).toInt().coerceIn(0, 255)
        val g = (Color.green(from) * inv + Color.green(to) * f).toInt().coerceIn(0, 255)
        val b = (Color.blue(from) * inv + Color.blue(to) * f).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    /**
     * Nudges [preferred] toward pure white or pure black until contrast against [background]
     * meets [minRatio] (WCAG AA `4.5:1` by default).
     */
    fun ensureReadableText(preferred: Int, background: Int, minRatio: Double = MIN_CONTRAST_AA): Int {
        if (contrastRatio(preferred, background) >= minRatio) return preferred
        val target = if (relativeLuminance(background) < 0.45) Color.WHITE else Color.BLACK
        for (step in 1..20) {
            val candidate = blendArgb(preferred, target, step / 20f)
            if (contrastRatio(candidate, background) >= minRatio) return candidate
        }
        return target
    }
}
