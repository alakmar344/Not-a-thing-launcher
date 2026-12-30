package com.nothinglauncher.home

import android.content.Intent
import android.view.KeyEvent
import android.view.View
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.LauncherState
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.util.RunnableList
import com.nothinglauncher.DeskHudActivity
import com.nothinglauncher.Intents
import com.nothinglauncher.NothingLockAccessibilityService
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.drawer.HiddenVaultSheet
import com.nothinglauncher.mindful.MindfulPauseManager

/**
 * Coordinates hardware keyboard shortcuts, configurable gesture actions, and Mindful Pause launch
 * gating on behalf of [NothingLauncher].
 */
internal class HomeShortcutController(
    private val host: NothingLauncher,
    private val prefs: NothingPrefs,
) {

    private val tmpScreenLoc = IntArray(2)

    fun handleKeyUp(
        keyCode: Int,
        event: KeyEvent?,
        isSpaceShown: Boolean,
        closeSpace: () -> Unit,
    ): Boolean {
        val ctrlOrMeta = event != null && (event.isCtrlPressed || event.isMetaPressed)
        if (keyCode == KeyEvent.KEYCODE_ESCAPE) {
            if (CustomizeSheet.isShowing()) {
                CustomizeSheet.dismissActive()
                return true
            }
            if (isSpaceShown) {
                closeSpace()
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
            host.isInState(LauncherState.NORMAL) &&
            AbstractFloatingView.getTopOpenView(host) == null &&
            !isSpaceShown
        ) {
            executeGestureAction(NothingPrefs.GestureAction.SEARCH)
            return true
        }
        return false
    }

    fun executeGestureAction(action: NothingPrefs.GestureAction) {
        when (action) {
            NothingPrefs.GestureAction.NONE -> Unit
            NothingPrefs.GestureAction.NOTIFICATIONS -> Intents.expandNotifications(host)
            NothingPrefs.GestureAction.SEARCH -> focusAllAppsSearch()
            NothingPrefs.GestureAction.ESSENTIAL_SPACE -> host.openEssentialSpace()
            NothingPrefs.GestureAction.DESK_HUD -> DeskHudActivity.launch(host)
            NothingPrefs.GestureAction.CUSTOMIZE -> CustomizeSheet.show(host)
            NothingPrefs.GestureAction.VAULT -> HiddenVaultSheet.openWithAuth(host) { host.refreshHiddenApps() }
            NothingPrefs.GestureAction.LOCK_SCREEN -> {
                if (!NothingLockAccessibilityService.lockScreenNow()) {
                    Sheets.showConfirm(
                        host,
                        R.string.nt_lock_permission_title,
                        R.string.nt_lock_permission_body,
                        R.string.nt_status_enable
                    ) {
                        Intents.openAccessibilitySettings(host)
                    }
                }
            }
        }
    }

    private fun focusAllAppsSearch() {
        val edit = host.appsView?.searchUiManager?.editText
        if (edit == null) {
            host.stateManager.goToState(LauncherState.ALL_APPS, true)
            return
        }
        if (host.isInState(LauncherState.ALL_APPS) && edit.isShown) {
            edit.requestFocus()
            edit.showKeyboard()
            return
        }
        val listener = object : StateManager.StateListener<LauncherState> {
            override fun onStateTransitionComplete(finalState: LauncherState) {
                host.stateManager.removeStateListener(this)
                if (finalState == LauncherState.ALL_APPS && edit.isAttachedToWindow) {
                    edit.post {
                        if (edit.isAttachedToWindow && host.isInState(LauncherState.ALL_APPS)) {
                            edit.requestFocus()
                            edit.showKeyboard()
                        }
                    }
                }
            }
        }
        host.stateManager.addStateListener(listener)
        host.stateManager.goToState(LauncherState.ALL_APPS, true)
    }

    fun startActivitySafelyInternal(
        v: View?,
        intent: Intent?,
        item: ItemInfo?,
        bypassMindful: Boolean,
        callSuper: (View?, Intent?, ItemInfo?) -> RunnableList?,
    ): RunnableList? {
        val targetComp = intent?.component ?: item?.targetComponent
        val targetPkg = targetComp?.packageName ?: intent?.`package`
        if (!bypassMindful &&
            targetPkg != null &&
            MindfulPauseManager.shouldIntercept(host, targetPkg, consumeBypass = host.hasBeenResumed())
        ) {
            val appLabel = item?.title?.toString()?.takeIf { it.isNotBlank() } ?: run {
                try {
                    host.packageManager.getApplicationLabel(
                        host.packageManager.getApplicationInfo(targetPkg, 0)
                    ).toString()
                } catch (_: Throwable) {
                    targetPkg.substringAfterLast('.')
                }
            }
            MindfulPauseManager.showPauseSheet(host, appLabel, targetPkg) {
                if (!host.isFinishing && !host.isDestroyed) {
                    MindfulPauseManager.consumeBypassIfValid(targetPkg)
                    startActivitySafelyInternal(v, intent, item, bypassMindful = true, callSuper = callSuper)
                }
            }
            return null
        }
        val list = callSuper(v, intent, item)
        if (list != null) {
            val comp = intent?.component ?: item?.targetComponent
            if (comp != null && comp.packageName != host.packageName) {
                prefs.recordAppLaunch(comp.flattenToString())
                host.refreshDrawerHeaderPublic()
                if (v != null && v.isAttachedToWindow) {
                    v.getLocationOnScreen(tmpScreenLoc)
                    host.notifyPipAppLaunching(
                        tmpScreenLoc[0] + v.width * 0.5f,
                        tmpScreenLoc[1] + v.height * 0.5f
                    )
                }
                PipInteractions.notifyWink()
            }
        }
        return list
    }
}
