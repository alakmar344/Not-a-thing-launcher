package com.nothinglauncher.perf

import android.content.Context
import android.os.PowerManager
import android.view.View
import android.view.ViewGroup
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Tracks whether Home workspace surfaces are genuinely visible and interactive.
 *
 * Launcher3 keeps off-screen Workspace pages, -1 Essential Space-covered layers, and ALL_APPS-
 * covered pages marked [View.VISIBLE] (alpha-faded), so `View.isShown` alone stays `true` even
 * when completely occluded. Binding live widgets/clocks/sensors to [isActive] drives background
 * wakeups and sensor power toward zero whenever Home is covered, backgrounded, off-page, or asleep.
 */
object HomeSurfaceVisibility {

    private class HostState(
        var workspaceRef: WeakReference<ViewGroup?>,
        var started: Boolean = true,
        var workspaceVisible: Boolean = true,
        var activePage: Int = -1
    )

    private val hosts = WeakHashMap<View, HostState>()
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    @Volatile private var powerManager: PowerManager? = null

    fun registerHost(decorView: View?, workspace: ViewGroup?) {
        if (decorView == null) return
        synchronized(hosts) {
            val state = hosts[decorView]
            if (state != null) {
                state.workspaceRef = WeakReference(workspace)
            } else {
                hosts[decorView] = HostState(WeakReference(workspace))
            }
        }
        notifyListeners()
    }

    fun unregisterHost(decorView: View?) {
        if (decorView == null) return
        val removed = synchronized(hosts) { hosts.remove(decorView) != null }
        if (removed) notifyListeners()
    }

    fun setStarted(decorView: View?, started: Boolean) {
        if (decorView == null) return
        val changed = synchronized(hosts) {
            val s = hosts[decorView] ?: return@synchronized false
            if (s.started == started) return@synchronized false
            s.started = started
            true
        }
        if (changed) notifyListeners()
    }

    fun setWorkspaceVisible(decorView: View?, visible: Boolean) {
        if (decorView == null) return
        val changed = synchronized(hosts) {
            val s = hosts[decorView] ?: return@synchronized false
            if (s.workspaceVisible == visible) return@synchronized false
            s.workspaceVisible = visible
            true
        }
        if (changed) notifyListeners()
    }

    fun setActivePage(decorView: View?, pageIndex: Int) {
        if (decorView == null) return
        val changed = synchronized(hosts) {
            val s = hosts[decorView] ?: return@synchronized false
            if (s.activePage == pageIndex) return@synchronized false
            s.activePage = pageIndex
            true
        }
        if (changed) notifyListeners()
    }

    fun addListener(listener: () -> Unit) {
        listeners += listener
    }

    fun removeListener(listener: () -> Unit) {
        listeners -= listener
    }

    fun isActive(view: View, reportedWindowVisible: Boolean? = null): Boolean {
        val winVis = reportedWindowVisible ?: (view.windowVisibility == View.VISIBLE)
        if (!view.isAttachedToWindow || !winVis ||
            view.visibility != View.VISIBLE || !view.isShown
        ) {
            return false
        }
        return isHostVisible(view)
    }

    /** Checks host/occlusion/page gating without re-checking [View.getWindowVisibility]. */
    fun isHostVisible(view: View): Boolean {
        val state = synchronized(hosts) { hosts[view.rootView] } ?: return true
        if (!state.started || !state.workspaceVisible) return false

        val pm = powerManager ?: (view.context.applicationContext.getSystemService(PowerManager::class.java)
            ?.also { powerManager = it })
        if (pm != null && !pm.isInteractive) return false

        val activePage = state.activePage
        if (activePage >= 0) {
            val ws = state.workspaceRef.get()
            if (ws != null) {
                val page = pageIndexOf(view, ws)
                if (page >= 0 && page != activePage) return false
            }
        }
        return true
    }

    private fun pageIndexOf(view: View, workspace: ViewGroup): Int {
        var curr: View? = view
        while (curr != null) {
            val p = curr.parent
            if (p === workspace) return workspace.indexOfChild(curr)
            curr = p as? View
        }
        return -1
    }

    private fun notifyListeners() {
        for (l in listeners) {
            try {
                l()
            } catch (_: Throwable) {
            }
        }
    }
}
