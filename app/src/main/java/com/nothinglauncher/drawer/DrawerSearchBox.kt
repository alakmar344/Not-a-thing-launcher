package com.nothinglauncher.drawer

import android.content.Context
import android.graphics.Rect
import android.text.Editable
import android.text.TextWatcher
import android.util.AttributeSet
import android.view.ViewGroup
import com.android.launcher3.allapps.ActivityAllAppsContainerView
import com.android.launcher3.allapps.search.AppsSearchContainerLayout
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.core.LauncherBridge

/**
 * Upgraded drawer Command Bar placed under [DrawerHeader]:
 * elevated satin capsule with subtle accent focus ring and [NothingSearchAlgorithm].
 */
class DrawerSearchBox @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppsSearchContainerLayout(context, attrs, defStyleAttr) {

    private var watcherAttached = false
    private var lastDark: Boolean? = null
    private var lastFocused: Boolean? = null

    override fun initializeSearch(appsView: ActivityAllAppsContainerView<*>) {
        super.initializeSearch(appsView)
        updateCapsuleSurface(focused = hasFocus())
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
        LauncherBridge.installSearchAlgorithm(this, NothingSearchAlgorithm(context))
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        updateCapsuleSurface(focused)
    }

    private fun updateCapsuleSurface(focused: Boolean) {
        val dark = LiquidGlassDrawable.isNight(context)
        if (lastDark == dark && lastFocused == focused) return
        lastDark = dark
        lastFocused = focused
        val radius = 25f * resources.displayMetrics.density
        val stroke = if (focused) AccentTheme.accentColor(context) else 0
        background = LiquidGlassDrawable.forPill(context, darkMode = dark, radiusPx = radius, accentStrokeColor = stroke)
    }

    override fun clearSearchResult() {
        super.clearSearchResult()
        PipInteractions.notifySearch(0, hasSmartMatch = false, emptyResults = false)
    }

    override fun setInsets(insets: Rect) {
        val hMargin = (20f * resources.displayMetrics.density).toInt()
        (layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.topMargin = (4f * resources.displayMetrics.density).toInt()
            it.leftMargin = insets.left + hMargin
            it.rightMargin = insets.right + hMargin
            layoutParams = it
        }
        updateCapsuleSurface(hasFocus())
    }
}
