package com.nothinglauncher

import android.annotation.SuppressLint
import android.graphics.Rect
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.nothinglauncher.core.TactileEngine
import com.nothinglauncher.perf.VisualTier

/**
 * Physical spring micro-interactions for tiles, pills, and icons.
 * Delegates haptics & synthesized click waveforms to [TactileEngine] and tracks press ticks
 * safely via [android.os.SystemClock.uptimeMillis] so callers invoking [tick]/[confirm] inside
 * `onClick` never produce jarring double haptic/audio impulses.
 */
object Tactile {

    @Volatile private var lastPressTickMs = 0L

    private fun spring(view: View, prop: DynamicAnimation.ViewProperty, target: Float, stiffness: Float, damping: Float) {
        if (Looper.myLooper() == null) {
            view.scaleX = target
            view.scaleY = target
            return
        }
        val tagKey = if (prop === DynamicAnimation.SCALE_X) R.id.nt_spring_x else R.id.nt_spring_y
        val existing = view.getTag(tagKey) as? SpringAnimation
        val anim = existing ?: SpringAnimation(view, prop, target).also {
            view.setTag(tagKey, it)
        }
        anim.spring = (anim.spring ?: SpringForce(target)).apply {
            finalPosition = target
            this.stiffness = stiffness
            this.dampingRatio = damping
        }
        anim.animateToFinalPosition(target)
    }

    @SuppressLint("ClickableViewAccessibility") // Never consumes the event; clicks and long-press pass through.
    fun press(view: View, pressedScale: Float = 0.965f, tickOnUp: Boolean = true) {
        val bounds = Rect()
        val slop = android.view.ViewConfiguration.get(view.context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var pressed = false
        fun release(v: View) {
            if (!pressed && v.scaleX == 1f && v.scaleY == 1f) return
            pressed = false
            if (VisualTier.motionAllowed(v.context)) {
                spring(v, DynamicAnimation.SCALE_X, 1f, 380f, SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY)
                spring(v, DynamicAnimation.SCALE_Y, 1f, 380f, SpringForce.DAMPING_RATIO_MEDIUM_BOUNCY)
            } else {
                v.scaleX = 1f
                v.scaleY = 1f
            }
        }
        view.setOnTouchListener { v, e ->
            if (!v.isEnabled) return@setOnTouchListener false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.x
                    downY = e.y
                    pressed = true
                    if (VisualTier.motionAllowed(v.context)) {
                        spring(v, DynamicAnimation.SCALE_X, pressedScale, 720f, SpringForce.DAMPING_RATIO_NO_BOUNCY)
                        spring(v, DynamicAnimation.SCALE_Y, pressedScale, 720f, SpringForce.DAMPING_RATIO_NO_BOUNCY)
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    if (pressed) {
                        bounds.set(-slop, -slop, v.width + slop, v.height + slop)
                        if (!bounds.contains(e.x.toInt(), e.y.toInt())) {
                            release(v)
                        }
                    }
                }
                MotionEvent.ACTION_UP -> {
                    if (tickOnUp && pressed) {
                        bounds.set(-slop, -slop, v.width + slop, v.height + slop)
                        val dx = kotlin.math.abs(e.x - downX)
                        val dy = kotlin.math.abs(e.y - downY)
                        if (v.isClickable && bounds.contains(e.x.toInt(), e.y.toInt()) && (dx <= slop * 3 || dy <= slop * 3)) {
                            lastPressTickMs = android.os.SystemClock.uptimeMillis()
                            TactileEngine.hapticTick(v)
                        }
                    }
                    release(v)
                }
                MotionEvent.ACTION_CANCEL -> release(v)
            }
            false
        }
    }

    /** [press] on [root] if it is a tile itself, else on each directly clickable child tile. */
    fun pressTiles(root: View, pressedScale: Float = 0.965f) {
        if (root.isClickable) {
            press(root, pressedScale)
        } else if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                val child = root.getChildAt(i)
                if (child.isClickable) press(child, pressedScale)
            }
        }
    }

    /** A subtle confirmation haptic tick + optional mechanical click sound (deduped against press up). */
    fun tick(view: View) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastPressTickMs in 0..80L) return
        lastPressTickMs = now
        TactileEngine.hapticTick(view)
    }

    /** Stronger milestone confirmation (habit checked, timer started, mode toggled). */
    fun confirm(view: View, cue: TactileEngine.Cue = TactileEngine.Cue.CONFIRM) {
        lastPressTickMs = android.os.SystemClock.uptimeMillis()
        TactileEngine.hapticConfirm(view, cue)
    }
}
