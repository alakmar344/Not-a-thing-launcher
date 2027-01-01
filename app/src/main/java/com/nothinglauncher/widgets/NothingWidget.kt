package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.pm.ActivityInfo
import android.graphics.Outline
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo
import com.android.systemui.plugins.CustomWidgetPlugin
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.LauncherStateStore
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.perf.HomeSurfaceVisibility

/**
 * Shared v1.5 base host for every Not a Thing dot-matrix widget.
 *
 * Inside [onViewCreated], `WidgetChrome` automatically:
 * 1. Opts out of AOSP's 16dp `RoundedCornerEnforcement` via `android.R.id.background` +
 *    `clipToOutline = true` using the live concentric `CornerLanguage` `tile_radius` (`26dp` default).
 * 2. Subscribes once per attached widget to [LauncherStateStore] for live `FONT`, `CORNER`,
 *    `SURFACE`, `THEME`, `ACCENT`, and `DENSITY` updates across all 20 widgets uniformly.
 * 3. Preserves semantic optical font weights (`REGULAR`/`MEDIUM`/`SEMIBOLD`) and monospace flags.
 */
abstract class NothingWidget(protected val appContext: Context) : CustomWidgetPlugin {

    abstract val labelRes: Int
    abstract val descriptionRes: Int
    open val previewRes: Int = 0
    open val spanX: Int = 4
    open val spanY: Int = 2
    open val minSpanX: Int = 2
    open val minSpanY: Int = 1
    open val autoPressTiles: Boolean = true
    open val hiddenFromPicker: Boolean = false
    open val resizeMode: Int =
        AppWidgetProviderInfo.RESIZE_HORIZONTAL or AppWidgetProviderInfo.RESIZE_VERTICAL

    internal open class LifecycleFrameLayout(
        context: Context,
        private val onVisibilityChangedCallback: (visible: Boolean) -> Unit
    ) : FrameLayout(context) {
        private val hostVisibilityListener = { dispatchVisibility() }

        private fun dispatchVisibility() {
            onVisibilityChangedCallback(HomeSurfaceVisibility.isActive(this))
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            HomeSurfaceVisibility.addListener(hostVisibilityListener)
            dispatchVisibility()
        }

        override fun onDetachedFromWindow() {
            HomeSurfaceVisibility.removeListener(hostVisibilityListener)
            onVisibilityChangedCallback(false)
            super.onDetachedFromWindow()
        }

        override fun onWindowVisibilityChanged(visibility: Int) {
            super.onWindowVisibilityChanged(visibility)
            dispatchVisibility()
        }

        override fun onVisibilityAggregated(isVisible: Boolean) {
            super.onVisibilityAggregated(isVisible)
            onVisibilityChangedCallback(
                isVisible && isShown && HomeSurfaceVisibility.isHostVisible(this)
            )
        }
    }

    abstract fun createView(host: AppWidgetHostView): View

    private companion object {
        const val MAX_SPAN = 12

        fun updateLucentRadiiRecursive(view: View, radiusPx: Float) {
            (view.background as? LucentSurfaceDrawable)?.let { d ->
                d.updateCornerRadiusPx(radiusPx)
            }
            if (view is ViewGroup) {
                for (i in 0 until view.childCount) {
                    updateLucentRadiiRecursive(view.getChildAt(i), radiusPx)
                }
            }
        }
    }

    final override fun onViewCreated(parent: AppWidgetHostView) {
        parent.removeAllViews()
        parent.setPadding(0, 0, 0, 0)
        val view = createView(parent)

        // Wrap in a chrome container tagged @android:id/background + clipToOutline so AOSP's
        // RoundedCornerEnforcement respects our real concentric tile_radius (26dp default, scaled
        // live by CornerLanguage) instead of force-clipping widgets and resize frames to 16dp.
        val chrome = FrameLayout(parent.context).apply {
            id = android.R.id.background
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, outline: Outline) {
                    val r = LucentSurfaces.scaledCornerPx(v.context, DesignTokens.CORNER_TILE_DP)
                    outline.setRoundRect(0, 0, v.width, v.height, r)
                }
            }
            addView(
                view,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
        }
        // Apply live FontHelper v2 tagging immediately (non-destructive weight preservation).
        FontHelper.applyRecursivePreservingWeight(view)

        var sub: LauncherStateStore.Subscription? = null
        chrome.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                sub?.unsubscribe()
                sub = LauncherStateStore.subscribe(
                    LauncherStateStore.Topic.FONT,
                    LauncherStateStore.Topic.CORNER,
                    LauncherStateStore.Topic.DENSITY,
                    LauncherStateStore.Topic.THEME,
                    LauncherStateStore.Topic.SURFACE,
                    LauncherStateStore.Topic.ACCENT,
                ) { topics ->
                    if (!v.isAttachedToWindow) return@subscribe
                    if (LauncherStateStore.Topic.FONT in topics) {
                        FontHelper.applyRecursivePreservingWeight(view)
                    }
                    if (LauncherStateStore.Topic.CORNER in topics) {
                        val r = LucentSurfaces.scaledCornerPx(v.context, DesignTokens.CORNER_TILE_DP)
                        updateLucentRadiiRecursive(view, r)
                        v.invalidateOutline()
                    }
                    v.invalidate()
                }
            }

            override fun onViewDetachedFromWindow(v: View) {
                sub?.unsubscribe()
                sub = null
            }
        })

        parent.addView(
            chrome,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        if (autoPressTiles) {
            com.nothinglauncher.Tactile.pressTiles(view, pressedScale = 0.975f)
        }
    }

    override fun updateWidgetInfo(info: AppWidgetProviderInfo, context: Context) {
        val provider = ComponentName(
            context.packageName,
            LauncherAppWidgetProviderInfo.CLS_CUSTOM_WIDGET_PREFIX + javaClass.name
        )
        val ai = ActivityInfo().apply {
            packageName = context.packageName
            name = javaClass.name
            applicationInfo = context.applicationInfo
        }
        com.nothinglauncher.core.LauncherBridge.installProviderInfo(info, provider, ai)
        info.label = context.getString(labelRes)
        info.icon = com.nothinglauncher.R.mipmap.ic_launcher
        info.initialLayout = 0
        info.configure = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.widgetFeatures = if (hiddenFromPicker) {
                AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER
            } else {
                0
            }
        }
        info.minWidth = 0
        info.minHeight = 0
        info.minResizeWidth = 0
        info.minResizeHeight = 0
        info.updatePeriodMillis = 0
        info.autoAdvanceViewId = View.NO_ID
        info.initialKeyguardLayout = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            info.targetCellWidth = spanX
            info.targetCellHeight = spanY
            info.maxResizeWidth = 0
            info.maxResizeHeight = 0
        }
        info.previewImage = previewRes
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            info.previewLayout = 0
            info.descriptionRes = descriptionRes
        }
        info.resizeMode = resizeMode
        info.widgetCategory = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN
        if (info is LauncherAppWidgetProviderInfo) {
            info.spanX = spanX
            info.spanY = spanY
            info.minSpanX = minSpanX
            info.minSpanY = minSpanY
            info.maxSpanX = MAX_SPAN
            info.maxSpanY = MAX_SPAN
        }
    }
}
