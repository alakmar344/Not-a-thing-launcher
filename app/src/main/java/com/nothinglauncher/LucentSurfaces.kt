package com.nothinglauncher

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Build
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.core.design.ThemeSnapshot
import com.nothinglauncher.core.design.WindowBlurHelper
import com.nothinglauncher.perf.VisualTier

/**
 * Single `:app` factory for [LucentSurfaceDrawable], [ThemeSnapshot], and unified overlay blur gating.
 * Every surface responds synchronously to Surface (`System` / `Paper` / `Obsidian` / `AMOLED`),
 * Look (`Classic` / `Lucent` / `Adaptive`), Frost (`0–100%`), Corner Language, Density, and live
 * wallpaper tinting.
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

    fun isAmoled(context: Context): Boolean =
        BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.BLACK && isNight(context)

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

    private class CachedSnapshot(
        val bootRev: Long,
        val isDark: Boolean,
        val isAmoled: Boolean,
        val rawAccent: Int,
        val adaptiveTint: Int,
        val focusMuted: Boolean,
        val density: Float,
        val value: ThemeSnapshot,
    )

    @Volatile private var cachedSnap: CachedSnapshot? = null

    /** Resolves (and caches) the single authoritative [ThemeSnapshot] for [context]. */
    fun snapshot(
        context: Context,
        darkMode: Boolean = isNight(context),
        amoled: Boolean = darkMode && BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.BLACK,
    ): ThemeSnapshot {
        val bootRev = BootPrefs.revision
        val boot = BootPrefs.snapshot
        val prefs = NothingPrefs.get(context)
        val look = currentLook()
        val rawAccent = AccentTheme.rawAccentColor(context, darkMode)
        val modeOverride = if (!prefs.focusMode) {
            com.nothinglauncher.mindful.FocusModes.modeAccentOverride(prefs, isDark = darkMode)
        } else {
            null
        }
        val effectiveAccent = modeOverride ?: rawAccent
        val adaptiveTint = if (look == LucentSurfaceDrawable.Look.ADAPTIVE) adaptiveTintColor(context) else Color.TRANSPARENT
        val focusMuted = prefs.focusMode
        val density = context.resources.displayMetrics.density

        val hit = cachedSnap
        if (hit != null &&
            hit.bootRev == bootRev &&
            hit.isDark == darkMode &&
            hit.isAmoled == amoled &&
            hit.rawAccent == effectiveAccent &&
            hit.adaptiveTint == adaptiveTint &&
            hit.focusMuted == focusMuted &&
            hit.density == density
        ) {
            return hit.value
        }

        val resolved = ThemeSnapshot.resolve(
            isDark = darkMode,
            isAmoled = amoled,
            look = look,
            frostPct = boot.frostLevelPct,
            adaptiveTint = adaptiveTint,
            rawAccent = effectiveAccent,
            focusMuted = focusMuted,
            cornerScale = boot.cornerLanguage.scale,
            densityScale = boot.densityMode.scale,
            density = density,
        )
        cachedSnap = CachedSnapshot(bootRev, darkMode, amoled, effectiveAccent, adaptiveTint, focusMuted, density, resolved)
        return resolved
    }

    /** Scales a base corner radius (px) by the user's global CornerLanguage setting. */
    fun scaledCornerPx(context: Context, baseDp: Float): Float =
        (baseDp * BootPrefs.snapshot.cornerLanguage.scale * context.resources.displayMetrics.density)
            .coerceAtLeast(4f * context.resources.displayMetrics.density)

    /**
     * In-window sibling blur gate (`View.setRenderEffect` under Drawer/Space/Folder, never on Home dock/widgets).
     * Splits **Visual Blur** (settled backdrop blur) from **Animation Blur** (live blur during swipe/spring transitions).
     */
    fun canBlurSibling(context: Context, animating: Boolean = false): Boolean {
        val boot = BootPrefs.snapshot
        if (!boot.visualBlurEnabled) return false
        if (animating && !boot.animationBlurEnabled) return false
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            VisualTier.motionAllowed(context) &&
            VisualTier.current(context) != VisualTier.Tier.LITE
    }

    /** Cross-window dialog/sheet blur gate (`Window.setBackgroundBlurRadius`). */
    fun canBlurOverlay(context: Context): Boolean =
        BootPrefs.snapshot.visualBlurEnabled &&
            canBlurSibling(context) &&
            WindowBlurHelper.isSupported(context)

    fun forCard(
        context: Context,
        darkMode: Boolean = isNight(context),
        radiusPx: Float = scaledCornerPx(context, DesignTokens.CORNER_TILE_DP),
        accentStrokeColor: Int = 0,
        amoled: Boolean = darkMode && isAmoled(context),
    ): LucentSurfaceDrawable {
        val appCtx = context.applicationContext ?: context
        return LucentSurfaceDrawable(
            cornerRadiusPx = radiusPx,
            darkMode = darkMode,
            density = context.resources.displayMetrics.density,
            tintColor = adaptiveTintColor(context),
            style = LucentSurfaceDrawable.Style.CARD,
            accentStrokeColor = accentStrokeColor,
            dynamicRuntime = true,
            amoled = amoled,
            tintProvider = { adaptiveTintColor(appCtx) },
            amoledProvider = { BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.BLACK },
        )
    }

    fun forDock(
        context: Context,
        darkMode: Boolean = isNight(context),
        radiusPx: Float = scaledCornerPx(context, DesignTokens.CORNER_DOCK_DP),
    ): LucentSurfaceDrawable {
        val appCtx = context.applicationContext ?: context
        return LucentSurfaceDrawable(
            cornerRadiusPx = radiusPx,
            darkMode = darkMode,
            density = context.resources.displayMetrics.density,
            tintColor = adaptiveTintColor(context),
            style = LucentSurfaceDrawable.Style.DOCK,
            dynamicRuntime = true,
            amoled = darkMode && isAmoled(context),
            tintProvider = { adaptiveTintColor(appCtx) },
            amoledProvider = { BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.BLACK },
        )
    }

    fun forPill(
        context: Context,
        darkMode: Boolean = isNight(context),
        radiusPx: Float = scaledCornerPx(context, DesignTokens.CORNER_PILL_DP),
        accentStrokeColor: Int = 0,
    ): LucentSurfaceDrawable {
        val appCtx = context.applicationContext ?: context
        return LucentSurfaceDrawable(
            cornerRadiusPx = radiusPx,
            darkMode = darkMode,
            density = context.resources.displayMetrics.density,
            tintColor = adaptiveTintColor(context),
            style = LucentSurfaceDrawable.Style.PILL,
            accentStrokeColor = accentStrokeColor,
            dynamicRuntime = true,
            amoled = darkMode && isAmoled(context),
            tintProvider = { adaptiveTintColor(appCtx) },
            amoledProvider = { BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.BLACK },
        )
    }

    /**
     * Sheet surface that honors the user's Frost slider proportionally around a readable sheet
     * opacity floor (so moving Frost visibly changes sheets instead of being silently ignored).
     */
    fun forSheet(
        context: Context,
        darkMode: Boolean = isNight(context),
        radiusPx: Float = scaledCornerPx(context, DesignTokens.CORNER_SHEET_DP),
        blurActive: Boolean = false,
    ): LucentSurfaceDrawable {
        val appCtx = context.applicationContext ?: context
        val f = BootPrefs.snapshot.frostLevelPct.coerceIn(0, 100) / 100f
        val sheetAlpha = if (blurActive) {
            if (darkMode) (178 + (60 * f)).toInt() else (196 + (48 * f)).toInt()
        } else {
            if (darkMode) (228 + (24 * f)).toInt() else (238 + (16 * f)).toInt()
        }.coerceIn(0, 255)
        return LucentSurfaceDrawable(
            cornerRadiusPx = radiusPx,
            darkMode = darkMode,
            density = context.resources.displayMetrics.density,
            tintColor = adaptiveTintColor(context),
            topOnlyCorners = true,
            style = LucentSurfaceDrawable.Style.SHEET,
            frostOverrideAlpha = sheetAlpha,
            dynamicRuntime = true,
            amoled = darkMode && isAmoled(context),
            tintProvider = { adaptiveTintColor(appCtx) },
            amoledProvider = { BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.BLACK },
        )
    }

    fun forIconDisc(
        context: Context,
        darkMode: Boolean = isNight(context),
        radiusPx: Float,
        squircle: Boolean = false,
    ): LucentSurfaceDrawable {
        val appCtx = context.applicationContext ?: context
        return LucentSurfaceDrawable(
            cornerRadiusPx = radiusPx,
            darkMode = darkMode,
            density = context.resources.displayMetrics.density,
            tintColor = adaptiveTintColor(context),
            style = LucentSurfaceDrawable.Style.ICON,
            squircle = squircle,
            dynamicRuntime = true,
            amoled = darkMode && isAmoled(context),
            tintProvider = { adaptiveTintColor(appCtx) },
            amoledProvider = { BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.BLACK },
            squirclePathBuilder = { path, l, t, r, b, scratch ->
                OpticalShapes.buildSquirclePath(path, l, t, r, b, arcScratch = scratch)
            },
        )
    }
}
