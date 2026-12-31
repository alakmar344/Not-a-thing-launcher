package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import android.view.View
import android.view.ViewGroup
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.NothingLockAccessibilityService
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.core.FontHelper

/**
 * 20th home element (index 19 — append-only): Nothing OS 5 **1×1 Quick Settings Tile** widget.
 * Tap executes the active tile action; long-tap cycles cleanly across Torch / Wi-Fi / BT /
 * DND / Awake / Lock / Clean Check / Focus Timer.
 */
class QuickTile1x1Widget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.nt_element_quick_tile_1x1
    override val descriptionRes = R.string.nt_element_quick_tile_1x1_sub
    override val spanX = 1
    override val spanY = 1
    override val minSpanX = 1
    override val minSpanY = 1

    enum class Action(val shortLabel: String, val badge: String) {
        WIFI("Wi-Fi", "WF"),
        BLUETOOTH("Bluetooth", "BT"),
        DND("DND", "DN"),
        AWAKE("Awake", "AW"),
        LOCK("Lock", "LK"),
        CLEAN("Clean", "CL"),
        SETTINGS("Settings", "ST"),
    }

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val prefs = NothingPrefs.get(ctx)
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        val badgeTv = TextView(ctx).apply {
            textSize = 15f
            gravity = Gravity.CENTER
            FontHelper.applySelected(this)
        }
        val labelTv = TextView(ctx).apply {
            textSize = 10f
            gravity = Gravity.CENTER
            maxLines = 1
            FontHelper.applySelected(this)
        }
        root.addView(badgeTv)
        root.addView(labelTv)

        fun currentAction(): Action {
            val sp = ctx.getSharedPreferences("nt_quick_tile_1x1", Context.MODE_PRIVATE)
            val idx = sp.getInt("action_idx_${host.appWidgetId}", 0)
            return Action.entries[idx.mod(Action.entries.size)]
        }

        fun cycleAction() {
            val sp = ctx.getSharedPreferences("nt_quick_tile_1x1", Context.MODE_PRIVATE)
            val next = (sp.getInt("action_idx_${host.appWidgetId}", 0) + 1).mod(Action.entries.size)
            sp.edit().putInt("action_idx_${host.appWidgetId}", next).apply()
        }

        fun bind() {
            val act = currentAction()
            AccentTheme.applyWidgetSurface(root, ctx, "quick_tile_1x1", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "quick_tile_1x1", defaultLight = false)
            val accent = AccentTheme.accentColorFor(ctx, sc)
            badgeTv.text = act.badge
            badgeTv.setTextColor(if (act == Action.AWAKE && prefs.caffeineEnabled) accent else sc.textPrimary)
            labelTv.text = act.shortLabel
            labelTv.setTextColor(sc.textSecondary)
            root.contentDescription = "${act.shortLabel} quick tile. Long press to switch tile."
        }

        root.setOnClickListener {
            Tactile.tick(it)
            when (currentAction()) {
                Action.WIFI -> runCatching {
                    ctx.startActivity(Intent(Settings.Panel.ACTION_WIFI).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                Action.BLUETOOTH -> runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                Action.DND -> runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                Action.AWAKE -> {
                    prefs.caffeineEnabled = !prefs.caffeineEnabled
                    bind()
                }
                Action.LOCK -> NothingLockAccessibilityService.lockScreenNow()
                Action.CLEAN -> runCatching {
                    ctx.startActivity(
                        Intent(ctx, com.nothinglauncher.feature.debloat.DeclutterActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
                Action.SETTINGS -> runCatching {
                    val cls = Class.forName("com.nothinglauncher.settings.NothingSettingsActivity")
                    ctx.startActivity(Intent(ctx, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
        }
        root.setOnLongClickListener {
            Tactile.confirm(it)
            cycleAction()
            bind()
            true
        }

        val themeListener: () -> Unit = { if (root.isAttachedToWindow) bind() }
        return LifecycleFrameLayout(ctx) { visible -> if (visible) bind() }.apply {
            addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    AccentTheme.addThemeListener(themeListener)
                    bind()
                }

                override fun onViewDetachedFromWindow(v: View) {
                    AccentTheme.removeThemeListener(themeListener)
                }
            })
        }
    }
}
