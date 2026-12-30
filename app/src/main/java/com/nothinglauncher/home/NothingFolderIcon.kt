package com.nothinglauncher.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.android.launcher3.folder.FolderIcon
import com.android.launcher3.folder.PreviewBackground
import com.android.launcher3.views.ActivityContext
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.icons.NothingIconLogic
import kotlin.math.roundToInt

/**
 * Custom [FolderIcon] wired via `res/layout/folder_icon.xml`:
 * renders a frosted translucent Squircle or Circle folder well with a 0.85dp architectural
 * hairline rim around the 2x2 preview icons instead of Launcher3's stock grey circle.
 */
class NothingFolderIcon @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : FolderIcon(context, attrs) {

    override fun onFinishInflate() {
        super.onFinishInflate()
        setFolderBackground(GlassPreviewBackground(context))
    }

    private class GlassPreviewBackground(private val ctx: Context) : PreviewBackground(ctx) {
        private var boxSize = 0
        private var boxLeft = 0
        private var boxTop = 0
        private var glass: LiquidGlassDrawable? = null
        private var lastNight: Boolean? = null
        private var lastShape: NothingPrefs.IconShape? = null
        private var lastBoxSize = 0
        private var restClipWidth = 0f
        private val clipBounds = RectF()
        private val tmpBounds = Rect()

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

        @Suppress("DEPRECATION")
        private fun currentScale(): Float {
            if (!mIsAccepting && !mIsHovered && mScaleAnimator == null) {
                if (restClipWidth <= 0f) {
                    clipPath.computeBounds(clipBounds, true)
                    restClipWidth = clipBounds.width()
                }
                return 1f
            }
            clipPath.computeBounds(clipBounds, true)
            val cw = clipBounds.width()
            val base = if (restClipWidth > 0f) restClipWidth else boxSize * 1.125f
            return if (base > 0f && cw > 0f) (cw / base).coerceIn(0.8f, 1.35f) else 1f
        }

        override fun drawBackground(canvas: Canvas) {
            if (boxSize <= 0) {
                super.drawBackground(canvas)
                return
            }
            val night = LiquidGlassDrawable.isNight(ctx)
            val shape = NothingIconLogic.currentShape(ctx)
            if (glass == null || lastNight != night || lastShape != shape || lastBoxSize != boxSize) {
                lastNight = night
                lastShape = shape
                lastBoxSize = boxSize
                val isSquircle = shape != NothingPrefs.IconShape.CIRCLE
                val radius = if (isSquircle) boxSize * 0.24f else boxSize * 0.5f
                glass = LiquidGlassDrawable.forIconDisc(
                    ctx,
                    darkMode = night,
                    radiusPx = radius,
                    squircle = isSquircle
                )
            }
            val scale = currentScale()
            val scaledSize = if (scale == 1f) boxSize else (boxSize * scale).roundToInt()
            val expand = (scaledSize - boxSize) / 2
            val left = boxLeft - expand
            val top = boxTop - expand
            tmpBounds.set(left, top, left + scaledSize, top + scaledSize)
            glass?.bounds = tmpBounds
            glass?.draw(canvas)

            val layout = FolderArchitect.Layout.fromName(NothingPrefs.get(ctx).folderLayoutName)
            if (layout != FolderArchitect.Layout.GRID) {
                val dotPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (night) 0x30FFFFFF else 0x22141517
                }
                val rDot = (scaledSize * 0.032f).coerceAtLeast(1.5f)
                FolderArchitect.computeSlots(layout, 4).forEach { slot ->
                    canvas.drawCircle(
                        left + slot.cx * scaledSize,
                        top + slot.cy * scaledSize,
                        rDot,
                        dotPaint
                    )
                }
            }
        }

        override fun drawBackgroundStroke(canvas: Canvas) {
            // Hairline rim is already cleanly rendered by LiquidGlassDrawable inside drawBackground.
        }
    }
}
