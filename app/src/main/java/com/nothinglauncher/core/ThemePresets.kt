package com.nothinglauncher.core

import android.content.Context
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.LauncherDataStore
import com.nothinglauncher.icons.NothingIconLogic

/**
 * One-tap full-system theme presets (`Theme Presets Studio`) — each preset atomically shifts
 * Surface, Look, Frost, Backdrop, Accent, Icon Style, Icon Shape, Corner Language, Density,
 * and Font Family together so the entire launcher transforms coherently in one gesture.
 */
object ThemePresets {

    data class Preset(
        val id: String,
        val labelRes: Int,
        val themeMode: BootPrefs.ThemeMode,
        val lookPreset: BootPrefs.LookPreset,
        val frostPct: Int,
        val backdrop: NothingPrefs.Background,
        val accent: AccentTheme.Palette,
        val iconStyle: NothingPrefs.IconStyle,
        val iconShape: NothingPrefs.IconShape,
        val cornerLanguage: BootPrefs.CornerLanguage,
        val densityMode: BootPrefs.DensityMode,
        val fontFamily: BootPrefs.FontFamily,
    )

    val ALL: List<Preset> = listOf(
        Preset(
            id = "obsidian_signal",
            labelRes = R.string.nt_theme_studio_obsidian_signal,
            themeMode = BootPrefs.ThemeMode.DARK,
            lookPreset = BootPrefs.LookPreset.LUCENT,
            frostPct = 70,
            backdrop = NothingPrefs.Background.DOTS,
            accent = AccentTheme.Palette.RED,
            iconStyle = NothingPrefs.IconStyle.COLOR,
            iconShape = NothingPrefs.IconShape.SQUIRCLE,
            cornerLanguage = BootPrefs.CornerLanguage.BALANCED,
            densityMode = BootPrefs.DensityMode.STANDARD,
            fontFamily = BootPrefs.FontFamily.GEIST,
        ),
        Preset(
            id = "paper_studio",
            labelRes = R.string.nt_theme_studio_paper_studio,
            themeMode = BootPrefs.ThemeMode.LIGHT,
            lookPreset = BootPrefs.LookPreset.LUCENT,
            frostPct = 76,
            backdrop = NothingPrefs.Background.SILK,
            accent = AccentTheme.Palette.RED,
            iconStyle = NothingPrefs.IconStyle.COLOR,
            iconShape = NothingPrefs.IconShape.SQUIRCLE,
            cornerLanguage = BootPrefs.CornerLanguage.SOFT,
            densityMode = BootPrefs.DensityMode.AIRY,
            fontFamily = BootPrefs.FontFamily.GEIST,
        ),
        Preset(
            id = "amoled_stealth",
            labelRes = R.string.nt_theme_studio_amoled_stealth,
            themeMode = BootPrefs.ThemeMode.BLACK,
            lookPreset = BootPrefs.LookPreset.CLASSIC,
            frostPct = 85,
            backdrop = NothingPrefs.Background.BLACK,
            accent = AccentTheme.Palette.RED,
            iconStyle = NothingPrefs.IconStyle.MONO,
            iconShape = NothingPrefs.IconShape.SQUIRCLE,
            cornerLanguage = BootPrefs.CornerLanguage.CRISP,
            densityMode = BootPrefs.DensityMode.COMPACT,
            fontFamily = BootPrefs.FontFamily.GEIST,
        ),
        Preset(
            id = "adaptive_glass",
            labelRes = R.string.nt_theme_studio_adaptive_glass,
            themeMode = BootPrefs.ThemeMode.SYSTEM,
            lookPreset = BootPrefs.LookPreset.ADAPTIVE,
            frostPct = 62,
            backdrop = NothingPrefs.Background.WALLPAPER,
            accent = AccentTheme.Palette.DYNAMIC,
            iconStyle = NothingPrefs.IconStyle.GLASS,
            iconShape = NothingPrefs.IconShape.CIRCLE,
            cornerLanguage = BootPrefs.CornerLanguage.SOFT,
            densityMode = BootPrefs.DensityMode.STANDARD,
            fontFamily = BootPrefs.FontFamily.PLUS_JAKARTA,
        ),
        Preset(
            id = "mono_ink",
            labelRes = R.string.nt_theme_studio_mono_ink,
            themeMode = BootPrefs.ThemeMode.DARK,
            lookPreset = BootPrefs.LookPreset.CLASSIC,
            frostPct = 80,
            backdrop = NothingPrefs.Background.DOTS,
            accent = AccentTheme.Palette.MONO,
            iconStyle = NothingPrefs.IconStyle.MONO,
            iconShape = NothingPrefs.IconShape.CIRCLE,
            cornerLanguage = BootPrefs.CornerLanguage.CRISP,
            densityMode = BootPrefs.DensityMode.COMPACT,
            fontFamily = BootPrefs.FontFamily.SPACE_GROTESK,
        ),
        Preset(
            id = "amber_warm",
            labelRes = R.string.nt_theme_studio_amber_warm,
            themeMode = BootPrefs.ThemeMode.DARK,
            lookPreset = BootPrefs.LookPreset.LUCENT,
            frostPct = 74,
            backdrop = NothingPrefs.Background.SILK,
            accent = AccentTheme.Palette.AMBER,
            iconStyle = NothingPrefs.IconStyle.DOTS,
            iconShape = NothingPrefs.IconShape.SQUIRCLE,
            cornerLanguage = BootPrefs.CornerLanguage.BALANCED,
            densityMode = BootPrefs.DensityMode.STANDARD,
            fontFamily = BootPrefs.FontFamily.GEIST,
        ),
    )

    fun apply(context: Context, preset: Preset) {
        val prefs = NothingPrefs.get(context)
        prefs.editBatch {
            background = preset.backdrop
            accentPalette = preset.accent
            iconStyle = preset.iconStyle
            iconShape = preset.iconShape
            clearAllWidgetSurfaces()
        }
        LauncherDataStore.applySnapshot(context) { cur ->
            cur.copy(
                themeMode = preset.themeMode,
                lookPreset = preset.lookPreset,
                frostLevelPct = preset.frostPct,
                accentHueDeg = -1f,
                cornerLanguage = preset.cornerLanguage,
                densityMode = preset.densityMode,
                fontFamily = preset.fontFamily,
                iconStyle = preset.iconStyle.name,
                iconShape = preset.iconShape.name,
            )
        }
        NothingIconLogic.refreshAll(context)
        AccentTheme.notifyThemeChanged()
    }
}
