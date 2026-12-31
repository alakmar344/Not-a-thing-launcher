package com.nothinglauncher.home

import android.Manifest
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Display
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.core.view.isVisible
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.BubbleTextView
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherSettings
import com.android.launcher3.LauncherState
import com.android.launcher3.folder.Folder
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.popup.PopupContainerWithArrow
import com.android.launcher3.popup.SystemShortcut
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.util.IntSet
import com.android.launcher3.util.RunnableList
import com.android.launcher3.util.TouchController
import com.android.systemui.plugins.shared.LauncherOverlayManager
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DotMatrixClockView
import com.nothinglauncher.Intents
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.MediaSessionRepository
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipCompanionSheet
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.WeatherRepository
import com.nothinglauncher.core.DevicePostureManager
import com.nothinglauncher.core.LauncherBridge
import com.nothinglauncher.core.LauncherStateStore
import com.nothinglauncher.drawer.DrawerMenuSheet
import com.nothinglauncher.drawer.HiddenVaultSheet
import com.nothinglauncher.drawer.NothingAllAppsContainerView
import com.nothinglauncher.drawer.SmartClusterSheet
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.mindful.FocusModes
import com.nothinglauncher.mindful.MindfulPauseManager
import com.nothinglauncher.perf.HomeSurfaceVisibility
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.pip.PipStageOverlay
import com.nothinglauncher.share.ShareSetupSheet
import com.nothinglauncher.space.EssentialSpaceOverlay
import com.nothinglauncher.widgets.HabitMatrixWidget
import java.lang.ref.WeakReference
import java.util.stream.Stream
import kotlin.math.abs

/**
 * Stock Launcher3 shell wired to Not a Thing V0 controllers:
 * - [HomeAppearanceController]: backdrop, dock translucent satin chrome, bar contrast & overlay blur.
 * - [HomeBarInsetsController]: grounded Hotseat dock/Search pill stack & cached header lookups.
 * - [HomeShortcutController]: gestures, keyboard shortcuts, Mindful Pause gate & launch recording.
 * - [HomeWidgetRecoveryController]: API 36.1 visibility-tracker guard & first-run tile placement.
 */
class NothingLauncher : Launcher() {

    private companion object {
        const val POWER_ON_AFTER_MS = 5 * 60_000L
        const val REQ_RECORD_AUDIO = 1305
    }

    private val prefs by lazy { NothingPrefs.get(this) }
    private val appearance by lazy { HomeAppearanceController(this, prefs) }
    private val barInsets by lazy { HomeBarInsetsController(this) }
    private val shortcuts by lazy { HomeShortcutController(this, prefs) }
    private val widgetRecovery by lazy { HomeWidgetRecoveryController(this) }

    private var essentialOverlay: EssentialSpaceOverlay? = null
    private var appliedDrawerMode: NothingPrefs.DrawerLayoutMode? = null
    private var lastWorkspaceScrollX = 0
    private var isResumedState = false
    private var pausedAt = 0L
    private var pipStage: PipStageOverlay? = null
    private var activeDragObj: com.android.launcher3.DropTarget.DragObject? = null
    private val dragScreenLoc = IntArray(2)
    private var postureUnsub: (() -> Unit)? = null
    private var scrollChainUnsub: (() -> Unit)? = null
    private var hierarchyChainUnsub: (() -> Unit)? = null
    private var dropTargetBarRef: WeakReference<View>? = null
    private var lastConfigWidthDp = -1
    private var lastConfigHeightDp = -1
    private var lastConfigNight = -1
    private var lastBootSnap: com.nothinglauncher.core.data.BootPrefs.BootSnapshot? = null

    val batchEdit = BatchEditController()
    private var batchDialog: android.app.Dialog? = null

    private val bootPrefListener: (com.nothinglauncher.core.data.BootPrefs.BootSnapshot) -> Unit = { snap ->
        val prev = lastBootSnap
        lastBootSnap = snap
        window?.decorView?.post {
            if (isDestroyed) return@post
            appearance.applyDockGlass(forceRefresh = true)
            workspace?.invalidate()
            invalidateFolderIcons()
            AccentTheme.notifyThemeChanged()
            val iconTintChanged = prev != null && (
                prev.wallpaperTintIcons != snap.wallpaperTintIcons ||
                    (snap.wallpaperTintIcons &&
                        (prev.accentHueDeg != snap.accentHueDeg || prev.accentIntensityPct != snap.accentIntensityPct))
                )
            if (iconTintChanged) {
                NothingIconLogic.refreshAll(this)
            }
        }
    }

    // Kept as a field on NothingLauncher for V27_1CrashFixTest reflection parity.
    private var disabledVisibilityTracker: Any? = null

    private val settlePageVisibility = Runnable {
        HomeSurfaceVisibility.setActivePage(window?.decorView, workspace?.currentPage ?: -1)
        pipStage?.onWorkspacePageSettled()
    }

    private val pendingRecreate = Runnable {
        if (isResumedState && !isFinishing &&
            appearance.appliedBackground != null &&
            (appearance.appliedBackground != prefs.background || appearance.appliedTier != VisualTier.current(this))
        ) {
            recreate()
        }
    }

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            NothingPrefs.K_CAFFEINE -> appearance.applyCaffeineFlag()
            NothingPrefs.K_HIDE_HOME_LABELS -> appearance.applyHomeLabelsVisibility()
            "folder_layout_v0" -> invalidateFolderIcons()
            NothingPrefs.K_HOME_MODE,
            NothingPrefs.K_AUTO_SCHEDULE_MODES,
            NothingPrefs.K_ULTRA_ECO -> {
                appearance.applyBackdrop()
                appearance.applyHomeLabelsVisibility()
                barInsets.refreshDrawerHeader()
                barInsets.refreshSearchPillVisibility()
                pipStage?.refreshFromPrefs(reposition = false)
                AccentTheme.notifyThemeChanged()
            }
            NothingPrefs.K_SHOW_SEARCH_PILL -> barInsets.refreshSearchPillVisibility()
            NothingPrefs.K_HIDDEN_PACKAGES -> {
                refreshHiddenApps()
                barInsets.refreshDrawerHeader()
            }
            NothingPrefs.K_CUSTOM_LABELS -> {
                barInsets.refreshDrawerHeader()
                (appsView as? NothingAllAppsContainerView)?.refreshDrawerLayoutMode()
            }
            NothingPrefs.K_RECENT_APPS, NothingPrefs.K_DRAWER_RECENTS -> barInsets.refreshDrawerHeader()
            NothingPrefs.K_SHOW_MASCOT,
            NothingPrefs.K_PIP_PRESENCE,
            NothingPrefs.K_PIP_WHISPERS,
            NothingPrefs.K_PIP_AMBIENT -> {
                barInsets.refreshDrawerHeader()
                barInsets.refreshSearchPillVisibility()
                pipStage?.refreshFromPrefs(reposition = true)
                AccentTheme.notifyThemeChanged()
            }
            NothingPrefs.K_PIP_ANCHOR,
            NothingPrefs.K_PIP_ANCHOR_X,
            NothingPrefs.K_PIP_ANCHOR_Y -> pipStage?.reposition(animate = true)
            NothingPrefs.K_ICON_SHAPE -> {
                barInsets.refreshDrawerHeader()
                barInsets.refreshSearchPillVisibility()
                pipStage?.refreshFromPrefs(reposition = false)
                invalidateFolderIcons()
            }
            NothingPrefs.K_DRAWER_MODE -> {
                appliedDrawerMode = prefs.drawerLayoutMode
                (appsView as? NothingAllAppsContainerView)?.refreshDrawerLayoutMode()
            }
            NothingPrefs.K_FOCUS_MODE,
            NothingPrefs.K_NIGHT_DIM,
            NothingPrefs.K_ACCENT_PALETTE,
            NothingPrefs.K_WIDGET_SURFACES -> {
                appearance.applyBackdrop()
                barInsets.refreshDrawerHeader()
                barInsets.refreshSearchPillVisibility()
                invalidateFolderIcons()
                AccentTheme.notifyThemeChanged()
            }
            NothingPrefs.K_BACKGROUND,
            NothingPrefs.K_QUALITY -> {
                val switchingNonWallpaperBg = key == NothingPrefs.K_BACKGROUND &&
                    appearance.appliedBackground != null &&
                    appearance.appliedBackground != NothingPrefs.Background.WALLPAPER &&
                    prefs.background != NothingPrefs.Background.WALLPAPER
                if (switchingNonWallpaperBg) {
                    appearance.applyBackdrop()
                } else if (isResumedState && !isFinishing) {
                    val needsRecreate = appearance.appliedBackground != null &&
                        (appearance.appliedBackground != prefs.background || appearance.appliedTier != VisualTier.current(this))
                    if (needsRecreate) {
                        window?.decorView?.removeCallbacks(pendingRecreate)
                        window?.decorView?.post(pendingRecreate)
                    }
                }
            }
        }
    }

    private fun invalidateFolderIcons() {
        val ws = workspace ?: return
        fun walk(v: View) {
            if (v is FolderIcon) {
                v.invalidate()
                return
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) walk(v.getChildAt(i))
            }
        }
        walk(ws)
        hotseat?.let { walk(it) }
    }

    override fun getDefaultOverlay(): LauncherOverlayManager {
        return EssentialSpaceOverlay(
            this,
            onRequestRecordPermission = {
                requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_RECORD_AUDIO)
            },
            onFocusModeToggled = {
                appearance.applyBackdrop()
                appearance.applyCaffeineFlag()
                refreshHiddenApps()
                PipInteractions.notifyNod()
            }
        ).also { essentialOverlay = it }
    }

    fun openEssentialSpace() {
        essentialOverlay?.openOverlay()
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_ESCAPE && batchEdit.isActive) {
            batchEdit.clear()
            return true
        }
        if (shortcuts.handleKeyUp(keyCode, event, essentialOverlay?.isShown == true) {
                essentialOverlay?.hideOverlay(220)
            }
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    // API 34+ dispatches predictive back through Launcher3's OnBackInvokedCallback -> onStateBack();
    // this fallback only runs on API 31–32.
    @android.annotation.SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            super.onBackPressed()
            return
        }
        if (batchEdit.isActive) {
            batchEdit.clear()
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
        if (batchEdit.isActive) {
            batchEdit.clear()
            return
        }
        val overlay = essentialOverlay
        if (overlay != null && overlay.isShown) {
            overlay.hideOverlay(260)
            return
        }
        super.onStateBack()
    }

    override fun setTheme(resid: Int) {
        super.setTheme(mapTheme(resid))
    }

    private fun mapTheme(resid: Int): Int {
        if (NothingPrefs.get(this).background == NothingPrefs.Background.WALLPAPER) return resid
        return if (NothingIconLogic.isNight(this) == 1) R.style.NtTheme_Backdrop_Dark
        else R.style.NtTheme_Backdrop_Light
    }

    override fun getDisplay(): Display? = try {
        super.getDisplay()
    } catch (_: UnsupportedOperationException) {
        getSystemService(android.hardware.display.DisplayManager::class.java)
            ?.getDisplay(Display.DEFAULT_DISPLAY)
    }

    @VisibleForTesting
    internal val supportsWidgetVisibilityTracking: Boolean
        get() = widgetRecovery.supportsWidgetVisibilityTracking

    @VisibleForTesting
    internal fun debugOpticalBlurPx(): Pair<Float, Float> = appearance.debugOpticalBlurPx()

    @VisibleForTesting
    internal fun pipStageForTests(): PipStageOverlay? = pipStage

    internal fun notifyPipOpticalDepth(drawer: Float, space: Float, customize: Float, folder: Float) {
        pipStage?.setOpticalDepth(drawer, space, customize, folder)
    }

    internal fun notifyPipAppLaunching(centerX: Float, centerY: Float) {
        pipStage?.onAppLaunching(centerX, centerY)
    }

    internal fun onEssentialSpaceTransition(progress: Float) {
        appearance.spaceProgress = progress.coerceIn(0f, 1f)
        if (appearance.spaceProgress > 0.05f) {
            rootView?.setDisallowBackGesture(false)
        }
        appearance.updateOpticalDepth()
    }

    internal fun setCustomizeSheetOpen(open: Boolean) = appearance.setCustomizeSheetOpen(open)

    fun refreshHiddenApps() {
        (appsView as? NothingAllAppsContainerView)?.applyHiddenFilter()
    }

    fun refreshBackdropPublic() = appearance.applyBackdrop()

    fun refreshDrawerHeaderPublic() = barInsets.refreshDrawerHeader()

    fun refreshDockAndSearchPublic() {
        appearance.applyDockGlass(forceRefresh = true)
        barInsets.refreshSearchPillVisibility()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        widgetRecovery.disableVisibilityTrackerIfUnsupported { disabledVisibilityTracker = it }
        lastConfigWidthDp = resources.configuration.screenWidthDp
        lastConfigHeightDp = resources.configuration.screenHeightDp
        lastConfigNight = NothingIconLogic.isNight(this)
        appearance.applyBackdrop()
        appearance.applyCaffeineFlag()
        wireWorkspaceInteractions()
        mountPipStageOverlay()
        window?.decorView?.let { HomeSurfaceVisibility.registerHost(it, workspace) }
        lastBootSnap = com.nothinglauncher.core.data.BootPrefs.snapshot
        prefs.addListener(prefListener)
        com.nothinglauncher.core.data.BootPrefs.addListener(bootPrefListener)
        val night = NothingIconLogic.isNight(this)
        if (prefs.iconsRenderedNight != night) {
            val firstRender = prefs.iconsRenderedNight == -1
            prefs.iconsRenderedNight = night
            if (!firstRender) NothingIconLogic.refreshAll(this)
        }
    }

    override fun onStart() {
        super.onStart()
        com.android.launcher3.uioverrides.plugins.NothingPluginManagerWrapper.tryReconnect(this)
        window?.decorView?.let { decor ->
            HomeSurfaceVisibility.registerHost(decor, workspace)
            HomeSurfaceVisibility.setStarted(decor, true)
            HomeSurfaceVisibility.setActivePage(decor, workspace?.currentPage ?: -1)
        }
        pipStage?.setHostStarted(true)
        LauncherBridge.attachMediaHost("home", this)
        postureUnsub?.invoke()
        postureUnsub = DevicePostureManager.observe(this) { snap ->
            essentialOverlay?.onPostureChanged(snap)
            pipStage?.reposition(animate = true)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val widthChanged = newConfig.screenWidthDp != lastConfigWidthDp
        val heightChanged = newConfig.screenHeightDp != lastConfigHeightDp
        lastConfigWidthDp = newConfig.screenWidthDp
        lastConfigHeightDp = newConfig.screenHeightDp
        if (widthChanged || heightChanged) {
            appearance.dotGrid?.let { appearance.updateBackdropParallax(workspace?.scrollX ?: 0) }
            appearance.applyDockGlass()
            barInsets.refreshSearchPillVisibility()
            pipStage?.refreshFromPrefs(reposition = true)
            (appsView as? NothingAllAppsContainerView)?.refreshDrawerLayoutMode()
            essentialOverlay?.onPostureChanged(DevicePostureManager.snapshot(this))
        }
    }

    override fun onResume() {
        super.onResume()
        isResumedState = true
        val needWindowModeChange = appearance.appliedBackground != null &&
            ((appearance.appliedBackground == NothingPrefs.Background.WALLPAPER) !=
                (prefs.background == NothingPrefs.Background.WALLPAPER))
        val needsRecreate = needWindowModeChange ||
            (appearance.appliedTier != null && appearance.appliedTier != VisualTier.current(this))
        if (needsRecreate) {
            recreate()
            return
        }
        val bgSwitchedInProcess = appearance.appliedBackground != null && appearance.appliedBackground != prefs.background
        val liveThemeChanged = bgSwitchedInProcess ||
            (appearance.appliedAccent != null && appearance.appliedAccent != prefs.accentPalette) ||
            (appearance.appliedNightDim != null && appearance.appliedNightDim != prefs.nightDimDots) ||
            (appearance.appliedFocus != null && appearance.appliedFocus != prefs.focusMode)
        if (liveThemeChanged) appearance.applyBackdrop()
        appearance.applyCaffeineFlag()
        barInsets.refreshSearchPillVisibility()
        appearance.applyHomeLabelsVisibility()
        pipStage?.refreshFromPrefs(reposition = false)
        val effectiveMode = FocusModes.resolveEffectiveMode(prefs)
        if (appearance.appliedHomeMode != null && appearance.appliedHomeMode != effectiveMode) {
            appearance.applyBackdrop()
            AccentTheme.notifyThemeChanged()
        }
        appearance.appliedHomeMode = effectiveMode
        if (appliedDrawerMode != null && appliedDrawerMode != prefs.drawerLayoutMode) {
            (appsView as? NothingAllAppsContainerView)?.refreshDrawerLayoutMode()
        }
        appliedDrawerMode = prefs.drawerLayoutMode
        refreshHiddenApps()
        barInsets.refreshDrawerHeader()
        MediaSessionRepository.refresh()
        if (WeatherRepository.hasListeners()) WeatherRepository.refresh(this, prefs) { }
        val now = SystemClock.elapsedRealtime()
        if (pausedAt == 0L || now - pausedAt >= POWER_ON_AFTER_MS) {
            if (VisualTier.motionAllowed(this)) workspace?.post { DotMatrixClockView.playPowerOn() }
        }
        if (pausedAt > 0L) pipStage?.onHomeReturnGreeting(now - pausedAt)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_RECORD_AUDIO) {
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                essentialOverlay?.onActivityResumed()
            } else if (!shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) {
                Toast.makeText(this, R.string.nt_mic_permission_denied, Toast.LENGTH_SHORT).show()
                Intents.start(
                    this,
                    Intent(
                        android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        android.net.Uri.fromParts("package", packageName, null)
                    )
                )
            } else {
                Toast.makeText(this, R.string.nt_mic_permission_denied, Toast.LENGTH_SHORT).show()
            }
        } else if (requestCode == 1324 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            LauncherStateStore.notifyTopics(setOf(LauncherStateStore.Topic.ALL))
        }
    }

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
        LauncherBridge.detachMediaHost("home")
        super.onStop()
    }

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

    override fun onDestroy() {
        window?.decorView?.removeCallbacks(pendingRecreate)
        postureUnsub?.invoke(); postureUnsub = null
        scrollChainUnsub?.invoke(); scrollChainUnsub = null
        hierarchyChainUnsub?.invoke(); hierarchyChainUnsub = null
        appearance.cancelAll()
        workspace?.removeCallbacks(settlePageVisibility)
        HomeSurfaceVisibility.unregisterHost(window?.decorView)
        prefs.removeListener(prefListener)
        com.nothinglauncher.core.data.BootPrefs.removeListener(bootPrefListener)
        CustomizeSheet.dismissActive()
        PipCompanionSheet.dismissActive()
        DrawerMenuSheet.dismissActive()
        SmartClusterSheet.dismissActive()
        HiddenVaultSheet.dismissActive()
        ShareSetupSheet.dismissActive()
        NothingShortcuts.dismissActive()
        MindfulPauseManager.dismissActive()
        HabitMatrixWidget.dismissActive()
        widgetRecovery.restoreVisibilityTrackerForDestroy {
            disabledVisibilityTracker.also { disabledVisibilityTracker = null }
        }
        super.onDestroy()
    }

    override fun onStateSetEnd(state: LauncherState) {
        super.onStateSetEnd(state)
        window?.decorView?.let { decor ->
            decor.removeCallbacks(appearance.postSyncSystemBars)
            decor.post(appearance.postSyncSystemBars)
            if (state == LauncherState.NORMAL && decor.isInTouchMode) {
                currentFocus?.clearFocus()
            }
        }
    }

    override fun onAllAppsTransition(progress: Float) {
        appearance.drawerProgress = progress.coerceIn(0f, 1f)
        if (appearance.drawerProgress in 0.03f..0.92f) {
            PipInteractions.notifyGaze(PipInteractions.Scope.HOME, 0f, -appearance.drawerProgress)
        } else if (appearance.drawerProgress <= 0.01f) {
            PipInteractions.notifyGaze(PipInteractions.Scope.HOME, 0f, 0f)
        }
        appearance.syncSystemBarAppearance()
        window?.decorView?.let { decor ->
            decor.removeCallbacks(appearance.postSyncSystemBars)
            decor.post(appearance.postSyncSystemBars)
        }
        appearance.updateBackdropParallax(workspace?.scrollX ?: 0)
        appearance.updateOpticalDepth()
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
            ).apply { ignoreInsets = true }
        )
        pipStage = stage
    }

    private fun wireWorkspaceInteractions() {
        hotseat?.let { hs ->
            hs.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> barInsets.repositionHotseatStack() }
            hs.shortcutsAndWidgets?.let { dockIcons ->
                var lastCount = dockIcons.childCount
                var posted = false
                dockIcons.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
                    barInsets.repositionHotseatStack()
                    val count = dockIcons.childCount
                    val glassMismatch = (count > 0 && !deviceProfile.isVerticalBarLayout) != (appearance.dockGlassBg != null)
                    if ((count != lastCount || glassMismatch) && !posted) {
                        lastCount = count
                        posted = true
                        dockIcons.post {
                            posted = false
                            if (isDestroyed) return@post
                            appearance.applyDockGlass()
                            barInsets.repositionHotseatStack()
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
            LauncherBridge.addScrollListener(ws) { _, scrollX, _, _, _ ->
                appearance.updateBackdropParallax(scrollX)
                val dx = scrollX - lastWorkspaceScrollX
                lastWorkspaceScrollX = scrollX
                if (dx != 0) {
                    val pages = (ws.childCount - 1).coerceAtLeast(1)
                    val atEdge = scrollX <= 0 || scrollX >= ws.width * pages
                    pipStage?.onWorkspaceScroll(dx.toFloat(), atEdge)
                    PipInteractions.notifyScroll(PipInteractions.Scope.HOME, dx.toFloat(), 0f, abs(dx) > 70)
                }
                HomeSurfaceVisibility.setActivePage(window?.decorView, -1)
                ws.removeCallbacks(settlePageVisibility)
                ws.postDelayed(settlePageVisibility, 140L)
            }
        }
        hierarchyChainUnsub?.invoke()
        hierarchyChainUnsub = dragLayer?.let { dl ->
            LauncherBridge.addHierarchyListener(dl, object : ViewGroup.OnHierarchyChangeListener {
                override fun onChildViewAdded(parent: View?, child: View?) {
                    val isNight = LiquidGlassDrawable.isNight(this@NothingLauncher)
                    val d = resources.displayMetrics.density
                    when (child) {
                        is Folder -> {
                            child.background = LiquidGlassDrawable.forCard(this@NothingLauncher, isNight, 30f * d)
                            appearance.animateFolderBlur(true, fromHotseat = child.info?.container == LauncherSettings.Favorites.CONTAINER_HOTSEAT)
                            notifyPipFolder(child)
                        }
                        is PopupContainerWithArrow<*> -> {
                            child.background = LiquidGlassDrawable.forCard(this@NothingLauncher, isNight, 24f * d)
                            appearance.animateFolderBlur(true, fromHotseat = false)
                            notifyPipFolder(child)
                        }
                    }
                }

                override fun onChildViewRemoved(parent: View?, child: View?) {
                    if (child is Folder || child is PopupContainerWithArrow<*>) {
                        val stillOpen = (0 until dl.childCount).any { i ->
                            val c = dl.getChildAt(i)
                            c is Folder || c is PopupContainerWithArrow<*>
                        }
                        if (!stillOpen) {
                            appearance.animateFolderBlur(false, fromHotseat = false)
                            pipStage?.onFolderOverlayChanged(open = false, targetX = 0f, targetY = 0f)
                        }
                    }
                }
            })
        }
        stateManager.addStateListener(object : StateManager.StateListener<LauncherState> {
            override fun onStateTransitionStart(toState: LauncherState) {
                if (toState == LauncherState.NORMAL && appearance.spaceProgress <= 0f) {
                    appearance.updateOpticalDepth()
                }
            }

            override fun onStateTransitionComplete(finalState: LauncherState) {
                appearance.drawerProgress = if (finalState == LauncherState.ALL_APPS) 1f else 0f
                appearance.updateBackdropParallax(workspace?.scrollX ?: 0)
                appearance.updateOpticalDepth()
                if (finalState == LauncherState.NORMAL) {
                    appearance.applyHomeLabelsVisibility()
                    barInsets.refreshSearchPillVisibility()
                    appearance.applyDockGlass()
                } else if (finalState == LauncherState.ALL_APPS) {
                    barInsets.refreshDrawerHeader()
                    refreshHiddenApps()
                }
            }
        })
    }

    private fun notifyPipFolder(child: View) {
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

    override fun createTouchControllers(): Array<TouchController> {
        val guardedBase = super.createTouchControllers().map { PipGuardedTouchController(it) }
        if (guardedBase.isEmpty()) return arrayOf(HomeGestureController())
        return Array(guardedBase.size + 1) { i ->
            when (i) {
                0 -> guardedBase[0]
                1 -> HomeGestureController()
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
            if (action == MotionEvent.ACTION_DOWN) ignoringForPip = isPointOverPipStage(ev)
            if (ignoringForPip) {
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) ignoringForPip = false
                return false
            }
            val handled = delegate.onControllerInterceptTouchEvent(ev)
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) ignoringForPip = false
            return handled
        }

        override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
            if (ignoringForPip) {
                if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) ignoringForPip = false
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
                dragRegion: Rect?,
                initialDragViewScale: Float,
                dragViewScaleOnDrop: Float,
                options: com.android.launcher3.dragndrop.DragOptions?
            ): com.android.launcher3.dragndrop.DragView<Launcher>? {
                if (prefs.lockHomeLayout && (source === workspace || source === hotseat || source is Folder)) {
                    Tactile.tick(dragLayer)
                    Toast.makeText(this@NothingLauncher, R.string.nt_lock_home_blocked, Toast.LENGTH_SHORT).show()
                    return null
                }
                @Suppress("UNCHECKED_CAST")
                return super.startDrag(
                    drawable, view, originalView, dragLayerX, dragLayerY, source, dragInfo,
                    dragRegion, initialDragViewScale, dragViewScaleOnDrop, options
                ) as? com.android.launcher3.dragndrop.DragView<Launcher>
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
                        dropTargetBarRef = WeakReference(it)
                    }
                }
                val overDanger = dropBar != null && dropBar.isShown &&
                    x in dropBar.left..dropBar.right && y in dropBar.top..dropBar.bottom
                pipStage?.onDragMove(dragScreenLoc[0] + x.toFloat(), dragScreenLoc[1] + y.toFloat(), overDanger)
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

    override fun bindInflatedItems(shortcuts: List<android.util.Pair<ItemInfo, View>>, boundAnim: android.animation.AnimatorSet?) {
        val safe = ArrayList<android.util.Pair<ItemInfo, View>>(shortcuts.size)
        for (pair in shortcuts) {
            val item = pair.first ?: continue
            val view = pair.second ?: continue
            if (view.tag == null) view.tag = item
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
                NothingShortcuts.BATCH_SELECT,
                NothingShortcuts.TOGGLE_MINDFUL,
                NothingShortcuts.CHANGE_ICON,
                NothingShortcuts.RENAME_APP,
                NothingShortcuts.HIDE_IN_VAULT,
                NothingShortcuts.QUICK_DECLUTTER
            )
        )
    }

    override fun removeItem(v: View?, itemInfo: ItemInfo, deleteFromDb: Boolean, reason: String?): Boolean {
        val removed = super.removeItem(v, itemInfo, deleteFromDb, reason)
        if (removed && deleteFromDb && itemInfo is com.android.launcher3.model.data.LauncherAppWidgetInfo) {
            com.nothinglauncher.widgets.QuickTile1x1Widget.removeState(this, itemInfo.appWidgetId)
        }
        return removed
    }

    internal fun toggleBatchSelect(itemInfo: ItemInfo) {
        if (itemInfo.id == ItemInfo.NO_ID) return
        val selected = batchEdit.toggle(
            BatchEditController.SelectedItem(
                id = itemInfo.id.toLong(),
                screenId = itemInfo.screenId,
                cellX = itemInfo.cellX,
                cellY = itemInfo.cellY,
                spanX = itemInfo.spanX.coerceAtLeast(1),
                spanY = itemInfo.spanY.coerceAtLeast(1),
                title = itemInfo.title?.toString().orEmpty(),
            )
        )
        Tactile.tick(dragLayer)
        if (!selected && !batchEdit.isActive) {
            batchDialog?.dismiss()
            batchDialog = null
            return
        }
        showBatchActions()
    }

    private fun showBatchActions() {
        val count = batchEdit.count
        if (count == 0) return
        batchDialog?.dismiss()
        val d = resources.displayMetrics.density
        val pad = (20 * d).toInt()
        val col = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        val title = android.widget.TextView(this).apply {
            text = getString(R.string.nt_batch_edit_hint, count)
            textSize = 18f
            setTextColor(getColor(R.color.text_primary))
            com.nothinglauncher.core.FontHelper.applySelected(this)
        }
        col.addView(title)
        val groupPlan = batchEdit.planGroupIntoFolder()
        fun addAction(labelRes: Int, enabled: Boolean = true, onClick: () -> Unit) {
            val btn = com.google.android.material.button.MaterialButton(
                this,
                null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle
            ).apply {
                text = getString(labelRes)
                isEnabled = enabled
                isAllCaps = false
                layoutParams = android.widget.LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = (10 * d).toInt() }
                setOnClickListener {
                    batchDialog?.dismiss()
                    batchDialog = null
                    onClick()
                }
            }
            col.addView(btn)
        }
        addAction(R.string.nt_batch_group_folder, enabled = groupPlan is BatchEditController.BatchPlan.GroupIntoFolder) {
            executeBatchPlan(groupPlan)
        }
        addAction(R.string.nt_batch_move_page) {
            val order = workspace?.screenOrder
            if (order == null || order.size() == 0) {
                executeBatchPlan(BatchEditController.BatchPlan.NoOp)
            } else {
                val curIdx = (workspace?.currentPage ?: 0).coerceIn(0, order.size() - 1)
                val targetScreenId = if (order.size() > 1) {
                    order.get((curIdx + 1) % order.size())
                } else {
                    order.get(0)
                }
                executeBatchPlan(batchEdit.planMoveToPage(targetScreenId))
            }
        }
        addAction(R.string.nt_batch_remove) {
            val plan = batchEdit.planRemoveSelected()
            if (plan is BatchEditController.BatchPlan.RemoveItems) {
                android.app.AlertDialog.Builder(this)
                    .setMessage(getString(R.string.nt_batch_remove_confirm, plan.itemIds.size))
                    .setPositiveButton(android.R.string.ok) { _, _ -> executeBatchPlan(plan) }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
        addAction(R.string.nt_batch_clear) { batchEdit.clear() }
        val dialog = com.nothinglauncher.Sheets.create(this, col)
        batchDialog = dialog
        com.nothinglauncher.Sheets.showSafely(this, dialog)
    }

    private fun executeBatchPlan(plan: BatchEditController.BatchPlan) {
        val ws = workspace ?: return
        val itemMap = HashMap<Long, Pair<ItemInfo, View>>()
        ws.mapOverItems { info, view ->
            if (info != null && view != null && info.id != ItemInfo.NO_ID) {
                itemMap[info.id.toLong()] = info to view
            }
            false
        }
        var updated = 0
        when (plan) {
            is BatchEditController.BatchPlan.MoveToPage -> {
                val targetLayout = ws.getScreenWithId(plan.targetScreenId)
                if (targetLayout != null) {
                    val tmpCell = IntArray(2)
                    for (id in plan.itemIds) {
                        val (info, view) = itemMap[id] ?: continue
                        if (info.screenId == plan.targetScreenId) continue
                        if (targetLayout.findCellForSpan(tmpCell, info.spanX.coerceAtLeast(1), info.spanY.coerceAtLeast(1))) {
                            modelWriter.moveItemInDatabase(
                                info,
                                LauncherSettings.Favorites.CONTAINER_DESKTOP,
                                plan.targetScreenId,
                                tmpCell[0],
                                tmpCell[1]
                            )
                            (view.parent as? ViewGroup)?.removeView(view)
                            ws.addInScreen(view, LauncherSettings.Favorites.CONTAINER_DESKTOP, plan.targetScreenId, tmpCell[0], tmpCell[1], info.spanX.coerceAtLeast(1), info.spanY.coerceAtLeast(1))
                            updated++
                        }
                    }
                }
            }
            is BatchEditController.BatchPlan.GroupIntoFolder -> {
                val layout = ws.getScreenWithId(plan.targetScreenId)
                val eligible = plan.itemIds.mapNotNull { id ->
                    val pair = itemMap[id] ?: return@mapNotNull null
                    if (pair.first is com.android.launcher3.model.data.WorkspaceItemInfo) pair else null
                }
                if (layout != null && eligible.size >= 2) {
                    eligible.forEach { (_, view) -> (view.parent as? ViewGroup)?.removeView(view) }
                    val fi = addFolder(
                        layout,
                        LauncherSettings.Favorites.CONTAINER_DESKTOP,
                        plan.targetScreenId,
                        plan.anchorX,
                        plan.anchorY
                    )
                    fi.mInfo.title = plan.folderTitle
                    eligible.forEach { (info, _) ->
                        fi.folder.addFolderContent(info as com.android.launcher3.model.data.WorkspaceItemInfo)
                        updated++
                    }
                    modelWriter.updateItemInDatabase(fi.mInfo)
                }
            }
            is BatchEditController.BatchPlan.RemoveItems -> {
                for (id in plan.itemIds) {
                    val (info, view) = itemMap[id] ?: continue
                    if (removeItem(view, info, true, "batch_edit")) updated++
                }
            }
            BatchEditController.BatchPlan.NoOp -> Unit
        }
        batchEdit.clear()
        if (updated > 0) {
            Toast.makeText(this, getString(R.string.nt_batch_done_fmt, updated), Toast.LENGTH_SHORT).show()
        }
    }

    override fun startActivitySafely(v: View?, intent: Intent?, item: ItemInfo?): RunnableList? =
        shortcuts.startActivitySafelyInternal(v, intent, item, bypassMindful = false) { view, target, info ->
            super.startActivitySafely(view, target, info)
        }

    override fun showDefaultOptions(x: Float, y: Float) {
        CustomizeSheet.show(this)
    }

    override fun finishBindingItems(pagesBoundFirst: IntSet?) {
        super.finishBindingItems(pagesBoundFirst)
        if (!prefs.defaultTilesPlaced && widgetRecovery.placeDefaultTiles()) prefs.defaultTilesPlaced = true
        appearance.applyHomeLabelsVisibility()
        barInsets.refreshSearchPillVisibility()
        appearance.applyDockGlass()
        refreshHiddenApps()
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
        private val tmpLoc = IntArray(2)
        private val tmpRect = Rect()

        private val gestureDetector = GestureDetector(
            this@NothingLauncher,
            object : GestureDetector.SimpleOnGestureListener() {
                override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                    if (sawDownWhileReady && isHomeReady() && isEmptyWorkspacePoint(e.rawX.toInt(), e.rawY.toInt())) {
                        appearance.dotGrid?.triggerRipple(e.rawX, e.rawY)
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
                            doubleTapArmed = sawDownWhileReady && isHomeReady() && isEmptyWorkspacePoint(e.rawX.toInt(), e.rawY.toInt())
                            return doubleTapArmed
                        }
                        MotionEvent.ACTION_UP -> {
                            if (doubleTapArmed && isHomeReady() && isEmptyWorkspacePoint(e.rawX.toInt(), e.rawY.toInt())) {
                                doubleTapArmed = false
                                Tactile.tick(dragLayer)
                                shortcuts.executeGestureAction(act)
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
                    if (sawDownWhileReady && act != NothingPrefs.GestureAction.NONE && isHomeReady() && detector.scaleFactor < 0.88f) {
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
                reset()
                return false
            }
            val action = ev.actionMasked
            if (action == MotionEvent.ACTION_DOWN) {
                ignoringPip = isPointOverPipStage(ev)
                sawDownWhileReady = !ignoringPip
            }
            if (ignoringPip) {
                intercepted = false; activeAction = null
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    ignoringPip = false; sawDownWhileReady = false
                }
                return false
            }
            if (gestureDetector.onTouchEvent(ev)) {
                intercepted = true; activeAction = null
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    intercepted = false; sawDownWhileReady = false
                }
                return true
            }
            if (!sawDownWhileReady) return false
            scaleDetector.onTouchEvent(ev)
            when (action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = ev.rawX; downY = ev.rawY; intercepted = false; activeAction = null
                }
                MotionEvent.ACTION_MOVE -> {
                    if (intercepted && activeAction != null) return true
                    val dy = ev.rawY - downY
                    val dx = ev.rawX - downX
                    val downAct = prefs.swipeDownAction
                    if (downAct != NothingPrefs.GestureAction.NONE && ev.pointerCount == 1 &&
                        dy > slop * 1.4f && abs(dy) > abs(dx) * 1.5f &&
                        !isOverVerticallyScrollableWidget(ev.rawX.toInt(), ev.rawY.toInt())
                    ) {
                        intercepted = true; activeAction = downAct; return true
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    sawDownWhileReady = false
                    if (intercepted) {
                        val pending = activeAction
                        intercepted = false; activeAction = null
                        if (action == MotionEvent.ACTION_UP && pending != null) {
                            Tactile.tick(dragLayer)
                            shortcuts.executeGestureAction(pending)
                        }
                        return true
                    }
                }
            }
            return intercepted
        }

        override fun onControllerTouchEvent(ev: MotionEvent): Boolean {
            scaleDetector.onTouchEvent(ev)
            if (ev.actionMasked == MotionEvent.ACTION_UP || ev.actionMasked == MotionEvent.ACTION_CANCEL) {
                val pending = activeAction
                reset()
                if (ev.actionMasked == MotionEvent.ACTION_UP && pending != null) {
                    Tactile.tick(dragLayer)
                    shortcuts.executeGestureAction(pending)
                }
            }
            return true
        }

        private fun reset() {
            sawDownWhileReady = false; doubleTapArmed = false; intercepted = false
            ignoringPip = false; activeAction = null
        }

        private fun isHomeReady(): Boolean =
            isInState(LauncherState.NORMAL) &&
                AbstractFloatingView.getTopOpenView(this@NothingLauncher) == null &&
                essentialOverlay?.isShown != true && !dragController.isDragging

        private fun isEmptyWorkspacePoint(rawX: Int, rawY: Int): Boolean {
            if (pipStage?.isTouchTargetHit(rawX.toFloat(), rawY.toFloat()) == true) return false
            if (hotseat?.let { hitContains(it, rawX, rawY) } == true) return false
            val ws = workspace ?: return false
            for (pageIndex in ws.visiblePageIndices) {
                val page = ws.getChildAt(pageIndex) as? ViewGroup ?: continue
                for (c in 0 until page.childCount) {
                    val sc = page.getChildAt(c) as? ViewGroup ?: continue
                    for (i in 0 until sc.childCount) if (hitContains(sc.getChildAt(i), rawX, rawY)) return false
                }
            }
            return true
        }

        private fun isOverVerticallyScrollableWidget(rawX: Int, rawY: Int): Boolean {
            val ws = workspace ?: return false
            for (pageIndex in ws.visiblePageIndices) {
                val page = ws.getChildAt(pageIndex) as? ViewGroup ?: continue
                for (c in 0 until page.childCount) {
                    val sc = page.getChildAt(c) as? ViewGroup ?: continue
                    for (i in 0 until sc.childCount) {
                        val child = sc.getChildAt(i)
                        if (hitContains(child, rawX, rawY) && canScrollUpRecursive(child)) return true
                    }
                }
            }
            return false
        }

        private fun canScrollUpRecursive(view: View): Boolean {
            if (view.canScrollVertically(-1)) return true
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) if (canScrollUpRecursive(view.getChildAt(i))) return true
            }
            return false
        }

        private fun hitContains(v: View, rawX: Int, rawY: Int): Boolean {
            if (!v.isVisible) return false
            v.getLocationOnScreen(tmpLoc)
            tmpRect.set(tmpLoc[0], tmpLoc[1], tmpLoc[0] + v.width, tmpLoc[1] + v.height)
            return tmpRect.contains(rawX, rawY)
        }
    }
}
