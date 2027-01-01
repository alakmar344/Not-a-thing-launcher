package com.nothinglauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.os.Looper
import android.util.AttributeSet
import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Switch
import androidx.core.content.ContextCompat
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.perf.VisualTier

/**
 * iOS-inspired physical capsule toggle: soft translucent off-track, vibrant accent track blend,
 * pure circular thumb with soft elevation shadow, and critically damped [SpringAnimation] glide.
 */
class NothingSwitch @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFF5F4F0.toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            setShadowLayer(1.6f * density, 0f, 0.6f * density, 0x16000000)
        }
    }
    private val rect = RectF()
    private var offColor = ContextCompat.getColor(context, R.color.hairline_strong)
    private var onColor = AccentTheme.accentColor(context)

    private var isNight = LucentSurfaces.isNight(context)

    fun refreshAccent() {
        isNight = LucentSurfaces.isNight(context)
        onColor = AccentTheme.accentColor(context)
        offColor = ContextCompat.getColor(context, R.color.hairline_strong)
        thumbPaint.color = 0xFFFFFFFF.toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            thumbPaint.setShadowLayer(
                if (isNight) 1.6f * density else 2.0f * density,
                0f,
                0.8f * density,
                if (isNight) 0x33000000 else 0x26000000
            )
        }
        invalidate()
    }

    private var progress = 0f
    private var springAnim: SpringAnimation? = null

    private object ProgressProperty : FloatPropertyCompat<NothingSwitch>("switchProgress") {
        override fun getValue(view: NothingSwitch): Float = view.progress
        override fun setValue(view: NothingSwitch, value: Float) {
            view.progress = value.coerceIn(0f, 1f)
            view.invalidate()
        }
    }

    var onCheckedChange: ((Boolean) -> Unit)? = null

    var isChecked: Boolean = false
        private set

    init {
        isClickable = true
        isFocusable = true
        refreshAccent()
        setOnClickListener {
            Tactile.tick(it)
            setChecked(!isChecked, animate = true, notify = true)
        }
    }

    fun setChecked(checked: Boolean, animate: Boolean = false, notify: Boolean = false) {
        val changed = checked != isChecked
        if (!changed && springAnim == null) {
            progress = if (checked) 1f else 0f
            invalidate()
            return
        }
        isChecked = checked
        val target = if (checked) 1f else 0f
        if (animate && isAttachedToWindow && Looper.myLooper() != null && VisualTier.motionAllowed(context)) {
            val anim = springAnim ?: SpringAnimation(this, ProgressProperty, target).also {
                it.minimumVisibleChange = 0.01f
                it.spring = SpringForce(target).apply {
                    stiffness = SpringMotion.SHEET_STIFFNESS
                    dampingRatio = SpringMotion.SHEET_DAMPING
                }
                springAnim = it
            }
            anim.animateToFinalPosition(target)
        } else {
            springAnim?.cancel()
            progress = target
            invalidate()
        }
        if (changed && notify) onCheckedChange?.invoke(checked)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refreshAccent()
    }

    override fun onDetachedFromWindow() {
        springAnim?.cancel()
        springAnim = null
        progress = if (isChecked) 1f else 0f
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(
            resolveSize((50 * density).toInt(), widthMeasureSpec),
            resolveSize((28 * density).toInt(), heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        rect.set(0f, 0f, width.toFloat(), height.toFloat())
        val r = rect.height() / 2f
        val p = progress.coerceIn(0f, 1f)
        val offTrackColor = Color.argb(
            if (isNight) 0xE6 else 0xC8,
            Color.red(offColor), Color.green(offColor), Color.blue(offColor)
        )
        trackPaint.color = blendColors(offTrackColor, onColor, p)
        canvas.drawRoundRect(rect, r, r, trackPaint)

        val pad = 2.5f * density
        val thumbR = (rect.height() - pad * 2f) * 0.5f
        val startX = rect.left + pad + thumbR
        val endX = rect.right - pad - thumbR
        val visualP = if (layoutDirection == LAYOUT_DIRECTION_RTL) 1f - p else p
        val cx = startX + (endX - startX) * visualP
        val cy = rect.centerY()
        canvas.drawCircle(cx, cy, thumbR, thumbPaint)
    }

    private fun blendColors(from: Int, to: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val a = (Color.alpha(from) * inv + Color.alpha(to) * ratio).toInt().coerceIn(0, 255)
        val r = (Color.red(from) * inv + Color.red(to) * ratio).toInt().coerceIn(0, 255)
        val g = (Color.green(from) * inv + Color.green(to) * ratio).toInt().coerceIn(0, 255)
        val b = (Color.blue(from) * inv + Color.blue(to) * ratio).toInt().coerceIn(0, 255)
        return Color.argb(a, r, g, b)
    }

    override fun onInitializeAccessibilityNodeInfo(info: AccessibilityNodeInfo) {
        super.onInitializeAccessibilityNodeInfo(info)
        info.className = Switch::class.java.name
        info.isCheckable = true
        info.isChecked = isChecked
    }

    override fun onInitializeAccessibilityEvent(event: AccessibilityEvent) {
        super.onInitializeAccessibilityEvent(event)
        event.className = Switch::class.java.name
        event.isChecked = isChecked
    }
}
