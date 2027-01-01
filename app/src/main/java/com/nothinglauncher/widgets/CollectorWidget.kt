package com.nothinglauncher.widgets

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.R
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.data.NothingDatabase
import com.nothinglauncher.feature.space.CollectorStore
import com.nothinglauncher.space.CollectorSheet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 19th home element (index 18 — append-only): Nothing OS 5 **Collector** sticker shelf widget.
 * Displays offline cropped/matted stickers stored canonically inside `filesDir/collector/` via Room.
 */
class CollectorWidget(context: Context) : NothingWidget(context) {
    override val labelRes = R.string.nt_element_collector
    override val descriptionRes = R.string.nt_element_collector_sub
    override val spanX = 4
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
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(10), dp(14), dp(10))
        }
        val labelCol = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val eyebrow = TextView(ctx).apply {
            setText(R.string.nt_widget_collector_eyebrow)
            textSize = 10f
            letterSpacing = 0.08f
            FontHelper.applySelected(this)
        }
        val statusTv = TextView(ctx).apply {
            setText(R.string.nt_widget_collector_empty)
            textSize = 12f
            FontHelper.applySelected(this)
        }
        labelCol.addView(eyebrow)
        labelCol.addView(statusTv)
        root.addView(labelCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val shelf = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        root.addView(shelf)

        fun renderShelf(bitmaps: List<Bitmap>, sc: AccentTheme.SurfaceColors) {
            shelf.removeAllViews()
            if (bitmaps.isEmpty()) {
                statusTv.setText(R.string.nt_widget_collector_empty)
                val placeholder = View(ctx).apply {
                    background = GradientDrawable().apply {
                        cornerRadius = 10f * d
                        setColor(sc.offDot)
                    }
                    layoutParams = LinearLayout.LayoutParams(dp(34), dp(34))
                }
                shelf.addView(placeholder)
            } else {
                statusTv.text = ctx.getString(R.string.nt_widget_collector_count_fmt, bitmaps.size)
                bitmaps.forEachIndexed { idx, bmp: Bitmap ->
                    val iv = ImageView(ctx).apply {
                        setImageBitmap(bmp)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        contentDescription = ctx.getString(R.string.nt_element_collector)
                        layoutParams = LinearLayout.LayoutParams(dp(38), dp(38)).apply {
                            if (idx > 0) marginStart = dp(6)
                        }
                    }
                    shelf.addView(iv)
                }
            }
        }

        fun bind() {
            AccentTheme.applyWidgetSurface(root, ctx, "collector", defaultLight = false)
            val sc = AccentTheme.surfaceColors(ctx, "collector", defaultLight = false)
            eyebrow.setTextColor(sc.textSecondary)
            statusTv.setTextColor(sc.textPrimary)

            val now = android.os.SystemClock.elapsedRealtime()
            val warm = cachedBitmaps
            if (warm != null && (now - cachedAtMs) in 0L..CACHE_TTL_MS && warm.none { it.isRecycled }) {
                renderShelf(warm, sc)
                return
            }

            val gen = cacheGeneration.get()
            bindJob?.cancel()
            bindJob = scope?.launch {
                val bitmaps = withContext(Dispatchers.IO) {
                    val items = CollectorStore.listItems(ctx).take(4)
                    items.mapNotNull { CollectorStore.loadBitmap(ctx, it, maxDimPx = 256) }
                }
                if (!root.isAttachedToWindow) return@launch
                if (gen == cacheGeneration.get()) {
                    cachedBitmaps = bitmaps
                    cachedAtMs = android.os.SystemClock.elapsedRealtime()
                }
                renderShelf(bitmaps, sc)
            }
        }

        root.setOnClickListener {
            CollectorSheet.show(ctx) {
                invalidateCache()
                if (root.isAttachedToWindow) bind()
            }
        }

        val themeListener: () -> Unit = { if (root.isAttachedToWindow) bind() }
        return LifecycleFrameLayout(ctx) { visible -> if (visible) bind() }.apply {
            addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) {
                    scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                    AccentTheme.addThemeListener(themeListener)
                    bind()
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

    companion object {
        private const val CACHE_TTL_MS = 60_000L
        private val cacheGeneration = java.util.concurrent.atomic.AtomicInteger(0)
        @Volatile private var cachedBitmaps: List<Bitmap>? = null
        @Volatile private var cachedAtMs: Long = 0L

        fun invalidateCache() {
            cacheGeneration.incrementAndGet()
            cachedBitmaps = null
            cachedAtMs = 0L
        }
    }
}
