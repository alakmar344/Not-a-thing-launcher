package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.view.Gravity
import android.view.View
import android.widget.TextView
import com.nothinglauncher.R
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.LucentSurfaceDrawable

/**
 * Minimal silent stub retained at index 15 of `R.array.custom_widget_providers` so persisted
 * widget IDs for indices 16..19 never shift on upgrades from pre-v1.0 builds.
 * Hidden from the v1.0 widget picker.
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
        val night = (ctx.resources.configuration.uiMode and
            android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val snap = com.nothinglauncher.core.data.BootPrefs.snapshot
        return TextView(ctx).apply {
            text = ctx.getString(R.string.nt_retired_widget_sub)
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding((16f * d).toInt(), (10f * d).toInt(), (16f * d).toInt(), (10f * d).toInt())
            setTextColor(if (night) DesignTokens.OBSIDIAN_INK else DesignTokens.PAPER_INK)
            alpha = 0.72f
            FontHelper.applySelected(this)
            background = LucentSurfaceDrawable(
                cornerRadiusPx = ctx.resources.getDimension(R.dimen.tile_radius),
                darkMode = night,
                density = d,
                frostPct = snap.frostLevelPct,
                look = when (snap.lookPreset) {
                    com.nothinglauncher.core.data.BootPrefs.LookPreset.CLASSIC -> LucentSurfaceDrawable.Look.CLASSIC
                    com.nothinglauncher.core.data.BootPrefs.LookPreset.LUCENT -> LucentSurfaceDrawable.Look.LUCENT
                    com.nothinglauncher.core.data.BootPrefs.LookPreset.ADAPTIVE -> LucentSurfaceDrawable.Look.ADAPTIVE
                }
            )
        }
    }
}
