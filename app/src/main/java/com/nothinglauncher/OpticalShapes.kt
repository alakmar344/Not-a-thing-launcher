package com.nothinglauncher

import android.graphics.Path
import android.graphics.RectF
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Analytic G2-continuous squircle path builder matching modern hardware icon geometry
 * (straight edge -> zero-to-1/r curvature cubic shoulder -> circular arc -> cubic shoulder -> edge).
 *
 * Replaces coarse superellipse `lineTo` polylines with exact symmetric cubic Bezier + arc segments
 * so icons, folder wells, badges, and bubbles stay razor-sharp at every density with zero runtime
 * allocations or trigonometry inside icon loops.
 */
object OpticalShapes {

    // Tuned optical profile: smooth continuous shoulders with calm straight edges and clean
    // breathing room inside rounded dock capsules and stationery cards.
    const val DEFAULT_CORNER_RATIO = 0.24f
    private const val DEFAULT_SMOOTHING = 0.62f

    // Precomputed constants for the default (r = 0.24, s = 0.62) unit square profile.
    private val THETA = Math.toRadians((45.0 * DEFAULT_SMOOTHING))
    private val SIN_THETA = sin(THETA).toFloat()
    private val COS_THETA = cos(THETA).toFloat()
    private val ARC_SWEEP_DEG = (90.0 * (1.0 - DEFAULT_SMOOTHING)).toFloat()
    private val ARC_START_FROM_TOP_DEG = -90f + (45f * DEFAULT_SMOOTHING)

    private val tmpArcTL = object : ThreadLocal<RectF>() {
        override fun initialValue(): RectF = RectF()
    }

    /**
     * Populates [out] with a closed clockwise G2-continuous squircle inside `[left, top, right, bottom]`.
     * Safe for non-square rectangles; clamps transition length automatically to half the shortest side.
     */
    fun buildSquirclePath(
        out: Path,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        cornerRatio: Float = DEFAULT_CORNER_RATIO,
        arcScratch: RectF? = null
    ) {
        out.reset()
        val w = right - left
        val h = bottom - top
        if (w <= 0f || h <= 0f) return
        val minSide = min(w, h)
        if (minSide < 2f) {
            out.addRect(left, top, right, bottom, Path.Direction.CW)
            return
        }
        @Suppress("NAME_SHADOWING")
        val arcScratch = arcScratch ?: tmpArcTL.get()!!
        val halfMin = minSide * 0.5f

        val r = (minSide * cornerRatio).coerceIn(1f, halfMin)
        // Exact Figma/iOS G2 join parameters between straight edge, cubic shoulder, and central arc:
        // arc_offset = r * (1 - cos(theta)), tangent intercept distance d = arc_offset / sin(theta),
        // and x1 placed so kappa(1) matches 1/r identically while kappa(0) == 0 along the straight edge.
        val arcDxFromCenter = r * SIN_THETA
        val arcInset = r * (1f - COS_THETA)
        val d = arcInset / SIN_THETA
        val x2Offset = (r - arcDxFromCenter) + d * COS_THETA
        val x1Offset = x2Offset + (1.5f * d * d) / (r * SIN_THETA)
        val pRaw = r * (1f + DEFAULT_SMOOTHING)
        val p = pRaw.coerceIn(x1Offset, halfMin)
        val c1 = x1Offset.coerceAtMost(p)
        val c2 = x2Offset.coerceAtMost(c1)
        val arcStartOffset = (r - arcDxFromCenter).coerceIn(0f, c2)
        val arcDeg = ARC_START_FROM_TOP_DEG

        // Start along top edge approaching top-right corner
        out.moveTo(left + p, top)
        out.lineTo(right - p, top)

        // Top-right corner: cubic ease-in -> central circular arc -> cubic ease-out
        out.cubicTo(
            right - c1, top,
            right - c2, top,
            right - arcStartOffset, top + arcInset
        )
        arcScratch.set(right - 2f * r, top, right, top + 2f * r)
        out.arcTo(arcScratch, arcDeg, ARC_SWEEP_DEG, false)
        out.cubicTo(
            right, top + c2,
            right, top + c1,
            right, top + p
        )

        // Right edge -> Bottom-right corner
        out.lineTo(right, bottom - p)
        out.cubicTo(
            right, bottom - c1,
            right, bottom - c2,
            right - arcInset, bottom - arcStartOffset
        )
        arcScratch.set(right - 2f * r, bottom - 2f * r, right, bottom)
        out.arcTo(arcScratch, 90f + arcDeg, ARC_SWEEP_DEG, false)
        out.cubicTo(
            right - c2, bottom,
            right - c1, bottom,
            right - p, bottom
        )

        // Bottom edge -> Bottom-left corner
        out.lineTo(left + p, bottom)
        out.cubicTo(
            left + c1, bottom,
            left + c2, bottom,
            left + arcStartOffset, bottom - arcInset
        )
        arcScratch.set(left, bottom - 2f * r, left + 2f * r, bottom)
        out.arcTo(arcScratch, 180f + arcDeg, ARC_SWEEP_DEG, false)
        out.cubicTo(
            left, bottom - c2,
            left, bottom - c1,
            left, bottom - p
        )

        // Left edge -> Top-left corner
        out.lineTo(left, top + p)
        out.cubicTo(
            left, top + c1,
            left, top + c2,
            left + arcInset, top + arcStartOffset
        )
        arcScratch.set(left, top, left + 2f * r, top + 2f * r)
        out.arcTo(arcScratch, 270f + arcDeg, ARC_SWEEP_DEG, false)
        out.cubicTo(
            left + c2, top,
            left + c1, top,
            left + p, top
        )

        out.close()
    }
}
