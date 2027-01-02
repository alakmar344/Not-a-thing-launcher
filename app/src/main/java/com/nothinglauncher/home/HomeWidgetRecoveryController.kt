package com.nothinglauncher.home

import android.content.ComponentName
import com.android.launcher3.AbstractFloatingView
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherSettings
import com.android.launcher3.LauncherState
import com.android.launcher3.PagedView
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo
import com.android.launcher3.widget.PendingAddWidgetInfo
import com.android.launcher3.widget.custom.CustomWidgetManager
import com.nothinglauncher.R
import com.nothinglauncher.widgets.ClockWidget
import com.nothinglauncher.widgets.MediaWidget
import com.nothinglauncher.widgets.WeatherWidget

/**
 * Isolates Android 16.1 widget-visibility-tracker compatibility probing and first-run default
 * home tile placement from [NothingLauncher].
 */
internal class HomeWidgetRecoveryController(
    private val host: NothingLauncher
) {

    // v2.0: WidgetVisibilityTracker and Launcher.onDestroy() handle API 36.1+ gating natively.
    val supportsWidgetVisibilityTracking: Boolean = android.os.Build.VERSION.SDK_INT >= 36

    /**
     * First run: calm Hero clock on top (plus Weather & Briefing on wide/tablet layouts) if cells
     * are free. Returns `false` so it retries on the next bind when Launcher3's plugin provider
     * list hasn't connected yet.
     */
    fun placeDefaultTiles(): Boolean {
        com.android.launcher3.uioverrides.plugins.NothingPluginManagerWrapper.tryReconnect(host)
        val screen = host.workspace.getScreenWithId(0) ?: return false
        val widgets = CustomWidgetManager.INSTANCE.get(host)
        fun provider(widget: Class<*>) = widgets.getWidgetProvider(
            ComponentName(host.packageName, LauncherAppWidgetProviderInfo.CLS_CUSTOM_WIDGET_PREFIX + widget.name)
        )
        val clockInfo = provider(ClockWidget::class.java) ?: return false
        // Guard against blank placeholder infos created before plugins finished connecting.
        if (clockInfo.icon != R.mipmap.ic_launcher) return false
        val cols = host.deviceProfile.inv.numColumns
        val rows = host.deviceProfile.inv.numRows
        fun placeAt(widget: Class<*>, col: Int, row: Int, spanX: Int, spanY: Int) {
            if (col + spanX > cols || row + spanY > rows || !screen.isRegionVacant(col, row, spanX, spanY)) return
            val info = provider(widget) ?: return
            host.addPendingItem(
                PendingAddWidgetInfo(info, LauncherSettings.Favorites.CONTAINER_DESKTOP),
                LauncherSettings.Favorites.CONTAINER_DESKTOP, 0, intArrayOf(col, row), spanX, spanY
            )
        }
        if (cols >= 6 && rows >= 4) {
            placeAt(ClockWidget::class.java, 0, 0, 4, 2)
            placeAt(WeatherWidget::class.java, 4, 0, cols - 4, 2)
            placeAt(MediaWidget::class.java, 4, 2, cols - 4, 2)
        } else {
            placeAt(ClockWidget::class.java, 0, 0, cols, 2)
        }
        AbstractFloatingView.closeOpenViews(host, false, AbstractFloatingView.TYPE_WIDGET_RESIZE_FRAME)
        return true
    }
}
