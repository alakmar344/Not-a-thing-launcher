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

/**
 * Upgraded drawer Command Bar placed under [DrawerHeader].
 * Wires [NothingSearchAlgorithm] cleanly into Launcher3's `AppsSearchContainerLayout`.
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
                    if (len == 0) {
                        PipInteractions.notifySearch(0, hasSmartMatch = false, emptyResults = false)
                    } else {
                        PipInteractions.notifySearch(len, hasSmartMatch = false, emptyResults = false)
                    }
                }
            })
        }
        // Swap stock DefaultAppSearchAlgorithm for NothingSearchAlgorithm using AllAppsSearchBarController's
        // existing text watcher, IME editor listener, and callback wiring.
        try {
            val controller = SEARCH_CONTROLLER_FIELD?.get(this) as? com.android.launcher3.allapps.search.AllAppsSearchBarController
            controller?.initialize(NothingSearchAlgorithm(context), this, com.android.launcher3.views.ActivityContext.lookupContext(context), this)
        } catch (_: Throwable) {
            // Graceful fallback to stock search algorithm if field signature ever changes.
        }
    }

    override fun clearSearchResult() {
        super.clearSearchResult()
        PipInteractions.notifySearch(0, hasSmartMatch = false, emptyResults = false)
    }

    private companion object {
        val SEARCH_CONTROLLER_FIELD: java.lang.reflect.Field? by lazy {
            try {
                AppsSearchContainerLayout::class.java.getDeclaredField("mSearchBarController").apply {
                    isAccessible = true
                }
            } catch (_: Throwable) {
                null
            }
        }
    }

    override fun setInsets(insets: Rect) {
        (layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.topMargin = 0
            layoutParams = it
        }
    }
}
