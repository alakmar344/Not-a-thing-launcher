package com.nothinglauncher.home

import android.graphics.Color
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.view.ViewGroup
import android.view.WindowManager
import androidx.core.view.WindowCompat
import androidx.dynamicanimation.animation.SpringAnimation
import com.android.launcher3.BubbleTextView
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.util.SystemUiController
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DotGridDrawable
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.mindful.FocusModes
import com.nothinglauncher.perf.HomeSurfaceVisibility
import com.nothinglauncher.perf.VisualTier
import kotlin.math.round

/**
 * Owns backdrop selection, dock translucent satin chrome (NO RenderEffect on Home dock/widgets
 * over wallpaper — Fix #1!), system bar contrast sync, and sibling workspace/hotseat blur
 * underneath full overlays (Drawer / Space / Folders / Customize sheet).
 */
internal class HomeAppearanceController(
    private val host: NothingLauncher,
    private val prefs: NothingPrefs,
) {

    var dotGrid: DotGridDrawable? = null
        private set
    var appliedBackground: NothingPrefs.Background? = null
        private set
    var appliedTier: VisualTier.Tier? = null
        private set
    var appliedAccent: AccentTheme.Palette? = null
        private set
    var appliedNightDim: Boolean? = null
        private set
    var appliedFocus: Boolean? = null
        private set
    var appliedHomeMode: FocusModes.HomeMode? = null

    var drawerProgress = 0f
    var spaceProgress = 0f
    private var folderProgress = 0f
    private var customizeProgress = 0f
    private var folderOpenFromHotseat = false
    private var lastWorkspaceBlurPx = -1f
    private var lastHotseatBlurPx = -1f
    private var overlayBlurAnimator: SpringAnimation? = null
    private var customizeBlurAnimator: SpringAnimation? = null

    var dockGlassBg: InsetDrawable? = null
        private set
    private var dockGlassDark: Boolean? = null
    private var dockGlassFrostPct: Int = -1
    private var dockGlassLook: com.nothinglauncher.core.data.BootPrefs.LookPreset? = null
    private var lastAppliedLightBars: Boolean? = null
    private var lastAppliedDrawerBarsActive: Boolean? = null

    val postSyncSystemBars = Runnable { syncSystemBarAppearance(force = true) }

    fun applyBackdrop() {
        appliedBackground = prefs.background
        appliedTier = VisualTier.current(host)
        appliedAccent = prefs.accentPalette
        appliedNightDim = prefs.nightDimDots
        appliedFocus = prefs.focusMode
        appliedHomeMode = FocusModes.resolveEffectiveMode(prefs)
        when (prefs.background) {
            NothingPrefs.Background.DOTS,
            NothingPrefs.Background.SILK -> {
                host.window?.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                dotGrid = DotGridDrawable.forTier(host)
                host.window?.setBackgroundDrawable(dotGrid)
            }
            NothingPrefs.Background.BLACK -> {
                dotGrid = null
                host.window?.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                host.window?.setBackgroundDrawable(ColorDrawable(Color.BLACK))
            }
            NothingPrefs.Background.WALLPAPER -> {
                dotGrid = null
                host.window?.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                host.window?.setBackgroundDrawable(ColorDrawable(0))
            }
        }
        dockGlassDark = null
        applyDockGlass()
        syncSystemBarAppearance(force = true)
    }

    fun syncSystemBarAppearance(force: Boolean = false) {
        val w = host.window ?: return
        val isDarkSurface = LucentSurfaces.isNight(host) ||
            prefs.background == NothingPrefs.Background.BLACK
        val lightBars = !isDarkSurface
        val drawerActive = drawerProgress > 0.05f
        if (!force && lastAppliedLightBars == lightBars && lastAppliedDrawerBarsActive == drawerActive) {
            return
        }
        lastAppliedLightBars = lightBars
        lastAppliedDrawerBarsActive = drawerActive
        WindowCompat.getInsetsController(w, w.decorView).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
        val flags = if (lightBars) {
            SystemUiController.FLAG_LIGHT_STATUS or SystemUiController.FLAG_LIGHT_NAV
        } else {
            SystemUiController.FLAG_DARK_STATUS or SystemUiController.FLAG_DARK_NAV
        }
        host.systemUiController?.updateUiState(SystemUiController.UI_STATE_BASE_WINDOW, flags)
        host.systemUiController?.updateUiState(
            SystemUiController.UI_STATE_SCRIM_VIEW,
            if (drawerActive) flags else 0
        )
        host.systemUiController?.updateUiState(
            SystemUiController.UI_STATE_ALL_APPS,
            if (drawerActive) flags else 0
        )
    }

    /** Translucent tinted satin dock surface with 0.6dp rim — never applies RenderEffect! */
    fun applyDockGlass(forceRefresh: Boolean = false) {
        val hs = host.hotseat ?: return
        val dockIcons = hs.shortcutsAndWidgets ?: return
        if (dockIcons.childCount == 0 || host.deviceProfile.isVerticalBarLayout) {
            if (dockIcons.background != null) dockIcons.background = null
            dockGlassBg = null
            dockGlassDark = null
            dockGlassFrostPct = -1
            dockGlassLook = null
            return
        }
        val isDark = LucentSurfaces.isNight(host)
        val snap = com.nothinglauncher.core.data.BootPrefs.snapshot
        val existing = dockGlassBg
        if (!forceRefresh &&
            existing != null &&
            dockGlassDark == isDark &&
            dockGlassFrostPct == snap.frostLevelPct &&
            dockGlassLook == snap.lookPreset &&
            dockIcons.background === existing
        ) {
            return
        }
        val glass = LucentSurfaces.forDock(host, isDark, host.resources.getDimension(com.nothinglauncher.R.dimen.dock_radius))
        val inset = InsetDrawable(glass, 0, 0, 0, 0)
        dockGlassDark = isDark
        dockGlassFrostPct = snap.frostLevelPct
        dockGlassLook = snap.lookPreset
        dockGlassBg = inset
        dockIcons.background = inset
    }

    fun applyCaffeineFlag() {
        if (prefs.caffeineEnabled) {
            host.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            host.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    fun applyHomeLabelsVisibility() {
        val visible = !prefs.hideHomeLabels && !FocusModes.shouldCalmLabels(prefs)
        fun applyContainer(vg: ViewGroup?, targetVisible: Boolean) {
            if (vg == null) return
            for (i in 0 until vg.childCount) {
                when (val child = vg.getChildAt(i)) {
                    is BubbleTextView -> child.setTextVisibility(targetVisible)
                    is FolderIcon -> child.setTextVisible(targetVisible)
                }
            }
        }
        host.hotseat?.shortcutsAndWidgets?.let { applyContainer(it, false) }
        val ws = host.workspace ?: return
        for (p in 0 until ws.childCount) {
            val cell = ws.getChildAt(p) as? ViewGroup ?: continue
            for (c in 0 until cell.childCount) {
                val shortcuts = cell.getChildAt(c) as? ViewGroup ?: continue
                applyContainer(shortcuts, visible)
            }
        }
    }

    fun updateBackdropParallax(scrollX: Int) {
        val grid = dotGrid ?: return
        val ws = host.workspace ?: return
        val pages = (ws.childCount - 1).coerceAtLeast(1)
        val totalW = (ws.width * pages).coerceAtLeast(1)
        val fractionX = ((scrollX.toFloat() / totalW) * 2f - 1f).coerceIn(-1f, 1f)
        grid.setParallax(fractionX, drawerProgress)
    }

    fun setCustomizeSheetOpen(open: Boolean) {
        customizeBlurAnimator?.cancel()
        val target = if (open) 1f else 0f
        customizeBlurAnimator = SpringMotion.springFloat(
            context = host,
            start = customizeProgress,
            target = target,
            stiffness = if (open) SpringMotion.SHEET_STIFFNESS else SpringMotion.CALM_STIFFNESS,
            dampingRatio = if (open) SpringMotion.SHEET_DAMPING else SpringMotion.CALM_DAMPING,
            onUpdate = { v ->
                customizeProgress = v.coerceIn(0f, 1f)
                updateOpticalDepth()
            }
        )
    }

    fun animateFolderBlur(open: Boolean, fromHotseat: Boolean) {
        if (open) folderOpenFromHotseat = fromHotseat
        overlayBlurAnimator?.cancel()
        val target = if (open) 1f else 0f
        overlayBlurAnimator = SpringMotion.springFloat(
            context = host,
            start = folderProgress,
            target = target,
            stiffness = if (open) SpringMotion.SHEET_STIFFNESS else SpringMotion.CALM_STIFFNESS,
            dampingRatio = if (open) SpringMotion.SHEET_DAMPING else SpringMotion.CALM_DAMPING,
            onUpdate = { v ->
                folderProgress = v.coerceIn(0f, 1f)
                updateOpticalDepth()
            }
        )
    }

    /** Blurs sibling workspace/hotseat nodes *underneath* open overlays (never the overlay itself). */
    fun updateOpticalDepth() {
        val motion = VisualTier.motionAllowed(host)
        val tier = VisualTier.current(host)
        com.nothinglauncher.core.design.LucentGlassShader.contourEnabled =
            tier != VisualTier.Tier.LITE && !prefs.ultraEcoMode
        val isAmoled = LucentSurfaces.isAmoled(host)
        val density = host.resources.displayMetrics.density
        // v2.0: 4dp step quantization halves RenderEffect uploads during swipe gestures.
        val blurStep = (4f * density).coerceAtLeast(1f)
        val occluded = drawerProgress >= 0.99f || spaceProgress >= 0.99f
        HomeSurfaceVisibility.setWorkspaceVisible(host.window?.decorView, !occluded)

        val wsDepth = maxOf(drawerProgress, spaceProgress, folderProgress, customizeProgress * 0.72f)
        val hsDepth = maxOf(
            drawerProgress,
            spaceProgress,
            if (folderOpenFromHotseat) 0f else folderProgress,
            customizeProgress * 0.72f
        )
        // v2.1: ColorOS 17 / OxygenOS 16 split — Visual Blur covers settled state; Animation Blur covers active drag/spring.
        val wsTransitioning = wsDepth > 0.02f && wsDepth < 0.98f
        val hsTransitioning = hsDepth > 0.02f && hsDepth < 0.98f
        val allowWsBlur = !isAmoled && LucentSurfaces.canBlurSibling(host, animating = wsTransitioning)
        val allowHsBlur = !isAmoled && LucentSurfaces.canBlurSibling(host, animating = hsTransitioning)

        host.workspace?.let { ws ->
            val scale = 1f - 0.065f * maxOf(drawerProgress, spaceProgress * 0.65f, folderProgress * 0.35f, customizeProgress * 0.90f)
            val alpha = if (occluded) 0f else (1f - 0.55f * maxOf(drawerProgress, spaceProgress)).coerceIn(0f, 1f)
            ws.scaleX = if (motion) scale else 1f
            ws.scaleY = if (motion) scale else 1f
            ws.alpha = alpha
            val rawBlur = if (allowWsBlur && !occluded) wsDepth * 20f * density else 0f
            val targetBlurPx = if (rawBlur >= 2f) round(rawBlur / blurStep) * blurStep else 0f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && targetBlurPx != lastWorkspaceBlurPx) {
                lastWorkspaceBlurPx = targetBlurPx
                ws.setRenderEffect(
                    if (targetBlurPx >= 2f) RenderEffect.createBlurEffect(targetBlurPx, targetBlurPx, Shader.TileMode.CLAMP)
                    else null
                )
            }
        }

        host.hotseat?.let { hs ->
            val hsScale = 1f - 0.055f * customizeProgress
            hs.scaleX = if (motion) hsScale else 1f
            hs.scaleY = if (motion) hsScale else 1f
            val hsAlpha = if (occluded) 0f else (1f - maxOf(drawerProgress, spaceProgress)).coerceIn(0f, 1f)
            hs.alpha = hsAlpha
            val rawBlur = if (allowHsBlur && !occluded) hsDepth * 16f * density else 0f
            val targetBlurPx = if (rawBlur >= 2f) round(rawBlur / blurStep) * blurStep else 0f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && targetBlurPx != lastHotseatBlurPx) {
                lastHotseatBlurPx = targetBlurPx
                hs.setRenderEffect(
                    if (targetBlurPx >= 2f) RenderEffect.createBlurEffect(targetBlurPx, targetBlurPx, Shader.TileMode.CLAMP)
                    else null
                )
            }
        }
    }

    fun debugOpticalBlurPx(): Pair<Float, Float> = lastWorkspaceBlurPx to lastHotseatBlurPx

    fun cancelAll() {
        host.window?.decorView?.removeCallbacks(postSyncSystemBars)
        overlayBlurAnimator?.cancel()
        customizeBlurAnimator?.cancel()
        dotGrid?.cancelAnimations()
    }
}
