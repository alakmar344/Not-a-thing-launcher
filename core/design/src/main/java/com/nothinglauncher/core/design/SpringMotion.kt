package com.nothinglauncher.core.design

import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce

/**
 * Interruptible Material 3 Expressive / Nothing OS 5 spring helpers built on
 * `androidx.dynamicanimation:dynamicanimation` (Apache-2.0). Respects [SurfaceRuntime.isMotionAllowed].
 */
object SpringMotion {

    /** Crisp sheet / overlay entrance (minimal overshoot, fast settle). */
    const val SHEET_STIFFNESS = 520f
    const val SHEET_DAMPING = 0.84f

    /** Playful tactile button/card bounce (used sparingly). */
    const val EXPRESSIVE_STIFFNESS = 420f
    const val EXPRESSIVE_DAMPING = 0.68f

    /** Calm page/drawer deceleration spring. */
    const val CALM_STIFFNESS = 340f
    const val CALM_DAMPING = 0.90f

    fun springTo(
        view: View,
        property: DynamicAnimation.ViewProperty,
        target: Float,
        stiffness: Float = SHEET_STIFFNESS,
        dampingRatio: Float = SHEET_DAMPING,
        startVelocity: Float = 0f,
    ): SpringAnimation? {
        if (!SurfaceRuntime.isMotionAllowed(view.context)) {
            property.setValue(view, target)
            return null
        }
        return SpringAnimation(view, property, target).apply {
            spring = SpringForce(target).apply {
                this.stiffness = stiffness
                this.dampingRatio = dampingRatio
            }
            if (startVelocity != 0f) setStartVelocity(startVelocity)
            start()
        }
    }

    /** Interruptible scale pop used on quick tiles, look chips, and folder cards. */
    fun pulseScale(view: View, peakScale: Float = 0.96f) {
        if (!SurfaceRuntime.isMotionAllowed(view.context)) return
        view.scaleX = peakScale
        view.scaleY = peakScale
        springTo(view, DynamicAnimation.SCALE_X, 1f, EXPRESSIVE_STIFFNESS, EXPRESSIVE_DAMPING)
        springTo(view, DynamicAnimation.SCALE_Y, 1f, EXPRESSIVE_STIFFNESS, EXPRESSIVE_DAMPING)
    }

    /** Interruptible vertical reveal for cards/sheets; cancels cleanly if user interacts mid-flight. */
    fun slideInY(view: View, offsetPx: Float) {
        if (!SurfaceRuntime.isMotionAllowed(view.context)) {
            view.translationY = 0f
            view.alpha = 1f
            return
        }
        view.translationY = offsetPx
        view.alpha = 0f
        springTo(view, DynamicAnimation.TRANSLATION_Y, 0f, SHEET_STIFFNESS, SHEET_DAMPING)
        springTo(view, DynamicAnimation.ALPHA, 1f, CALM_STIFFNESS, CALM_DAMPING)
    }
}
