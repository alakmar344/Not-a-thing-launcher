package com.nothinglauncher

import android.content.ComponentCallbacks2
import android.os.Handler
import android.os.Looper
import androidx.appcompat.app.AppCompatDelegate
import com.android.launcher3.LauncherApplication
import com.android.launcher3.dagger.LauncherComponentProvider
import com.android.launcher3.graphics.theme.ThemePreference
import com.nothinglauncher.core.LauncherBridge
import com.nothinglauncher.core.LauncherStateStore
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.HttpClients
import com.nothinglauncher.core.data.LauncherDataStore
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.core.design.SurfaceRuntime
import com.nothinglauncher.core.design.ThemeSnapshot
import com.nothinglauncher.feature.debloat.DebloatActivity
import com.nothinglauncher.feature.debloat.DeclutterBridge
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.mindful.MindfulPauseManager
import com.nothinglauncher.perf.HomeSurfaceVisibility
import com.nothinglauncher.perf.VisualTier

/** Stock Launcher3 application plus unified v1.5 `NothingEnv` state hydration and runtime wiring. */
class NothingApplication : LauncherApplication() {

    @Volatile private var lastBootSnapshot: BootPrefs.BootSnapshot? = null
    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    private val bootListener: (BootPrefs.BootSnapshot) -> Unit = { next ->
        val prev = lastBootSnapshot
        lastBootSnapshot = next
        val topics = LauncherStateStore.topicsForBootChange(prev, next)
        if (topics.isNotEmpty()) {
            val emit = {
                if (prev != null && prev.themeMode != next.themeMode) {
                    applyNightModeDelegate(next.themeMode)
                }
                if (prev == null || prev.cornerLanguage != next.cornerLanguage) {
                    com.android.launcher3.widget.RoundedCornerEnforcement.sCornerRadiusScale = next.cornerLanguage.scale
                }
                if (LauncherStateStore.Topic.ICONS in topics) {
                    NothingIconLogic.refreshAll(this)
                }
                LauncherStateStore.notifyTopics(topics)
            }
            if (Looper.myLooper() == Looper.getMainLooper()) {
                emit()
            } else {
                mainHandler.post(emit)
            }
        }
    }

    override fun onCreate() {
        // Frame-1 synchronous snapshot read (zero runBlocking, zero flash).
        val initial = BootPrefs.init(this)
        BootPrefs.migrateFromLegacyIfNeeded(this)
        val boot = BootPrefs.snapshot
        lastBootSnapshot = boot
        applyNightModeDelegate(boot.themeMode)
        BootPrefs.addListener(bootListener)

        HttpClients.appVersion = BuildConfig.VERSION_NAME
        SurfaceRuntime.register(object : SurfaceRuntime.Host {
            override fun isMotionAllowed(context: android.content.Context): Boolean =
                VisualTier.motionAllowed(context)

            override fun isLiteTier(context: android.content.Context): Boolean =
                VisualTier.current(context) == VisualTier.Tier.LITE

            override fun isUltraEco(context: android.content.Context): Boolean =
                NothingPrefs.get(context).ultraEcoMode

            override fun isNight(context: android.content.Context): Boolean =
                LucentSurfaces.isNight(context)

            override fun isAmoled(context: android.content.Context): Boolean =
                LucentSurfaces.isAmoled(context)

            override fun accentColor(context: android.content.Context): Int =
                AccentTheme.accentColor(context)

            override fun isCircleShape(context: android.content.Context): Boolean =
                NothingPrefs.get(context).iconShape == NothingPrefs.IconShape.CIRCLE

            override fun lookMode(): LucentSurfaceDrawable.Look =
                LucentSurfaces.currentLook()

            override fun frostPct(): Int =
                BootPrefs.snapshot.frostLevelPct

            override fun cornerScale(): Float =
                BootPrefs.snapshot.cornerLanguage.scale

            override fun densityScale(): Float =
                BootPrefs.snapshot.densityMode.scale

            override fun adaptiveTintColor(context: android.content.Context): Int =
                LucentSurfaces.adaptiveTintColor(context)

            override fun themeSnapshot(context: android.content.Context): ThemeSnapshot =
                LucentSurfaces.snapshot(context)

            override fun tick(view: android.view.View) = Tactile.tick(view)
            override fun confirm(view: android.view.View) = Tactile.confirm(view)
            override fun reject(view: android.view.View) = Tactile.softReject(view)
            override fun isSurfaceActive(view: android.view.View): Boolean =
                HomeSurfaceVisibility.isActive(view)

            override fun addVisibilityListener(listener: () -> Unit) =
                HomeSurfaceVisibility.addListener(listener)

            override fun removeVisibilityListener(listener: () -> Unit) =
                HomeSurfaceVisibility.removeListener(listener)
        })
        DeclutterBridge.register(object : DeclutterBridge.Host {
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
                val intent = android.content.Intent(context, DebloatActivity::class.java)
                if (context !is android.app.Activity) {
                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
            }
        })
        // v2.0 + v2.1: Configure base AOSP derivative seams directly (eliminating view-tree/reflection overrides).
        com.android.launcher3.BubbleTextView.sThemeAllDisplays = true
        com.android.launcher3.folder.Folder.sUseCustomTypography = true
        com.android.launcher3.popup.ArrowPopup.sUseUnifiedGlassCard = true
        com.android.launcher3.dragndrop.DragView.sUseVelocityTilt = true
        com.android.launcher3.views.SpringRelativeLayout.sUseRubberBandOverscroll = true
        com.android.launcher3.pageindicators.PageIndicatorDots.sUseExpressivePillSpring = true
        com.android.launcher3.icons.DotRenderer.sHighContrastBorder = true
        com.android.launcher3.widget.RoundedCornerEnforcement.sCornerRadiusScale = boot.cornerLanguage.scale
        com.nothinglauncher.core.design.LucentGlassShader.contourEnabled =
            VisualTier.current(this) != VisualTier.Tier.LITE && !NothingPrefs.get(this).ultraEcoMode
        NothingIconLogic.registerThemeBridge()
        applyFirstRunDefaults()
        super.onCreate()
        // Reconcile authoritative Jetpack DataStore asynchronously once on startup.
        LauncherDataStore.hydrateBootPrefs(this)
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
        VisualTier.checkPastExits(this)
        IconFactory.configureForTier(this)
        WeatherRepository.attachAppContext(this)
    }

    @Suppress("DEPRECATION")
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
            themePref.setValue(NothingIconLogic.currentThemeValue(this))
        }
    }

    companion object {
        fun applyNightModeDelegate(mode: BootPrefs.ThemeMode) {
            val target = when (mode) {
                BootPrefs.ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                BootPrefs.ThemeMode.DARK,
                BootPrefs.ThemeMode.BLACK -> AppCompatDelegate.MODE_NIGHT_YES
                BootPrefs.ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
            if (AppCompatDelegate.getDefaultNightMode() != target) {
                AppCompatDelegate.setDefaultNightMode(target)
            }
        }
    }
}
