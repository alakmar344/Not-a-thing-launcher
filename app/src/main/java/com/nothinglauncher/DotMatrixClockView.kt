package com.nothinglauncher

import android.content.Context
import android.text.format.DateFormat
import android.util.AttributeSet
import java.util.Calendar
import java.util.TimeZone

/**
 * Live dot-matrix clock. Respects the system 12/24-hour setting and blinks the colon
 * in the accent colour once per second. It only ticks while actually visible.
 */
class DotMatrixClockView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : DotMatrixView(context, attrs, defStyleAttr) {

    var blinkColon: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            tick()
            if (running) {
                removeCallbacks(ticker)
                postDelayed(ticker, if (value) 500L else 1000L)
            }
        }

    /** Optional timezone override (e.g. World Clock mode). Null uses device default timezone. */
    var timeZone: TimeZone? = null
        set(value) {
            if (field?.id != value?.id) {
                field = value
                cal = Calendar.getInstance(value ?: TimeZone.getDefault())
                lastTextKey = -1
                tick()
            }
        }

    /** Called whenever the displayed minute changes (and once on first tick). */
    var onMinuteChanged: ((Calendar) -> Unit)? = null

    /** Freezes the clock at a given time (previews / screenshot tests). */
    var previewTime: Pair<Int, Int>? = null
        set(value) { field = value; tick(); updateRunning() }

    /** Whether this clock takes part in [playPowerOn] (set from the visual tier). */
    var powerOnEnabled: Boolean = false

    private var cal: Calendar = Calendar.getInstance()
    private var lastMinuteStamp = -1L
    private var lastTextKey = -1
    private var lastColonIndex = -2
    private var running = false

    private val visibilityListener = { updateRunning() }

    private val ticker = object : Runnable {
        override fun run() {
            tick()
            if (running) {
                val now = System.currentTimeMillis()
                val delay = if (blinkColon && com.nothinglauncher.perf.VisualTier.motionAllowed(context)) {
                    1000L - now % 1000L
                } else {
                    60_000L - now % 60_000L
                }
                postDelayed(this, delay)
            }
        }
    }

    init {
        tick()
    }

    fun tick() {
        val c = cal
        if (timeZone == null) {
            c.timeZone = TimeZone.getDefault()
        }
        val preview = previewTime
        if (preview != null) {
            c.timeInMillis = System.currentTimeMillis()
            c.set(Calendar.HOUR_OF_DAY, preview.first)
            c.set(Calendar.MINUTE, preview.second)
            c.set(Calendar.SECOND, 0)
        } else {
            c.timeInMillis = System.currentTimeMillis()
        }
        val is24 = is24Hour()
        val hour = c.get(Calendar.HOUR_OF_DAY)
        val minute = c.get(Calendar.MINUTE)
        // This runs every second; the digits only change once a minute (or on a 12/24h switch).
        val key = (hour * 60 + minute) * 2 + if (is24) 1 else 0
        if (key != lastTextKey) {
            lastTextKey = key
            val h = if (is24) hour else if (hour % 12 == 0) 12 else hour % 12
            val hh = if (is24 && h < 10) "0$h" else h.toString()
            text = if (minute < 10) "$hh:0$minute" else "$hh:$minute"
        }
        val colon = text.indexOf(':')
        if (colon != lastColonIndex) {
            lastColonIndex = colon
            accentIndices = if (colon >= 0) java.util.Collections.singleton(colon) else emptySet()
        }
        val canBlink = blinkColon && com.nothinglauncher.perf.VisualTier.motionAllowed(context)
        accentVisible = !canBlink || preview != null || c.get(Calendar.SECOND) % 2 == 0

        val stamp = c.timeInMillis / 60_000L
        if (stamp != lastMinuteStamp) {
            lastMinuteStamp = stamp
            onMinuteChanged?.invoke(c)
        }
    }

    fun is24Hour(): Boolean = try {
        DateFormat.is24HourFormat(context)
    } catch (e: Exception) {
        true
    }

    private fun updateRunning() {
        val shouldRun = previewTime == null && com.nothinglauncher.perf.HomeSurfaceVisibility.isActive(this)
        if (shouldRun == running) return
        running = shouldRun
        removeCallbacks(ticker)
        if (running) post(ticker)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached += this
        com.nothinglauncher.perf.HomeSurfaceVisibility.addListener(visibilityListener)
        updateRunning()
    }

    override fun onDetachedFromWindow() {
        attached -= this
        com.nothinglauncher.perf.HomeSurfaceVisibility.removeListener(visibilityListener)
        super.onDetachedFromWindow()
        running = false
        removeCallbacks(ticker)
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateRunning()
    }

    override fun onVisibilityChanged(changedView: android.view.View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateRunning()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        updateRunning()
    }

    companion object {
        /** Attached clocks (main thread only); weak so a dropped widget view is never kept. */
        private val attached: MutableSet<DotMatrixClockView> =
            java.util.Collections.newSetFromMap(java.util.WeakHashMap())

        /** Runs the power-on sweep on every visible clock that has it enabled. */
        fun playPowerOn() {
            for (clock in attached.toList()) {
                if (clock.powerOnEnabled && clock.isShown && clock.previewTime == null) clock.playReveal()
            }
        }
    }
}
