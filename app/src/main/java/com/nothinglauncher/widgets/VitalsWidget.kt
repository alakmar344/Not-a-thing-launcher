package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DotRingGaugeView
import com.nothinglauncher.HardwareControlRepository
import com.nothinglauncher.Intents
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import java.util.Locale

/**
 * 2x2 System Vitals tile: Storage ring + free GB + RAM + opt-in Screen Time.
 * Tap cycles Storage / RAM / Screen Time view; long-press/button opens Storage settings.
 */
class VitalsWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_vitals
    override val descriptionRes = R.string.element_vitals_sub
    override val previewRes = R.drawable.preview_widget_vitals
    override val spanX = 2
    override val spanY = 2
    override val minSpanX = 2
    override val minSpanY = 2

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val appCtx = ctx.applicationContext ?: ctx
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_vitals, host, false)
        val dot = root.findViewById<View>(R.id.vitalsDot)
        val label = root.findViewById<TextView>(R.id.vitalsLabel)
        val ring = root.findViewById<DotRingGaugeView>(R.id.vitalsRing)
        val footer = root.findViewById<TextView>(R.id.vitalsFooter)
        val prefs = com.nothinglauncher.NothingPrefs.get(ctx)
        var mode = prefs.vitalsMode // 0 = storage, 1 = ram, 2 = battery, 3 = screen time

        fun bind() {
            val v = HardwareControlRepository.readVitals(ctx)
            val bat = HardwareControlRepository.readBattery(ctx)
            AccentTheme.applyWidgetSurface(root, ctx, "vitals", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "vitals", defaultLight = false)
            label.setTextColor(sc.textSecondary)
            footer.setTextColor(sc.textSecondary)
            ring.accentColor = AccentTheme.accentColorFor(ctx, sc)
            ring.applySurfaceColors(sc)
            AccentTheme.tintDot(dot, ctx, sc)
            when (mode) {
                0 -> {
                    label.setText(R.string.vitals_storage)
                    ring.progress01 = v.storageUsedPct / 100f
                    ring.highlightActive = v.storageUsedPct >= 88
                    ring.centerText = "${v.storageUsedPct}%"
                    ring.subtitle = "USED"
                    footer.text = String.format(Locale.US, "%.1f GB FREE", v.freeStorageGb)
                }
                1 -> {
                    label.setText(R.string.vitals_ram)
                    ring.progress01 = v.ramUsedPct / 100f
                    ring.highlightActive = v.ramUsedPct >= 85
                    ring.centerText = "${v.ramUsedPct}%"
                    ring.subtitle = "MEM"
                    footer.text = String.format(Locale.US, "%.1f / %.1f GB", v.availRamGb, v.totalRamGb)
                }
                2 -> {
                    label.setText(R.string.battery)
                    val known = bat.levelPct in 0..100
                    ring.progress01 = if (known) bat.levelPct / 100f else 0f
                    ring.highlightActive = bat.charging || (known && bat.levelPct <= 20)
                    ring.centerText = if (known) "${bat.levelPct}%" else "--%"
                    ring.subtitle = if (bat.charging) "CHRG" else if (bat.powerSaveMode) "SAVE" else "BAT"
                    footer.text = if (bat.tempCelsius != 0f) {
                        String.format(Locale.US, "%.1f°C · %s", bat.tempCelsius, if (bat.charging) "CHARGING" else "IDLE")
                    } else {
                        if (bat.charging) "CHARGING" else if (bat.powerSaveMode) "POWER SAVE" else if (known) "BATTERY OK" else "UNAVAILABLE"
                    }
                }
                else -> {
                    label.setText(R.string.vitals_screen)
                    val mins = v.screenTimeMinutesToday
                    if (mins == null) {
                        ring.progress01 = 0f
                        ring.highlightActive = false
                        ring.centerText = "--"
                        ring.subtitle = "ACCESS"
                        footer.setText(R.string.vitals_tap_usage)
                    } else {
                        val h = mins / 60
                        val m = mins % 60
                        ring.progress01 = (mins / 360f).coerceIn(0f, 1f)
                        ring.highlightActive = mins >= 240
                        ring.centerText = if (h > 0) "${h}H" else "${m}M"
                        ring.subtitle = if (h > 0) "${m}M" else "TODAY"
                        footer.text = "${h}H ${m}M ACTIVE"
                    }
                }
            }
        }

        val cycleClick = View.OnClickListener {
            Tactile.tick(it)
            mode = (mode + 1) % 4
            prefs.vitalsMode = mode
            bind()
        }
        footer.setOnClickListener {
            Tactile.tick(it)
            val intent = when (mode) {
                1 -> Intent(Settings.ACTION_MANAGE_ALL_APPLICATIONS_SETTINGS)
                2 -> Intent(Intent.ACTION_POWER_USAGE_SUMMARY)
                3 -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
                else -> Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
            }
            Intents.start(ctx, intent, it)
        }
        val batReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                if (root.isAttachedToWindow && mode == 2) bind()
            }
        }
        var batRegistered = false
        var stateSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null
        val wrapper = LifecycleFrameLayout(ctx) { visible ->
            if (visible && !batRegistered) {
                try {
                    appCtx.registerReceiver(
                        batReceiver,
                        android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                    )
                    batRegistered = true
                } catch (_: Throwable) {}
                bind()
            } else if (!visible && batRegistered) {
                try { appCtx.unregisterReceiver(batReceiver) } catch (_: Throwable) {}
                batRegistered = false
            }
        }.apply {
            addView(root)
            setOnClickListener(cycleClick)
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    stateSub?.unsubscribe()
                    stateSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
                        com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
                        com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
                        com.nothinglauncher.core.LauncherStateStore.Topic.SURFACE,
                        com.nothinglauncher.core.LauncherStateStore.Topic.MODE
                    ) {
                        if (root.isAttachedToWindow) root.post { if (root.isAttachedToWindow) bind() }
                    }
                    bind()
                }

                override fun onViewDetachedFromWindow(v: View) {
                    stateSub?.unsubscribe()
                    stateSub = null
                    if (batRegistered) {
                        try { appCtx.unregisterReceiver(batReceiver) } catch (_: Throwable) {}
                        batRegistered = false
                    }
                }
            })
        }
        bind()
        return wrapper
    }
}
