package com.nothinglauncher.core.design

import android.content.Context
import android.os.Looper
import android.view.View
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatValueHolder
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

    /** Material 3 Expressive spatial & effect tokens (v2.0 unified motion). */
    const val SPATIAL_FAST_STIFFNESS = 800f
    const val SPATIAL_FAST_DAMPING = 0.80f
    const val SPATIAL_DEFAULT_STIFFNESS = 380f
    const val SPATIAL_DEFAULT_DAMPING = 0.85f
    const val EFFECT_CRISP_STIFFNESS = 1200f
    const val EFFECT_CRISP_DAMPING = 0.98f

    fun springTo(
        view: View,
        property: DynamicAnimation.ViewProperty,
        target: Float,
        stiffness: Float = SHEET_STIFFNESS,
        dampingRatio: Float = SHEET_DAMPING,
        startVelocity: Float = 0f,
    ): SpringAnimation? {
        if (Looper.myLooper() == null || !SurfaceRuntime.isMotionAllowed(view.context)) {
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

    /**
     * Interruptible scalar spring for blur depth, overlay settle, and drawable ripples.
     * Snaps immediately to [target] when motion is disabled or called off the main looper.
     */
    fun springFloat(
        context: Context?,
        start: Float,
        target: Float,
        stiffness: Float = SHEET_STIFFNESS,
        dampingRatio: Float = SHEET_DAMPING,
        minVisibleChange: Float = 0.002f,
        onUpdate: (Float) -> Unit,
        onEnd: ((cancelled: Boolean) -> Unit)? = null,
    ): SpringAnimation? {
        if (start == target || Looper.myLooper() == null || (context != null && !SurfaceRuntime.isMotionAllowed(context))) {
            onUpdate(target)
            onEnd?.invoke(false)
            return null
        }
        val holder = FloatValueHolder(start)
        return SpringAnimation(holder).apply {
            minimumVisibleChange = minVisibleChange
            spring = SpringForce(target).apply {
                this.stiffness = stiffness
                this.dampingRatio = dampingRatio
            }
            addUpdateListener { _, value, _ -> onUpdate(value) }
            addEndListener { _, canceled, value, _ ->
                if (!canceled) onUpdate(target) else onUpdate(value)
                onEnd?.invoke(canceled)
            }
            animateToFinalPosition(target)
        }
    }

    /** Interruptible scale pop used on quick tiles, look chips, and folder cards. */
    fun pulseScale(view: View, peakScale: Float = 0.96f) {
        if (Looper.myLooper() == null || !SurfaceRuntime.isMotionAllowed(view.context)) {
            view.scaleX = 1f
            view.scaleY = 1f
            return
        }
        view.scaleX = peakScale
        view.scaleY = peakScale
        springTo(view, DynamicAnimation.SCALE_X, 1f, EXPRESSIVE_STIFFNESS, EXPRESSIVE_DAMPING)
        springTo(view, DynamicAnimation.SCALE_Y, 1f, EXPRESSIVE_STIFFNESS, EXPRESSIVE_DAMPING)
    }

    /** Interruptible vertical reveal for cards/sheets; cancels cleanly if user interacts mid-flight. */
    fun slideInY(view: View, offsetPx: Float) {
        if (Looper.myLooper() == null || !SurfaceRuntime.isMotionAllowed(view.context)) {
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
