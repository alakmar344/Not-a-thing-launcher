package com.nothinglauncher.home

import android.app.WallpaperManager
import android.content.Context
import android.util.AttributeSet
import com.android.launcher3.LauncherAppState
import com.android.launcher3.Workspace
import com.android.launcher3.pageindicators.PageIndicatorDots
import com.android.launcher3.util.Executors

/**
 * Product [Workspace] subclass (wired via `res/layout/launcher.xml` overlay — zero edits to
 * `third_party/aosp/`) that guards [setWallpaperDimension] on devices where [WallpaperManager]
 * is disabled or stubbed (e.g., Android 12 ATD, kiosk, or headless enterprise profiles where
 * `DisabledWallpaperManager.getDesiredMinimumWidth()` throws an uncaught `NullPointerException`).
 */
class NothingWorkspace @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : Workspace<PageIndicatorDots>(context, attrs, defStyle) {

    override fun setWallpaperDimension() {
        val wm = try {
            WallpaperManager.getInstance(context)
        } catch (_: Throwable) {
            return
        } ?: return
        try {
            if (!wm.isWallpaperSupported) return
        } catch (_: Throwable) {
            return
        }
        Executors.THREAD_POOL_EXECUTOR.execute {
            try {
                val size = LauncherAppState.getIDP(context).defaultWallpaperSize
                if (size.x != wm.desiredMinimumWidth || size.y != wm.desiredMinimumHeight) {
                    wm.suggestDesiredDimensions(size.x, size.y)
                }
            } catch (_: Throwable) {
                // DisabledWallpaperManager and stubbed wallpaper services can throw NPE/SecurityException.
            }
        }
    }
}
