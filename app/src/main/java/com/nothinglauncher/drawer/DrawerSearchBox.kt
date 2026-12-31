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
import com.nothinglauncher.R
import com.nothinglauncher.core.LauncherBridge

/**
 * v28.0 thumb-zone bottom-anchored Search capsule:
 * spans cleanly across the bottom with room on the trailing edge for the paired ⋮ / ✕ button
 * managed by [NothingAllAppsContainerView].
 */
class DrawerSearchBox @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppsSearchContainerLayout(context, attrs, defStyleAttr) {

    var onQueryChanged: ((String) -> Unit)? = null

    private var watcherAttached = false
    private var lastDark: Boolean? = null
    private var lastFocused: Boolean? = null
    private var navBottomInsetPx: Int = 0
    private var imeLiftPx: Int = 0

    init {
        // Replace AppsSearchContainerLayout's prefixed inline hint icon so only drawableStart renders.
        hint = context.getString(R.string.nt_drawer_search_apps_hint)
    }

    override fun initializeSearch(appsView: ActivityAllAppsContainerView<*>) {
        super.initializeSearch(appsView)
        updateCapsuleSurface(focused = hasFocus())
        if (!watcherAttached) {
            watcherAttached = true
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    val raw = s?.toString().orEmpty()
                    onQueryChanged?.invoke(raw)
                    PipInteractions.notifySearch(raw.trim().length, hasSmartMatch = false, emptyResults = false)
                }
            })
        }
        LauncherBridge.installSearchAlgorithm(
            this,
            NothingSearchAlgorithm(context) { appsView.appsStore?.apps }
        )
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val parentWidth = MeasureSpec.getSize(widthMeasureSpec)
        val lp = layoutParams as? ViewGroup.MarginLayoutParams
        val maxW = (parentWidth - (lp?.leftMargin ?: 0) - (lp?.rightMargin ?: 0)).coerceAtLeast(0)
        val density = resources.displayMetrics.density
        val desiredW = if (com.nothinglauncher.BigScreenUi.isLargeScreen(context)) {
            minOf(maxW, (580f * density).toInt())
        } else {
            maxW
        }
        val hSize = MeasureSpec.getSize(heightMeasureSpec)
        val desiredH = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.EXACTLY && hSize > 0) {
            hSize
        } else {
            (52f * density).toInt()
        }
        val heightSpec = MeasureSpec.makeMeasureSpec(desiredH, MeasureSpec.EXACTLY)
        // Compensate for AppsSearchContainerLayout.onMeasure()'s workspace-grid width shrink so
        // super.onMeasure() still initializes TextView's internal Layout/cursor at full capsule width.
        val launcher = try {
            com.android.launcher3.Launcher.getLauncher(context)
        } catch (_: RuntimeException) {
            null
        }
        val appsRv = (parent as? ActivityAllAppsContainerView<*>)?.activeRecyclerView
        if (launcher != null && appsRv != null && desiredW > 0) {
            val dp = launcher.deviceProfile
            val n = dp.numShownHotseatIcons.coerceAtLeast(2)
            val bs = dp.workspaceIconProfile.cellLayoutBorderSpacePx.x
            val iconVis = kotlin.math.round(
                com.android.launcher3.icons.IconNormalizer.ICON_VISIBLE_AREA_FACTOR *
                    dp.workspaceIconProfile.iconSizePx
            )
            val rvPad = appsRv.paddingLeft + appsRv.paddingRight
            val padSum = paddingLeft + paddingRight
            val targetRowW = ((desiredW - iconVis - padSum - ((n - 1) * bs) / n.toFloat()) * n / (n - 1).toFloat())
                .toInt()
                .coerceAtLeast(desiredW)
            val compensatedW = (targetRowW + rvPad).coerceAtLeast(desiredW)
            super.onMeasure(MeasureSpec.makeMeasureSpec(compensatedW, MeasureSpec.EXACTLY), heightSpec)
            setMeasuredDimension(desiredW, desiredH)
        } else {
            setMeasuredDimension(desiredW, desiredH)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        // Skip AppsSearchContainerLayout.onLayout()'s mContentOverlap shift and translationX override
        // so the paired ⋮ / ✕ action button stays pixel-locked inside the trailing edge.
        translationX = 0f
        if (changed) {
            invalidate()
        }
    }

    override fun onFocusChanged(focused: Boolean, direction: Int, previouslyFocusedRect: Rect?) {
        super.onFocusChanged(focused, direction, previouslyFocusedRect)
        updateCapsuleSurface(focused)
    }

    fun updateCapsuleSurface(focused: Boolean = hasFocus()) {
        val dark = LiquidGlassDrawable.isNight(context)
        if (lastDark == dark && lastFocused == focused) return
        lastDark = dark
        lastFocused = focused
        val radius = 26f * resources.displayMetrics.density
        val stroke = if (focused) AccentTheme.accentColor(context) else 0
        background = LiquidGlassDrawable.forPill(context, darkMode = dark, radiusPx = radius, accentStrokeColor = stroke)
    }

    fun refreshTheme() {
        lastDark = null
        updateCapsuleSurface(hasFocus())
    }

    fun applyBottomInsets(navBottomPx: Int, imeLiftPx: Int) {
        this.navBottomInsetPx = navBottomPx.coerceAtLeast(0)
        this.imeLiftPx = imeLiftPx.coerceAtLeast(0)
        val lp = layoutParams as? ViewGroup.MarginLayoutParams ?: return
        val baseMargin = (14f * resources.displayMetrics.density).toInt()
        val targetBottom = this.navBottomInsetPx + this.imeLiftPx + baseMargin
        if (lp.bottomMargin != targetBottom) {
            lp.bottomMargin = targetBottom
            layoutParams = lp
        }
    }

    fun restingBottomMarginPx(): Int {
        val baseMargin = (14f * resources.displayMetrics.density).toInt()
        return navBottomInsetPx + imeLiftPx + baseMargin
    }

    override fun clearSearchResult() {
        super.clearSearchResult()
        onQueryChanged?.invoke("")
        PipInteractions.notifySearch(0, hasSmartMatch = false, emptyResults = false)
    }

    override fun setInsets(insets: Rect) {
        val hMargin = (20f * resources.displayMetrics.density).toInt()
        val baseMargin = (14f * resources.displayMetrics.density).toInt()
        navBottomInsetPx = insets.bottom.coerceAtLeast(0)
        (layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.topMargin = (8f * resources.displayMetrics.density).toInt()
            it.leftMargin = insets.left + hMargin
            it.rightMargin = insets.right + hMargin
            it.bottomMargin = navBottomInsetPx + imeLiftPx + baseMargin
            layoutParams = it
        }
        updateCapsuleSurface(hasFocus())
    }
}
