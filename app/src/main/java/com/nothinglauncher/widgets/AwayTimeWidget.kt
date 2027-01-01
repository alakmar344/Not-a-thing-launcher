package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.R
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.feature.space.AwayTimeTracker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/**
 * 18th home element (index 17 — append-only): Nothing OS 5 **Away Time** widget.
 * Shows today's screen-free duration, longest break, and 7-day trend dots from `UsageEvents`
 * loaded asynchronously off the main thread.
 */
class AwayTimeWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.nt_element_away_time
    override val descriptionRes = R.string.nt_element_away_time_sub
    override val spanX = 2
    override val spanY = 1
    override val minSpanX = 2
    override val minSpanY = 1
    override val hiddenFromPicker = true

    override fun createView(host: AppWidgetHostView): View {
        val ctx = host.context
        val d = ctx.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        var scope: CoroutineScope? = null
        var bindJob: Job? = null

        val root = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val eyebrow = TextView(ctx).apply {
            setText(R.string.nt_widget_away_eyebrow)
            textSize = 10f
            letterSpacing = 0.08f
            FontHelper.applySelected(this)
        }
        val valueTv = TextView(ctx).apply {
            text = "—"
            textSize = 24f
            FontHelper.applySelected(this)
        }
        val subTv = TextView(ctx).apply {
            setText(R.string.nt_widget_away_enable)
            textSize = 11.5f
            FontHelper.applySelected(this)
        }
        val dotsRow = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        root.addView(eyebrow)
        root.addView(valueTv)
        root.addView(subTv)
        root.addView(dotsRow)

        var cachedDays: List<AwayTimeTracker.DaySummary>? = null
        var cachedAtMs = 0L

        fun renderDays(days: List<AwayTimeTracker.DaySummary>, sc: AccentTheme.SurfaceColors, accent: Int) {
            dotsRow.removeAllViews()
            if (days.isEmpty()) {
                valueTv.text = "0m"
                subTv.setText(R.string.nt_widget_away_enable)
                return
            }
            val today = days.last()
            val mins = TimeUnit.MILLISECONDS.toMinutes(today.totalAwayMs)
            val longestMins = TimeUnit.MILLISECONDS.toMinutes(today.longestBreakMs)
            valueTv.text = if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m"
            subTv.text = if (today.breakCount > 0) {
                ctx.getString(R.string.nt_widget_away_longest_fmt, longestMins, today.breakCount)
            } else {
                ctx.getString(R.string.nt_widget_away_none)
            }

            val maxMs = days.maxOf { it.totalAwayMs }.coerceAtLeast(1L)
            days.forEachIndexed { idx, day ->
                val ratio = (day.totalAwayMs.toFloat() / maxMs).coerceIn(0.15f, 1f)
                val isToday = idx == days.lastIndex
                val dotColor = if (isToday) accent else (if (day.totalAwayMs > 0L) sc.onDot else sc.offDot)
                val dot = View(ctx).apply {
                    alpha = if (isToday) 1f else 0.4f + ratio * 0.5f
                    background = GradientDrawable().apply {
                        shape = GradientDrawable.OVAL
                        setColor(dotColor)
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(7), dp(7)).apply {
                        if (idx > 0) marginStart = dp(5)
                    }
                }
                dotsRow.addView(dot)
            }
        }

        fun bind(forceReload: Boolean = false) {
            AccentTheme.applyWidgetSurface(root, ctx, "away_time", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "away_time", defaultLight = false)
            val accent = AccentTheme.accentColorFor(ctx, sc)
            eyebrow.setTextColor(sc.textSecondary)
            valueTv.setTextColor(sc.textPrimary)
            subTv.setTextColor(sc.textSecondary)

            val now = android.os.SystemClock.elapsedRealtime()
            val warm = cachedDays
            if (!forceReload && warm != null && (now - cachedAtMs) in 0L..CACHE_TTL_MS) {
                renderDays(warm, sc, accent)
                return
            }

            bindJob?.cancel()
            bindJob = scope?.launch {
                val days = withContext(Dispatchers.IO) { AwayTimeTracker.loadLast7Days(ctx) }
                if (!root.isAttachedToWindow) return@launch
                cachedDays = days
                cachedAtMs = android.os.SystemClock.elapsedRealtime()
                renderDays(days, sc, accent)
            }
        }

        root.setOnClickListener {
            runCatching {
                ctx.startActivity(
                    Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }

        val themeListener: () -> Unit = { if (root.isAttachedToWindow) bind(forceReload = false) }
        return LifecycleFrameLayout(ctx) { visible -> if (visible) bind(forceReload = false) }.apply {
            addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                    AccentTheme.addThemeListener(themeListener)
                    bind(forceReload = false)
                }

                override fun onViewDetachedFromWindow(v: View) {
                    AccentTheme.removeThemeListener(themeListener)
                    bindJob?.cancel()
                    bindJob = null
                    scope?.cancel()
                    scope = null
                }
            })
        }
    }

    private companion object {
        const val CACHE_TTL_MS = 5 * 60_000L
    }
}
