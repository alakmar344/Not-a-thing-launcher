package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.SharedPreferences
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DayRolloverWatcher
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.mindful.FocusModes
import com.nothinglauncher.mindful.MindfulPauseManager

/**
 * 17th home element (v25): Daily Intention, active Living Mode & Mindful Pause impulse shield.
 * 100% event-driven (0 timers, 0 polling, 0 background battery).
 */
class IntentionWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.nt_element_intention
    override val descriptionRes = R.string.nt_element_intention_sub
    override val previewRes = R.drawable.preview_widget_intention
    override val spanX = 4
    override val spanY = 1
    override val minSpanX = 2
    override val hiddenFromPicker = true
    override val minSpanY = 1

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val prefs = NothingPrefs.get(ctx)
        val root = LayoutInflater.from(ctx).inflate(R.layout.widget_intention, host, false)
        val modePill = root.findViewById<TextView>(R.id.intentionModePill)
        val savedPill = root.findViewById<TextView>(R.id.intentionSavedPill)
        val ecoBadge = root.findViewById<TextView>(R.id.intentionEcoBadge)
        val headline = root.findViewById<TextView>(R.id.intentionText)
        val accentDot = root.findViewById<View>(R.id.intentionAccentDot)

        fun bind() {
            AccentTheme.applyWidgetSurface(root, ctx, "intention", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "intention", defaultLight = false)
            val accent = AccentTheme.accentColorFor(ctx, sc)
            AccentTheme.tintDot(accentDot, ctx, sc)

            modePill.text = FocusModes.effectiveLabel(ctx, prefs)
            AccentTheme.applySurfacePill(modePill, sc, active = false)
            modePill.setTextColor(sc.textSecondary)

            val saved = MindfulPauseManager.impulsesSavedToday(prefs)
            savedPill.text = ctx.getString(R.string.nt_mindful_saved_pill, saved)
            AccentTheme.applySurfacePill(savedPill, sc, active = false)
            savedPill.setTextColor(if (saved > 0) accent else sc.textSecondary)

            ecoBadge.isVisible = prefs.ultraEcoMode
            ecoBadge.setTextColor(accent)

            val intention = MindfulPauseManager.activeIntention(prefs)
            if (intention.isBlank()) {
                headline.setText(R.string.nt_intention_empty)
                headline.setTextColor(sc.textSecondary)
            } else {
                headline.text = intention
                headline.setTextColor(sc.textPrimary)
            }
        }

        val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
            when (key) {
                NothingPrefs.K_ACCENT_PALETTE,
                NothingPrefs.K_FOCUS_MODE,
                NothingPrefs.K_WIDGET_SURFACES,
                NothingPrefs.K_HOME_MODE,
                NothingPrefs.K_AUTO_SCHEDULE_MODES,
                NothingPrefs.K_DAILY_INTENTION,
                NothingPrefs.K_DAILY_INTENTION_DATE,
                NothingPrefs.K_MINDFUL_SAVED_DATE,
                NothingPrefs.K_MINDFUL_SAVED_TODAY,
                NothingPrefs.K_ULTRA_ECO -> if (root.isAttachedToWindow) bind()
            }
        }
        val themeListener: () -> Unit = { if (root.isAttachedToWindow) bind() }

        val wrapper = LifecycleFrameLayout(ctx) { visible ->
            if (visible) bind()
        }.apply {
            addView(root)
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    prefs.addListener(prefListener)
                    AccentTheme.addThemeListener(themeListener)
                    bind()
                }

                override fun onViewDetachedFromWindow(v: View) {
                    prefs.removeListener(prefListener)
                    AccentTheme.removeThemeListener(themeListener)
                }
            })
        }
        DayRolloverWatcher.attach(root) { bind() }

        modePill.setOnClickListener {
            Tactile.tick(it)
            MindfulPauseManager.showModeSheet(ctx) { bind() }
        }
        savedPill.setOnClickListener {
            Tactile.tick(it)
            MindfulPauseManager.showAppsPickerSheet(ctx) { bind() }
        }
        root.setOnClickListener {
            Tactile.tick(it)
            MindfulPauseManager.showIntentionEditor(ctx) { bind() }
        }
        root.setOnLongClickListener {
            Tactile.confirm(it)
            MindfulPauseManager.showModeSheet(ctx) { bind() }
            true
        }

        bind()
        return wrapper
    }
}
