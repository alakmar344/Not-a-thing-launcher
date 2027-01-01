package com.nothinglauncher.core

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.LayoutInflaterCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.nothinglauncher.DotGridDrawable
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.ThemeSnapshot

/**
 * Shared v1.5 `NothingEnv` host helper applied by every activity so polarity, AMOLED,
 * edge-to-edge cutout insets (`L/T/R/B`), backdrop, status/nav bar icons, live font switching,
 * and `ThemeSnapshot` rebinds behave identically everywhere — just like iOS system chrome.
 */
object NothingThemeHost {

    fun syncLocalNightMode(activity: AppCompatActivity) {
        val target = when (BootPrefs.snapshot.themeMode) {
            BootPrefs.ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            BootPrefs.ThemeMode.DARK,
            BootPrefs.ThemeMode.BLACK -> AppCompatDelegate.MODE_NIGHT_YES
            BootPrefs.ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        if (activity.delegate.localNightMode != target) {
            activity.delegate.localNightMode = target
        }
    }

    /** Installs a non-destructive XML [LayoutInflater.Factory2] that tags every TextView for live FontHelper v2 updates. */
    fun installFontFactory(activity: Activity) {
        val inflater = activity.layoutInflater
        if (inflater.factory2 != null) return
        val appCompatDelegate = (activity as? AppCompatActivity)?.delegate
        try {
            LayoutInflaterCompat.setFactory2(inflater, object : LayoutInflater.Factory2 {
                override fun onCreateView(parent: View?, name: String, context: Context, attrs: android.util.AttributeSet): View? {
                    val created = appCompatDelegate?.createView(parent, name, context, attrs)
                        ?: FontHelper.createTaggedTextView(name, context, attrs)
                    if (created != null) FontHelper.tagAndApplyFromAttrs(created, attrs)
                    return created
                }

                override fun onCreateView(name: String, context: Context, attrs: android.util.AttributeSet): View? =
                    onCreateView(null, name, context, attrs)
            })
        } catch (_: Throwable) {
            // Safe fallback if a parent inflater already locked its factory.
        }
    }

    /** Configures edge-to-edge system bars matching resolved [ThemeSnapshot] polarity & AMOLED. */
    fun applySystemBars(activity: Activity, snap: ThemeSnapshot = LucentSurfaces.snapshot(activity)) {
        val window = activity.window ?: return
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.TRANSPARENT
        window.navigationBarColor = Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !snap.isDark
        controller.isAppearanceLightNavigationBars = !snap.isDark
    }

    /** Applies the canonical backdrop (`AMOLED #000`, `DotGridDrawable`, or flat surface) to [root]. */
    fun applyBackdrop(root: View, useDotGrid: Boolean = true): ThemeSnapshot {
        val snap = LucentSurfaces.snapshot(root.context)
        root.background = when {
            snap.isAmoled -> ColorDrawable(DesignTokens.AMOLED_BLACK)
            useDotGrid -> DotGridDrawable.forTier(root.context)
            else -> ColorDrawable(snap.surface)
        }
        return snap
    }

    /** Applies `L/T/R/B` edge-to-edge system bar + display cutout insets consistently on phones & foldables. */
    fun applyEdgeToEdgeInsets(
        target: View,
        extraHorizontalDp: Float = 0f,
        extraTopDp: Float = 0f,
        extraBottomDp: Float = 0f,
    ) {
        val d = target.resources.displayMetrics.density
        val exH = (extraHorizontalDp * d).toInt()
        val exT = (extraTopDp * d).toInt()
        val exB = (extraBottomDp * d).toInt()
        ViewCompat.setOnApplyWindowInsetsListener(target) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            v.setPadding(bars.left + exH, bars.top + exT, bars.right + exH, bars.bottom + exB)
            insets
        }
        ViewCompat.requestApplyInsets(target)
    }

    /** Attaches a lifecycle-safe live subscription that rebinds [onThemeChange] on any global `NothingEnv` change. */
    fun bindLive(onThemeChange: (Set<LauncherStateStore.Topic>) -> Unit): LauncherStateStore.Subscription =
        LauncherStateStore.subscribe(
            LauncherStateStore.Topic.THEME,
            LauncherStateStore.Topic.ACCENT,
            LauncherStateStore.Topic.SURFACE,
            LauncherStateStore.Topic.BACKDROP,
            LauncherStateStore.Topic.FONT,
            LauncherStateStore.Topic.CORNER,
            LauncherStateStore.Topic.DENSITY,
            LauncherStateStore.Topic.MODE,
            LauncherStateStore.Topic.QUALITY,
            LauncherStateStore.Topic.ECO,
        ) { topics -> onThemeChange(topics) }

    /** Helper to cap content width cleanly on tablets and unfolded foldables. */
    fun applyTabletWidthCap(view: View, maxWidthDp: Int = 960) {
        val dm = view.resources.displayMetrics
        val maxPx = (maxWidthDp * dm.density).toInt()
        val lp = view.layoutParams ?: return
        lp.width = if (dm.widthPixels > maxPx) maxPx else ViewGroup.LayoutParams.MATCH_PARENT
        view.layoutParams = lp
    }
}
