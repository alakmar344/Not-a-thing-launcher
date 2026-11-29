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
    private val dotCount = 40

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
        letterSpacing = 0.12f
        typeface = try { ResourcesCompat.getFont(context, R.font.space_mono_regular) } catch (e: Exception) { null }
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

    private val ringX = FloatArray(40)
    private val ringY = FloatArray(40)
    private val innerTickX = FloatArray(4)
    private val innerTickY = FloatArray(4)
    private var geomW = -1
    private var geomH = -1
    private var geomCx = 0f
    private var geomCy = 0f
    private var geomDotR = 0f
    private var geomRingR = 0f

    private fun ensureGeometry() {
        if (geomW == width && geomH == height) return
        geomW = width
        geomH = height
        val availW = width - paddingLeft - paddingRight
        val availH = height - paddingTop - paddingBottom
        val size = min(availW, availH).toFloat()
        if (size <= 0f) {
            geomRingR = 0f
            return
        }
        val cx = paddingLeft + availW / 2f
        val cy = paddingTop + availH / 2f
        val dotR = size * 0.026f
        val ringR = size / 2f - dotR * 1.6f
        geomCx = cx
        geomCy = cy
        geomDotR = dotR
        geomRingR = ringR
        for (i in 0 until 40) {
            ringX[i] = cx + ringR * COS_40[i]
            ringY[i] = cy + ringR * SIN_40[i]
        }
        val innerR = ringR * 0.80f
        for (k in 0 until 4) {
            val idx = k * 10
            innerTickX[k] = cx + innerR * COS_40[idx]
            innerTickY[k] = cy + innerR * SIN_40[idx]
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        ensureGeometry()
        val ringR = geomRingR
        if (ringR <= 0f) return
        val cx = geomCx
        val cy = geomCy
        val dotR = geomDotR
        val litCount = (level / 100f * dotCount).roundToInt()
        val low = level <= lowThreshold && !charging
        val litPaint = if (low) accentPaint else onPaint
        val offR = dotR * 0.8f

        for (i in 0 until dotCount) {
            val x = ringX[i]
            val y = ringY[i]
            when {
                i < litCount -> canvas.drawCircle(x, y, dotR, litPaint)
                charging && i == litCount -> {
                    canvas.drawCircle(x, y, dotR * (1.55f + 0.4f * pulse), haloPaint)
                    accentPaint.alpha = (90 + 165 * pulse).toInt()
                    canvas.drawCircle(x, y, dotR * (0.9f + 0.3f * pulse), accentPaint)
                    accentPaint.alpha = 255
                }
                else -> canvas.drawCircle(x, y, offR, offPaint)
            }
        }
        val innerPipR = dotR * 0.48f
        for (k in 0 until 4) {
            val p = if (k == 0 && (charging || low)) accentPaint else offPaint
            canvas.drawCircle(innerTickX[k], innerTickY[k], innerPipR, p)
        }

        // Percentage in dot-matrix type.
        val raster = DotFont.rasterizeCached(levelText)
        val pitch = min(ringR * 0.17f, (ringR * 1.15f) / raster.columns.coerceAtLeast(1))
        val r = pitch * 0.38f
        val textW = raster.columns * pitch
        val textH = DotFont.ROWS * pitch
        val x0 = cx - textW / 2f
        val y0 = cy - textH / 2f - 6f * density
        val textPaint = if (low) accentPaint else onPaint
        var ry = y0 + 0.5f * pitch
        for (row in 0 until DotFont.ROWS) {
            val rowLit = raster.lit[row]
            var rx = x0 + 0.5f * pitch
            for (col in 0 until raster.columns) {
                if (rowLit[col]) canvas.drawCircle(rx, ry, r, textPaint)
                rx += pitch
            }
            ry += pitch
        }

        val label = when {
            charging -> labelCharging
            low -> labelLow
            else -> labelNormal
        }
        canvas.drawText(label, cx, y0 + textH + 16f * density, labelPaint)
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
