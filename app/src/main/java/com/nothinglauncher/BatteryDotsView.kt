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
) : View(context, attrs), com.nothinglauncher.core.FontHelper.FontAware {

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
        typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.SEMIBOLD) } catch (e: Exception) { null }
        fontFeatureSettings = "tnum"
        letterSpacing = -0.03f
    }
    private val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (e: Exception) { null }
    }
    private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = (0.75f * density).coerceAtLeast(1f)
    }
    private val arcRect = android.graphics.RectF()

    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.dot_on) }
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.dot_off) }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.accent_brand) }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accentPaint.color
        alpha = 0x26
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.text_secondary)
        textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 10.5f, resources.displayMetrics)
        textAlign = Paint.Align.CENTER
        letterSpacing = 0.02f
        typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (e: Exception) { null }
    }

    override fun onFontFamilyChanged(family: com.nothinglauncher.core.data.BootPrefs.FontFamily) {
        percentPaint.typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.SEMIBOLD) } catch (_: Exception) { null }
        val med = try { com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (_: Exception) { null }
        unitPaint.typeface = med
        labelPaint.typeface = med
        invalidate()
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
            levelPercentText = "$levelText%"
            updateDescription()
            invalidate()
        }

    private var levelText = "0"
    private var levelPercentText = "0%"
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
            haloPaint.alpha = 0x26
            invalidate()
        }

    fun applySurfaceColors(sc: AccentTheme.SurfaceColors) {
        onPaint.color = sc.onDot
        offPaint.color = sc.offDot
        labelPaint.color = sc.textSecondary
        invalidate()
    }

    private var pulse = 1f
    private var pulsePhase = 0f
    private var pulseRunning = false
    private val lowThreshold = 15
    private var receiverRegistered = false
    private val appCtx = context.applicationContext ?: context
    private val visibilityListener = { syncForegroundState() }

    private val pulseSteps = com.nothinglauncher.perf.VisualTier.effects(context).pulseSteps
    private val pulseRunnable = object : Runnable {
        override fun run() {
            if (!pulseRunning ||
                !charging ||
                !isVisibleAndActive() ||
                !com.nothinglauncher.perf.VisualTier.motionAllowed(context)
            ) {
                pulseRunning = false
                pulse = 1f
                return
            }
            pulsePhase = (pulsePhase + 0.13f) % 2f
            val raw = if (pulsePhase <= 1f) pulsePhase else 2f - pulsePhase
            val steps = if (pulseSteps > 0) pulseSteps else 8
            val q = (raw * steps).roundToInt() / steps.toFloat()
            if (q != pulse) {
                pulse = q
                invalidate()
            }
            postDelayed(this, 180L)
        }
    }

    // Resolved once: onDraw runs while charging pulse is active.
    private val labelCharging = context.getString(R.string.charging).uppercase()
    private val labelLow = context.getString(R.string.battery_low).uppercase()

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
            val batteryStatus = appCtx.registerReceiver(null, filter)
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
        val dotR = (size * 0.025f).coerceIn(1.8f * density, 3.2f * density)
        val ringR = (size * 0.44f) - dotR * 1.6f
        if (ringR <= 0f) return

        // Whisper-subtle inner instrument hairline ring
        innerRingPaint.color = offPaint.color
        innerRingPaint.alpha = 120
        canvas.drawCircle(cx, cy, ringR - dotR * 2.5f, innerRingPaint)

        val frac = (level / 100f).coerceIn(0f, 1f)
        val low = level <= lowThreshold && !charging
        val litCount = (frac * dotCount).roundToInt().coerceIn(0, dotCount)
        val activeColor = if (low) accentPaint.color else onPaint.color
        sweepArcPaint.style = Paint.Style.FILL
        trackArcPaint.style = Paint.Style.FILL
        trackArcPaint.color = offPaint.color
        sweepArcPaint.color = activeColor

        for (i in 0 until dotCount) {
            val dx = cx + ringR * COS_36[i]
            val dy = cy + ringR * SIN_36[i]
            val isLit = i < litCount
            val isTip = litCount > 0 && i == litCount - 1
            if (isTip && charging) {
                haloPaint.alpha = (60 + 90 * pulse).toInt().coerceIn(0, 255)
                canvas.drawCircle(dx, dy, dotR * (1.8f + 0.35f * pulse), haloPaint)
                canvas.drawCircle(dx, dy, dotR * 1.25f, accentPaint)
            } else if (isTip) {
                haloPaint.alpha = 52
                canvas.drawCircle(dx, dy, dotR * 1.7f, haloPaint)
                canvas.drawCircle(dx, dy, dotR * 1.18f, accentPaint)
            } else {
                canvas.drawCircle(
                    dx, dy,
                    if (isLit) dotR * 1.04f else dotR * 0.72f,
                    if (isLit) sweepArcPaint else trackArcPaint
                )
            }
        }

        // Bold watchOS-style tabular value paired with a lighter scaled "%" unit suffix
        val tallCard = availH > availW * 1.25f
        val showStatus = (charging || low || tallCard) && size >= 84f * density
        val mainSize = (size * 0.255f).coerceIn(15f * density, 32f * density)
        val unitSize = mainSize * 0.56f
        percentPaint.color = if (low) accentPaint.color else onPaint.color
        percentPaint.textSize = mainSize
        percentPaint.textAlign = Paint.Align.LEFT
        unitPaint.color = if (low) accentPaint.color else labelPaint.color
        unitPaint.textSize = unitSize
        unitPaint.alpha = if (low) 220 else 190
        val numW = percentPaint.measureText(levelText)
        val pctW = unitPaint.measureText("%")
        val gap = mainSize * 0.05f
        val startX = cx - (numW + gap + pctW) * 0.5f
        val pctY = cy - (percentPaint.ascent() + percentPaint.descent()) * 0.5f - (if (showStatus) 5.5f * density else 0f)
        canvas.drawText(levelText, startX, pctY, percentPaint)
        canvas.drawText("%", startX + numW + gap, pctY, unitPaint)

        if (showStatus) {
            val status = when {
                charging -> labelCharging
                low -> labelLow
                else -> context.getString(R.string.nt_battery_ready)
            }
            labelPaint.color = if (low) accentPaint.color else onPaint.color
            labelPaint.alpha = if (low) 255 else 155
            labelPaint.textSize = (size * 0.088f).coerceIn(9.5f * density, 11.5f * density)
            canvas.drawText(status, cx, pctY + 14.5f * density, labelPaint)
            labelPaint.alpha = 255
        }
    }

    private companion object {
        val COS_36 = FloatArray(36) { i -> cos(Math.toRadians(-90.0 + i * 360.0 / 36.0)).toFloat() }
        val SIN_36 = FloatArray(36) { i -> sin(Math.toRadians(-90.0 + i * 360.0 / 36.0)).toFloat() }
    }

    private fun isVisibleAndActive(): Boolean =
        isAttachedToWindow &&
            windowVisibility == VISIBLE &&
            visibility == VISIBLE &&
            isShown &&
            com.nothinglauncher.perf.HomeSurfaceVisibility.isHostVisible(this)

    private fun syncReceiver() {
        val wantReceiver = isVisibleAndActive()
        if (wantReceiver && !receiverRegistered) {
            try {
                val sticky = appCtx.registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                receiverRegistered = true
                if (sticky != null) {
                    batteryReceiver.onReceive(appCtx, sticky)
                } else {
                    queryInitialBattery()
                }
            } catch (_: Throwable) {}
        } else if (!wantReceiver && receiverRegistered) {
            try {
                appCtx.unregisterReceiver(batteryReceiver)
                receiverRegistered = false
            } catch (_: Throwable) {}
        }
    }

    private fun syncForegroundState() {
        syncReceiver()
        updatePulse()
    }

    private fun updatePulse() {
        val shouldPulse = charging &&
            isVisibleAndActive() &&
            com.nothinglauncher.perf.VisualTier.motionAllowed(context)
        if (shouldPulse && !pulseRunning) {
            pulseRunning = true
            removeCallbacks(pulseRunnable)
            post(pulseRunnable)
        } else if (!shouldPulse) {
            pulseRunning = false
            removeCallbacks(pulseRunnable)
            if (pulse != 1f) {
                pulse = 1f
                invalidate()
            }
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        com.nothinglauncher.perf.HomeSurfaceVisibility.addListener(visibilityListener)
        syncForegroundState()
    }

    override fun onDetachedFromWindow() {
        com.nothinglauncher.perf.HomeSurfaceVisibility.removeListener(visibilityListener)
        pulseRunning = false
        removeCallbacks(pulseRunnable)
        if (receiverRegistered) {
            try {
                appCtx.unregisterReceiver(batteryReceiver)
                receiverRegistered = false
            } catch (_: Throwable) {}
        }
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        syncForegroundState()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        syncForegroundState()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        syncForegroundState()
    }
}
