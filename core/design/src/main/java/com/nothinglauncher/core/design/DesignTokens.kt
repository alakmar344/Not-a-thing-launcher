package com.nothinglauncher.core.design

import android.graphics.Color
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Single canonical Not a Thing v1.5 design tokens and WCAG 2.1 AA contrast math.
 *
 * Every surface, sheet, card, widget, pill, button, popup, folder, dock, and poster derives its
 * colors, corner radii, strokes, blur radii, dim amounts, and spacing rhythm from these constants
 * (via [ThemeSnapshot]) so changing a single environment setting coheres the entire launcher live.
 */
object DesignTokens {

    /** Default Frost/Readability slider position (`70%` satin opacity floor over wallpaper). */
    const val DEFAULT_FROST_PCT = 70

    /** Minimum text contrast ratio (WCAG 2.1 AA normal text). */
    const val MIN_CONTRAST_AA = 4.5

    /** Minimum large-text / UI control contrast ratio. */
    const val MIN_CONTRAST_AA_LARGE = 3.0

    // --- Canonical Surface & Ink Palette (single source of truth) ---
    const val PAPER_SURFACE = 0xFFF4F3EF.toInt()
    const val PAPER_RAISED = 0xFFECEAE4.toInt()
    const val PAPER_SHEET = 0xFFFBFBF8.toInt()
    const val PAPER_DOCK_BOT = 0xFFECEAE3.toInt()
    const val PAPER_INK = 0xFF141517.toInt()
    const val PAPER_INK_SECONDARY = 0xFF525866.toInt()
    const val PAPER_INK_TERTIARY = 0xFF5D6371.toInt()
    const val PAPER_DOT_OFF = 0xFFD4D2CB.toInt()
    const val PAPER_HAIRLINE = 0x1A141517
    const val PAPER_HAIRLINE_STRONG = 0x33141517

    const val OBSIDIAN_SURFACE = 0xFF111214.toInt()
    const val OBSIDIAN_RAISED = 0xFF1A1D23.toInt()
    const val OBSIDIAN_SHEET = 0xFF13151A.toInt()
    const val OBSIDIAN_TOP = 0xFF171A21.toInt()
    const val OBSIDIAN_BOT = 0xFF0E1014.toInt()
    const val OBSIDIAN_INK = 0xFFF2F2F0.toInt()
    const val OBSIDIAN_INK_SECONDARY = 0xFFA5ABB8.toInt()
    const val OBSIDIAN_INK_TERTIARY = 0xFF8B93A3.toInt()
    const val OBSIDIAN_DOT_OFF = 0xFF2D313B.toInt()
    const val OBSIDIAN_HAIRLINE = 0x1FFFFFFF
    const val OBSIDIAN_HAIRLINE_STRONG = 0x38FFFFFF

    const val AMOLED_BLACK = 0xFF000000.toInt()
    const val AMOLED_RAISED = 0xFF0D0E11.toInt()
    const val AMOLED_SHEET = 0xFF07080A.toInt()
    const val AMOLED_DOT_OFF = 0xFF242730.toInt()
    const val AMOLED_HAIRLINE = 0x24FFFFFF

    // --- Brand & Semantic Accents (WCAG AA on Paper, Obsidian & AMOLED) ---
    const val SIGNAL_RED_LIGHT = 0xFFC41926.toInt()
    const val SIGNAL_RED_DARK = 0xFFFF525C.toInt()

    const val DESTRUCTIVE_LIGHT = SIGNAL_RED_LIGHT
    const val DESTRUCTIVE_DARK = SIGNAL_RED_DARK

    const val AMBER_LIGHT = 0xFF945E21.toInt()
    const val AMBER_DARK = 0xFFD99B5A.toInt()

    const val PHOSPHOR_LIGHT = 0xFF336F50.toInt()
    const val PHOSPHOR_DARK = 0xFF66B38B.toInt()

    const val COBALT_LIGHT = 0xFF445A82.toInt()
    const val COBALT_DARK = 0xFF89A4D4.toInt()

    const val MONO_LIGHT = 0xFF535967.toInt()
    const val MONO_DARK = 0xFFA3A9B6.toInt()

    // --- Canonical Concentric Corner Radii (dp, scaled by CornerLanguage) ---
    const val CORNER_SHEET_DP = 28f
    const val CORNER_TILE_DP = 26f
    const val CORNER_CARD_DP = 24f
    const val CORNER_DOCK_DP = 20f
    const val CORNER_PILL_DP = 19f
    const val CORNER_CONTROL_DP = 14f
    const val CORNER_CHIP_DP = 12f
    const val CORNER_ICON_INNER_DP = 10f

    // --- Canonical Stroke Widths (dp) ---
    const val STROKE_ICON_DP = 0.45f
    const val STROKE_HAIRLINE_DP = 0.55f
    const val STROKE_SHEET_DP = 0.60f
    const val STROKE_CONTROL_DP = 0.75f
    const val STROKE_FOCUS_DP = 1.6f
    const val STROKE_ACTIVE_RING_DP = 2.0f

    // --- Canonical Spacing & Touch Targets (dp, scaled by DensityMode) ---
    const val PAGE_MARGIN_DP = 18f
    const val CARD_PADDING_DP = 16f
    const val COMPACT_PADDING_DP = 14f
    const val SECTION_GAP_DP = 16f
    const val TILE_GAP_DP = 12f
    const val ROW_MIN_HEIGHT_DP = 52f
    const val MIN_TOUCH_TARGET_DP = 48f

    // --- Canonical Blur Radii & Backdrop Dim ---
    const val BLUR_SHEET_DP = 28f
    const val BLUR_DIALOG_DP = 22f
    const val BLUR_WORKSPACE_DP = 22f
    const val BLUR_HOTSEAT_DP = 18f
    const val DIM_LIGHT = 0.44f
    const val DIM_DARK = 0.56f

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
        val opaqueBg = (background and 0x00FFFFFF) or 0xFF000000.toInt()
        if (contrastRatio(preferred, opaqueBg) >= minRatio) return preferred
        val darkRatio = contrastRatio(Color.BLACK, opaqueBg)
        val lightRatio = contrastRatio(Color.WHITE, opaqueBg)
        val target = if (lightRatio >= darkRatio) Color.WHITE else Color.BLACK
        for (step in 1..24) {
            val candidate = blendArgb(preferred, target, step / 24f)
            if (contrastRatio(candidate, opaqueBg) >= minRatio) return candidate
        }
        return target
    }
}
