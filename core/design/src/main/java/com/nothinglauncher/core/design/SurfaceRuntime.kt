package com.nothinglauncher.core.design

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.view.View

/**
 * Lightweight host-provided runtime bridge so isolated feature modules and `:core:design`
 * drawables can honor motion, visual tier, surface occlusion gating, haptics, look/frost state,
 * and wallpaper adaptive tinting without depending on `:app` or `:core:data`.
 */
object SurfaceRuntime {

    interface Host {
        fun isMotionAllowed(context: Context): Boolean
        fun isLiteTier(context: Context): Boolean
        fun isUltraEco(context: Context): Boolean
        fun isNight(context: Context): Boolean
        fun accentColor(context: Context): Int
        fun isCircleShape(context: Context): Boolean
        fun lookMode(): LucentSurfaceDrawable.Look = LucentSurfaceDrawable.Look.LUCENT
        fun frostPct(): Int = DesignTokens.DEFAULT_FROST_PCT
        fun adaptiveTintColor(context: Context): Int = Color.TRANSPARENT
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

    fun accentColor(context: Context): Int =
        host?.accentColor(context) ?: if (isNight(context)) DesignTokens.SIGNAL_RED_DARK else DesignTokens.SIGNAL_RED_LIGHT

    fun isCircleShape(context: Context): Boolean =
        host?.isCircleShape(context) ?: false

    fun lookMode(): LucentSurfaceDrawable.Look =
        host?.lookMode() ?: LucentSurfaceDrawable.Look.LUCENT

    fun frostPct(): Int =
        (host?.frostPct() ?: DesignTokens.DEFAULT_FROST_PCT).coerceIn(0, 100)

    fun adaptiveTintColor(context: Context): Int =
        host?.adaptiveTintColor(context) ?: Color.TRANSPARENT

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
