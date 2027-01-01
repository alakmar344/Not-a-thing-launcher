package com.nothinglauncher.drawer

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.OpticalShapes
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import kotlin.math.abs
import kotlin.math.cos

/**
 * v28.0 right-edge A–Z scrubber:
 * - At rest: renders a calm, subtly legible dot-rhythm cue along the edge.
 * - While actively dragging: fans out into legible letters with a cosine wave
 *   and a G2-squircle magnified loupe.
 */
class DotWaveIndexView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs), com.nothinglauncher.core.FontHelper.FontAware {

    var onLetterSelected: ((String) -> Unit)? = null
    var onScrubStateChanged: ((String?) -> Unit)? = null

    private var activeIndex: Int = -1
    private var touching: Boolean = false
    private var touchY: Float = -1f
    private var lastEmittedIndex: Int = -1

    private val density = context.resources.displayMetrics.density
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_SP, 10.5f, context.resources.displayMetrics
        )
        typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (_: Exception) { null }
    }
    private val hairlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeWidth = (1f * density).coerceAtLeast(1f)
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubbleBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubbleRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.7f * density
    }
    private val bubbleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = android.util.TypedValue.applyDimension(
            android.util.TypedValue.COMPLEX_UNIT_SP, 18f, context.resources.displayMetrics
        )
        typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.SEMIBOLD) } catch (_: Exception) { null }
    }
    private val bubbleRect = RectF()
    private val bubblePath = Path()

    private val edgeStripPx: Float get() = com.nothinglauncher.core.design.DesignTokens.MIN_TOUCH_TARGET_DP * density

    init {
        contentDescription = "A to Z app index"
        androidx.core.view.ViewCompat.setAccessibilityDelegate(
            this,
            object : androidx.core.view.AccessibilityDelegateCompat() {
                override fun onInitializeAccessibilityNodeInfo(
                    host: View,
                    info: androidx.core.view.accessibility.AccessibilityNodeInfoCompat
                ) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.stateDescription = LETTERS.getOrNull(activeIndex) ?: LETTERS.first()
                    info.addAction(androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SCROLL_FORWARD)
                    info.addAction(androidx.core.view.accessibility.AccessibilityNodeInfoCompat.AccessibilityActionCompat.ACTION_SCROLL_BACKWARD)
                }

                override fun performAccessibilityAction(host: View, action: Int, args: android.os.Bundle?): Boolean {
                    val cur = if (activeIndex in LETTERS.indices) activeIndex else 0
                    return when (action) {
                        androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_SCROLL_FORWARD -> {
                            val next = (cur + 1).coerceAtMost(LETTERS.lastIndex)
                            activeIndex = next
                            onLetterSelected?.invoke(LETTERS[next])
                            announceForAccessibility(LETTERS[next])
                            true
                        }
                        androidx.core.view.accessibility.AccessibilityNodeInfoCompat.ACTION_SCROLL_BACKWARD -> {
                            val prev = (cur - 1).coerceAtLeast(0)
                            activeIndex = prev
                            onLetterSelected?.invoke(LETTERS[prev])
                            announceForAccessibility(LETTERS[prev])
                            true
                        }
                        else -> super.performAccessibilityAction(host, action, args)
                    }
                }
            }
        )
    }

    override fun onFontFamilyChanged(family: com.nothinglauncher.core.data.BootPrefs.FontFamily) {
        labelPaint.typeface = try {
            com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM)
        } catch (_: Exception) { null }
        bubbleTextPaint.typeface = try {
            com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.SEMIBOLD)
        } catch (_: Exception) { null }
        invalidate()
    }

    private val isRtlView: Boolean
        get() = layoutDirection == View.LAYOUT_DIRECTION_RTL

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val h = (height - paddingTop - paddingBottom).toFloat()
        if (h <= 0f) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val onEdge = if (isRtlView) {
                    event.x <= paddingLeft + edgeStripPx
                } else {
                    event.x >= width - paddingRight - edgeStripPx
                }
                if (!onEdge) return false
                touching = true
                touchY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
                val normY = (((event.y - paddingTop) / h) - 0.5f) * 2f
                val idx = indexForY(event.y, paddingTop.toFloat(), h, LETTERS.size)
                activeIndex = idx
                lastEmittedIndex = idx
                Tactile.tick(this)
                onLetterSelected?.invoke(LETTERS[idx])
                onScrubStateChanged?.invoke(LETTERS[idx])
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!touching) return false
                touchY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
                val normY = (((event.y - paddingTop) / h) - 0.5f) * 2f
                val idx = indexForY(event.y, paddingTop.toFloat(), h, LETTERS.size)
                activeIndex = idx
                if (idx != lastEmittedIndex) {
                    lastEmittedIndex = idx
                    Tactile.tick(this)
                    announceForAccessibility(LETTERS[idx])
                    onLetterSelected?.invoke(LETTERS[idx])
                }
                onScrubStateChanged?.invoke(LETTERS[idx])
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (!touching) return false
                touching = false
                touchY = -1f
                lastEmittedIndex = -1
                parent?.requestDisallowInterceptTouchEvent(false)
                onScrubStateChanged?.invoke(null)
                if (event.actionMasked == MotionEvent.ACTION_UP) performClick()
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean = super.performClick()

    fun setActiveLetter(letter: String) {
        val norm = letter.trim().uppercase().take(1)
        val idx = LETTERS.indexOf(norm)
        if (idx >= 0 && idx != activeIndex) {
            activeIndex = idx
            if (touching) invalidate()
        }
    }

    @VisibleForTesting
    internal fun isScrubbingForTests(): Boolean = touching

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = LETTERS.size
        val availH = (height - paddingTop - paddingBottom).toFloat()
        if (availH <= 0f || width <= 0) return

        val rtl = isRtlView
        val step = availH / count
        val isNight = LucentSurfaces.isNight(context)
        val baseX = if (rtl) paddingLeft + 7f * density else width - paddingRight - 7f * density

        // Rest state: a calm, subtly legible dot-rhythm cue so A–Z scrubbing is discoverable without clutter.
        if (!touching) {
            val hairlineColor = ContextCompat.getColor(context, R.color.hairline_strong)
            hairlinePaint.color = hairlineColor
            hairlinePaint.alpha = if (isNight) 52 else 58
            val yTop = paddingTop + step * 1.1f
            val yBot = height - paddingBottom - step * 1.1f
            if (yBot > yTop) {
                canvas.drawLine(baseX, yTop, baseX, yBot, hairlinePaint)
            }
            val cueColor = ContextCompat.getColor(context, R.color.text_tertiary)
            dotPaint.color = cueColor
            for (i in 0 until count step 2) {
                val cy = paddingTop + (i + 0.5f) * step
                val isAnchor = (i % 6 == 0) || i == count - 1
                dotPaint.alpha = if (isAnchor) {
                    if (isNight) 150 else 135
                } else {
                    if (isNight) 84 else 72
                }
                val r = if (isAnchor) 1.55f * density else 1.0f * density
                canvas.drawCircle(baseX, cy, r, dotPaint)
            }
            return
        }

        val accent = AccentTheme.accentColor(context)
        val dimColor = ContextCompat.getColor(context, R.color.text_tertiary)
        val primaryColor = ContextCompat.getColor(context, R.color.text_primary)
        val maxWaveDx = 22f * density
        val waveRadius = step * 3.8f
        val textBaselineOffset = -(labelPaint.ascent() + labelPaint.descent()) * 0.5f

        for (i in 0 until count) {
            val cy = paddingTop + (i + 0.5f) * step
            var waveShift = 0f
            if (touchY >= 0f) {
                val dist = abs(cy - touchY)
                if (dist < waveRadius) {
                    val norm = (dist / waveRadius) * (Math.PI.toFloat() * 0.5f)
                    val cosine = cos(norm)
                    waveShift = cosine * cosine * maxWaveDx
                }
            }
            val cx = if (rtl) baseX + waveShift else baseX - waveShift
            val isActive = i == activeIndex
            when {
                isActive -> {
                    dotPaint.color = accent
                    canvas.drawCircle(cx, cy, 4.2f * density, dotPaint)
                }
                waveShift > maxWaveDx * 0.22f -> {
                    labelPaint.color = primaryColor
                    labelPaint.alpha = 235
                    canvas.drawText(LETTERS[i], cx, cy + textBaselineOffset, labelPaint)
                }
                else -> {
                    dotPaint.color = dimColor
                    dotPaint.alpha = if (i % 3 == 0) 130 else 58
                    canvas.drawCircle(cx, cy, if (i % 3 == 0) 1.4f * density else 0.9f * density, dotPaint)
                }
            }
        }

        if (activeIndex in LETTERS.indices) {
            val bubbleSize = 48f * density
            val bx = if (rtl) {
                (paddingLeft + 46f * density).coerceAtMost((width - bubbleSize - 2f * density).coerceAtLeast(0f))
            } else {
                (width - paddingRight - 46f * density - bubbleSize).coerceAtLeast(2f * density)
            }
            val by = (touchY - bubbleSize * 0.5f).coerceIn(
                paddingTop.toFloat(),
                (height - paddingBottom - bubbleSize).coerceAtLeast(paddingTop.toFloat())
            )
            bubbleRect.set(bx, by, bx + bubbleSize, by + bubbleSize)
            OpticalShapes.buildSquirclePath(bubblePath, bubbleRect.left, bubbleRect.top, bubbleRect.right, bubbleRect.bottom)
            val snap = LucentSurfaces.snapshot(context)
            bubbleBgPaint.color = snap.surfaceSheet
            bubbleRimPaint.color = snap.hairlineStrong
            canvas.drawPath(bubblePath, bubbleBgPaint)
            canvas.drawPath(bubblePath, bubbleRimPaint)
            bubbleTextPaint.color = snap.accent
            val tOff = -(bubbleTextPaint.ascent() + bubbleTextPaint.descent()) * 0.5f
            canvas.drawText(LETTERS[activeIndex], bubbleRect.centerX(), bubbleRect.centerY() + tOff, bubbleTextPaint)
        }
    }

    companion object {
        val LETTERS = listOf(
            "#", "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L",
            "M", "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z"
        )

        @VisibleForTesting
        fun indexForY(y: Float, top: Float, height: Float, count: Int = LETTERS.size): Int {
            if (height <= 0f || count <= 0) return 0
            val frac = ((y - top) / height).coerceIn(0f, 0.9999f)
            return (frac * count).toInt().coerceIn(0, count - 1)
        }
    }
}
