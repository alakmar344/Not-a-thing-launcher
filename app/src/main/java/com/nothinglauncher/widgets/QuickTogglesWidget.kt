package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.HardwareControlRepository
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Tactile

/**
 * Glyph Switchboard (4x1): tactile hardware control pills directly on Home
 * (Torch, Essential Focus Mode, Caffeine Screen-Awake, Sound/Vibrate).
 */
class QuickTogglesWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.element_toggles
    override val descriptionRes = R.string.element_toggles_sub
    override val previewRes = R.drawable.preview_widget_toggles
    override val spanX = 4
    override val spanY = 1
    override val minSpanX = 4
    override val minSpanY = 1
    override val autoPressTiles = false

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val appCtx = ctx.applicationContext ?: ctx
        val prefs = NothingPrefs.get(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_quick_toggles, host, false)

        val torchBtn = root.findViewById<View>(R.id.wtTorch)
        val focusBtn = root.findViewById<View>(R.id.wtFocus)
        val caffeineBtn = root.findViewById<View>(R.id.wtCaffeine)
        val soundBtn = root.findViewById<View>(R.id.wtSound)

        listOf(torchBtn, focusBtn, caffeineBtn, soundBtn).forEach { Tactile.press(it, 0.94f) }

        fun bind() {
            fun style(btn: View, iconId: Int, labelId: Int, active: Boolean) {
                val sc = AccentTheme.applySurfaceTile(btn, ctx, "toggles", active, defaultLight = false)
                val accent = AccentTheme.accentColorFor(ctx, sc)
                btn.findViewById<ImageView>(iconId).setColorFilter(
                    if (active && !prefs.focusMode) accent else sc.textPrimary
                )
                btn.findViewById<TextView>(labelId).setTextColor(if (active) sc.textPrimary else sc.textSecondary)
                btn.isSelected = active
            }

            style(torchBtn, R.id.wtTorchIcon, R.id.wtTorchLabel, HardwareControlRepository.torchOn)
            style(focusBtn, R.id.wtFocusIcon, R.id.wtFocusLabel, prefs.focusMode)
            style(caffeineBtn, R.id.wtCaffeineIcon, R.id.wtCaffeineLabel, prefs.caffeineEnabled)
            val ringer = HardwareControlRepository.ringerMode(ctx)
            style(soundBtn, R.id.wtSoundIcon, R.id.wtSoundLabel, ringer != AudioManager.RINGER_MODE_NORMAL)
            soundBtn.findViewById<TextView>(R.id.wtSoundLabel).setText(
                when (ringer) {
                    AudioManager.RINGER_MODE_VIBRATE -> R.string.sound_vibrate
                    AudioManager.RINGER_MODE_SILENT -> R.string.sound_silent
                    else -> R.string.toggle_sound
                }
            )
        }

        val ringerReceiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: android.content.Intent?) {
                if (root.isAttachedToWindow) bind()
            }
        }
        var ringerRegistered = false
        val torchListener: (Boolean) -> Unit = { if (root.isAttachedToWindow) bind() }
        var stateSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null

        val wrapper = LifecycleFrameLayout(ctx) { visible ->
            if (visible && !ringerRegistered) {
                try {
                    androidx.core.content.ContextCompat.registerReceiver(
                        appCtx,
                        ringerReceiver,
                        android.content.IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
                        androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
                    )
                    ringerRegistered = true
                } catch (_: Throwable) {}
                bind()
            } else if (!visible && ringerRegistered) {
                try { appCtx.unregisterReceiver(ringerReceiver) } catch (_: Throwable) {}
                ringerRegistered = false
            }
        }.apply {
            addView(root)
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    HardwareControlRepository.addTorchListener(ctx, torchListener)
                    stateSub?.unsubscribe()
                    stateSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
                        com.nothinglauncher.core.LauncherStateStore.Topic.MODE,
                        com.nothinglauncher.core.LauncherStateStore.Topic.DESK,
                        com.nothinglauncher.core.LauncherStateStore.Topic.THEME,
                        com.nothinglauncher.core.LauncherStateStore.Topic.ACCENT,
                        com.nothinglauncher.core.LauncherStateStore.Topic.SURFACE
                    ) {
                        if (root.isAttachedToWindow) root.post { if (root.isAttachedToWindow) bind() }
                    }
                    bind()
                }

                override fun onViewDetachedFromWindow(v: View) {
                    HardwareControlRepository.removeTorchListener(torchListener)
                    stateSub?.unsubscribe()
                    stateSub = null
                    if (ringerRegistered) {
                        try { appCtx.unregisterReceiver(ringerReceiver) } catch (_: Throwable) {}
                        ringerRegistered = false
                    }
                }
            })
        }

        torchBtn.setOnClickListener {
            Tactile.confirm(it)
            HardwareControlRepository.toggleTorch(ctx)
            if (HardwareControlRepository.torchOn) PipInteractions.notifyBeaconFlare() else PipInteractions.notifyNod()
            bind()
        }
        focusBtn.setOnClickListener {
            Tactile.confirm(it)
            prefs.focusMode = !prefs.focusMode
            PipInteractions.notifyNod()
            bind()
        }
        caffeineBtn.setOnClickListener {
            Tactile.confirm(it)
            prefs.caffeineEnabled = !prefs.caffeineEnabled
            PipInteractions.notifyNod()
            bind()
        }
        soundBtn.setOnClickListener {
            Tactile.confirm(it)
            HardwareControlRepository.cycleRingerOrOpenSettings(ctx)
            bind()
        }

        bind()
        return wrapper
    }
}
