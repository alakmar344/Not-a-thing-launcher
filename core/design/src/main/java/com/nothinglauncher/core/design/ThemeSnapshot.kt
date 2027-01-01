package com.nothinglauncher.core.design

import android.graphics.Color
import kotlin.math.max

/**
 * Immutable semantic environment snapshot (`NothingEnv`) resolved from live state.
 *
 * Mirrors the cohesion of iOS semantic materials and SwiftUI `@Environment`: every activity,
 * sheet, widget, folder, drawer, popup, poster, and search surface reads the same resolved
 * palette, concentric radii, density rhythm, frost level, and WCAG AA foregrounds.
 */
data class ThemeSnapshot(
    val isDark: Boolean,
    val isAmoled: Boolean,
    val look: LucentSurfaceDrawable.Look,
    val frostPct: Int,
    val adaptiveTint: Int,
    val cornerScale: Float,
    val densityScale: Float,
    val density: Float,
    val surface: Int,
    val surfaceRaised: Int,
    val surfaceSheet: Int,
    val surfaceDock: Int,
    val surfaceChip: Int,
    val ink: Int,
    val inkSecondary: Int,
    val inkTertiary: Int,
    val dotOn: Int,
    val dotOff: Int,
    val hairline: Int,
    val hairlineStrong: Int,
    val accent: Int,
    val onAccent: Int,
    val accentContainer: Int,
    val onAccentContainer: Int,
    val destructive: Int,
    val onDestructive: Int,
    val activePillBg: Int,
    val activePillText: Int,
    val activePillAccent: Int,
    val backdropDim: Float,
    val sheetBlurDp: Float,
    val dialogBlurDp: Float,
) {
    /** Concentric corner radii scaled by global CornerLanguage (`Crisp`/`Balanced`/`Soft`). */
    val sheetRadiusPx: Float get() = scaleCorner(DesignTokens.CORNER_SHEET_DP)
    val tileRadiusPx: Float get() = scaleCorner(DesignTokens.CORNER_TILE_DP)
    val cardRadiusPx: Float get() = scaleCorner(DesignTokens.CORNER_CARD_DP)
    val dockRadiusPx: Float get() = scaleCorner(DesignTokens.CORNER_DOCK_DP)
    val pillRadiusPx: Float get() = scaleCorner(DesignTokens.CORNER_PILL_DP)
    val controlRadiusPx: Float get() = scaleCorner(DesignTokens.CORNER_CONTROL_DP)
    val chipRadiusPx: Float get() = scaleCorner(DesignTokens.CORNER_CHIP_DP)

    /** Density-scaled spacing tokens (`Compact`/`Standard`/`Airy`). */
    val pageMarginPx: Int get() = (DesignTokens.PAGE_MARGIN_DP * densityScale * density).toInt().coerceAtLeast(12)
    val cardPaddingPx: Int get() = (DesignTokens.CARD_PADDING_DP * densityScale * density).toInt().coerceAtLeast(10)
    val compactPaddingPx: Int get() = (DesignTokens.COMPACT_PADDING_DP * densityScale * density).toInt().coerceAtLeast(8)
    val sectionGapPx: Int get() = (DesignTokens.SECTION_GAP_DP * densityScale * density).toInt().coerceAtLeast(8)
    val tileGapPx: Int get() = (DesignTokens.TILE_GAP_DP * densityScale * density).toInt().coerceAtLeast(6)
    val rowMinHeightPx: Int get() = max(
        (DesignTokens.MIN_TOUCH_TARGET_DP * density).toInt(),
        (DesignTokens.ROW_MIN_HEIGHT_DP * densityScale * density).toInt()
    )

    /** iOS-style concentric inner corner calculation: `max(minInner, outer - padding)`. */
    fun innerRadiusPx(outerRadiusPx: Float, paddingPx: Float): Float =
        (outerRadiusPx - paddingPx).coerceAtLeast(4f * density)

    fun scaleCorner(baseDp: Float): Float =
        (baseDp * cornerScale.coerceIn(0.35f, 1.5f) * density).coerceAtLeast(4f * density)

    companion object {
        fun resolve(
            isDark: Boolean,
            isAmoled: Boolean = false,
            look: LucentSurfaceDrawable.Look = LucentSurfaceDrawable.Look.LUCENT,
            frostPct: Int = DesignTokens.DEFAULT_FROST_PCT,
            adaptiveTint: Int = Color.TRANSPARENT,
            rawAccent: Int = if (isDark) DesignTokens.SIGNAL_RED_DARK else DesignTokens.SIGNAL_RED_LIGHT,
            focusMuted: Boolean = false,
            cornerScale: Float = 1.0f,
            densityScale: Float = 1.0f,
            density: Float = 1.0f,
        ): ThemeSnapshot {
            val useAmoled = isDark && isAmoled
            val rawBase = when {
                useAmoled -> DesignTokens.AMOLED_BLACK
                isDark -> DesignTokens.OBSIDIAN_SURFACE
                else -> DesignTokens.PAPER_SURFACE
            }
            val rawRaised = when {
                useAmoled -> DesignTokens.AMOLED_RAISED
                isDark -> DesignTokens.OBSIDIAN_RAISED
                else -> DesignTokens.PAPER_RAISED
            }
            val rawSheet = when {
                useAmoled -> DesignTokens.AMOLED_SHEET
                isDark -> DesignTokens.OBSIDIAN_SHEET
                else -> DesignTokens.PAPER_SHEET
            }
            val rawDock = when {
                useAmoled -> DesignTokens.AMOLED_RAISED
                isDark -> DesignTokens.OBSIDIAN_BOT
                else -> DesignTokens.PAPER_DOCK_BOT
            }

            fun tintIfAdaptive(c: Int): Int {
                if (look != LucentSurfaceDrawable.Look.ADAPTIVE || Color.alpha(adaptiveTint) == 0) return c
                val opaqueTint = (adaptiveTint and 0x00FFFFFF) or 0xFF000000.toInt()
                val amount = if (useAmoled) 0.08f else if (isDark) 0.14f else 0.09f
                return DesignTokens.blendArgb(c, opaqueTint, amount)
            }

            val surface = tintIfAdaptive(rawBase)
            val surfaceRaised = tintIfAdaptive(rawRaised)
            val surfaceSheet = tintIfAdaptive(rawSheet)
            val surfaceDock = tintIfAdaptive(rawDock)

            val rawInk = if (isDark) DesignTokens.OBSIDIAN_INK else DesignTokens.PAPER_INK
            val rawSec = if (isDark) DesignTokens.OBSIDIAN_INK_SECONDARY else DesignTokens.PAPER_INK_SECONDARY
            val rawTer = if (isDark) DesignTokens.OBSIDIAN_INK_TERTIARY else DesignTokens.PAPER_INK_TERTIARY

            val ink = DesignTokens.ensureReadableText(rawInk, surfaceRaised)
            val inkSecondary = DesignTokens.ensureReadableText(rawSec, surfaceRaised)
            val inkTertiary = DesignTokens.ensureReadableText(rawTer, surfaceRaised)

            val dotOff = when {
                useAmoled -> DesignTokens.AMOLED_DOT_OFF
                isDark -> DesignTokens.OBSIDIAN_DOT_OFF
                else -> DesignTokens.PAPER_DOT_OFF
            }
            val hairline = when {
                useAmoled -> DesignTokens.AMOLED_HAIRLINE
                isDark -> DesignTokens.OBSIDIAN_HAIRLINE
                else -> DesignTokens.PAPER_HAIRLINE
            }
            val hairlineStrong = if (isDark) DesignTokens.OBSIDIAN_HAIRLINE_STRONG else DesignTokens.PAPER_HAIRLINE_STRONG

            val accentCandidate = if (focusMuted) inkSecondary else rawAccent
            val accent = DesignTokens.ensureReadableText(accentCandidate, surfaceRaised)
            val onAccent = DesignTokens.ensureReadableText(
                if (DesignTokens.relativeLuminance(accent) > 0.35) DesignTokens.PAPER_INK else Color.WHITE,
                accent
            )
            val accentContainer = DesignTokens.blendArgb(surfaceRaised, accent, if (isDark) 0.22f else 0.14f)
            val onAccentContainer = DesignTokens.ensureReadableText(
                if (isDark) Color.WHITE else DesignTokens.PAPER_INK,
                accentContainer
            )

            val destructive = DesignTokens.ensureReadableText(
                if (isDark) DesignTokens.DESTRUCTIVE_DARK else DesignTokens.DESTRUCTIVE_LIGHT,
                surfaceRaised
            )
            val onDestructive = DesignTokens.ensureReadableText(
                if (DesignTokens.relativeLuminance(destructive) > 0.35) DesignTokens.PAPER_INK else Color.WHITE,
                destructive
            )

            val activePillBg = ink
            val activePillText = DesignTokens.ensureReadableText(surface, activePillBg)
            // Accent on inverted active pills/tiles must pass contrast against activePillBg itself!
            val activePillAccent = if (focusMuted) {
                DesignTokens.ensureReadableText(
                    DesignTokens.blendArgb(activePillText, activePillBg, 0.24f),
                    activePillBg
                )
            } else {
                DesignTokens.ensureReadableText(rawAccent, activePillBg)
            }

            val surfaceChip = DesignTokens.blendArgb(surfaceRaised, ink, if (isDark) 0.06f else 0.04f)

            return ThemeSnapshot(
                isDark = isDark,
                isAmoled = useAmoled,
                look = look,
                frostPct = frostPct.coerceIn(0, 100),
                adaptiveTint = adaptiveTint,
                cornerScale = cornerScale,
                densityScale = densityScale,
                density = density.coerceAtLeast(1f),
                surface = surface,
                surfaceRaised = surfaceRaised,
                surfaceSheet = surfaceSheet,
                surfaceDock = surfaceDock,
                surfaceChip = surfaceChip,
                ink = ink,
                inkSecondary = inkSecondary,
                inkTertiary = inkTertiary,
                dotOn = ink,
                dotOff = dotOff,
                hairline = hairline,
                hairlineStrong = hairlineStrong,
                accent = accent,
                onAccent = onAccent,
                accentContainer = accentContainer,
                onAccentContainer = onAccentContainer,
                destructive = destructive,
                onDestructive = onDestructive,
                activePillBg = activePillBg,
                activePillText = activePillText,
                activePillAccent = activePillAccent,
                backdropDim = if (isDark) DesignTokens.DIM_DARK else DesignTokens.DIM_LIGHT,
                sheetBlurDp = DesignTokens.BLUR_SHEET_DP,
                dialogBlurDp = DesignTokens.BLUR_DIALOG_DP,
            )
        }
    }
}
