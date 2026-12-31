package com.nothinglauncher.core.design

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.view.View

/**
 * Lightweight host-provided runtime bridge so isolated feature modules (such as `:feature:pip`)
 * can honor motion, visual tier, surface occlusion gating, haptics, chirps, and theme config
 * without depending on `:app`.
 */
object SurfaceRuntime {

    interface Host {
        fun isMotionAllowed(context: Context): Boolean
        fun isLiteTier(context: Context): Boolean
        fun isUltraEco(context: Context): Boolean
        fun isNight(context: Context): Boolean
        fun accentColor(context: Context): Int
        fun isCircleShape(context: Context): Boolean
        fun readPipConfig(context: Context): PipConfig
        fun tick(view: View)
        fun confirm(view: View)
        fun playChirp(context: Context?, chirp: PipChirp)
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

    fun readPipConfig(context: Context): PipConfig =
        host?.readPipConfig(context) ?: PipConfig(accentColor = accentColor(context))

    fun tick(view: View) {
        host?.tick(view)
    }

    fun confirm(view: View) {
        host?.confirm(view)
    }

    fun playChirp(context: Context?, chirp: PipChirp) {
        host?.playChirp(context, chirp)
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
