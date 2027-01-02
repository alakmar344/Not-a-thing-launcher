package com.nothinglauncher.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.folder.PreviewBackground
import com.android.launcher3.model.data.ItemInfoWithIcon
import com.android.launcher3.views.ActivityContext
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.icons.NothingIconLogic
import kotlin.math.roundToInt

/**
 * Custom [FolderIcon] wired via `res/layout/folder_icon.xml`:
 * - Renders a frosted translucent Squircle or Circle folder well with a hairline rim.
 * - Positions real folder preview icons using all 6 One UI 9.5 [FolderArchitect] layouts
 *   (`GRID`, `MAX_XL`, `ARC`, `RADIAL`, `HERO`, `STACK`) without touching vendored Launcher3.
 * - Zero per-frame Paint allocation; caches `(night, shape, boxSize, frostPct, lookPreset)`.
 */
class NothingFolderIcon @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FolderIcon(context, attrs) {

    private var glassBg: GlassPreviewBackground? = null
    private val tmpIconRect = Rect()
    private var touchDownY = 0f
    private var swipeOpenedFolder = false

    override fun onFinishInflate() {
        super.onFinishInflate()
        val bg = GlassPreviewBackground(context)
        glassBg = bg
        setFolderBackground(bg)
    }

    override fun onTouchEvent(event: android.view.MotionEvent): Boolean {
        val folderId = mInfo?.id?.toLong() ?: -1L
        val isCover = folderId >= 0L && FolderCoverStore.isCover(context, folderId)
        if (isCover) {
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> {
                    touchDownY = event.y
                    swipeOpenedFolder = false
                }
                android.view.MotionEvent.ACTION_MOVE -> {
                    val slop = (28f * resources.displayMetrics.density)
                    if (!swipeOpenedFolder && touchDownY - event.y > slop) {
                        swipeOpenedFolder = true
                        folder?.animateOpen()
                        return true
                    }
                }
                android.view.MotionEvent.ACTION_UP -> {
                    if (swipeOpenedFolder) {
                        swipeOpenedFolder = false
                        return true
                    }
                    val isTap = (event.eventTime - event.downTime) < android.view.ViewConfiguration.getLongPressTimeout()
                    val lead = if (isTap) getPreviewItemsOnPage(0).firstOrNull() as? ItemInfoWithIcon else null
                    val intent = lead?.intent
                    if (intent != null) {
                        try {
                            val launch = android.content.Intent(intent)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            context.startActivity(launch)
                            com.nothinglauncher.Tactile.tick(this)
                            return true
                        } catch (_: Throwable) {
                            // Fall through to opening the folder normally if the lead app cannot launch.
                        }
                    }
                }
                android.view.MotionEvent.ACTION_CANCEL -> swipeOpenedFolder = false
            }
        }
        return super.onTouchEvent(event)
    }

    override fun dispatchDraw(canvas: Canvas) {
        val layout = FolderArchitect.Layout.fromName(NothingPrefs.get(context).folderLayoutName)
        if (layout == FolderArchitect.Layout.GRID) {
            super.dispatchDraw(canvas)
            return
        }
        val bg = glassBg ?: run {
            super.dispatchDraw(canvas)
            return
        }
        // Draw child views (folder title label) without letting stock PreviewItemManager overlap 2x2 icons.
        val prevVisible = iconVisible
        for (i in 0 until childCount) {
            drawChild(canvas, getChildAt(i), drawingTime)
        }
        if (!prevVisible) return
        bg.drawBackground(canvas)
        val previewItems = getPreviewItemsOnPage(0)
        if (previewItems.isNotEmpty()) {
            val slots = FolderArchitect.computeSlots(layout, previewItems.size)
            val bounds = bg.currentDrawBounds()
            val wellSize = bounds.width().coerceAtLeast(1)
            val save = canvas.save()
            tmpClipPath.rewind()
            val isCircle = NothingPrefs.get(context).iconShape == NothingPrefs.IconShape.CIRCLE
            tmpClipRectF.set(bounds)
            if (isCircle) {
                tmpClipPath.addOval(tmpClipRectF, android.graphics.Path.Direction.CW)
            } else {
                com.nothinglauncher.OpticalShapes.buildSquirclePath(tmpClipPath, tmpClipRectF.left, tmpClipRectF.top, tmpClipRectF.right, tmpClipRectF.bottom)
            }
            canvas.clipPath(tmpClipPath)
            val indices = if (layout == FolderArchitect.Layout.STACK) slots.indices.reversed() else slots.indices
            for (idx in indices) {
                val item = previewItems.getOrNull(idx) as? ItemInfoWithIcon ?: continue
                val slot = slots[idx]
                val iconDrawable = NothingIconLogic.drawableForInfo(context, item.bitmap)
                val iconSize = (wellSize * slot.scale).roundToInt().coerceAtLeast(1)
                val cx = bounds.left + slot.cx * wellSize
                val cy = bounds.top + slot.cy * wellSize
                val half = iconSize / 2
                tmpIconRect.set((cx - half).roundToInt(), (cy - half).roundToInt(), (cx + half).roundToInt(), (cy + half).roundToInt())
                iconDrawable.bounds = tmpIconRect
                iconDrawable.alpha = (slot.alpha * 255f).roundToInt().coerceIn(0, 255)
                iconDrawable.draw(canvas)
                iconDrawable.alpha = 255
            }
            canvas.restoreToCount(save)
        }
        drawDot(canvas)
    }

    private val tmpClipPath = android.graphics.Path()
    private val tmpClipRectF = RectF()

    private class GlassPreviewBackground(private val ctx: Context) : PreviewBackground(ctx) {
        private var boxSize = 0
        private var boxLeft = 0
        private var boxTop = 0
        private var glass: LucentSurfaceDrawable? = null
        private var lastNight: Boolean? = null
        private var lastShape: NothingPrefs.IconShape? = null
        private var lastFrostPct = -1
        private var lastLook: BootPrefs.LookPreset? = null
        private var lastBoxSize = 0
        private val tmpBounds = Rect()

        fun currentDrawBounds(): Rect {
            val scale = getScale().coerceIn(0.8f, 1.35f)
            val scaledSize = if (scale == 1f) boxSize else (boxSize * scale).roundToInt()
            val expand = (scaledSize - boxSize) / 2
            val left = boxLeft - expand
            val top = boxTop - expand
            tmpBounds.set(left, top, left + scaledSize, top + scaledSize)
            return tmpBounds
        }

        override fun setup(
            context: Context,
            activity: ActivityContext,
            invalidateDelegate: View?,
            availableSpaceX: Int,
            topPadding: Int
        ) {
            super.setup(context, activity, invalidateDelegate, availableSpaceX, topPadding)
            val dp = activity.deviceProfile
            boxSize = dp.folderIconSizePx
            boxLeft = (availableSpaceX - boxSize) / 2
            boxTop = topPadding + dp.folderIconOffsetYPx
        }

        override fun drawBackground(canvas: Canvas) {
            if (boxSize <= 0) {
                super.drawBackground(canvas)
                return
            }
            val night = LucentSurfaces.isNight(ctx)
            val shape = NothingIconLogic.currentShape(ctx)
            val snap = BootPrefs.snapshot
            if (glass == null ||
                lastNight != night ||
                lastShape != shape ||
                lastBoxSize != boxSize ||
                lastFrostPct != snap.frostLevelPct ||
                lastLook != snap.lookPreset
            ) {
                lastNight = night
                lastShape = shape
                lastBoxSize = boxSize
                lastFrostPct = snap.frostLevelPct
                lastLook = snap.lookPreset
                val isSquircle = shape != NothingPrefs.IconShape.CIRCLE
                val radius = if (isSquircle) boxSize * 0.24f else boxSize * 0.5f
                glass = LucentSurfaces.forIconDisc(
                    ctx,
                    darkMode = night,
                    radiusPx = radius,
                    squircle = isSquircle
                )
            }
            glass?.bounds = currentDrawBounds()
            glass?.draw(canvas)
        }

        override fun drawBackgroundStroke(canvas: Canvas) {
            // Hairline rim is already cleanly rendered by LucentSurfaceDrawable inside drawBackground.
        }
    }
}
