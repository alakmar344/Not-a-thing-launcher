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

    override fun onFinishInflate() {
        super.onFinishInflate()
        val bg = GlassPreviewBackground(context)
        glassBg = bg
        setFolderBackground(bg)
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
            val clipPath = android.graphics.Path()
            val isCircle = NothingPrefs.get(context).iconShape == NothingPrefs.IconShape.CIRCLE
            val bf = RectF(bounds)
            if (isCircle) {
                clipPath.addOval(bf, android.graphics.Path.Direction.CW)
            } else {
                com.nothinglauncher.OpticalShapes.buildSquirclePath(clipPath, bf.left, bf.top, bf.right, bf.bottom)
            }
            canvas.clipPath(clipPath)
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
        private var restClipWidth = 0f
        private val clipBounds = RectF()
        private val tmpBounds = Rect()

        fun currentDrawBounds(): Rect {
            val scale = currentScale()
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
            restClipWidth = 0f
        }

        private fun currentScale(): Float {
            clipPath.computeBounds(clipBounds, true)
            val cw = clipBounds.width()
            if (restClipWidth <= 0f && cw > 0f) {
                restClipWidth = cw
                return 1f
            }
            val base = if (restClipWidth > 0f) restClipWidth else boxSize * 1.125f
            return if (base > 0f && cw > 0f) (cw / base).coerceIn(0.8f, 1.35f) else 1f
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
