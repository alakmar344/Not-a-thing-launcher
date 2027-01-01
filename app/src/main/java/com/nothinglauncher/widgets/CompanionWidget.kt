package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.TextView
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.R
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.LauncherStateStore

/**
 * Minimal silent stub retained at index 15 of `R.array.custom_widget_providers` so persisted
 * widget IDs for indices 16..19 never shift on upgrades from pre-v1.0 builds.
 * Now dynamically follows `LucentSurfaces.snapshot` (polarity, AMOLED, Frost, Look, Font, Corner).
 */
class CompanionWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.nt_retired_widget_title
    override val descriptionRes = R.string.nt_retired_widget_sub
    override val previewRes = 0
    override val spanX = 4
    override val spanY = 1
    override val minSpanX = 2
    override val minSpanY = 1
    override val autoPressTiles = false
    override val hiddenFromPicker = true

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val d = ctx.resources.displayMetrics.density
        val tv = TextView(ctx).apply {
            text = ctx.getString(R.string.nt_retired_widget_sub)
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding((16f * d).toInt(), (10f * d).toInt(), (16f * d).toInt(), (10f * d).toInt())
            alpha = 0.78f
            FontHelper.applySelected(this)
        }
        fun bind() {
            val snap = LucentSurfaces.snapshot(ctx)
            tv.setTextColor(snap.ink)
            tv.background = LucentSurfaces.forCard(ctx, snap.isDark, snap.tileRadiusPx, amoled = snap.isAmoled)
        }
        bind()
        var sub: LauncherStateStore.Subscription? = null
        tv.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                sub?.unsubscribe()
                sub = LauncherStateStore.subscribeSimple(
                    LauncherStateStore.Topic.THEME,
                    LauncherStateStore.Topic.SURFACE,
                    LauncherStateStore.Topic.CORNER,
                ) { if (tv.isAttachedToWindow) tv.post { if (tv.isAttachedToWindow) bind() } }
            }

            override fun onViewDetachedFromWindow(v: View) {
                sub?.unsubscribe()
                sub = null
            }
        })
        return tv
    }
}
