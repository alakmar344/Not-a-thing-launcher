package com.nothinglauncher.core.design

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.view.View

/**
 * Lightweight host-provided runtime bridge so isolated feature modules and `:core:design`
 * drawables honor motion, visual tier, polarity, AMOLED, look/frost, adaptive wallpaper tint,
 * corner language, density rhythm, and haptics without depending on `:app` or `:core:data`.
 */
object SurfaceRuntime {

    interface Host {
        fun isMotionAllowed(context: Context): Boolean
        fun isLiteTier(context: Context): Boolean
        fun isUltraEco(context: Context): Boolean
        fun isNight(context: Context): Boolean
        fun isAmoled(context: Context): Boolean = false
        fun accentColor(context: Context): Int
        fun isCircleShape(context: Context): Boolean
        fun lookMode(): LucentSurfaceDrawable.Look = LucentSurfaceDrawable.Look.LUCENT
        fun frostPct(): Int = DesignTokens.DEFAULT_FROST_PCT
        fun cornerScale(): Float = 1.0f
        fun densityScale(): Float = 1.0f
        fun adaptiveTintColor(context: Context): Int = Color.TRANSPARENT
        fun themeSnapshot(context: Context): ThemeSnapshot? = null
        fun tick(view: View)
        fun confirm(view: View)
        fun reject(view: View) = Unit
        fun isSurfaceActive(view: View): Boolean
        fun addVisibilityListener(listener: () -> Unit)
        fun removeVisibilityListener(listener: () -> Unit)
    }

    @Volatile private var host: Host? = null

    fun register(provider: Host) {
        host = provider
    }

    fun isMotionAllowed(context: Context): Boolean =
        host?.isMotionAllowed(context) ?: ValueAnimator.areAnimatorsEnabled()

    fun isLiteTier(context: Context): Boolean =
        host?.isLiteTier(context) ?: false

    fun isUltraEco(context: Context): Boolean =
        host?.isUltraEco(context) ?: false

    fun isNight(context: Context): Boolean =
        host?.isNight(context) ?: (
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
            )

    fun isAmoled(context: Context): Boolean =
        host?.isAmoled(context) ?: false

    fun accentColor(context: Context): Int =
        host?.accentColor(context) ?: if (isNight(context)) DesignTokens.SIGNAL_RED_DARK else DesignTokens.SIGNAL_RED_LIGHT

    fun destructiveColor(context: Context): Int =
        if (isNight(context)) DesignTokens.DESTRUCTIVE_DARK else DesignTokens.DESTRUCTIVE_LIGHT

    fun isCircleShape(context: Context): Boolean =
        host?.isCircleShape(context) ?: false

    fun lookMode(): LucentSurfaceDrawable.Look =
        host?.lookMode() ?: LucentSurfaceDrawable.Look.LUCENT

    fun frostPct(): Int =
        (host?.frostPct() ?: DesignTokens.DEFAULT_FROST_PCT).coerceIn(0, 100)

    fun cornerScale(): Float =
        (host?.cornerScale() ?: 1.0f).coerceIn(0.35f, 1.5f)

    fun densityScale(): Float =
        (host?.densityScale() ?: 1.0f).coerceIn(0.75f, 1.35f)

    fun adaptiveTintColor(context: Context): Int =
        host?.adaptiveTintColor(context) ?: Color.TRANSPARENT

    fun themeSnapshot(context: Context): ThemeSnapshot =
        host?.themeSnapshot(context) ?: ThemeSnapshot.resolve(
            isDark = isNight(context),
            isAmoled = isAmoled(context),
            look = lookMode(),
            frostPct = frostPct(),
            adaptiveTint = adaptiveTintColor(context),
            rawAccent = accentColor(context),
            cornerScale = cornerScale(),
            densityScale = densityScale(),
            density = context.resources.displayMetrics.density,
        )

    fun tick(view: View) {
        host?.tick(view)
    }

    fun confirm(view: View) {
        host?.confirm(view)
    }

    fun reject(view: View) {
        host?.reject(view)
    }

    fun isSurfaceActive(view: View): Boolean =
        host?.isSurfaceActive(view) ?: view.isAttachedToWindow

    fun addVisibilityListener(listener: () -> Unit) {
        host?.addVisibilityListener(listener)
    }

    fun removeVisibilityListener(listener: () -> Unit) {
        host?.removeVisibilityListener(listener)
    }
}
