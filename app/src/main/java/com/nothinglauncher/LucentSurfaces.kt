package com.nothinglauncher

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.core.design.WindowBlurHelper
import com.nothinglauncher.perf.VisualTier

/**
 * Single `:app` factory for [LucentSurfaceDrawable] and unified overlay blur gating.
 * Replaces legacy `LiquidGlassDrawable` so every surface responds synchronously to
 * Surface (`Paper` / `Obsidian` / `AMOLED` / `System`), Look (`Classic` / `Lucent` / `Adaptive`),
 * Frost (`0–100%`), and dynamic wallpaper tinting.
 */
object LucentSurfaces {

    fun isNight(context: Context): Boolean {
        val snap = BootPrefs.snapshot
        return when (snap.themeMode) {
            BootPrefs.ThemeMode.LIGHT -> false
            BootPrefs.ThemeMode.DARK,
            BootPrefs.ThemeMode.BLACK -> true
            BootPrefs.ThemeMode.SYSTEM -> {
                val mode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                mode == Configuration.UI_MODE_NIGHT_YES
            }
        }
    }

    fun currentLook(): LucentSurfaceDrawable.Look = when (BootPrefs.snapshot.lookPreset) {
        BootPrefs.LookPreset.CLASSIC -> LucentSurfaceDrawable.Look.CLASSIC
        BootPrefs.LookPreset.LUCENT -> LucentSurfaceDrawable.Look.LUCENT
        BootPrefs.LookPreset.ADAPTIVE -> LucentSurfaceDrawable.Look.ADAPTIVE
    }

    fun adaptiveTintColor(context: Context): Int =
        if (currentLook() == LucentSurfaceDrawable.Look.ADAPTIVE) {
            AccentTheme.resolveDynamicAccent(context)
        } else {
            Color.TRANSPARENT
        }

    /** In-window sibling blur gate (`View.setRenderEffect` under Drawer/Space/Folder, never on Home dock/widgets). */
    fun canBlurSibling(context: Context): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            VisualTier.motionAllowed(context) &&
            VisualTier.current(context) != VisualTier.Tier.LITE

    /** Cross-window dialog/sheet blur gate (`Window.setBackgroundBlurRadius`). */
    fun canBlurOverlay(context: Context): Boolean =
        canBlurSibling(context) && WindowBlurHelper.isSupported(context)

    fun forCard(
        context: Context,
        darkMode: Boolean = isNight(context),
        radiusPx: Float = context.resources.getDimension(R.dimen.tile_radius),
        accentStrokeColor: Int = 0
    ): LucentSurfaceDrawable = LucentSurfaceDrawable(
        cornerRadiusPx = radiusPx,
        darkMode = darkMode,
        density = context.resources.displayMetrics.density,
        tintColor = adaptiveTintColor(context),
        style = LucentSurfaceDrawable.Style.CARD,
        accentStrokeColor = accentStrokeColor,
        dynamicRuntime = true
    )

    fun forDock(
        context: Context,
        darkMode: Boolean = isNight(context),
        radiusPx: Float = context.resources.getDimension(R.dimen.dock_radius)
    ): LucentSurfaceDrawable = LucentSurfaceDrawable(
        cornerRadiusPx = radiusPx,
        darkMode = darkMode,
        density = context.resources.displayMetrics.density,
        tintColor = adaptiveTintColor(context),
        style = LucentSurfaceDrawable.Style.DOCK,
        dynamicRuntime = true
    )

    fun forPill(
        context: Context,
        darkMode: Boolean = isNight(context),
        radiusPx: Float = context.resources.getDimension(R.dimen.pill_radius),
        accentStrokeColor: Int = 0
    ): LucentSurfaceDrawable = LucentSurfaceDrawable(
        cornerRadiusPx = radiusPx,
        darkMode = darkMode,
        density = context.resources.displayMetrics.density,
        tintColor = adaptiveTintColor(context),
        style = LucentSurfaceDrawable.Style.PILL,
        accentStrokeColor = accentStrokeColor,
        dynamicRuntime = true
    )

    fun forSheet(
        context: Context,
        darkMode: Boolean = isNight(context),
        radiusPx: Float = context.resources.getDimension(R.dimen.card_radius),
        blurActive: Boolean = false
    ): LucentSurfaceDrawable {
        val sheetAlpha = if (blurActive) {
            if (darkMode) 0xCC else 0xD8
        } else {
            if (darkMode) 0xF6 else 0xFC
        }
        return LucentSurfaceDrawable(
            cornerRadiusPx = radiusPx,
            darkMode = darkMode,
            density = context.resources.displayMetrics.density,
            tintColor = adaptiveTintColor(context),
            topOnlyCorners = true,
            style = LucentSurfaceDrawable.Style.SHEET,
            frostOverrideAlpha = sheetAlpha,
            dynamicRuntime = true
        )
    }

    fun forIconDisc(
        context: Context,
        darkMode: Boolean = isNight(context),
        radiusPx: Float,
        squircle: Boolean = false
    ): LucentSurfaceDrawable = LucentSurfaceDrawable(
        cornerRadiusPx = radiusPx,
        darkMode = darkMode,
        density = context.resources.displayMetrics.density,
        tintColor = adaptiveTintColor(context),
        style = LucentSurfaceDrawable.Style.ICON,
        squircle = squircle,
        dynamicRuntime = true,
        squirclePathBuilder = { path, l, t, r, b, scratch ->
            OpticalShapes.buildSquirclePath(path, l, t, r, b, arcScratch = scratch)
        }
    )
}
