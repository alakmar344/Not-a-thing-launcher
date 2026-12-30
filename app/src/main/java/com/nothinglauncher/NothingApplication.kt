package com.nothinglauncher

import android.content.ComponentCallbacks2
import com.android.launcher3.LauncherApplication
import com.android.launcher3.dagger.LauncherComponentProvider
import com.android.launcher3.graphics.theme.ThemePreference
import com.nothinglauncher.core.LauncherBridge
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.mindful.MindfulPauseManager
import com.nothinglauncher.perf.VisualTier

/** Stock Launcher3 application plus the Not a Thing first-run defaults and unified core wiring. */
class NothingApplication : LauncherApplication() {

    override fun onCreate() {
        // Fix #4: read tiny synchronous frame-1 boot snapshot once (no runBlocking, no theme flash).
        com.nothinglauncher.core.data.BootPrefs.init(this)
        com.nothinglauncher.core.data.BootPrefs.migrateFromLegacyIfNeeded(this)
        NothingIconLogic.registerThemeBridge()
        applyFirstRunDefaults()
        super.onCreate()
        // Protect launches originating from any surface (Home, Drawer, Essential Space digest, shortcuts).
        LauncherBridge.setLaunchInterceptor { ctx, pkg, proceed ->
            if (MindfulPauseManager.shouldIntercept(ctx, pkg)) {
                val appLabel = try {
                    val pm = ctx.packageManager
                    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
                } catch (_: Throwable) {
                    pkg.substringAfterLast('.')
                }
                MindfulPauseManager.showPauseSheet(ctx, appLabel, pkg, proceed)
                true
            } else {
                false
            }
        }
        // Android 12+: if the system killed home for memory last time, Auto quality goes Lite.
        VisualTier.checkPastExits(this)
        IconFactory.configureForTier(this)
        WeatherRepository.schedulePeriodicRefresh(this)
    }

    /**
     * Gives back what the Not a Thing layer can rebuild cheaply as soon as home is out of
     * sight. On a 3–4 GB phone (and under Android 17's per-app memory limits) every megabyte
     * the launcher holds while another app runs makes it likelier to be killed and cold-start.
     */
    @Suppress("DEPRECATION") // TRIM_MEMORY_RUNNING_* are only delivered before Android 14.
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        val releaseLow = level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        val releaseDeep = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        LauncherBridge.trimCaches(level, releaseLow, releaseDeep)
    }

    private fun applyFirstRunDefaults() {
        val prefs = NothingPrefs.get(this)
        val themePref = LauncherComponentProvider.get(this).themePreference
        if (!prefs.defaultsApplied) {
            themePref.setValue(NothingIconLogic.currentThemeValue(this))
            prefs.defaultsApplied = true
        } else if (themePref.value == ThemePreference.MONO_THEME_VALUE) {
            // Upgrade v27 installs from stock mono-icons to the native Nothing IconThemeFactory.
            themePref.setValue(NothingIconLogic.currentThemeValue(this))
        }
    }
}
