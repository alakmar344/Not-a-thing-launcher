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
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * Niagara-style one-handed right-edge A–Z Dot-Wave thumb scrubber (Concept 3):
 * shows calm letters/dots at rest and ripples softly toward the user's thumb when dragged.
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
        textSize = 9.5f * density
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubbleBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val bubbleRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 0.7f * density
    }
    private val bubbleTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 18f * density
        typeface = try { ResourcesCompat.getFont(context, R.font.plus_jakarta_medium) } catch (_: Exception) { null }
    }
    private val bubbleRect = RectF()
    private val bubblePath = Path()

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val h = (height - paddingTop - paddingBottom).toFloat()
        if (h <= 0f) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                touching = true
                touchY = event.y
                parent?.requestDisallowInterceptTouchEvent(true)
                val normY = (((event.y - paddingTop) / h) - 0.5f) * 2f
                PipInteractions.notifyScrub(PipInteractions.Scope.DRAWER, 0.85f, normY)
                val idx = indexForY(event.y, paddingTop.toFloat(), h, LETTERS.size)
                activeIndex = idx
                if (idx != lastEmittedIndex) {
                    lastEmittedIndex = idx
                    Tactile.tick(this)
                    onLetterSelected?.invoke(LETTERS[idx])
                    onScrubStateChanged?.invoke(LETTERS[idx])
                } else {
                    onScrubStateChanged?.invoke(LETTERS[idx])
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                touching = false
                touchY = -1f
                lastEmittedIndex = -1
                parent?.requestDisallowInterceptTouchEvent(false)
                onScrubStateChanged?.invoke(null)
                PipInteractions.notifyGaze(PipInteractions.Scope.DRAWER, 0f, 0f)
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    fun setActiveLetter(letter: String) {
        val norm = letter.trim().uppercase().take(1)
        val idx = LETTERS.indexOf(norm)
        if (idx >= 0 && idx != activeIndex) {
            activeIndex = idx
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val count = LETTERS.size
        val availH = (height - paddingTop - paddingBottom).toFloat()
        if (availH <= 0f || width <= 0) return

        val step = availH / count
        val accent = AccentTheme.accentColor(context)
        val dimColor = ContextCompat.getColor(context, R.color.text_tertiary)
        val primaryColor = ContextCompat.getColor(context, R.color.text_primary)
        val isNight = LiquidGlassDrawable.isNight(context)

        val baseX = width - paddingRight - 13f * density
        val maxWaveDx = 22f * density
        val waveRadius = step * 3.8f

        val textBaselineOffset = -(labelPaint.ascent() + labelPaint.descent()) * 0.5f

        for (i in 0 until count) {
            val cy = paddingTop + (i + 0.5f) * step
            var waveShift = 0f
            if (touching && touchY >= 0f) {
                val dist = abs(cy - touchY)
                if (dist < waveRadius) {
                    val norm = (dist / waveRadius) * (Math.PI.toFloat() * 0.5f)
                    val cosine = cos(norm)
                    waveShift = cosine * cosine * maxWaveDx
                }
            }
            val cx = baseX - waveShift
            val isActive = i == activeIndex
            if (isActive && touching) {
                dotPaint.color = accent
                canvas.drawCircle(cx, cy, 4.2f * density, dotPaint)
            } else if (isActive) {
                dotPaint.color = accent
                canvas.drawCircle(cx, cy, 3.2f * density, dotPaint)
            } else if (touching && waveShift > maxWaveDx * 0.25f) {
                labelPaint.color = primaryColor
                labelPaint.alpha = 230
                canvas.drawText(LETTERS[i], cx, cy + textBaselineOffset, labelPaint)
            } else {
                dotPaint.color = dimColor
                dotPaint.alpha = if (i % 3 == 0) 150 else 85
                canvas.drawCircle(cx, cy, if (i % 3 == 0) 1.6f * density else 1.15f * density, dotPaint)
            }
        }

        if (touching && activeIndex in LETTERS.indices) {
            val bubbleSize = 46f * density
            val bx = (width - paddingRight - 72f * density).coerceAtLeast(2f * density)
            val by = (touchY - bubbleSize * 0.5f).coerceIn(
                paddingTop.toFloat(),
                (height - paddingBottom - bubbleSize).coerceAtLeast(paddingTop.toFloat())
            )
            bubbleRect.set(bx, by, bx + bubbleSize, by + bubbleSize)
            buildSquircleBubblePath(bubbleRect)
            bubbleBgPaint.color = if (isNight) 0xEB1E2027.toInt() else 0xF5FAF9F6.toInt()
            bubbleRimPaint.color = if (isNight) 0x1EFFFFFF else 0x1E000000
            canvas.drawPath(bubblePath, bubbleBgPaint)
            canvas.drawPath(bubblePath, bubbleRimPaint)
            bubbleTextPaint.color = primaryColor
            val tOff = -(bubbleTextPaint.ascent() + bubbleTextPaint.descent()) * 0.5f
            canvas.drawText(LETTERS[activeIndex], bubbleRect.centerX(), bubbleRect.centerY() + tOff, bubbleTextPaint)
        }
    }

    private fun buildSquircleBubblePath(r: RectF) {
        bubblePath.reset()
        val power = 2.0 / 3.5
        val cx = r.centerX()
        val cy = r.centerY()
        val rx = r.width() * 0.5f
        val ry = r.height() * 0.5f
        val steps = 48
        for (i in 0 until steps) {
            val theta = (2.0 * Math.PI * i) / steps
            val c = cos(theta)
            val s = sin(theta)
            val x = cx + (rx * sign(c) * abs(c).pow(power)).toFloat()
            val y = cy + (ry * sign(s) * abs(s).pow(power)).toFloat()
            if (i == 0) bubblePath.moveTo(x, y) else bubblePath.lineTo(x, y)
        }
        bubblePath.close()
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
