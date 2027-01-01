package com.nothinglauncher

import android.annotation.SuppressLint
import android.graphics.Rect
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.nothinglauncher.core.TactileEngine
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.perf.VisualTier

/**
 * Physical spring micro-interactions for tiles, pills, and icons built on [SpringMotion]
 * and [TactileEngine]. Composes cleanly with any existing [View.OnTouchListener] instead
 * of clobbering it, and dedupes press-up ticks against explicit `onClick` [tick]/[confirm] calls.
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

    @SuppressLint("ClickableViewAccessibility") // Never consumes unless the chained listener does.
    fun press(
        view: View,
        pressedScale: Float = 0.965f,
        tickOnUp: Boolean = true,
        existingListener: View.OnTouchListener? = null
    ) {
        val bounds = Rect()
        val slop = android.view.ViewConfiguration.get(view.context).scaledTouchSlop
        var downX = 0f
        var downY = 0f
        var pressed = false
        fun release(v: View) {
            if (!pressed && v.scaleX == 1f && v.scaleY == 1f) return
            pressed = false
            if (VisualTier.motionAllowed(v.context)) {
                spring(v, DynamicAnimation.SCALE_X, 1f, SpringMotion.EXPRESSIVE_STIFFNESS, SpringMotion.EXPRESSIVE_DAMPING)
                spring(v, DynamicAnimation.SCALE_Y, 1f, SpringMotion.EXPRESSIVE_STIFFNESS, SpringMotion.EXPRESSIVE_DAMPING)
            } else {
                v.scaleX = 1f
                v.scaleY = 1f
            }
        }
        val tagKey = R.id.nt_press_listener
        val prior = existingListener ?: (view.getTag(tagKey) as? View.OnTouchListener)
        val wrapper = View.OnTouchListener { v, e ->
            if (!v.isEnabled) return@OnTouchListener prior?.onTouch(v, e) ?: false
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.x
                    downY = e.y
                    pressed = true
                    if (VisualTier.motionAllowed(v.context)) {
                        spring(v, DynamicAnimation.SCALE_X, pressedScale, SpringMotion.SHEET_STIFFNESS, SpringMotion.CALM_DAMPING)
                        spring(v, DynamicAnimation.SCALE_Y, pressedScale, SpringMotion.SHEET_STIFFNESS, SpringMotion.CALM_DAMPING)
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
            prior?.onTouch(v, e) ?: false
        }
        view.setTag(tagKey, prior)
        view.setOnTouchListener(wrapper)
    }

    /** [press] on [root] if clickable, otherwise recursively on clickable descendants (depth <= 2). */
    fun pressTiles(root: View, pressedScale: Float = 0.965f, depth: Int = 2) {
        if (root is EditText) return
        if (root.isClickable) {
            press(root, pressedScale)
            return
        }
        if (depth <= 0 || root !is ViewGroup) return
        for (i in 0 until root.childCount) {
            val child = root.getChildAt(i)
            pressTiles(child, pressedScale, depth - 1)
        }
    }

    /** Crisp micro-tick haptic + optional mechanical click sound (deduped against press up). */
    fun tick(view: View) {
        val now = android.os.SystemClock.uptimeMillis()
        if (now - lastPressTickMs in 0..80L) return
        lastPressTickMs = now
        TactileEngine.hapticTick(view)
    }

    /** Subtle mechanical detent for scrubbers, segmented thumbs, and stack page snaps. */
    fun detent(view: View) {
        lastPressTickMs = android.os.SystemClock.uptimeMillis()
        TactileEngine.hapticDetent(view)
    }

    /** Stronger milestone confirmation (habit checked, timer started, mode toggled). */
    fun confirm(view: View, cue: TactileEngine.Cue = TactileEngine.Cue.CONFIRM) {
        lastPressTickMs = android.os.SystemClock.uptimeMillis()
        TactileEngine.hapticConfirm(view, cue)
    }

    /** Gentle boundary / blocked-action haptic feedback (locked layout, empty action, vault reject). */
    fun softReject(view: View) {
        lastPressTickMs = android.os.SystemClock.uptimeMillis()
        TactileEngine.hapticReject(view)
    }
}
