package com.nothinglauncher.mindful

import android.content.Context
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import java.util.Calendar

/**
 * Context-adaptive Living Modes (`AUTO`, `STANDARD`, `DEEP_WORK`, `ZEN`, `NIGHT`).
 *
 * Evaluated lazily on resume, rollover, or mode switches with zero alarms, zero WorkManager jobs,
 * and zero background services (true zero-idle battery footprint).
 */
object FocusModes {

    enum class HomeMode(val labelRes: Int, val shortLabelRes: Int) {
        AUTO(R.string.nt_mode_auto, R.string.nt_mode_auto),
        STANDARD(R.string.nt_mode_standard, R.string.nt_mode_standard_short),
        DEEP_WORK(R.string.nt_mode_deep_work, R.string.nt_mode_work_short),
        ZEN(R.string.nt_mode_zen, R.string.nt_mode_zen),
        NIGHT(R.string.nt_mode_night, R.string.nt_mode_night)
    }

    /** Resolves the active concrete mode (`STANDARD`, `DEEP_WORK`, `ZEN`, or `NIGHT`). */
    fun resolveEffectiveMode(
        prefs: NothingPrefs,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): HomeMode {
        val selected = prefs.homeMode
        if (selected != HomeMode.AUTO) return selected
        if (!prefs.autoScheduleModes) return HomeMode.STANDARD
        return when (hourOfDay) {
            in 22..23, in 0..6 -> HomeMode.NIGHT
            in 9..16 -> HomeMode.DEEP_WORK
            else -> HomeMode.STANDARD
        }
    }

    fun effectiveLabel(
        context: Context,
        prefs: NothingPrefs = NothingPrefs.get(context),
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): String {
        val effective = resolveEffectiveMode(prefs, hourOfDay)
        val effLabel = context.getString(effective.shortLabelRes)
        return if (prefs.homeMode == HomeMode.AUTO && prefs.autoScheduleModes) {
            context.getString(R.string.nt_mode_auto_fmt, effLabel)
        } else {
            context.getString(effective.labelRes)
        }
    }

    fun shouldDimDots(
        prefs: NothingPrefs,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): Boolean {
        val m = resolveEffectiveMode(prefs, hourOfDay)
        return m == HomeMode.DEEP_WORK || m == HomeMode.ZEN || m == HomeMode.NIGHT
    }

    fun shouldCalmLabels(
        prefs: NothingPrefs,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): Boolean = resolveEffectiveMode(prefs, hourOfDay) == HomeMode.ZEN

    fun shouldMuteWhispers(
        prefs: NothingPrefs,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): Boolean {
        val m = resolveEffectiveMode(prefs, hourOfDay)
        return m == HomeMode.DEEP_WORK || m == HomeMode.ZEN || m == HomeMode.NIGHT
    }

    /** Polarity-safe accent adjustment in active Living Modes without altering saved user palette. */
    fun modeAccentOverride(
        prefs: NothingPrefs,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY),
        isDark: Boolean = true,
    ): Int? {
        if (prefs.accentPalette == AccentTheme.Palette.MONO &&
            com.nothinglauncher.core.data.BootPrefs.snapshot.accentHueDeg < 0f
        ) {
            return null
        }
        return when (resolveEffectiveMode(prefs, hourOfDay)) {
            HomeMode.NIGHT -> if (isDark) com.nothinglauncher.core.design.DesignTokens.AMBER_DARK else com.nothinglauncher.core.design.DesignTokens.AMBER_LIGHT
            HomeMode.ZEN -> if (isDark) com.nothinglauncher.core.design.DesignTokens.PHOSPHOR_DARK else com.nothinglauncher.core.design.DesignTokens.PHOSPHOR_LIGHT
            else -> null
        }
    }

    /** Adds calm extra breathing seconds during Deep Work or Night when enabled. */
    fun effectivePauseSeconds(
        prefs: NothingPrefs,
        hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    ): Int {
        val base = prefs.mindfulPauseSeconds.coerceIn(2, 15)
        if (!prefs.mindfulStrengthenInModes) return base
        val m = resolveEffectiveMode(prefs, hourOfDay)
        return when (m) {
            HomeMode.DEEP_WORK, HomeMode.NIGHT -> (base + 2).coerceAtMost(15)
            HomeMode.ZEN -> (base + 1).coerceAtMost(15)
            else -> base
        }
    }

    fun cycleMode(prefs: NothingPrefs): HomeMode {
        val order = HomeMode.entries
        val next = order[(order.indexOf(prefs.homeMode) + 1) % order.size]
        prefs.homeMode = next
        return next
    }

    fun applyMode(context: Context, mode: HomeMode) {
        val prefs = NothingPrefs.get(context)
        prefs.homeMode = mode
        AccentTheme.notifyThemeChanged()
    }
}
