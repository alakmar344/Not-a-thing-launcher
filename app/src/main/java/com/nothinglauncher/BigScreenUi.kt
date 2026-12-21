package com.nothinglauncher

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.nothinglauncher.core.DevicePostureManager
import kotlin.math.min

/**
 * Responsive layout breakpoints for phones, foldables, tablets, landscape docks,
 * and desktop windowing across every Not a Thing surface.
 *
 * Delegates policy decisions to [DevicePostureManager] (backed by Jetpack WindowManager 1.5.1)
 * while preserving the existing lightweight helper API.
 */
object BigScreenUi {

    fun isLargeScreen(context: Context): Boolean =
        DevicePostureManager.snapshot(context).isLargeScreen

    fun isUltraWide(context: Context): Boolean =
        DevicePostureManager.snapshot(context).isUltraWide

    /** Columns for Minimal List mode inside the App Drawer (1 on phone, 2 on tablet/foldable, 3 on ultra-wide). */
    fun drawerListColumns(context: Context): Int =
        DevicePostureManager.policy(context).drawerListColumns

    /** Columns for Command Search cards on wide displays. */
    fun searchCommandColumns(context: Context): Int =
        DevicePostureManager.policy(context).searchCommandColumns

    /** Maximum width for floating bottom sheets on tablets/foldables so they never stretch edge-to-edge or span hinges. */
    fun sheetWindowWidthPx(context: Context): Int =
        DevicePostureManager.sheetWindowWidthPx(context)

    /** Maximum height for bottom sheets so they stay scroll-safe on short landscape phones and split-screen. */
    fun sheetWindowMaxHeightPx(context: Context): Int =
        DevicePostureManager.sheetMaxHeightPx(context)

    /** Centers and caps wide single-column containers on tablets/foldables. */
    fun applyMaxWidth(view: View, maxWidthDp: Int = 760) {
        val cfg = view.resources.configuration
        val lp = view.layoutParams ?: return
        if (cfg.screenWidthDp < maxWidthDp + 48) {
            if (lp.width != ViewGroup.LayoutParams.MATCH_PARENT && lp.width > 0) {
                lp.width = ViewGroup.LayoutParams.MATCH_PARENT
                view.layoutParams = lp
            }
            return
        }
        val dm = view.resources.displayMetrics
        val maxPx = (maxWidthDp * dm.density).toInt()
        lp.width = min(dm.widthPixels, maxPx)
        if (lp is FrameLayout.LayoutParams) lp.gravity = Gravity.CENTER_HORIZONTAL
        view.layoutParams = lp
    }
}
