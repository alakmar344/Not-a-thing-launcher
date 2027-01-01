package com.nothinglauncher.core

import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Looper
import android.util.AttributeSet
import android.view.Gravity
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.perf.VisualTier
import kotlin.math.roundToInt

/**
 * Shared v1.5 control library enforcing iOS-grade visual, motion, haptic, and WCAG AA cohesion
 * across Settings, Pixel Lab, Customize, Drawer Menu, StandBy HUD, Sheets, and Debloater.
 */
object NothingControls {

    /**
     * Attaches interruptible spring vertical drag-to-dismiss to any bottom sheet root/handle.
     * Flings down or pulls past 28% of height dismisses; shorter pulls snap back with [SpringMotion].
     */
    fun attachSheetDragToDismiss(dialog: Dialog, sheetRoot: View, dragHandle: View? = null) {
        val touchSlop = ViewConfiguration.get(sheetRoot.context).scaledTouchSlop
        val target = dragHandle ?: sheetRoot
        var downRawY = 0f
        var dragging = false
        var tracker: VelocityTracker? = null

        target.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawY = ev.rawY
                    dragging = false
                    tracker?.recycle()
                    tracker = VelocityTracker.obtain()?.apply { addMovement(ev) }
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(ev)
                    val dy = ev.rawY - downRawY
                    if (!dragging && dy > touchSlop) {
                        dragging = true
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    if (dragging) {
                        sheetRoot.translationY = dy.coerceAtLeast(0f)
                        val progress = (dy / sheetRoot.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                        sheetRoot.alpha = 1f - progress * 0.25f
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.addMovement(ev)
                    tracker?.computeCurrentVelocity(1000)
                    val vy = tracker?.yVelocity ?: 0f
                    val dy = sheetRoot.translationY
                    val threshold = (sheetRoot.height * 0.28f).coerceAtLeast(90f * v.resources.displayMetrics.density)
                    tracker?.recycle()
                    tracker = null
                    if (ev.actionMasked == MotionEvent.ACTION_UP && dragging && (dy > threshold || vy > 1100f)) {
                        Tactile.tick(v)
                        dialog.dismiss()
                    } else if (dragging) {
                        SpringMotion.springTo(sheetRoot, DynamicAnimation.TRANSLATION_Y, 0f)
                        SpringMotion.springTo(sheetRoot, DynamicAnimation.ALPHA, 1f)
                    }
                    dragging = false
                    true
                }
                else -> false
            }
        }
    }

    /** Creates the canonical `36×4dp` sheet drag handle. */
    fun dragHandle(context: Context, bottomMarginDp: Int = 14): View {
        val d = context.resources.displayMetrics.density
        return View(context).apply {
            setBackgroundResource(R.drawable.bg_drag_handle)
            alpha = 0.65f
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (4 * d).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (bottomMarginDp * d).toInt()
            }
        }
    }

    /** Creates the canonical `48dp` minimum-height circular icon button (`←`, `×`, `>`). */
    fun circularIconButton(
        context: Context,
        iconRes: Int,
        contentDescription: String,
        onClick: () -> Unit,
    ): ImageButton {
        val d = context.resources.displayMetrics.density
        val snap = LucentSurfaces.snapshot(context)
        val size = (DesignTokens.MIN_TOUCH_TARGET_DP * d).toInt()
        return ImageButton(context).apply {
            layoutParams = ViewGroup.LayoutParams(size, size)
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            val pad = (13 * d).toInt()
            setPadding(pad, pad, pad, pad)
            imageTintList = android.content.res.ColorStateList.valueOf(snap.ink)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(snap.surfaceRaised)
                setStroke((DesignTokens.STROKE_HAIRLINE_DP * d).toInt().coerceAtLeast(1), snap.hairlineStrong)
            }
            foreground = ContextCompat.getDrawable(context, R.drawable.fg_ripple_pill)
            this.contentDescription = contentDescription
            Tactile.press(this, 0.92f)
            setOnClickListener {
                Tactile.tick(it)
                onClick()
            }
        }
    }

    /** Canonical pinned top header bar shared by Settings, Pixel Lab, Declutter, Debloat, and StandBy. */
    fun headerBar(
        context: Context,
        title: String,
        subtitle: String? = null,
        onBack: () -> Unit,
        trailingView: View? = null,
        iconRes: Int = R.drawable.ic_back,
    ): LinearLayout {
        val d = context.resources.displayMetrics.density
        val snap = LucentSurfaces.snapshot(context)
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            val topRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val backBtn = circularIconButton(context, iconRes, context.getString(R.string.back), onBack)
                addView(backBtn)
                addView(View(context), LinearLayout.LayoutParams(0, 1, 1f))
                if (trailingView != null) {
                    addView(trailingView)
                }
            }
            addView(topRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            val titleView = TextView(context).apply {
                text = title
                textSize = 28f
                letterSpacing = -0.025f
                setTextColor(snap.ink)
                FontHelper.applySelected(this, FontHelper.Weight.SEMIBOLD)
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    topMargin = (10 * d).toInt()
                }
            }
            addView(titleView)
            if (!subtitle.isNullOrBlank()) {
                val sub = TextView(context).apply {
                    text = subtitle
                    textSize = 13.5f
                    setTextColor(snap.inkSecondary)
                    FontHelper.applySelected(this, FontHelper.Weight.REGULAR)
                    layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                        topMargin = (4 * d).toInt()
                    }
                }
                addView(sub)
            }
        }
    }
}

/**
 * Shared iOS-style frosted segmented capsule with an interruptible `SpringAnimation` gliding thumb.
 * Reused across Settings, Pixel Lab, Drawer Menu, Customize Sheet, and StandBy HUD.
 */
class SegmentedCapsuleView(
    context: Context,
    private val count: Int,
    private val padPx: Int = (3f * context.resources.displayMetrics.density).toInt(),
) : FrameLayout(context) {

    private val d = resources.displayMetrics.density
    private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trackDrawable = android.graphics.drawable.GradientDrawable()
    private val pillRect = RectF()
    private var thumbPos = 0f
    private var selectedIdx = 0
    private var springAnim: SpringAnimation? = null

    private object ThumbPosProp : FloatPropertyCompat<SegmentedCapsuleView>("thumbPos") {
        override fun getValue(v: SegmentedCapsuleView): Float = v.thumbPos
        override fun setValue(v: SegmentedCapsuleView, value: Float) {
            v.thumbPos = value
            v.invalidate()
        }
    }

    init {
        setWillNotDraw(false)
        background = trackDrawable
        setPadding(padPx, padPx, padPx, padPx)
        refreshTheme()
    }

    fun refreshTheme() {
        val snap = LucentSurfaces.snapshot(context)
        val radius = snap.pillRadiusPx
        trackDrawable.cornerRadius = radius
        trackDrawable.setColor(
            if (snap.isDark) snap.surfaceRaised else 0xFFE6E4DD.toInt()
        )
        trackDrawable.setStroke(
            (DesignTokens.STROKE_HAIRLINE_DP * d).toInt().coerceAtLeast(1),
            snap.hairline
        )
        pillPaint.color = if (snap.isDark) 0xFF282C35.toInt() else 0xFFFFFFFF.toInt()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pillPaint.setShadowLayer(2f * d, 0f, 1f * d, if (snap.isDark) 0x33000000 else 0x16141820)
        }
        invalidate()
    }

    fun setSelectedIndex(idx: Int, animate: Boolean) {
        selectedIdx = idx.coerceIn(0, (count - 1).coerceAtLeast(0))
        val target = selectedIdx.toFloat()
        if (animate && isAttachedToWindow && Looper.myLooper() != null && VisualTier.motionAllowed(context)) {
            val anim = springAnim ?: SpringAnimation(this, ThumbPosProp, target).apply {
                minimumVisibleChange = 0.01f
                spring = SpringForce(target).apply {
                    stiffness = SpringMotion.SHEET_STIFFNESS
                    dampingRatio = SpringMotion.SHEET_DAMPING
                }
                springAnim = this
            }
            anim.animateToFinalPosition(target)
        } else {
            springAnim?.cancel()
            thumbPos = target
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val innerW = (width - padPx * 2).toFloat()
        val innerH = (height - padPx * 2).toFloat()
        if (innerW <= 0f || innerH <= 0f || count <= 0) return
        val segW = innerW / count
        val visualPos = if (layoutDirection == LAYOUT_DIRECTION_RTL) (count - 1 - thumbPos) else thumbPos
        val left = padPx + visualPos * segW
        pillRect.set(left, padPx.toFloat(), left + segW, padPx + innerH)
        val r = innerH * 0.5f
        canvas.drawRoundRect(pillRect, r, r, pillPaint)
    }

    override fun onDetachedFromWindow() {
        springAnim?.cancel()
        springAnim = null
        thumbPos = selectedIdx.toFloat()
        super.onDetachedFromWindow()
    }

    companion object {
        /** Convenience builder creating a complete accessible segmented capsule bound to [options]. */
        fun create(
            context: Context,
            options: List<String>,
            selected: Int,
            contentDescriptionPrefix: String,
            optionIds: List<Int> = emptyList(),
            onSelect: (Int) -> Unit,
        ): SegmentedCapsuleView {
            val d = context.resources.displayMetrics.density
            val container = SegmentedCapsuleView(context, options.size)
            val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            val views = ArrayList<TextView>(options.size)

            fun paint(sel: Int, animate: Boolean) {
                val snap = LucentSurfaces.snapshot(context)
                container.refreshTheme()
                views.forEachIndexed { idx, tv ->
                    val on = idx == sel
                    tv.isSelected = on
                    tv.setTextColor(if (on) snap.ink else snap.inkSecondary)
                    FontHelper.applySelected(tv, if (on) FontHelper.Weight.MEDIUM else FontHelper.Weight.REGULAR)
                }
                container.setSelectedIndex(sel, animate)
            }

            options.forEachIndexed { idx, label ->
                val tv = TextView(context).apply {
                    if (idx < optionIds.size) id = optionIds[idx]
                    text = label
                    textSize = 12.5f
                    gravity = Gravity.CENTER
                    maxLines = 1
                    ellipsize = android.text.TextUtils.TruncateAt.END
                    minimumHeight = (DesignTokens.MIN_TOUCH_TARGET_DP * d).toInt()
                    setPadding((6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt())
                    foreground = ContextCompat.getDrawable(context, R.drawable.fg_ripple_pill)
                    isClickable = true
                    isFocusable = true
                    contentDescription = "$contentDescriptionPrefix: $label"
                    ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                            super.onInitializeAccessibilityNodeInfo(host, info)
                            info.isCheckable = true
                            info.isChecked = host.isSelected
                        }
                    })
                    setOnClickListener {
                        if (!isSelected) Tactile.tick(this)
                        paint(idx, animate = true)
                        onSelect(idx)
                    }
                }
                views += tv
                row.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            }
            container.addView(row, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            paint(selected.coerceIn(0, (options.size - 1).coerceAtLeast(0)), animate = false)
            return container
        }
    }
}

/**
 * Custom accessible slider with live accent coloring (including custom HCT hue), optional detent
 * ticks, spring thumb feel, and `48dp` minimum touch height. Replaces both hardcoded-red Material
 * `Slider` and raw Android `SeekBar`.
 */
class LucentSlider @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    var minValue: Int = 0
    var maxValue: Int = 100
    var stepSize: Int = 1
    var value: Int = 70
        set(next) {
            val clamped = snapValue(next)
            if (clamped == field) return
            field = clamped
            invalidate()
        }
    var onValueChanged: ((Int, Boolean) -> Unit)? = null
    var valueFormatter: ((Int) -> String)? = null

    private val d = resources.displayMetrics.density
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND }
    private val tickPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val thumbRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private var lastDetent = Int.MIN_VALUE

    init {
        isClickable = true
        isFocusable = true
        minimumHeight = (DesignTokens.MIN_TOUCH_TARGET_DP * d).toInt()
        ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.SeekBar::class.java.name
                info.stateDescription = valueFormatter?.invoke(value) ?: "$value"
                info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SCROLL_FORWARD)
                info.addAction(AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SCROLL_BACKWARD)
            }

            override fun performAccessibilityAction(host: View, action: Int, args: android.os.Bundle?): Boolean {
                val delta = maxOf(stepSize, ((maxValue - minValue) / 10).coerceAtLeast(1))
                when (action) {
                    AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD -> {
                        updateFromUser(value + delta)
                        return true
                    }
                    AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD -> {
                        updateFromUser(value - delta)
                        return true
                    }
                }
                return super.performAccessibilityAction(host, action, args)
            }
        })
    }

    private fun snapValue(raw: Int): Int {
        val clamped = raw.coerceIn(minValue, maxValue)
        if (stepSize <= 1) return clamped
        val offset = clamped - minValue
        return (minValue + (offset.toFloat() / stepSize).roundToInt() * stepSize).coerceIn(minValue, maxValue)
    }

    private fun updateFromUser(next: Int) {
        val snapped = snapValue(next)
        val changed = snapped != value
        value = snapped
        if (changed) {
            if (snapped != lastDetent && (snapped == minValue || snapped == maxValue || snapped % 25 == 0)) {
                lastDetent = snapped
                Tactile.detent(this)
            }
            onValueChanged?.invoke(snapped, true)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = (DesignTokens.MIN_TOUCH_TARGET_DP * d).toInt()
        setMeasuredDimension(resolveSize((200 * d).toInt(), widthMeasureSpec), resolveSize(h, heightMeasureSpec))
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val snap = LucentSurfaces.snapshot(context)
        val thumbR = 10f * d
        val trackH = 6f * d
        val left = paddingLeft + thumbR
        val right = width - paddingRight - thumbR
        val cy = height * 0.5f
        val range = (maxValue - minValue).coerceAtLeast(1).toFloat()
        val frac = ((value - minValue) / range).coerceIn(0f, 1f)
        val visualFrac = if (layoutDirection == LAYOUT_DIRECTION_RTL) 1f - frac else frac
        val thumbX = left + (right - left) * visualFrac

        trackPaint.strokeWidth = trackH
        trackPaint.color = snap.dotOff
        canvas.drawLine(left, cy, right, cy, trackPaint)

        fillPaint.strokeWidth = trackH
        fillPaint.color = snap.accent
        if (layoutDirection == LAYOUT_DIRECTION_RTL) {
            canvas.drawLine(thumbX, cy, right, cy, fillPaint)
        } else {
            canvas.drawLine(left, cy, thumbX, cy, fillPaint)
        }

        // Subtle detent ticks at 0/25/50/75/100%.
        tickPaint.color = snap.inkTertiary
        for (i in 0..4) {
            val tx = left + (right - left) * (i / 4f)
            canvas.drawCircle(tx, cy, 1.5f * d, tickPaint)
        }

        thumbPaint.color = snap.accent
        canvas.drawCircle(thumbX, cy, thumbR, thumbPaint)
        thumbRingPaint.strokeWidth = 1.5f * d
        thumbRingPaint.color = snap.surfaceSheet
        canvas.drawCircle(thumbX, cy, thumbR, thumbRingPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!isEnabled) return false
        val thumbR = 10f * d
        val left = paddingLeft + thumbR
        val right = width - paddingRight - thumbR
        val span = (right - left).coerceAtLeast(1f)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val frac = ((event.x - left) / span).coerceIn(0f, 1f)
                val logical = if (layoutDirection == LAYOUT_DIRECTION_RTL) 1f - frac else frac
                updateFromUser((minValue + logical * (maxValue - minValue)).roundToInt())
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val frac = ((event.x - left) / span).coerceIn(0f, 1f)
                val logical = if (layoutDirection == LAYOUT_DIRECTION_RTL) 1f - frac else frac
                updateFromUser((minValue + logical * (maxValue - minValue)).roundToInt())
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                performClick()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()
}
