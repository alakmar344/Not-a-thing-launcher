package com.nothinglauncher

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import androidx.core.content.ContextCompat
import com.nothinglauncher.perf.VisualTier
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * Procedural Nothing Glyph LED Matrix Visualizer for Desk HUD's GLYPH stage.
 * Renders concentric hardware C-arcs, audio-reactive equalizer rings, Focus Timer arc,
 * and interactive touch ripples over a crisp dot lattice. Strictly visibility-gated.
 */
class GlyphMatrixCanvasView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dot_off)
    }
    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dot_on)
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_brand)
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_brand)
    }

    var accentColor: Int
        get() = accentPaint.color
        set(value) {
            accentPaint.color = value
            glowPaint.color = value
            invalidate()
        }

    var isAudioActive: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var timerProgress01: Float = 0f
        set(value) {
            val v = value.coerceIn(0f, 1f)
            if (field != v) {
                field = v
                invalidate()
            }
        }

    enum class Pattern(val labelRes: Int) {
        REACTOR(R.string.nt_desk_pattern_reactor),
        BREATHE(R.string.nt_desk_pattern_breathe),
        SPECTRUM(R.string.nt_desk_pattern_spectrum),
        RADAR(R.string.nt_desk_pattern_radar);

        companion object {
            fun fromOrdinal(ordinal: Int): Pattern =
                entries.getOrElse(ordinal) { REACTOR }
        }
    }

    var pattern: Pattern = Pattern.REACTOR
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    fun cyclePattern(): Pattern {
        val next = Pattern.entries[(pattern.ordinal + 1) % Pattern.entries.size]
        pattern = next
        return next
    }

    /** Returns 4-4-6 physiological breathing prompt resource id. */
    fun currentBreathePromptRes(nowMs: Long = System.currentTimeMillis()): Int {
        val pos = ((nowMs % BREATHE_CYCLE_MS) + BREATHE_CYCLE_MS) % BREATHE_CYCLE_MS
        return when {
            pos < 4000L -> R.string.nt_breathe_inhale
            pos < 8000L -> R.string.nt_breathe_hold
            else -> R.string.nt_breathe_exhale
        }
    }

    private fun breatheExpansion(nowMs: Long = System.currentTimeMillis()): Float {
        val pos = ((nowMs % BREATHE_CYCLE_MS) + BREATHE_CYCLE_MS) % BREATHE_CYCLE_MS
        val linear = when {
            pos < 4000L -> pos / 4000f
            pos < 8000L -> 1f
            else -> 1f - ((pos - 8000L) / 6000f)
        }
        val t = linear.coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    var timerRunning: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    private val effects = VisualTier.effects(context)
    private val tier = VisualTier.current(context)
    private val frameMs = if (tier == VisualTier.Tier.LITE) 140L else 48L

    private var phase = 0f
    private var rippleActive = false
    private var rippleNx = 0.5f
    private var rippleNy = 0.5f
    private var rippleRadius = 0f
    private var running = false

    private val animator = object : Runnable {
        override fun run() {
            if (!running || !VisualTier.motionAllowed(context)) {
                running = false
                return
            }
            val step = if (isAudioActive) 0.16f else if (timerRunning) 0.08f else 0.045f
            phase = (phase + step) % (Math.PI.toFloat() * 200f)
            if (rippleActive) {
                rippleRadius += 0.055f
                if (rippleRadius > 1.3f) {
                    rippleActive = false
                    rippleRadius = 0f
                }
            }
            invalidate()
            val nextDelay = when {
                tier == VisualTier.Tier.LITE -> 140L
                isAudioActive || timerRunning || rippleActive -> 48L
                else -> 72L
            }
            postDelayed(this, nextDelay)
        }
    }

    fun triggerRipple(nx: Float = 0.5f, ny: Float = 0.5f) {
        rippleNx = nx.coerceIn(0f, 1f)
        rippleNy = ny.coerceIn(0f, 1f)
        rippleRadius = 0.04f
        rippleActive = true
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && width > 0 && height > 0) {
            Tactile.tick(this)
            triggerRipple(event.x / width.toFloat(), event.y / height.toFloat())
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_UP) {
            performClick()
            return true
        }
        return super.onTouchEvent(event)
    }

    private fun updateRunning() {
        val allowed = VisualTier.motionAllowed(context)
        val shouldRun = allowed && isAttachedToWindow && windowVisibility == VISIBLE && visibility == VISIBLE && isShown
        if (shouldRun == running) return
        running = shouldRun
        removeCallbacks(animator)
        if (running) post(animator)
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); updateRunning() }
    override fun onDetachedFromWindow() { running = false; removeCallbacks(animator); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(visibility: Int) { super.onWindowVisibilityChanged(visibility); updateRunning() }
    override fun onVisibilityChanged(changedView: View, visibility: Int) { super.onVisibilityChanged(changedView, visibility); updateRunning() }
    override fun onVisibilityAggregated(isVisible: Boolean) { super.onVisibilityAggregated(isVisible); updateRunning() }

    private var geomW = -1
    private var geomH = -1
    private var gCols = 0
    private var gRows = 0
    private var gLatR = 0f
    private var gCx = 0f
    private var gCy = 0f
    private var gSize = 0f
    private var gMaxDiag = 1f
    private var latticeX = FloatArray(0)
    private var latticeY = FloatArray(0)
    private var latticeDistCenterNorm = FloatArray(0)
    private var latticeAngle = FloatArray(0)
    private val specCols = FloatArray(SPEC_BARS)
    private val outerX = FloatArray(OUTER_DOTS)
    private val outerY = FloatArray(OUTER_DOTS)
    private var gOuterDotR = 0f
    private val innerX = FloatArray(INNER_DOTS)
    private val innerY = FloatArray(INNER_DOTS)
    private var gInnerDotR = 0f
    private val coreX = FloatArray(CORE_DOTS)
    private val coreY = FloatArray(CORE_DOTS)
    private var gCoreDotR = 0f
    private val tickX = FloatArray(4)
    private val tickY = FloatArray(4)
    private var gBarX = 0f
    private var gBarY = 0f

    private fun ensureGeometry() {
        if (geomW == width && geomH == height) return
        geomW = width
        geomH = height
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) {
            gCols = 0
            gRows = 0
            return
        }
        val cols = (w / (18f * density)).toInt().coerceIn(12, 34)
        val rows = (h / (18f * density)).toInt().coerceIn(10, 24)
        val stepX = w / cols
        val stepY = h / rows
        gCols = cols
        gRows = rows
        gLatR = min(stepX, stepY) * 0.14f
        val cx = w / 2f
        val cy = h / 2f
        gCx = cx
        gCy = cy
        val size = min(w, h)
        gSize = size
        gMaxDiag = (hypot(w, h) * 0.5f).coerceAtLeast(1f)
        val centerNormScale = (size * 0.55f).coerceAtLeast(1f)

        val lx = FloatArray(cols) { c -> (c + 0.5f) * stepX }
        val ly = FloatArray(rows) { r -> (r + 0.5f) * stepY }
        latticeX = lx
        latticeY = ly
        val dists = FloatArray(rows * cols)
        val angles = FloatArray(rows * cols)
        for (r in 0 until rows) {
            val dy = ly[r] - cy
            val rowOff = r * cols
            for (c in 0 until cols) {
                val dx = lx[c] - cx
                val idx = rowOff + c
                dists[idx] = hypot(dx, dy) / centerNormScale
                val ang = atan2(dy.toDouble(), dx.toDouble()).toFloat()
                angles[idx] = if (ang < 0f) ang + TWO_PI else ang
            }
        }
        latticeDistCenterNorm = dists
        latticeAngle = angles

        val outerR = size * 0.40f
        gOuterDotR = (size * 0.0145f).coerceAtLeast(1.8f * density)
        for (i in 0 until OUTER_DOTS) {
            outerX[i] = cx + outerR * COS_48[i]
            outerY[i] = cy + outerR * SIN_48[i]
        }
        val innerR = size * 0.23f
        gInnerDotR = gOuterDotR * 0.85f
        for (i in 0 until INNER_DOTS) {
            innerX[i] = cx + innerR * COS_24[i]
            innerY[i] = cy + innerR * SIN_24[i]
        }
        val coreR = size * 0.11f
        gCoreDotR = gOuterDotR * 0.65f
        for (i in 0 until CORE_DOTS) {
            coreX[i] = cx + coreR * COS_12[i]
            coreY[i] = cy + coreR * SIN_12[i]
        }
        val tickR = outerR + gOuterDotR * 3.1f
        for (cardinal in 0 until 4) {
            tickX[cardinal] = cx + tickR * COS_4[cardinal]
            tickY[cardinal] = cy + tickR * SIN_4[cardinal]
        }
        gBarX = cx + size * 0.32f
        gBarY = cy + size * 0.34f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        ensureGeometry()
        val cols = gCols
        val rows = gRows
        if (cols <= 0 || rows <= 0) return

        val w = width.toFloat()
        val h = height.toFloat()
        val latR = gLatR
        val latBoostR = latR * 1.35f
        val maxDiag = gMaxDiag
        val lx = latticeX
        val ly = latticeY
        val dists = latticeDistCenterNorm
        val angles = latticeAngle
        val rx = rippleNx * w
        val ry = rippleNy * h
        val bandScale = rippleActive
        val pat = pattern
        val breath = if (pat == Pattern.BREATHE) breatheExpansion() else 0f
        val sweep = if (pat == Pattern.RADAR) {
            val raw = (phase * 0.7f) % TWO_PI
            if (raw < 0f) raw + TWO_PI else raw
        } else 0f

        if (pat == Pattern.SPECTRUM) {
            val bLow = if (isAudioActive) FocusSoundEngine.bandLow else (0.28f + 0.14f * sin(phase)).toFloat()
            val bMid = if (isAudioActive) FocusSoundEngine.bandMid else (0.24f + 0.14f * cos(phase * 1.1f)).toFloat()
            val bHigh = if (isAudioActive) FocusSoundEngine.bandHigh else (0.18f + 0.12f * sin(phase * 1.3f)).toFloat()
            for (b in 0 until SPEC_BARS) {
                val base = when {
                    b < 5 -> bLow
                    b < 11 -> bMid
                    else -> bHigh
                }
                val ripple = 0.72f + 0.28f * sin(phase * 1.9f + b * 0.85f)
                specCols[b] = (base * ripple).coerceIn(0.08f, 0.96f)
            }
        }

        for (r in 0 until rows) {
            val py = ly[r]
            val rowOff = r * cols
            val dyRipple = py - ry
            val rowHeightNorm = if (rows > 1) 1f - r.toFloat() / (rows - 1).toFloat() else 0f
            for (c in 0 until cols) {
                val px = lx[c]
                var dotRadius = latR
                var paint = offPaint

                if (bandScale) {
                    val distNorm = hypot(px - rx, dyRipple) / maxDiag
                    val band = abs(distNorm - rippleRadius)
                    if (band < 0.11f) {
                        val boost = 1f - band / 0.11f
                        dotRadius = latR * (1f + 1.4f * boost)
                        paint = accentPaint
                    }
                } else {
                    val idx = rowOff + c
                    val distCenter = dists[idx]
                    when (pat) {
                        Pattern.BREATHE -> {
                            val haloEdge = 0.22f + 0.68f * breath
                            if (distCenter <= haloEdge) {
                                val edgeDelta = haloEdge - distCenter
                                if (edgeDelta < 0.14f) {
                                    paint = accentPaint
                                    dotRadius = latBoostR * 1.12f
                                } else {
                                    dotRadius = latR * (1f + 0.35f * breath)
                                    paint = onPaint
                                }
                            }
                        }
                        Pattern.SPECTRUM -> {
                            val barIdx = ((c * SPEC_BARS) / cols).coerceIn(0, SPEC_BARS - 1)
                            val level = specCols[barIdx]
                            if (rowHeightNorm <= level) {
                                if (rowHeightNorm > level - 0.14f) {
                                    paint = accentPaint
                                    dotRadius = latBoostR * 1.15f
                                } else {
                                    paint = onPaint
                                    dotRadius = latBoostR * 0.95f
                                }
                            }
                        }
                        Pattern.RADAR -> {
                            val diff = (sweep - angles[idx] + TWO_PI) % TWO_PI
                            if (distCenter < 1.05f && diff < 0.85f) {
                                if (diff < 0.18f) {
                                    paint = accentPaint
                                    dotRadius = latBoostR * 1.2f
                                } else {
                                    paint = onPaint
                                    dotRadius = latR * (1f + 0.32f * (1f - diff / 0.85f))
                                }
                            }
                        }
                        Pattern.REACTOR -> {
                            if (distCenter < 1.15f) {
                                val wave = 0.5f + 0.5f * sin(distCenter * 7f - phase)
                                if (wave > 0.78f) dotRadius = latBoostR
                            }
                        }
                    }
                }
                canvas.drawCircle(px, py, dotRadius, paint)
            }
        }

        // Concentric Glyph C-Arc (Outer hardware ring: 48 LEDs)
        val outerDotR = gOuterDotR
        val outerAccentR = outerDotR * 1.25f
        val outerGlowR = outerDotR * 1.65f
        val phaseOuter = phase * 1.4f
        val activeProgressIdx = ((timerProgress01 * OUTER_DOTS).toInt() - 1).coerceAtLeast(0)
        for (i in 0 until OUTER_DOTS) {
            if (OUTER_GAP_MASK[i]) continue
            val x = outerX[i]
            val y = outerY[i]

            val bandWave = 0.5f + 0.5f * sin(phaseOuter + i * 0.55f)
            val lit = when {
                pat == Pattern.BREATHE -> (i.toFloat() / OUTER_DOTS) <= (0.25f + 0.75f * breath)
                pat == Pattern.RADAR -> i % 4 == 0 || ((sweep / TWO_PI) * OUTER_DOTS).toInt() == i
                isAudioActive -> bandWave > 0.35f
                timerRunning -> (i.toFloat() / OUTER_DOTS) <= timerProgress01
                else -> bandWave > 0.60f
            }
            val isAccent = (pat == Pattern.BREATHE && breath > 0.92f && i % 6 == 0) ||
                (isAudioActive && bandWave > 0.84f) ||
                (!isAudioActive && timerRunning && i == activeProgressIdx) ||
                (!isAudioActive && !timerRunning && i % 12 == 0)

            val p = when {
                isAccent -> accentPaint
                lit -> onPaint
                else -> offPaint
            }
            if (effects.dotGlow && (lit || isAccent)) {
                glowPaint.color = if (isAccent) accentPaint.color else onPaint.color
                glowPaint.alpha = if (isAccent) 0x26 else 0x0E
                canvas.drawCircle(x, y, outerGlowR, glowPaint)
            }
            canvas.drawCircle(x, y, if (isAccent) outerAccentR else outerDotR, p)
        }

        // Inner Equalizer / Telemetry Ring (24 LEDs)
        val innerDotR = gInnerDotR
        val innerDimR = innerDotR * 0.72f
        val phaseInner = phase * 1.8f
        for (i in 0 until INNER_DOTS) {
            val wave = 0.5f + 0.5f * cos(phaseInner - i * 0.65f)
            val lit = when (pat) {
                Pattern.BREATHE -> breath > 0.35f || i % 2 == 0
                Pattern.SPECTRUM -> specCols[(i * SPEC_BARS / INNER_DOTS).coerceIn(0, SPEC_BARS - 1)] > 0.35f
                else -> if (isAudioActive) wave > 0.42f else wave > 0.68f
            }
            val isAccent = (pat == Pattern.SPECTRUM && specCols[(i * SPEC_BARS / INNER_DOTS).coerceIn(0, SPEC_BARS - 1)] > 0.72f) ||
                (isAudioActive && wave > 0.85f)
            val p = if (isAccent) accentPaint else if (lit) onPaint else offPaint
            canvas.drawCircle(innerX[i], innerY[i], if (lit) innerDotR else innerDimR, p)
        }

        // Core Reactor Ring (12 LEDs)
        val coreDotR = gCoreDotR
        val activeCoreIdx = ((phase * 2.2f).toInt() % CORE_DOTS + CORE_DOTS) % CORE_DOTS
        for (i in 0 until CORE_DOTS) {
            val lead = i == activeCoreIdx || (isAudioActive && i == (activeCoreIdx + 6) % CORE_DOTS)
            val coreP = when {
                lead -> accentPaint
                i % 3 == 0 -> onPaint
                else -> offPaint
            }
            canvas.drawCircle(coreX[i], coreY[i], if (lead) coreDotR * 1.25f else coreDotR, coreP)
        }

        // Cardinal calibration ticks around outer hardware bezel
        val tickDotR = outerDotR * 0.72f
        for (cardinal in 0 until 4) {
            canvas.drawCircle(tickX[cardinal], tickY[cardinal], tickDotR, if (cardinal == 0) accentPaint else onPaint)
        }

        // Bottom-right signature hardware dot + twin exclamation bar
        canvas.drawCircle(gBarX, gBarY, outerDotR * 1.3f, accentPaint)
        canvas.drawCircle(gBarX + outerDotR * 3.1f, gBarY, outerDotR * 0.85f, onPaint)
    }

    private companion object {
        const val OUTER_DOTS = 48
        const val INNER_DOTS = 24
        const val CORE_DOTS = 12
        const val SPEC_BARS = 16
        const val BREATHE_CYCLE_MS = 14000L
        const val TWO_PI = (PI * 2.0).toFloat()
        val OUTER_GAP_MASK = BooleanArray(OUTER_DOTS) { i ->
            val angleDeg = -90.0 + i * (360.0 / OUTER_DOTS)
            val normDeg = (angleDeg + 360.0) % 360.0
            normDeg in 32.0..52.0 || normDeg in 212.0..232.0
        }
        val COS_48 = FloatArray(OUTER_DOTS) { i -> cos(Math.toRadians(-90.0 + i * (360.0 / OUTER_DOTS))).toFloat() }
        val SIN_48 = FloatArray(OUTER_DOTS) { i -> sin(Math.toRadians(-90.0 + i * (360.0 / OUTER_DOTS))).toFloat() }
        val COS_24 = FloatArray(INNER_DOTS) { i -> cos(Math.toRadians(-90.0 + i * (360.0 / INNER_DOTS))).toFloat() }
        val SIN_24 = FloatArray(INNER_DOTS) { i -> sin(Math.toRadians(-90.0 + i * (360.0 / INNER_DOTS))).toFloat() }
        val COS_12 = FloatArray(CORE_DOTS) { i -> cos(Math.toRadians(-90.0 + i * (360.0 / CORE_DOTS))).toFloat() }
        val SIN_12 = FloatArray(CORE_DOTS) { i -> sin(Math.toRadians(-90.0 + i * (360.0 / CORE_DOTS))).toFloat() }
        val COS_4 = FloatArray(4) { c -> cos(Math.toRadians(c * 90.0)).toFloat() }
        val SIN_4 = FloatArray(4) { c -> sin(Math.toRadians(c * 90.0)).toFloat() }
    }
}
