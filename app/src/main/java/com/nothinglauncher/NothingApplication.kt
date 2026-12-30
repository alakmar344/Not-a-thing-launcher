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
        com.nothinglauncher.core.data.HttpClients.appVersion = BuildConfig.VERSION_NAME
        com.nothinglauncher.core.design.SurfaceRuntime.register(object : com.nothinglauncher.core.design.SurfaceRuntime.Host {
            override fun isMotionAllowed(context: android.content.Context): Boolean = VisualTier.motionAllowed(context)
            override fun isLiteTier(context: android.content.Context): Boolean =
                VisualTier.current(context) == VisualTier.Tier.LITE
            override fun isUltraEco(context: android.content.Context): Boolean =
                NothingPrefs.get(context).ultraEcoMode
            override fun isNight(context: android.content.Context): Boolean =
                LiquidGlassDrawable.isNight(context)
            override fun accentColor(context: android.content.Context): Int =
                AccentTheme.accentColor(context)
            override fun isCircleShape(context: android.content.Context): Boolean =
                NothingPrefs.get(context).iconShape == NothingPrefs.IconShape.CIRCLE
            override fun readPipConfig(context: android.content.Context): com.nothinglauncher.core.design.PipConfig {
                val p = NothingPrefs.get(context)
                return com.nothinglauncher.core.design.PipConfig(
                    accentColor = AccentTheme.accentColor(context),
                    circleShape = p.iconShape == NothingPrefs.IconShape.CIRCLE,
                    finish = p.pipFinish,
                    flair = p.pipFlair,
                    ambientIdleEnabled = p.pipAmbientEnabled,
                )
            }
            override fun tick(view: android.view.View) = Tactile.tick(view)
            override fun confirm(view: android.view.View) = Tactile.confirm(view)
            override fun playChirp(context: android.content.Context?, chirp: com.nothinglauncher.core.design.PipChirp) {
                val mapped = when (chirp) {
                    com.nothinglauncher.core.design.PipChirp.HAPPY -> PipChirpEngine.Chirp.HAPPY
                    com.nothinglauncher.core.design.PipChirp.LOVE -> PipChirpEngine.Chirp.LOVE
                    com.nothinglauncher.core.design.PipChirp.PING -> PipChirpEngine.Chirp.PING
                    com.nothinglauncher.core.design.PipChirp.CELEBRATE -> PipChirpEngine.Chirp.CELEBRATE
                    com.nothinglauncher.core.design.PipChirp.STARTLED -> PipChirpEngine.Chirp.STARTLED
                    com.nothinglauncher.core.design.PipChirp.DIZZY -> PipChirpEngine.Chirp.DIZZY
                }
                PipChirpEngine.play(context, mapped)
            }
            override fun isSurfaceActive(view: android.view.View): Boolean =
                com.nothinglauncher.perf.HomeSurfaceVisibility.isActive(view)
            override fun addVisibilityListener(listener: () -> Unit) =
                com.nothinglauncher.perf.HomeSurfaceVisibility.addListener(listener)
            override fun removeVisibilityListener(listener: () -> Unit) =
                com.nothinglauncher.perf.HomeSurfaceVisibility.removeListener(listener)
        })
        com.nothinglauncher.feature.debloat.DeclutterBridge.register(object : com.nothinglauncher.feature.debloat.DeclutterBridge.Host {
            override fun hiddenPackages(context: android.content.Context): Set<String> =
                NothingPrefs.get(context).hiddenPackages
            override fun setPackageHidden(context: android.content.Context, packageName: String, hidden: Boolean) {
                val p = NothingPrefs.get(context)
                p.hiddenPackages = if (hidden) p.hiddenPackages + packageName else p.hiddenPackages - packageName
            }
            override fun setPackagesHidden(context: android.content.Context, packageNames: Collection<String>, hidden: Boolean) {
                val p = NothingPrefs.get(context)
                p.hiddenPackages = if (hidden) p.hiddenPackages + packageNames else p.hiddenPackages - packageNames.toSet()
            }
            override fun openDeepDebloat(context: android.content.Context) {
                val cls = runCatching { Class.forName("com.nothinglauncher.feature.debloat.DebloatActivity") }.getOrNull()
                if (cls != null) {
                    context.startActivity(
                        android.content.Intent(context, cls).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        })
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
