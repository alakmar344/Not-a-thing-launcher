package com.nothinglauncher.widgets

import android.app.NotificationManager
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.HardwareControlRepository
import com.nothinglauncher.Intents
import com.nothinglauncher.NothingLockAccessibilityService
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.feature.debloat.DeclutterActivity
import com.nothinglauncher.settings.NothingSettingsActivity

/**
 * 20th home element (index 19 — append-only): Nothing OS 5 **1×1 Quick Settings Tile** widget.
 * Tap executes the active tile action; long-tap cycles cleanly across Wi-Fi / BT / DND /
 * Awake / Lock / Torch / Clean / Settings.
 */
class QuickTile1x1Widget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.nt_element_quick_tile_1x1
    override val descriptionRes = R.string.nt_element_quick_tile_1x1_sub
    override val spanX = 1
    override val spanY = 1
    override val minSpanX = 1
    override val minSpanY = 1
    override val hiddenFromPicker = true

    enum class Action(val shortLabel: String, val badge: String) {
        WIFI("Wi-Fi", "WF"),
        BLUETOOTH("Bluetooth", "BT"),
        DND("DND", "DN"),
        AWAKE("Awake", "AW"),
        LOCK("Lock", "LK"),
        TORCH("Torch", "TR"),
        CLEAN("Clean", "CL"),
        SETTINGS("Settings", "ST"),
    }

    companion object {
        private const val PREFS_FILE = "nt_quick_tile_1x1"

        fun removeState(context: Context, appWidgetId: Int) {
            context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                .edit()
                .remove("action_idx_$appWidgetId")
                .apply()
        }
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
            val sp = ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            val idx = sp.getInt("action_idx_${host.appWidgetId}", 0)
            return Action.entries[idx.mod(Action.entries.size)]
        }

        fun cycleAction() {
            val sp = ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
            val next = (sp.getInt("action_idx_${host.appWidgetId}", 0) + 1).mod(Action.entries.size)
            sp.edit().putInt("action_idx_${host.appWidgetId}", next).apply()
        }

        fun bind() {
            val act = currentAction()
            AccentTheme.applyWidgetSurface(root, ctx, "quick_tile_1x1", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "quick_tile_1x1", defaultLight = false)
            val accent = AccentTheme.accentColorFor(ctx, sc)
            val active = (act == Action.AWAKE && prefs.caffeineEnabled) ||
                (act == Action.TORCH && HardwareControlRepository.torchOn)
            badgeTv.text = act.badge
            badgeTv.setTextColor(if (active) accent else sc.textPrimary)
            labelTv.text = act.shortLabel
            labelTv.setTextColor(sc.textSecondary)
            root.contentDescription = ctx.getString(R.string.nt_widget_quick_tile_cd, act.shortLabel)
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
                Action.DND -> {
                    val nm = ctx.getSystemService(NotificationManager::class.java)
                    if (nm != null && nm.isNotificationPolicyAccessGranted) {
                        val next = if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                            NotificationManager.INTERRUPTION_FILTER_PRIORITY
                        } else {
                            NotificationManager.INTERRUPTION_FILTER_ALL
                        }
                        nm.setInterruptionFilter(next)
                    } else {
                        runCatching {
                            ctx.startActivity(Intent(Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }
                Action.AWAKE -> {
                    prefs.caffeineEnabled = !prefs.caffeineEnabled
                    AccentTheme.notifyThemeChanged()
                    bind()
                }
                Action.LOCK -> {
                    if (!NothingLockAccessibilityService.lockScreenNow()) {
                        Toast.makeText(ctx, R.string.nt_lock_permission_body, Toast.LENGTH_LONG).show()
                        Intents.openAccessibilitySettings(ctx)
                    }
                }
                Action.TORCH -> {
                    HardwareControlRepository.toggleTorch(ctx)
                    bind()
                }
                Action.CLEAN -> runCatching {
                    ctx.startActivity(Intent(ctx, DeclutterActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                Action.SETTINGS -> runCatching {
                    ctx.startActivity(Intent(ctx, NothingSettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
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
