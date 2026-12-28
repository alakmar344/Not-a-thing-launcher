package com.nothinglauncher.home

import android.Manifest
import android.animation.ValueAnimator
import android.content.ComponentCallbacks2
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Rect
import android.graphics.RenderEffect
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.BubbleTextView
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherSettings
import com.android.launcher3.LauncherState
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.popup.SystemShortcut
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.util.IntSet
import com.android.launcher3.util.RunnableList
import com.android.launcher3.util.TouchController
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo
import com.android.launcher3.widget.PendingAddWidgetInfo
import com.android.launcher3.widget.custom.CustomWidgetManager
import com.android.systemui.plugins.shared.LauncherOverlayManager
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DeskHudActivity
import com.nothinglauncher.DotGridDrawable
import com.nothinglauncher.DotMatrixClockView
import com.nothinglauncher.Intents
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.MediaSessionRepository
import com.nothinglauncher.NothingLockAccessibilityService
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.WeatherRepository
import com.nothinglauncher.drawer.DrawerHeader
import com.nothinglauncher.drawer.HiddenVaultSheet
import com.nothinglauncher.drawer.NothingAllAppsContainerView
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.perf.HomeSurfaceVisibility
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.pip.PipStageOverlay
import com.nothinglauncher.space.EssentialSpaceOverlay
import com.nothinglauncher.widgets.ClockWidget
import com.nothinglauncher.widgets.DeskBriefingWidget
import com.nothinglauncher.widgets.WeatherWidget
import java.util.stream.Stream
import kotlin.math.abs

/**
 * Stock Launcher3 with the Not a Thing v13 surface: interactive dot-grid parallax & ripples,
 * hardware accent palettes, in-process -1 Essential Space overlay, configurable home gestures,
 * long-press Vault/Rename shortcuts, and the v10/v13 customize sheet.
 */
class NothingLauncher : Launcher() {

    private companion object {
        /** Away from home at least this long -> the clock plays its power-on sweep. */
        const val POWER_ON_AFTER_MS = 5 * 60_000L
        const val REQ_RECORD_AUDIO = 1305
    }

    private val prefs by lazy { NothingPrefs.get(this) }
    private var dotGrid: DotGridDrawable? = null
    private var essentialOverlay: EssentialSpaceOverlay? = null
    private var appliedAccent: AccentTheme.Palette? = null
    private var appliedNightDim: Boolean? = null
    private var appliedFocus: Boolean? = null
    private var appliedDrawerMode: NothingPrefs.DrawerLayoutMode? = null
    private var drawerProgress = 0f
    private var spaceProgress = 0f
    private var folderProgress = 0f
    private var customizeProgress = 0f
    private var folderOpenFromHotseat = false
    private var lastWorkspaceBlurPx = -1f
    private var lastHotseatBlurPx = -1f
    private var lastWorkspaceScrollX = 0
    private var overlayBlurAnimator: ValueAnimator? = null
    private var customizeBlurAnimator: ValueAnimator? = null
    private var isResumedState = false
    private var dockGlassDark: Boolean? = null
    private var dockGlassBg: InsetDrawable? = null
    private val settlePageVisibility = Runnable {
        HomeSurfaceVisibility.setActivePage(window?.decorView, workspace?.currentPage ?: -1)
        pipStage?.onWorkspacePageSettled()
    }
    private var cachedDrawerHeaderRef: java.lang.ref.WeakReference<DrawerHeader>? = null
    private var cachedSearchPillRef: java.lang.ref.WeakReference<HotseatSearchPill>? = null
    private var pipStage: PipStageOverlay? = null
    private var activeDragObj: com.android.launcher3.DropTarget.DragObject? = null
    private val dragScreenLoc = IntArray(2)
    private var postureUnsub: (() -> Unit)? = null
    private var scrollChainUnsub: (() -> Unit)? = null
    private var hierarchyChainUnsub: (() -> Unit)? = null
    private var dropTargetBarRef: java.lang.ref.WeakReference<View>? = null
    private var lastConfigWidthDp = -1
    private var lastConfigHeightDp = -1
    private var lastConfigNight = -1
    private val pendingRecreate = Runnable {
        if (isResumedState && !isFinishing &&
            appliedBackground != null &&
            (appliedBackground != prefs.background || appliedTier != VisualTier.current(this))
        ) {
            recreate()
        }
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            NothingPrefs.K_CAFFEINE -> applyCaffeineFlag()
            NothingPrefs.K_HIDE_HOME_LABELS -> applyHomeLabelsVisibility()
            NothingPrefs.K_HOME_MODE,
            NothingPrefs.K_AUTO_SCHEDULE_MODES,
            NothingPrefs.K_ULTRA_ECO -> {
                applyBackdrop()
                applyHomeLabelsVisibility()
                refreshDrawerHeader()
                refreshSearchPillVisibility()
                pipStage?.refreshFromPrefs(reposition = false)
                com.nothinglauncher.AccentTheme.notifyThemeChanged()
            }
            NothingPrefs.K_SHOW_SEARCH_PILL -> refreshSearchPillVisibility()
            NothingPrefs.K_HIDDEN_PACKAGES -> {
                refreshHiddenApps()
                refreshDrawerHeader()
            }
            NothingPrefs.K_CUSTOM_LABELS -> {
                refreshDrawerHeader()
                (appsView as? NothingAllAppsContainerView)?.refreshDrawerLayoutMode()
            }
            NothingPrefs.K_RECENT_APPS, NothingPrefs.K_DRAWER_RECENTS -> refreshDrawerHeader()
            NothingPrefs.K_SHOW_MASCOT,
            NothingPrefs.K_PIP_PRESENCE,
            NothingPrefs.K_PIP_WHISPERS,
            NothingPrefs.K_PIP_AMBIENT -> {
                refreshDrawerHeader()
                refreshSearchPillVisibility()
                pipStage?.refreshFromPrefs(reposition = true)
                com.nothinglauncher.AccentTheme.notifyThemeChanged()
            }
            NothingPrefs.K_PIP_ANCHOR,
            NothingPrefs.K_PIP_ANCHOR_X,
            NothingPrefs.K_PIP_ANCHOR_Y -> {
                pipStage?.reposition(animate = true)
            }
            NothingPrefs.K_ICON_SHAPE -> {
                refreshDrawerHeader()
                refreshSearchPillVisibility()
                pipStage?.refreshFromPrefs(reposition = false)
            }
            NothingPrefs.K_DRAWER_MODE -> {
                appliedDrawerMode = prefs.drawerLayoutMode
                (appsView as? NothingAllAppsContainerView)?.refreshDrawerLayoutMode()
            }
            NothingPrefs.K_FOCUS_MODE,
            NothingPrefs.K_NIGHT_DIM,
            NothingPrefs.K_ACCENT_PALETTE,
            NothingPrefs.K_WIDGET_SURFACES -> {
                applyBackdrop()
                refreshDrawerHeader()
                refreshSearchPillVisibility()
                com.nothinglauncher.AccentTheme.notifyThemeChanged()
            }
            NothingPrefs.K_BACKGROUND,
            NothingPrefs.K_QUALITY -> {
                val switchingNonWallpaperBg = key == NothingPrefs.K_BACKGROUND &&
                    appliedBackground != null &&
                    appliedBackground != NothingPrefs.Background.WALLPAPER &&
                    prefs.background != NothingPrefs.Background.WALLPAPER
                if (switchingNonWallpaperBg) {
                    applyBackdrop()
                } else if (isResumedState && !isFinishing) {
                    val needsRecreate = appliedBackground != null &&
                        (appliedBackground != prefs.background || appliedTier != VisualTier.current(this))
                    if (needsRecreate) {
                        window?.decorView?.removeCallbacks(pendingRecreate)
                        window?.decorView?.post(pendingRecreate)
                    }
                }
            }
        }
    }

    override fun getDefaultOverlay(): LauncherOverlayManager {
        return EssentialSpaceOverlay(
            this,
            onRequestRecordPermission = {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_RECORD_AUDIO)
            },
            onFocusModeToggled = {
                applyBackdrop()
                applyCaffeineFlag()
                refreshHiddenApps()
                PipInteractions.notifyNod()
            }
        ).also { essentialOverlay = it }
    }

    fun openEssentialSpace() {
        essentialOverlay?.openOverlay()
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        val ctrlOrMeta = event != null && (event.isCtrlPressed || event.isMetaPressed)
        if (keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (CustomizeSheet.isShowing()) {
                CustomizeSheet.dismissActive()
                return true
            }
            if (essentialOverlay?.isShown == true) {
                essentialOverlay?.hideOverlay(220)
                return true
            }
        }
        if (ctrlOrMeta) {
            when (keyCode) {
                KeyEvent.KEYCODE_K -> {
                    executeGestureAction(NothingPrefs.GestureAction.SEARCH)
                    return true
                }
                KeyEvent.KEYCODE_D -> {
                    executeGestureAction(NothingPrefs.GestureAction.DESK_HUD)
                    return true
                }
                KeyEvent.KEYCODE_C -> if (event.isShiftPressed) {
                    executeGestureAction(NothingPrefs.GestureAction.CUSTOMIZE)
                    return true
                }
            }
        }
        if ((keyCode == KeyEvent.KEYCODE_SLASH || keyCode == KeyEvent.KEYCODE_SEARCH) &&
            isInState(LauncherState.NORMAL) &&
            AbstractFloatingView.getTopOpenView(this) == null &&
            essentialOverlay?.isShown != true
        ) {
            executeGestureAction(NothingPrefs.GestureAction.SEARCH)
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
            return
        }
        if (isInAutoCancelActionMode) {
            finishAutoCancelActionMode()
            return
        }
        if (dragController.isDragging) {
            dragController.cancelDrag()
            return
        }
        val topView = AbstractFloatingView.getTopOpenView(this)
        if (topView != null && topView.canHandleBack()) {
            topView.onBackInvoked()
            return
        }
        onStateBack()
    }

    override fun onStateBack() {
        val overlay = essentialOverlay
        if (overlay != null && overlay.isShown) {
            overlay.hideOverlay(260)
            return
        }
        super.onStateBack()
    }

    /**
     * Launcher3 picks a theme from the wallpaper colours. Unless the user shows the wallpaper,
     * the backdrop is our own, so pick the variant whose text reads on it instead.
     */
    override fun setTheme(resid: Int) {
        super.setTheme(mapTheme(resid))
    }

    private fun mapTheme(resid: Int): Int {
        if (NothingPrefs.get(this).background == NothingPrefs.Background.WALLPAPER) return resid
        return if (NothingIconLogic.isNight(this) == 1) R.style.NtTheme_Backdrop_Dark
        else R.style.NtTheme_Backdrop_Light
    }

    override fun getDisplay(): android.view.Display? {
        return try {
            super.getDisplay()
        } catch (_: UnsupportedOperationException) {
            getSystemService(android.hardware.display.DisplayManager::class.java)
                ?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
        }
    }

    private var disabledVisibilityTracker: Any? = null

    /**
     * `AppWidgetHostView.startVisibilityTracking()` / `stopVisibilityTracking()` were added in
     * API 36.1 (Android 16 QPR2), not API 36.0. Probe them directly instead of gating on
     * `SDK_INT >= 36` so Android 8–16.0 and OEM builds lacking those methods stay safe.
     */
    @androidx.annotation.VisibleForTesting
    internal val supportsWidgetVisibilityTracking: Boolean by lazy(LazyThreadSafetyMode.NONE) {
        try {
            android.appwidget.AppWidgetHostView::class.java.getMethod("startVisibilityTracking")
            android.appwidget.AppWidgetHostView::class.java.getMethod("stopVisibilityTracking")
            true
        } catch (_: NoSuchMethodException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun disableWidgetVisibilityTrackerIfUnsupported() {
        if (supportsWidgetVisibilityTracking) return
        try {
            val field = Launcher::class.java.getDeclaredField("mWidgetVisibilityTracker")
            field.isAccessible = true
            val tracker = field.get(this) ?: return
            // Unregister directly instead of reflecting on WidgetVisibilityTracker.destroy(),
            // which R8 inlines into Launcher.onDestroy() in minified release builds.
            if (tracker is com.android.launcher3.PagedView.PageSwitchListener) {
                workspace?.removePageSwitchListener(tracker)
            }
            if (tracker is StateManager.StateListener<*>) {
                @Suppress("UNCHECKED_CAST")
                stateManager?.removeStateListener(tracker as StateManager.StateListener<LauncherState>)
            }
            disabledVisibilityTracker = tracker
            field.set(this, null)
        } catch (_: ReflectiveOperationException) {
        }
    }

    private fun restoreWidgetVisibilityTrackerForDestroy() {
        val tracker = disabledVisibilityTracker ?: return
        try {
            val field = Launcher::class.java.getDeclaredField("mWidgetVisibilityTracker")
            field.isAccessible = true
            field.set(this, tracker)
        } catch (_: ReflectiveOperationException) {
        } finally {
            disabledVisibilityTracker = null
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        disableWidgetVisibilityTrackerIfUnsupported()
        lastConfigWidthDp = resources.configuration.screenWidthDp
        lastConfigHeightDp = resources.configuration.screenHeightDp
        lastConfigNight = NothingIconLogic.isNight(this)
        applyBackdrop()
        applyCaffeineFlag()
        wireWorkspaceInteractions()
        mountPipStageOverlay()
        window?.decorView?.let { HomeSurfaceVisibility.registerHost(it, workspace) }
        prefs.addListener(prefListener)
        // Icons are rendered for light or dark mode; re-render them after a switch.
        val night = NothingIconLogic.isNight(this)
        if (prefs.iconsRenderedNight != night) {
            val firstRender = prefs.iconsRenderedNight == -1
            prefs.iconsRenderedNight = night
            if (!firstRender) NothingIconLogic.refreshAll(this)
        }
    }

    private var appliedBackground: NothingPrefs.Background? = null
    private var appliedTier: VisualTier.Tier? = null
    private var appliedHomeMode: com.nothinglauncher.mindful.FocusModes.HomeMode? = null

    override fun onStart() {
        super.onStart()
        com.android.launcher3.uioverrides.plugins.NothingPluginManagerWrapper.tryReconnect(this)
        window?.decorView?.let { decor ->
            HomeSurfaceVisibility.registerHost(decor, workspace)
            HomeSurfaceVisibility.setStarted(decor, true)
            HomeSurfaceVisibility.setActivePage(decor, workspace?.currentPage ?: -1)
        }
        pipStage?.setHostStarted(true)
        com.nothinglauncher.core.LauncherBridge.attachMediaHost("home", this)
        postureUnsub?.invoke()
        postureUnsub = com.nothinglauncher.core.DevicePostureManager.observe(this) { snap ->
            essentialOverlay?.onPostureChanged(snap)
            pipStage?.reposition(animate = true)
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        val widthChanged = newConfig.screenWidthDp != lastConfigWidthDp
        val heightChanged = newConfig.screenHeightDp != lastConfigHeightDp
        lastConfigWidthDp = newConfig.screenWidthDp
        lastConfigHeightDp = newConfig.screenHeightDp
        if (widthChanged || heightChanged) {
            dotGrid?.let { updateBackdropParallax(workspace?.scrollX ?: 0) }
            applyDockGlass()
            refreshSearchPillVisibility()
            pipStage?.refreshFromPrefs(reposition = true)
            (appsView as? NothingAllAppsContainerView)?.refreshDrawerLayoutMode()
            essentialOverlay?.onPostureChanged(com.nothinglauncher.core.DevicePostureManager.snapshot(this))
        }
    }

    override fun onResume() {
        super.onResume()
        isResumedState = true
        // Re-create only when backdrop window mode or visual tier requires rebuilding window chrome.
        val needWindowModeChange = appliedBackground != null &&
            ((appliedBackground == NothingPrefs.Background.WALLPAPER) !=
                (prefs.background == NothingPrefs.Background.WALLPAPER))
        val needsRecreate = needWindowModeChange ||
            (appliedTier != null && appliedTier != VisualTier.current(this))
        if (needsRecreate) {
            recreate()
            return
        }
        val bgSwitchedInProcess = appliedBackground != null && appliedBackground != prefs.background
        val liveThemeChanged = bgSwitchedInProcess ||
            (appliedAccent != null && appliedAccent != prefs.accentPalette) ||
            (appliedNightDim != null && appliedNightDim != prefs.nightDimDots) ||
            (appliedFocus != null && appliedFocus != prefs.focusMode)
        if (liveThemeChanged) {
            applyBackdrop()
        }
        applyCaffeineFlag()
        refreshSearchPillVisibility()
        applyHomeLabelsVisibility()
        pipStage?.refreshFromPrefs(reposition = false)
        // Re-evaluate zero-alarm Living Mode schedule cleanly on every resume.
        val effectiveMode = com.nothinglauncher.mindful.FocusModes.resolveEffectiveMode(prefs)
        if (appliedHomeMode != null && appliedHomeMode != effectiveMode) {
            applyBackdrop()
            com.nothinglauncher.AccentTheme.notifyThemeChanged()
        }
        appliedHomeMode = effectiveMode
        if (appliedDrawerMode != null && appliedDrawerMode != prefs.drawerLayoutMode) {
            (appsView as? NothingAllAppsContainerView)?.refreshDrawerLayoutMode()
        }
        appliedDrawerMode = prefs.drawerLayoutMode
        refreshHiddenApps()
        refreshDrawerHeader()
        // Workspace views stay attached while home is in the background, so live elements are
        // refreshed here: media after notification access was granted, weather when stale.
        // Weather only if an element is on a home screen: otherwise this sent the user's IP to
        // a geolocation service every half hour of home use without anything showing it.
        MediaSessionRepository.refresh()
        if (WeatherRepository.hasListeners()) WeatherRepository.refresh(this, prefs) { }
        // Coming back to home after a while (or on first start) lights the LED clock up with a
        // short scan. Not on every app switch: that would get old fast. Posted so the
        // workspace has been laid out and the clock is actually on screen.
        val now = SystemClock.elapsedRealtime()
        if (pausedAt == 0L || now - pausedAt >= POWER_ON_AFTER_MS) {
            if (VisualTier.motionAllowed(this)) workspace?.post { DotMatrixClockView.playPowerOn() }
        }
        if (pausedAt > 0L) {
            pipStage?.onHomeReturnGreeting(now - pausedAt)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_RECORD_AUDIO) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                essentialOverlay?.onActivityResumed()
            } else if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                android.widget.Toast.makeText(this, R.string.nt_mic_permission_denied, android.widget.Toast.LENGTH_SHORT).show()
                val appDetails = android.content.Intent(
                    android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.fromParts("package", packageName, null)
                )
                Intents.start(this, appDetails)
            } else {
                android.widget.Toast.makeText(this, R.string.nt_mic_permission_denied, android.widget.Toast.LENGTH_SHORT).show()
            }
        } else if (requestCode == 1324) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                com.nothinglauncher.core.LauncherStateStore.notifyTopics(
                    setOf(com.nothinglauncher.core.LauncherStateStore.Topic.ALL)
                )
            }
        }
    }

    private var pausedAt = 0L

    override fun onPause() {
        isResumedState = false
        super.onPause()
        pausedAt = SystemClock.elapsedRealtime()
    }

    override fun onStop() {
        postureUnsub?.invoke()
        postureUnsub = null
        window?.decorView?.let { HomeSurfaceVisibility.setStarted(it, false) }
        pipStage?.setHostStarted(false)
        com.nothinglauncher.core.LauncherBridge.detachMediaHost("home")
        super.onStop()
    }

    /**
     * When home goes to the background, close the widget picker: its previews are the
     * largest bitmaps Launcher3 holds for us and are rebuilt in a moment when reopened. Lite
     * devices do it as soon as home is hidden, the rest only once the system asks for memory
     * back (BACKGROUND, or Android 13's RUNNING_LOW signals).
     */
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val lite = VisualTier.current(this) == VisualTier.Tier.LITE
        val release = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            (lite && level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN)
        if (release && !isStarted) {
            AbstractFloatingView.closeOpenViews(this, false, AbstractFloatingView.TYPE_WIDGETS_FULL_SHEET)
        }
    }

    /**
     * A config change this Activity doesn't list in android:configChanges (e.g. system
     * dark/light mode switching, display size/font scale) destroys and recreates it even while
     * the Customize sheet is open. Dismiss any open sheet so its window doesn't outlive the
     * Activity token it was shown on ("WindowLeaked").
     */
    override fun onDestroy() {
        window?.decorView?.removeCallbacks(pendingRecreate)
        window?.decorView?.removeCallbacks(postSyncSystemBars)
        postureUnsub?.invoke()
        postureUnsub = null
        scrollChainUnsub?.invoke()
        scrollChainUnsub = null
        hierarchyChainUnsub?.invoke()
        hierarchyChainUnsub = null
        overlayBlurAnimator?.cancel()
        customizeBlurAnimator?.cancel()
        dotGrid?.cancelAnimations()
        workspace?.removeCallbacks(settlePageVisibility)
        HomeSurfaceVisibility.unregisterHost(window?.decorView)
        prefs.removeListener(prefListener)
        CustomizeSheet.dismissActive()
        com.nothinglauncher.PipCompanionSheet.dismissActive()
        com.nothinglauncher.drawer.DrawerMenuSheet.dismissActive()
        com.nothinglauncher.drawer.SmartClusterSheet.dismissActive()
        com.nothinglauncher.drawer.HiddenVaultSheet.dismissActive()
        com.nothinglauncher.share.ShareSetupSheet.dismissActive()
        NothingShortcuts.dismissActive()
        com.nothinglauncher.mindful.MindfulPauseManager.dismissActive()
        com.nothinglauncher.widgets.HabitMatrixWidget.dismissActive()
        restoreWidgetVisibilityTrackerForDestroy()
        super.onDestroy()
    }

    /**
     * Wallpaper colour hint changes are handled by ThemeManager in Android 16 Launcher3.
     */

    private fun applyBackdrop() {
        appliedBackground = prefs.background
        appliedTier = VisualTier.current(this)
        appliedAccent = prefs.accentPalette
        appliedNightDim = prefs.nightDimDots
        appliedFocus = prefs.focusMode
        appliedHomeMode = com.nothinglauncher.mindful.FocusModes.resolveEffectiveMode(prefs)
        val bg = ContextCompat.getColor(this, R.color.nothing_bg)
        when (prefs.background) {
            NothingPrefs.Background.DOTS,
            NothingPrefs.Background.SILK -> {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                dotGrid = DotGridDrawable.forTier(this)
                window?.setBackgroundDrawable(dotGrid)
            }
            NothingPrefs.Background.BLACK -> {
                dotGrid = null
                window?.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                window?.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
            }
            NothingPrefs.Background.WALLPAPER -> {
                dotGrid = null
                window?.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
                window?.setBackgroundDrawable(ColorDrawable(0))
            }
        }
        dockGlassDark = null
        applyDockGlass()
        syncSystemBarAppearance(force = true)
    }

    private var lastAppliedLightBars: Boolean? = null
    private var lastAppliedDrawerBarsActive: Boolean? = null
    private val postSyncSystemBars = Runnable { syncSystemBarAppearance(force = true) }

    private fun syncSystemBarAppearance(force: Boolean = false) {
        val w = window ?: return
        val isDarkSurface = LiquidGlassDrawable.isNight(this) ||
            prefs.background == NothingPrefs.Background.BLACK
        val lightBars = !isDarkSurface
        val drawerActive = drawerProgress > 0.05f
        if (!force && lastAppliedLightBars == lightBars && lastAppliedDrawerBarsActive == drawerActive) {
            return
        }
        lastAppliedLightBars = lightBars
        lastAppliedDrawerBarsActive = drawerActive
        androidx.core.view.WindowCompat.getInsetsController(w, w.decorView).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
        val flags = if (lightBars) {
            com.android.launcher3.util.SystemUiController.FLAG_LIGHT_STATUS or
                com.android.launcher3.util.SystemUiController.FLAG_LIGHT_NAV
        } else {
            com.android.launcher3.util.SystemUiController.FLAG_DARK_STATUS or
                com.android.launcher3.util.SystemUiController.FLAG_DARK_NAV
        }
        systemUiController?.updateUiState(com.android.launcher3.util.SystemUiController.UI_STATE_BASE_WINDOW, flags)
        // AOSP ScrimView can evaluate a stale dark background color while AllApps is open, and
        // AllAppsTransitionController.setProgress() overwrites UI_STATE_ALL_APPS with nav-only flags.
        systemUiController?.updateUiState(
            com.android.launcher3.util.SystemUiController.UI_STATE_SCRIM_VIEW,
            if (drawerActive) flags else 0
        )
        systemUiController?.updateUiState(
            com.android.launcher3.util.SystemUiController.UI_STATE_ALL_APPS,
            if (drawerActive) flags else 0
        )
    }

    override fun onStateSetEnd(state: LauncherState) {
        super.onStateSetEnd(state)
        window?.decorView?.let { decor ->
            decor.removeCallbacks(postSyncSystemBars)
            decor.post(postSyncSystemBars)
            if (state == LauncherState.NORMAL && decor.isInTouchMode) {
                currentFocus?.clearFocus()
            }
        }
    }

    private fun applyDockGlass() {
        val hs = hotseat ?: return
        val dockIcons = hs.shortcutsAndWidgets ?: return
        if (dockIcons.childCount == 0 || deviceProfile.isVerticalBarLayout) {
            if (dockIcons.background != null) dockIcons.background = null
            dockGlassBg = null
            dockGlassDark = null
            return
        }
        val isDark = LiquidGlassDrawable.isNight(this)
        val existing = dockGlassBg
        if (existing != null && dockGlassDark == isDark && dockIcons.background === existing) {
            return
        }
        val d = resources.displayMetrics.density
        // Concentric 18dp radius keeps outer square/squircle dock icons comfortably inside the pill edges.
        val glass = LiquidGlassDrawable.forDock(this, isDark, 18f * d)
        val inset = InsetDrawable(glass, 0, 0, 0, 0)
        dockGlassDark = isDark
        dockGlassBg = inset
        dockIcons.background = inset
    }

    /** Frame-exact finger tracking from Launcher3's AllAppsTransitionController (60/120Hz). */
    override fun onAllAppsTransition(progress: Float) {
        drawerProgress = progress.coerceIn(0f, 1f)
        if (drawerProgress in 0.03f..0.92f) {
            PipInteractions.notifyGaze(PipInteractions.Scope.HOME, 0f, -drawerProgress)
        } else if (drawerProgress <= 0.01f) {
            PipInteractions.notifyGaze(PipInteractions.Scope.HOME, 0f, 0f)
        }
        syncSystemBarAppearance()
        window?.decorView?.let { decor ->
            decor.removeCallbacks(postSyncSystemBars)
            decor.post(postSyncSystemBars)
        }
        updateBackdropParallax(workspace?.scrollX ?: 0)
        updateOpticalDepth()
    }

    internal fun onEssentialSpaceTransition(progress: Float) {
        spaceProgress = progress.coerceIn(0f, 1f)
        if (spaceProgress > 0.05f) {
            rootView?.setDisallowBackGesture(false)
        }
        updateOpticalDepth()
    }

    internal fun setCustomizeSheetOpen(open: Boolean) {
        customizeBlurAnimator?.cancel()
        val target = if (open) 1f else 0f
        if (!VisualTier.motionAllowed(this)) {
            customizeProgress = target
            updateOpticalDepth()
            return
        }
        customizeBlurAnimator = ValueAnimator.ofFloat(customizeProgress, target).apply {
            duration = if (open) 240L else 190L
            interpolator = android.view.animation.DecelerateInterpolator(2.2f)
            addUpdateListener {
                customizeProgress = it.animatedValue as Float
                updateOpticalDepth()
            }
            start()
        }
    }

    private fun animateFolderBlur(open: Boolean, fromHotseat: Boolean) {
        if (open) folderOpenFromHotseat = fromHotseat
        overlayBlurAnimator?.cancel()
        val target = if (open) 1f else 0f
        if (!VisualTier.motionAllowed(this)) {
            folderProgress = target
            updateOpticalDepth()
            return
        }
        overlayBlurAnimator = ValueAnimator.ofFloat(folderProgress, target).apply {
            duration = if (open) 220L else 180L
            interpolator = android.view.animation.DecelerateInterpolator(2.0f)
            addUpdateListener {
                folderProgress = it.animatedValue as Float
                updateOpticalDepth()
            }
            start()
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun debugOpticalBlurPx(): Pair<Float, Float> = lastWorkspaceBlurPx to lastHotseatBlurPx

    private fun updateOpticalDepth() {
        val motion = VisualTier.motionAllowed(this)
        val tier = VisualTier.current(this)
        val allowBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && motion && tier != VisualTier.Tier.LITE
        val density = resources.displayMetrics.density
        val blurStep = (2f * density).coerceAtLeast(1f)
        val occluded = drawerProgress >= 0.99f || spaceProgress >= 0.99f
        HomeSurfaceVisibility.setWorkspaceVisible(window?.decorView, !occluded)

        val wsDepth = maxOf(drawerProgress, spaceProgress, folderProgress, customizeProgress * 0.72f)
        val hsDepth = maxOf(
            drawerProgress,
            spaceProgress,
            if (folderOpenFromHotseat) 0f else folderProgress,
            customizeProgress * 0.72f
        )

        workspace?.let { ws ->
            val scale = 1f - 0.065f * maxOf(drawerProgress, spaceProgress * 0.65f, folderProgress * 0.35f, customizeProgress * 0.90f)
            val alpha = if (occluded) 0f else (1f - 0.55f * maxOf(drawerProgress, spaceProgress)).coerceIn(0f, 1f)
            ws.scaleX = if (motion) scale else 1f
            ws.scaleY = if (motion) scale else 1f
            ws.alpha = alpha
            val rawBlur = if (allowBlur && !occluded) wsDepth * 22f * density else 0f
            val targetBlurPx = if (rawBlur >= 1f) kotlin.math.round(rawBlur / blurStep) * blurStep else 0f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && targetBlurPx != lastWorkspaceBlurPx) {
                lastWorkspaceBlurPx = targetBlurPx
                ws.setRenderEffect(
                    if (targetBlurPx >= 1f) RenderEffect.createBlurEffect(targetBlurPx, targetBlurPx, Shader.TileMode.CLAMP)
                    else null
                )
            }
        }

        hotseat?.let { hs ->
            val hsScale = 1f - 0.055f * customizeProgress
            hs.scaleX = if (motion) hsScale else 1f
            hs.scaleY = if (motion) hsScale else 1f
            val hsAlpha = if (occluded) 0f else (1f - maxOf(drawerProgress, spaceProgress)).coerceIn(0f, 1f)
            hs.alpha = hsAlpha
            val rawBlur = if (allowBlur && !occluded) hsDepth * 18f * density else 0f
            val targetBlurPx = if (rawBlur >= 1f) kotlin.math.round(rawBlur / blurStep) * blurStep else 0f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && targetBlurPx != lastHotseatBlurPx) {
                lastHotseatBlurPx = targetBlurPx
                hs.setRenderEffect(
                    if (targetBlurPx >= 1f) RenderEffect.createBlurEffect(targetBlurPx, targetBlurPx, Shader.TileMode.CLAMP)
                    else null
                )
            }
        }
        pipStage?.setOpticalDepth(drawerProgress, spaceProgress, customizeProgress, folderProgress)
    }

    private fun mountPipStageOverlay() {
        val dl = dragLayer ?: return
        if (pipStage != null && pipStage?.parent === dl) return
        val stage = layoutInflater.inflate(R.layout.pip_stage_overlay, dl, false) as? PipStageOverlay ?: return
        val scrimView = dl.findViewById<View?>(com.android.launcher3.R.id.scrim_view)
        val insertIdx = if (scrimView != null) dl.indexOfChild(scrimView).coerceAtLeast(0) else dl.childCount
        dl.addView(
            stage,
            insertIdx,
            com.android.launcher3.views.BaseDragLayer.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply {
                ignoreInsets = true
            }
        )
        pipStage = stage
    }

    @androidx.annotation.VisibleForTesting
    internal fun pipStageForTests(): PipStageOverlay? = pipStage

    private fun applyCaffeineFlag() {
        if (prefs.caffeineEnabled) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun repositionHotseatStack() {
        val hs = hotseat ?: return
        val dockIcons = hs.shortcutsAndWidgets ?: return
        val pill = hs.qsb ?: return
        if (deviceProfile.isVerticalBarLayout || deviceProfile.isQsbInline) {
            dockIcons.translationY = 0f
            pill.translationY = 0f
            return
        }
        hs.clipChildren = false
        hs.clipToPadding = false
        if (dockIcons.height <= 0 || hs.height <= 0) return
        val d = resources.displayMetrics.density
        // Swap AOSP's Dock-above-QSB stack cleanly via GPU translationY so the grounded Dock sits
        // at the bottom edge above the gesture bar and the compact centered Search pill hovers 12dp above it.
        val dockBottomAnchor = if (pill.bottom > dockIcons.bottom) pill.bottom else hs.height - hs.paddingBottom
        val dockTy = (dockBottomAnchor - dockIcons.bottom).toFloat()
        if (dockIcons.translationY != dockTy) dockIcons.translationY = dockTy
        if (pill.height > 0) {
            val gapPx = (12f * d).toInt()
            val pillTargetBottom = dockIcons.top + dockIcons.translationY - gapPx
            val pillTy = pillTargetBottom - pill.bottom
            if (pill.translationY != pillTy) pill.translationY = pillTy
        }
    }

    private fun wireWorkspaceInteractions() {
        hotseat?.let { hs ->
            hs.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                repositionHotseatStack()
            }
            hs.shortcutsAndWidgets?.let { dockIcons ->
                var lastCount = dockIcons.childCount
                var posted = false
                dockIcons.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                    repositionHotseatStack()
                    val count = dockIcons.childCount
                    val glassMismatch = (count > 0 && !deviceProfile.isVerticalBarLayout) != (dockGlassBg != null)
                    if ((count != lastCount || glassMismatch) && !posted) {
                        lastCount = count
                        posted = true
                        dockIcons.post {
                            posted = false
                            if (isDestroyed) return@post
                            applyDockGlass()
                            repositionHotseatStack()
                            for (i in 0 until dockIcons.childCount) {
                                when (val c = dockIcons.getChildAt(i)) {
                                    is BubbleTextView -> c.setTextVisibility(false)
                                    is FolderIcon -> c.setTextVisible(false)
                                }
                            }
                        }
                    }
                }
            }
        }
        scrollChainUnsub?.invoke()
        scrollChainUnsub = workspace?.let { ws ->
            com.nothinglauncher.core.LauncherBridge.addScrollListener(ws) { _, scrollX, _, _, _ ->
                updateBackdropParallax(scrollX)
                val dx = scrollX - lastWorkspaceScrollX
                lastWorkspaceScrollX = scrollX
                if (dx != 0) {
                    val pages = (ws.childCount - 1).coerceAtLeast(1)
                    val maxScroll = ws.width * pages
                    val atEdge = scrollX <= 0 || scrollX >= maxScroll
                    pipStage?.onWorkspaceScroll(dx.toFloat(), atEdge)
                    PipInteractions.notifyScroll(
                        PipInteractions.Scope.HOME,
                        dx = dx.toFloat(),
                        dy = 0f,
                        fast = abs(dx) > 70
                    )
                }
                HomeSurfaceVisibility.setActivePage(window?.decorView, -1)
                ws.removeCallbacks(settlePageVisibility)
                ws.postDelayed(settlePageVisibility, 140L)
            }
        }
        hierarchyChainUnsub?.invoke()
        hierarchyChainUnsub = dragLayer?.let { dl ->
            com.nothinglauncher.core.LauncherBridge.addHierarchyListener(dl, object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(parent: View?, child: View?) {
                    when (child) {
                        is com.android.launcher3.folder.Folder -> {
                            val isNight = LiquidGlassDrawable.isNight(this@NothingLauncher)
                            val d = resources.displayMetrics.density
                            child.background = LiquidGlassDrawable.forCard(this@NothingLauncher, isNight, 30f * d)
                            val fromDock = child.info?.container == LauncherSettings.Favorites.CONTAINER_HOTSEAT
                            animateFolderBlur(true, fromHotseat = fromDock)
                            child.post {
                                if (!child.isAttachedToWindow) return@post
                                child.getLocationOnScreen(dragScreenLoc)
                                pipStage?.onFolderOverlayChanged(
                                    open = true,
                                    targetX = dragScreenLoc[0] + child.width * 0.5f,
                                    targetY = dragScreenLoc[1] + child.height * 0.5f
                                )
                            }
                        }
                        is com.android.launcher3.popup.PopupContainerWithArrow<*> -> {
                            val isNight = LiquidGlassDrawable.isNight(this@NothingLauncher)
                            val d = resources.displayMetrics.density
                            child.background = LiquidGlassDrawable.forCard(this@NothingLauncher, isNight, 24f * d)
                            animateFolderBlur(true, fromHotseat = false)
                            child.post {
                                if (!child.isAttachedToWindow) return@post
                                child.getLocationOnScreen(dragScreenLoc)
                                pipStage?.onFolderOverlayChanged(
                                    open = true,
                                    targetX = dragScreenLoc[0] + child.width * 0.5f,
                                    targetY = dragScreenLoc[1] + child.height * 0.5f
                                )
                            }
                        }
                    }
                }

                override fun onChildViewRemoved(parent: View?, child: View?) {
                    if (child is com.android.launcher3.folder.Folder ||
                        child is com.android.launcher3.popup.PopupContainerWithArrow<*>
                    ) {
                        val stillOpen = (0 until dl.childCount).any { i ->
                            val c = dl.getChildAt(i)
                            c is com.android.launcher3.folder.Folder ||
                                c is com.android.launcher3.popup.PopupContainerWithArrow<*>
                        }
                        if (!stillOpen) {
                            animateFolderBlur(false, fromHotseat = false)
                            pipStage?.onFolderOverlayChanged(open = false, targetX = 0f, targetY = 0f)
                        }
                    }
                }
            })
        }
        stateManager.addStateListener(object : StateManager.StateListener<LauncherState> {
            override fun onStateTransitionStart(toState: LauncherState) {
                if (toState == LauncherState.NORMAL && spaceProgress <= 0f) {
                    updateOpticalDepth()
                }
            }

            override fun onStateTransitionComplete(finalState: LauncherState) {
                drawerProgress = if (finalState == LauncherState.ALL_APPS) 1f else 0f
                updateBackdropParallax(workspace?.scrollX ?: 0)
                updateOpticalDepth()
                if (finalState == LauncherState.NORMAL) {
                    applyHomeLabelsVisibility()
                    refreshSearchPillVisibility()
                    applyDockGlass()
                } else if (finalState == LauncherState.ALL_APPS) {
                    refreshDrawerHeader()
                    refreshHiddenApps()
                }
            }
        })
    }

    private fun updateBackdropParallax(scrollX: Int) {
        val grid = dotGrid ?: return
        val ws = workspace ?: return
        val pages = (ws.childCount - 1).coerceAtLeast(1)
        val totalW = (ws.width * pages).coerceAtLeast(1)
        val fractionX = ((scrollX.toFloat() / totalW) * 2f - 1f).coerceIn(-1f, 1f)
        grid.setParallax(fractionX, drawerProgress)
    }

    fun refreshHiddenApps() {
        (appsView as? NothingAllAppsContainerView)?.applyHiddenFilter()
    }

    fun refreshBackdropPublic() = applyBackdrop()

    fun refreshDrawerHeaderPublic() = refreshDrawerHeader()

    private fun refreshDrawerHeader() {
        val av = appsView ?: return
        val cached = cachedDrawerHeaderRef?.get()
        val header = if (cached != null && cached.isAttachedToWindow) {
            cached
        } else {
            findFirstView(av, DrawerHeader::class.java)?.also {
                cachedDrawerHeaderRef = java.lang.ref.WeakReference(it)
            }
        }
        header?.refresh()
    }

    private fun refreshSearchPillVisibility() {
        val hs = hotseat ?: return
        val cached = cachedSearchPillRef?.get()
        val pill = if (cached != null && cached.isAttachedToWindow) {
            cached
        } else {
            findFirstView(hs, HotseatSearchPill::class.java)?.also {
                cachedSearchPillRef = java.lang.ref.WeakReference(it)
            }
        }
        pill?.refreshVisibility()
        pill?.refreshAccent()
        repositionHotseatStack()
    }

    private fun applyHomeLabelsVisibility() {
        val visible = !prefs.hideHomeLabels && !com.nothinglauncher.mindful.FocusModes.shouldCalmLabels(prefs)
        fun applyContainer(vg: ViewGroup?, targetVisible: Boolean) {
            if (vg == null) return
            for (i in 0 until vg.childCount) {
                when (val child = vg.getChildAt(i)) {
                    is BubbleTextView -> child.setTextVisibility(targetVisible)
                    is FolderIcon -> child.setTextVisible(targetVisible)
                }
            }
        }
        // Dock icons share compact cell height with no label room (matches AOSP CellLayout).
        hotseat?.shortcutsAndWidgets?.let { applyContainer(it, false) }
        val ws = workspace ?: return
        for (p in 0 until ws.childCount) {
            val cell = ws.getChildAt(p) as? ViewGroup ?: continue
            for (c in 0 until cell.childCount) {
                val shortcuts = cell.getChildAt(c) as? ViewGroup ?: continue
                applyContainer(shortcuts, visible)
            }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun <T : View> findFirstView(root: View, cls: Class<T>): T? {
        if (cls.isInstance(root)) return root as T
        if (root !is ViewGroup) return null
        for (i in 0 until root.childCount) {
            val found = findFirstView(root.getChildAt(i), cls)
            if (found != null) return found
        }
        return null
    }

    override fun createTouchControllers(): Array<TouchController> {
        val base = super.createTouchControllers()
        val guardedBase = base.map { PipGuardedTouchController(it) }
        if (guardedBase.isEmpty()) return arrayOf(HomeGestureController())
        return Array(guardedBase.size + 1) { i ->
            when {
                i == 0 -> guardedBase[0]
                i == 1 -> HomeGestureController()
                else -> guardedBase[i - 1]
            }
        }
    }

    private fun isPointOverPipStage(ev: MotionEvent): Boolean =
        isInState(LauncherState.NORMAL) &&
            AbstractFloatingView.getTopOpenView(this) == null &&
            essentialOverlay?.isShown != true &&
            !dragController.isDragging &&
            pipStage?.isTouchTargetHit(ev.rawX, ev.rawY) == true

    private inner class PipGuardedTouchController(
        private val delegate: TouchController
    ) : TouchController {
        private var ignoringForPip = false

        override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
            val action = ev.actionMasked
            if (action == MotionEvent.ACTION_DOWN) {
                ignoringForPip = isPointOverPipStage(ev)
            }
            if (ignoringForPip) {
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    ignoringForPip = false
                }
                return false
            }
            val handled = delegate.onControllerInterceptTouchEvent(ev)
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                ignoringForPip = false
            }
            return handled
        }

        override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
            if (ignoringForPip) {
                if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                    ignoringForPip = false
                }
                return false
            }
            return delegate.onControllerTouchEvent(ev)
        }
    }

    override fun initDragController() {
        mDragController = object : com.android.launcher3.dragndrop.LauncherDragController(this@NothingLauncher) {
            override fun startDrag(
                drawable: android.graphics.drawable.Drawable?,
                view: View?,
                originalView: com.android.launcher3.dragndrop.DraggableView?,
                dragLayerX: Int,
                dragLayerY: Int,
                source: com.android.launcher3.DragSource?,
                dragInfo: ItemInfo?,
                dragRegion: android.graphics.Rect?,
                initialDragViewScale: Float,
                dragViewScaleOnDrop: Float,
                options: com.android.launcher3.dragndrop.DragOptions?
            ): com.android.launcher3.dragndrop.DragView<com.android.launcher3.Launcher>? {
                if (prefs.lockHomeLayout && (source === workspace || source === hotseat || source is com.android.launcher3.folder.Folder)) {
                    Tactile.tick(dragLayer)
                    android.widget.Toast.makeText(
                        this@NothingLauncher,
                        R.string.nt_lock_home_blocked,
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    return null
                }
                @Suppress("UNCHECKED_CAST")
                return super.startDrag(
                    drawable,
                    view,
                    originalView,
                    dragLayerX,
                    dragLayerY,
                    source,
                    dragInfo,
                    dragRegion,
                    initialDragViewScale,
                    dragViewScaleOnDrop,
                    options
                ) as? com.android.launcher3.dragndrop.DragView<com.android.launcher3.Launcher>
            }

            override fun handleMoveEvent(x: Int, y: Int) {
                super.handleMoveEvent(x, y)
                val dl = dragLayer ?: return
                dl.getLocationOnScreen(dragScreenLoc)
                val cachedBar = dropTargetBarRef?.get()
                val dropBar = if (cachedBar != null && cachedBar.isAttachedToWindow) {
                    cachedBar
                } else {
                    dl.findViewById<View?>(com.android.launcher3.R.id.drop_target_bar)?.also {
                        dropTargetBarRef = java.lang.ref.WeakReference(it)
                    }
                }
                val overDanger = dropBar != null &&
                    dropBar.isShown &&
                    x in dropBar.left..dropBar.right &&
                    y in dropBar.top..dropBar.bottom
                pipStage?.onDragMove(
                    rawX = dragScreenLoc[0] + x.toFloat(),
                    rawY = dragScreenLoc[1] + y.toFloat(),
                    overDangerBar = overDanger
                )
            }
        }
        mDragController.addDragListener(object : com.android.launcher3.dragndrop.DragController.DragListener {
            override fun onDragStart(
                dragObject: com.android.launcher3.DropTarget.DragObject,
                options: com.android.launcher3.dragndrop.DragOptions
            ) {
                activeDragObj = dragObject
                pipStage?.onDragSessionStart()
            }

            override fun onDragEnd() {
                val dropped = activeDragObj?.let { !it.cancelled } == true
                activeDragObj = null
                pipStage?.onDragSessionEnd(dropped)
            }
        })
    }

    override fun bindInflatedItems(
        shortcuts: List<android.util.Pair<ItemInfo, View>>,
        boundAnim: android.animation.AnimatorSet?
    ) {
        val safe = ArrayList<android.util.Pair<ItemInfo, View>>(shortcuts.size)
        for (pair in shortcuts) {
            val item = pair.first ?: continue
            val view = pair.second ?: continue
            if (view.tag == null) {
                view.tag = item
            }
            safe += android.util.Pair.create(item, view)
        }
        super.bindInflatedItems(safe, boundAnim)
    }

    override fun refreshAndBindWidgetsForPackageUser(packageUser: com.android.launcher3.util.PackageUserKey?) {
        com.android.launcher3.uioverrides.plugins.NothingPluginManagerWrapper.tryReconnect(this)
        super.refreshAndBindWidgetsForPackageUser(packageUser)
    }

    override fun getSupportedShortcuts(itemInfo: ItemInfo): Stream<SystemShortcut.Factory<*>> {
        @Suppress("UNCHECKED_CAST")
        return Stream.concat(
            super.getSupportedShortcuts(itemInfo) as Stream<SystemShortcut.Factory<*>>,
            Stream.of(
                NothingShortcuts.TOGGLE_MINDFUL,
                NothingShortcuts.CHANGE_ICON,
                NothingShortcuts.RENAME_APP,
                NothingShortcuts.HIDE_IN_VAULT
            )
        )
    }

    override fun startActivitySafely(v: View?, intent: Intent?, item: ItemInfo?): RunnableList? =
        startActivitySafelyInternal(v, intent, item, bypassMindful = false)

    private fun startActivitySafelyInternal(
        v: View?,
        intent: Intent?,
        item: ItemInfo?,
        bypassMindful: Boolean
    ): RunnableList? {
        val targetComp = intent?.component ?: item?.targetComponent
        val targetPkg = targetComp?.packageName ?: intent?.`package`
        if (!bypassMindful &&
            targetPkg != null &&
            com.nothinglauncher.mindful.MindfulPauseManager.shouldIntercept(this, targetPkg, consumeBypass = hasBeenResumed())
        ) {
            val appLabel = item?.title?.toString()?.takeIf { it.isNotBlank() } ?: run {
                try {
                    packageManager.getApplicationLabel(packageManager.getApplicationInfo(targetPkg, 0)).toString()
                } catch (_: Throwable) {
                    targetPkg.substringAfterLast('.')
                }
            }
            com.nothinglauncher.mindful.MindfulPauseManager.showPauseSheet(this, appLabel, targetPkg) {
                if (!isFinishing && !isDestroyed) {
                    com.nothinglauncher.mindful.MindfulPauseManager.consumeBypassIfValid(targetPkg)
                    startActivitySafelyInternal(v, intent, item, bypassMindful = true)
                }
            }
            return null
        }
        val list = super.startActivitySafely(v, intent, item)
        if (list != null) {
            val comp = intent?.component ?: item?.targetComponent
            if (comp != null && comp.packageName != packageName) {
                prefs.recordAppLaunch(comp.flattenToString())
                refreshDrawerHeader()
                if (v != null && v.isAttachedToWindow) {
                    v.getLocationOnScreen(dragScreenLoc)
                    pipStage?.onAppLaunching(
                        dragScreenLoc[0] + v.width * 0.5f,
                        dragScreenLoc[1] + v.height * 0.5f
                    )
                }
                PipInteractions.notifyWink()
            }
        }
        return list
    }

    /** Long-press on empty home: the Appearance sheet instead of the stock menu. */
    override fun showDefaultOptions(x: Float, y: Float) {
        CustomizeSheet.show(this)
    }

    override fun finishBindingItems(pagesBoundFirst: IntSet?) {
        super.finishBindingItems(pagesBoundFirst)
        if (!prefs.defaultTilesPlaced && placeDefaultTiles()) prefs.defaultTilesPlaced = true
        applyHomeLabelsVisibility()
        refreshSearchPillVisibility()
        applyDockGlass()
        refreshHiddenApps()
    }

    private fun executeGestureAction(action: NothingPrefs.GestureAction) {
        when (action) {
            NothingPrefs.GestureAction.NONE -> Unit
            NothingPrefs.GestureAction.NOTIFICATIONS -> Intents.expandNotifications(this)
            NothingPrefs.GestureAction.SEARCH -> {
                val edit = appsView?.searchUiManager?.editText
                if (edit != null) {
                    if (isInState(LauncherState.ALL_APPS) && edit.isShown) {
                        edit.requestFocus()
                        edit.showKeyboard()
                    } else {
                        val listener = object : StateManager.StateListener<LauncherState> {
                            override fun onStateTransitionComplete(finalState: LauncherState) {
                                stateManager.removeStateListener(this)
                                if (finalState == LauncherState.ALL_APPS && edit.isAttachedToWindow) {
                                    edit.post {
                                        if (edit.isAttachedToWindow && isInState(LauncherState.ALL_APPS)) {
                                            edit.requestFocus()
                                            edit.showKeyboard()
                                        }
                                    }
                                }
                            }
                        }
                        stateManager.addStateListener(listener)
                        stateManager.goToState(LauncherState.ALL_APPS, true)
                    }
                } else {
                    stateManager.goToState(LauncherState.ALL_APPS, true)
                }
            }
            NothingPrefs.GestureAction.ESSENTIAL_SPACE -> openEssentialSpace()
            NothingPrefs.GestureAction.DESK_HUD -> DeskHudActivity.launch(this)
            NothingPrefs.GestureAction.CUSTOMIZE -> CustomizeSheet.show(this)
            NothingPrefs.GestureAction.VAULT -> HiddenVaultSheet.openWithAuth(this) { refreshHiddenApps() }
            NothingPrefs.GestureAction.LOCK_SCREEN -> {
                if (!NothingLockAccessibilityService.lockScreenNow()) {
                    Sheets.showConfirm(
                        this,
                        R.string.nt_lock_permission_title,
                        R.string.nt_lock_permission_body,
                        R.string.nt_status_enable
                    ) {
                        Intents.openAccessibilitySettings(this)
                    }
                }
            }
        }
    }

    private inner class HomeGestureController : TouchController {

        private val slop = ViewConfiguration.get(this@NothingLauncher).scaledTouchSlop.toFloat()
        private var downX = 0f
        private var downY = 0f
        private var sawDownWhileReady = false
        private var intercepted = false
        private var ignoringPip = false
        private var activeAction: NothingPrefs.GestureAction? = null
        private var doubleTapArmed = false

        private val gestureDetector = GestureDetector(
            this@NothingLauncher,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    if (sawDownWhileReady && isHomeReady() && isEmptyWorkspacePoint(e.rawX.toInt(), e.rawY.toInt())) {
                        dotGrid?.triggerRipple(e.rawX, e.rawY)
                        pipStage?.onEmptyCanvasTap(e.rawX, e.rawY)
                        PipInteractions.notifyLookAtScreen(PipInteractions.Scope.HOME, e.rawX, e.rawY, true)
                        PipInteractions.notifyNod(PipInteractions.Scope.HOME)
                    }
                    return false
                }

                override fun onDoubleTapEvent(e: MotionEvent): Boolean {
                    val act = prefs.doubleTapAction
                    if (act == NothingPrefs.GestureAction.NONE) return false
                    when (e.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            doubleTapArmed = sawDownWhileReady &&
                                isHomeReady() &&
                                isEmptyWorkspacePoint(e.rawX.toInt(), e.rawY.toInt())
                            return doubleTapArmed
                        }
                        MotionEvent.ACTION_UP -> {
                            if (doubleTapArmed && isHomeReady() && isEmptyWorkspacePoint(e.rawX.toInt(), e.rawY.toInt())) {
                                doubleTapArmed = false
                                Tactile.tick(dragLayer)
                                executeGestureAction(act)
                                return true
                            }
                            doubleTapArmed = false
                        }
                        MotionEvent.ACTION_CANCEL -> doubleTapArmed = false
                    }
                    return false
                }
            }
        )

        private val scaleDetector = ScaleGestureDetector(
            this@NothingLauncher,
            object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
                override fun onScale(detector: ScaleGestureDetector): Boolean {
                    val act = prefs.pinchAction
                    if (sawDownWhileReady &&
                        act != NothingPrefs.GestureAction.NONE &&
                        isHomeReady() &&
                        detector.scaleFactor < 0.88f
                    ) {
                        intercepted = true
                        activeAction = act
                        return true
                    }
                    return false
                }
            }
        )

        override fun onControllerInterceptTouchEvent(ev: MotionEvent): Boolean {
            if (!isHomeReady()) {
                sawDownWhileReady = false
                doubleTapArmed = false
                intercepted = false
                ignoringPip = false
                activeAction = null
                return false
            }
            val action = ev.actionMasked
            if (action == MotionEvent.ACTION_DOWN) {
                ignoringPip = isPointOverPipStage(ev)
                sawDownWhileReady = !ignoringPip
            }
            if (ignoringPip) {
                intercepted = false
                activeAction = null
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    ignoringPip = false
                    sawDownWhileReady = false
                }
                return false
            }
            if (gestureDetector.onTouchEvent(ev)) {
                intercepted = true
                activeAction = null
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    intercepted = false
                    sawDownWhileReady = false
                }
                return true
            }
            if (!sawDownWhileReady) return false
            scaleDetector.onTouchEvent(ev)
            when (action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX
                    downY = ev.rawY
                    intercepted = false
                    activeAction = null
                }
                MotionEvent.ACTION_MOVE -> {
                    if (intercepted && activeAction != null) return true
                    val dy = ev.rawY - downY
                    val dx = ev.rawX - downX
                    val downAct = prefs.swipeDownAction
                    if (downAct != NothingPrefs.GestureAction.NONE &&
                        ev.pointerCount == 1 &&
                        dy > slop * 1.4f &&
                        abs(dy) > abs(dx) * 1.5f &&
                        !isOverVerticallyScrollableWidget(ev.rawX.toInt(), ev.rawY.toInt())
                    ) {
                        intercepted = true
                        activeAction = downAct
                        return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    sawDownWhileReady = false
                    if (intercepted) {
                        val pending = activeAction
                        intercepted = false
                        activeAction = null
                        if (ev.actionMasked == MotionEvent.ACTION_UP && pending != null) {
                            Tactile.tick(dragLayer)
                            executeGestureAction(pending)
                        }
                        return true
                    }
                }
            }
            return intercepted
        }

        override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
            scaleDetector.onTouchEvent(ev)
            when (ev.actionMasked) {
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val pending = activeAction
                    intercepted = false
                    sawDownWhileReady = false
                    doubleTapArmed = false
                    activeAction = null
                    if (ev.actionMasked == MotionEvent.ACTION_UP && pending != null) {
                        Tactile.tick(dragLayer)
                        executeGestureAction(pending)
                    }
                }
            }
            return true
        }

        private fun isHomeReady(): Boolean =
            isInState(LauncherState.NORMAL) &&
                AbstractFloatingView.getTopOpenView(this@NothingLauncher) == null &&
                essentialOverlay?.isShown != true &&
                !dragController.isDragging

        private fun isEmptyWorkspacePoint(rawX: Int, rawY: Int): Boolean {
            if (pipStage?.isTouchTargetHit(rawX.toFloat(), rawY.toFloat()) == true) return false
            val hs = hotseat
            if (hs != null && hitContains(hs, rawX, rawY)) return false
            val ws = workspace ?: return false
            val indices = ws.visiblePageIndices
            for (pageIndex in indices) {
                val page = ws.getChildAt(pageIndex) as? ViewGroup ?: continue
                for (c in 0 until page.childCount) {
                    val shortcuts = page.getChildAt(c) as? ViewGroup ?: continue
                    for (i in 0 until shortcuts.childCount) {
                        if (hitContains(shortcuts.getChildAt(i), rawX, rawY)) return false
                    }
                }
            }
            return true
        }

        private fun isOverVerticallyScrollableWidget(rawX: Int, rawY: Int): Boolean {
            val ws = workspace ?: return false
            val indices = ws.visiblePageIndices
            for (pageIndex in indices) {
                val page = ws.getChildAt(pageIndex) as? ViewGroup ?: continue
                for (c in 0 until page.childCount) {
                    val shortcuts = page.getChildAt(c) as? ViewGroup ?: continue
                    for (i in 0 until shortcuts.childCount) {
                        val child = shortcuts.getChildAt(i)
                        if (hitContains(child, rawX, rawY) && canScrollUpRecursive(child)) return true
                    }
                }
            }
            return false
        }

        private fun canScrollUpRecursive(view: View): Boolean {
            if (view.canScrollVertically(-1)) return true
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    if (canScrollUpRecursive(view.getChildAt(i))) return true
                }
            }
            return false
        }

        private val tmpLoc = IntArray(2)
        private val tmpRect = Rect()

        private fun hitContains(v: View, rawX: Int, rawY: Int): Boolean {
            if (!v.isVisible) return false
            v.getLocationOnScreen(tmpLoc)
            tmpRect.set(tmpLoc[0], tmpLoc[1], tmpLoc[0] + v.width, tmpLoc[1] + v.height)
            return tmpRect.contains(rawX, rawY)
        }
    }

    /**
     * First run: the v10 home - LED clock on top, battery & date below (if the cells are free).
     *
     * Returns false (so it is retried on the next bind) only when Launcher3 hasn't registered
     * the Not a Thing elements: CustomWidgetManager skips them while the system's widget
     * provider list is still empty, which can happen right after install. The flag used to be
     * set before trying, so that case silently lost the default home for good. Occupied cells
     * (e.g. a restored layout) still count as done.
     */
    private fun placeDefaultTiles(): Boolean {
        com.android.launcher3.uioverrides.plugins.NothingPluginManagerWrapper.tryReconnect(this)
        val screen = workspace.getScreenWithId(0) ?: return false
        val widgets = CustomWidgetManager.INSTANCE.get(this)
        fun provider(widget: Class<*>) = widgets.getWidgetProvider(
            ComponentName(packageName, LauncherAppWidgetProviderInfo.CLS_CUSTOM_WIDGET_PREFIX + widget.name)
        )
        val clockInfo = provider(ClockWidget::class.java) ?: return false
        // Guard against blank placeholder infos created before plugins finished connecting.
        if (clockInfo.icon != R.mipmap.ic_launcher) return false
        val cols = deviceProfile.inv.numColumns
        val rows = deviceProfile.inv.numRows
        fun placeAt(widget: Class<*>, col: Int, row: Int, spanX: Int, spanY: Int) {
            if (col + spanX > cols || row + spanY > rows || !screen.isRegionVacant(col, row, spanX, spanY)) return
            val info = provider(widget) ?: return
            addPendingItem(
                PendingAddWidgetInfo(info, LauncherSettings.Favorites.CONTAINER_DESKTOP),
                LauncherSettings.Favorites.CONTAINER_DESKTOP, 0, intArrayOf(col, row), spanX, spanY
            )
        }
        if (cols >= 6 && rows >= 4) {
            // Big-screen v28.0 canvas: frameless Hero top-left + calm right contextual column.
            placeAt(ClockWidget::class.java, 0, 0, 4, 2)
            placeAt(WeatherWidget::class.java, 4, 0, cols - 4, 2)
            placeAt(DeskBriefingWidget::class.java, 4, 2, cols - 4, 2)
        } else {
            // Phone v28.0 canvas: single frameless Hero with zero duplicate boxed date/battery cards.
            placeAt(ClockWidget::class.java, 0, 0, cols, 2)
        }
        // Adding goes through the drag & drop path, which opens a resize frame on the last tile.
        AbstractFloatingView.closeOpenViews(this, false, AbstractFloatingView.TYPE_WIDGET_RESIZE_FRAME)
        return true
    }
}
