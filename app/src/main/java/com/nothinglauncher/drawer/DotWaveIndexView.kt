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
import androidx.core.content.res.ResourcesCompat
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.OpticalShapes
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import kotlin.math.abs
import kotlin.math.cos

/**
 * v28.0 right-edge A–Z scrubber:
 * - At rest: renders only a whisper-faint vertical edge hairline (no idle badge or heavy track).
 * - While actively dragging: fans out into legible Plus Jakarta Sans letters with a cosine wave
 *   and a G2-squircle magnified loupe.
 */
class DotWaveIndexView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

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
            android.util.TypedValue.COMPLEX_UNIT_SP, 10f, context.resources.displayMetrics
        )
        typeface = try { ResourcesCompat.getFont(context, R.font.geist_medium) } catch (_: Exception) { null }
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
        typeface = try { ResourcesCompat.getFont(context, R.font.plus_jakarta_semibold) } catch (_: Exception) { null }
    }
    private val bubbleRect = RectF()
    private val bubblePath = Path()

    private val edgeStripPx: Float get() = 34f * density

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
                PipInteractions.notifyScrub(PipInteractions.Scope.DRAWER, if (isRtlView) -0.85f else 0.85f, normY)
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
                PipInteractions.notifyScrub(PipInteractions.Scope.DRAWER, if (isRtlView) -0.85f else 0.85f, normY)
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
                PipInteractions.notifyGaze(PipInteractions.Scope.DRAWER, 0f, 0f)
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
        val isNight = LiquidGlassDrawable.isNight(context)
        val baseX = if (rtl) paddingLeft + 7f * density else width - paddingRight - 7f * density

        // Rest state: only a whisper-faint vertical edge hairline — zero idle badge or tick clutter.
        if (!touching) {
            val hairlineColor = ContextCompat.getColor(context, R.color.hairline_strong)
            hairlinePaint.color = hairlineColor
            hairlinePaint.alpha = if (isNight) 58 else 64
            val yTop = paddingTop + step * 1.2f
            val yBot = height - paddingBottom - step * 1.2f
            if (yBot > yTop) {
                canvas.drawLine(baseX, yTop, baseX, yBot, hairlinePaint)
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
            bubbleBgPaint.color = if (isNight) 0xF21B1F27.toInt() else 0xF9FAF9F6.toInt()
            bubbleRimPaint.color = if (isNight) 0x30FFFFFF else 0x22000000
            canvas.drawPath(bubblePath, bubbleBgPaint)
            canvas.drawPath(bubblePath, bubbleRimPaint)
            bubbleTextPaint.color = accent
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
