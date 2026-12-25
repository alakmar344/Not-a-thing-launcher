package com.nothinglauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

/**
 * Minimalist Dot-Matrix Media Waveform Visualizer.
 * Renders dynamic dot-matrix equalizer bars that pulse smoothly while playback is active.
 */
class MediaDotsView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val density = resources.displayMetrics.density

    private val onPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dot_on)
    }
    private val offPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.dot_off)
    }
    private val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.accent_brand)
    }

    var accentColor: Int
        get() = accentPaint.color
        set(value) { accentPaint.color = value; invalidate() }

    fun applySurfaceColors(sc: AccentTheme.SurfaceColors) {
        onPaint.color = sc.onDot
        offPaint.color = sc.offDot
        invalidate()
    }

    var isPlaying: Boolean = true
        set(value) { field = value; updateRunning(); invalidate() }

    init {
        // Decorative visualiser; the media tile's title/artist views carry the information.
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private val frameMs = com.nothinglauncher.perf.VisualTier.effects(context).visualizerFrameMs

    private var rng = 0x1A2B3C4D
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val activeBarPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barRect = android.graphics.RectF()
    private val barLevels = FloatArray(18) { 0.25f + 0.55f * (((it * 5 + 2) % 7) / 6f) }
    private var running = false
    private var geomW = -1
    private var geomH = -1
    private val visibilityListener = { updateRunning() }

    private fun nextRandStep(): Int {
        rng = rng * 1664525 + 1013904223
        return ((rng ushr 16) % 3) - 1
    }

    private val animator = object : Runnable {
        override fun run() {
            if (!running ||
                !isPlaying ||
                !com.nothinglauncher.perf.HomeSurfaceVisibility.isActive(this@MediaDotsView) ||
                !com.nothinglauncher.perf.VisualTier.motionAllowed(context)
            ) {
                running = false
                return
            }
            for (i in barLevels.indices) {
                val delta = nextRandStep() * 0.16f
                barLevels[i] = (barLevels[i] + delta).coerceIn(0.18f, 0.96f)
            }
            invalidate()
            // Faster and smoother on capable phones, calmer (fewer redraws) on Lite ones.
            postDelayed(this, frameMs)
        }
    }

    /** Only animate while playing, motion is permitted, and view is genuinely visible (not occluded/off-page/screen-off). */
    private fun updateRunning() {
        val shouldRun = isPlaying &&
            com.nothinglauncher.perf.HomeSurfaceVisibility.isActive(this) &&
            com.nothinglauncher.perf.VisualTier.motionAllowed(context)
        if (shouldRun == running) return
        running = shouldRun
        removeCallbacks(animator)
        if (running) post(animator)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        com.nothinglauncher.perf.HomeSurfaceVisibility.addListener(visibilityListener)
        updateRunning()
    }

    override fun onDetachedFromWindow() {
        com.nothinglauncher.perf.HomeSurfaceVisibility.removeListener(visibilityListener)
        running = false
        removeCallbacks(animator)
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateRunning()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateRunning()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        updateRunning()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val cols = barLevels.size
        val barW = (2.4f * density).coerceAtMost((w / cols) * 0.52f)
        val step = w / cols
        val playing = isPlaying

        for (c in 0 until cols) {
            val frac = if (playing) barLevels[c] else 0.18f
            val bh = (h * frac).coerceAtLeast(barW * 1.4f)
            val cx = step * c + step * 0.5f
            val top = (h - bh) * 0.5f
            barRect.set(cx - barW * 0.5f, top, cx + barW * 0.5f, top + bh)
            val isPeak = playing && frac > 0.72f
            val paint = if (isPeak) {
                activeBarPaint.apply { color = accentPaint.color; alpha = 230 }
            } else {
                barPaint.apply {
                    color = onPaint.color
                    alpha = if (playing) 185 else 72
                }
            }
            canvas.drawRoundRect(barRect, barW * 0.5f, barW * 0.5f, paint)
        }
    }
}
