package com.nothinglauncher.mindful

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.R
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Zero-allocation 24-dot breathing circle for Mindful Pause.
 * Purely passive: never runs its own timer or loop — updates strictly from caller-driven progress.
 */
class BreathRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private val density = resources.displayMetrics.density
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dot_off)
    }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val countPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = ContextCompat.getColor(context, R.color.text_primary)
        fontFeatureSettings = "tnum"
        typeface = try {
            com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM)
        } catch (_: Throwable) {
            null
        }
    }

    var accentColor: Int = AccentTheme.accentColor(context)
        set(value) {
            if (field != value) {
                field = value
                dotPaint.color = value
                haloPaint.color = value
                haloPaint.alpha = 0x26
                invalidate()
            }
        }

    /** Normalized breath expansion in `0..1` (0 = rest, 1 = full inhale). */
    var breathPhase: Float = 0.25f
        set(value) {
            val v = value.coerceIn(0f, 1f)
            if (field != v) {
                field = v
                invalidate()
            }
        }

    /** Overall countdown progress `0..1` (1 = full wait elapsed / ready to open). */
    var countdownProgress: Float = 0f
        set(value) {
            val v = value.coerceIn(0f, 1f)
            if (field != v) {
                field = v
                invalidate()
            }
        }

    var centerLabel: String = ""
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    init {
        dotPaint.color = accentColor
        haloPaint.color = accentColor
        haloPaint.alpha = 0x26
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val availH = (height - paddingTop - paddingBottom).toFloat()
        val size = min(availW, availH)
        if (size <= 4f) return

        val cx = paddingLeft + availW * 0.5f
        val cy = paddingTop + availH * 0.5f
        val baseR = size * 0.30f
        val maxExpand = size * 0.12f
        val ringR = baseR + maxExpand * breathPhase
        val dotR = (size * 0.025f).coerceIn(2.0f * density, 3.6f * density)
        val litCount = (countdownProgress * DOT_COUNT).toInt().coerceIn(0, DOT_COUNT)

        // Soft center breathing halo
        haloPaint.alpha = (18 + 38 * breathPhase).toInt().coerceIn(0, 255)
        canvas.drawCircle(cx, cy, ringR * 0.88f, haloPaint)

        for (i in 0 until DOT_COUNT) {
            val x = cx + ringR * COS_24[i]
            val y = cy + ringR * SIN_24[i]
            val lit = i < litCount
            canvas.drawCircle(
                x,
                y,
                if (lit) dotR * 1.18f else dotR * 0.82f,
                if (lit) dotPaint else offPaint
            )
        }

        if (centerLabel.isNotEmpty()) {
            countPaint.textSize = (size * 0.24f).coerceIn(18f * density, 30f * density)
            val baseY = cy - (countPaint.ascent() + countPaint.descent()) * 0.5f
            canvas.drawText(centerLabel, cx, baseY, countPaint)
        }
    }

    private companion object {
        const val DOT_COUNT = 24
        val COS_24 = FloatArray(DOT_COUNT) { i -> cos(Math.toRadians(-90.0 + i * 360.0 / DOT_COUNT)).toFloat() }
        val SIN_24 = FloatArray(DOT_COUNT) { i -> sin(Math.toRadians(-90.0 + i * 360.0 / DOT_COUNT)).toFloat() }
    }
}
