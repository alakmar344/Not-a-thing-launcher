package com.nothinglauncher.drawer

import android.content.Context
import android.graphics.Rect
import android.text.Editable
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.ViewGroup
import com.android.launcher3.allapps.ActivityAllAppsContainerView
import com.android.launcher3.allapps.search.AppsSearchContainerLayout
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.core.LauncherBridge

/**
 * Upgraded drawer Command Bar placed under [DrawerHeader].
 * Wires [NothingSearchAlgorithm] cleanly into Launcher3's `AppsSearchContainerLayout` via [LauncherBridge].
 */
class DrawerSearchBox @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppsSearchContainerLayout(context, attrs, defStyleAttr) {

    private var watcherAttached = false

    override fun initializeSearch(appsView: ActivityAllAppsContainerView<*>) {
        super.initializeSearch(appsView)
        background = com.nothinglauncher.LiquidGlassDrawable.forPill(context)
        if (!watcherAttached) {
            watcherAttached = true
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    val len = s?.toString()?.trim()?.length ?: 0
                    PipInteractions.notifySearch(len, hasSmartMatch = false, emptyResults = false)
                }
            })
        }
        // Swap stock DefaultAppSearchAlgorithm for NothingSearchAlgorithm through LauncherBridge.
        LauncherBridge.installSearchAlgorithm(this, NothingSearchAlgorithm(context))
    }

    override fun clearSearchResult() {
        super.clearSearchResult()
        PipInteractions.notifySearch(0, hasSmartMatch = false, emptyResults = false)
    }

    private var lastDark: Boolean? = null

    override fun setInsets(insets: Rect) {
        (layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.topMargin = 0
            it.leftMargin = insets.left
            it.rightMargin = insets.right
            layoutParams = it
        }
        val dark = com.nothinglauncher.LiquidGlassDrawable.isNight(context)
        if (lastDark != dark) {
            lastDark = dark
            background = com.nothinglauncher.LiquidGlassDrawable.forPill(context, darkMode = dark)
        }
    }
}
