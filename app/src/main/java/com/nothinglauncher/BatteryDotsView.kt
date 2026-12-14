package com.nothinglauncher

import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.util.TypedValue
import android.view.View
import android.view.animation.LinearInterpolator
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Battery level as a ring of dots with the percentage in dot-matrix type in the middle.
 * The ring turns accent-coloured when low; while charging the next dot breathes.
 * Designed for the light "paper" tile.
 */
class BatteryDotsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val sweepArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val trackArcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val percentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = try { ResourcesCompat.getFont(context, R.font.plus_jakarta_semibold) } catch (e: Exception) { null }
        fontFeatureSettings = "tnum"
        letterSpacing = -0.03f
    }
    private val arcRect = android.graphics.RectF()

    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.ink) }
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.paper_dot_off) }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.nothing_red) }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentPaint.color
        alpha = 0x38
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.ink_secondary)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 9.5f, resources.displayMetrics)
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.02f
        typeface = try { ResourcesCompat.getFont(context, R.font.plus_jakarta_medium) } catch (e: Exception) { null }
    }

    var level: Int = 0
        set(value) {
            val v = value.coerceIn(0, 100)
            // ACTION_BATTERY_CHANGED also fires for voltage/temperature changes, many times per
            // level step; only a visible change is worth a redraw.
            if (v == field && levelSet) return
            levelSet = true
            field = v
            levelText = field.toString()
            updateDescription()
            invalidate()
        }

    private var levelText = "0"
    private var levelSet = false

    var charging: Boolean = false
        set(value) {
            if (value == field) return
            field = value; updateDescription(); updatePulse(); onStateChanged?.invoke(level, value); invalidate()
        }

    var onStateChanged: ((level: Int, charging: Boolean) -> Unit)? = null

    var accentColor: Int
        get() = accentPaint.color
        set(value) {
            accentPaint.color = value
            haloPaint.color = value
            haloPaint.alpha = 0x38
            invalidate()
        }

    fun applySurfaceColors(sc: AccentTheme.SurfaceColors) {
        onPaint.color = sc.onDot
        offPaint.color = sc.offDot
        labelPaint.color = sc.textSecondary
        invalidate()
    }

    private var pulse = 1f
    private var pulseAnimator: ValueAnimator? = null

    private val lowThreshold = 15

    private var receiverRegistered = false

    private val pulseSteps = com.nothinglauncher.perf.VisualTier.effects(context).pulseSteps

    // Resolved once: onDraw runs at 60 fps while the charging pulse animates.
    private val labelCharging = context.getString(R.string.charging).uppercase()
    private val labelLow = context.getString(R.string.battery_low).uppercase()
    private val labelNormal = context.getString(R.string.battery).uppercase()

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            if (lvl >= 0 && scale > 0) {
                level = (lvl * 100 / scale.toFloat()).roundToInt()
            }
            charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        }
    }

    init {
        queryInitialBattery()
    }

    private fun queryInitialBattery() {
        if (isInEditMode) return
        try {
            val filter = IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            val batteryStatus = context.registerReceiver(null, filter)
            if (batteryStatus != null) {
                val lvl = batteryStatus.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = batteryStatus.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                val status = batteryStatus.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                if (lvl >= 0 && scale > 0) {
                    level = (lvl * 100 / scale.toFloat()).roundToInt()
                }
                charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            }
        } catch (_: Throwable) {}
    }

    private fun updateDescription() {
        contentDescription = "${context.getString(R.string.battery_widget)} $level%" +
            if (charging) ", ${context.getString(R.string.charging)}" else ""
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val availH = (height - paddingTop - paddingBottom).toFloat()
        val size = min(availW, availH)
        if (size <= 0f) return

        val cx = paddingLeft + availW * 0.5f
        val cy = paddingTop + availH * 0.5f
        val dotCount = 36
        val dotR = (size * 0.024f).coerceIn(1.8f * density, 3.2f * density)
        val ringR = (size * 0.42f) - dotR * 2f
        if (ringR <= 0f) return

        val frac = (level / 100f).coerceIn(0f, 1f)
        val low = level <= lowThreshold && !charging
        val litCount = (frac * dotCount).roundToInt().coerceIn(0, dotCount)
        val activeColor = if (low) accentPaint.color else onPaint.color
        sweepArcPaint.style = Paint.Style.FILL
        trackArcPaint.style = Paint.Style.FILL
        trackArcPaint.color = offPaint.color
        sweepArcPaint.color = activeColor

        for (i in 0 until dotCount) {
            val angle = -90.0 + i * (360.0 / dotCount)
            val dx = cx + ringR * cos(Math.toRadians(angle)).toFloat()
            val dy = cy + ringR * sin(Math.toRadians(angle)).toFloat()
            val isLit = i < litCount
            val isTip = charging && litCount > 0 && i == litCount - 1
            if (isTip) {
                haloPaint.alpha = (60 + 110 * pulse).toInt().coerceIn(0, 255)
                canvas.drawCircle(dx, dy, dotR * (1.7f + 0.4f * pulse), haloPaint)
                canvas.drawCircle(dx, dy, dotR * 1.25f, accentPaint)
            } else {
                canvas.drawCircle(
                    dx, dy,
                    if (isLit) dotR else dotR * 0.72f,
                    if (isLit) sweepArcPaint else trackArcPaint
                )
            }
        }

        // Clean architectural percentage centered inside the 36-dot instrument dial — zero filler word
        percentPaint.color = if (low) accentPaint.color else onPaint.color
        percentPaint.textSize = (size * 0.24f).coerceIn(18f * density, 30f * density)
        val pctY = cy - (percentPaint.ascent() + percentPaint.descent()) * 0.5f - (if (charging || low) 5f * density else 0f)
        canvas.drawText("$levelText%", cx, pctY, percentPaint)

        if (charging || low) {
            val status = if (charging) context.getString(R.string.charging) else context.getString(R.string.battery_low)
            labelPaint.color = if (low) accentPaint.color else onPaint.color
            labelPaint.alpha = if (low) 255 else 160
            labelPaint.textSize = (size * 0.088f).coerceIn(9.5f * density, 11.5f * density)
            canvas.drawText(status, cx, pctY + 14f * density, labelPaint)
            labelPaint.alpha = 255
        }
    }

    private companion object {
        val COS_40 = FloatArray(40) { i -> cos(Math.toRadians(-90.0 + i * 360.0 / 40.0)).toFloat() }
        val SIN_40 = FloatArray(40) { i -> sin(Math.toRadians(-90.0 + i * 360.0 / 40.0)).toFloat() }
    }

    private fun updatePulse() {
        val shouldPulse = charging &&
            isAttachedToWindow &&
            windowVisibility == VISIBLE &&
            visibility == VISIBLE &&
            isShown &&
            com.nothinglauncher.perf.VisualTier.motionAllowed(context)
        if (shouldPulse && pulseAnimator == null) {
            pulseAnimator = ValueAnimator.ofFloat(0f, 1f, 0f).apply {
                duration = 1600
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    val v = it.animatedValue as Float
                    // Lite/balanced tiers quantise the pulse: the animator still ticks per frame
                    // (cheap), but the ring only redraws when the visible step changes.
                    val q = if (pulseSteps > 0) (v * pulseSteps).roundToInt() / pulseSteps.toFloat() else v
                    if (q != pulse) { pulse = q; invalidate() }
                }
                start()
            }
        } else if (!shouldPulse) {
            pulseAnimator?.cancel()
            pulseAnimator = null
            pulse = 1f
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updatePulse()
        if (!receiverRegistered) {
            try {
                // A protected system broadcast, so it is delivered to a not-exported receiver;
                // stating the flag keeps this correct under Android 14+'s registration rules.
                ContextCompat.registerReceiver(
                    context, batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                    ContextCompat.RECEIVER_NOT_EXPORTED
                )
                receiverRegistered = true
            } catch (_: Throwable) {}
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        pulseAnimator?.cancel()
        pulseAnimator = null
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(batteryReceiver)
                receiverRegistered = false
            } catch (_: Throwable) {}
        }
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updatePulse()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updatePulse()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        updatePulse()
    }
}
