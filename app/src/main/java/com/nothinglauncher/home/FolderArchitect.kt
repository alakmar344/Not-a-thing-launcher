package com.nothinglauncher.home

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * One UI 9.5 Home Up–inspired **Folder Architect** supporting 6 layouts:
 * `GRID`, `MAX_XL`, `ARC`, `RADIAL`, `HERO`, and `STACK`.
 *
 * Computes normalized slot coordinates `(cx, cy, scale)` strictly inside `[0f, 1f]` so both
 * `NothingFolderIcon` preview wells and Pixel Lab layout previews stay crisp and deterministic.
 */
object FolderArchitect {

    enum class Layout(val label: String) {
        GRID("Grid"),
        MAX_XL("Max XL"),
        ARC("Arc"),
        RADIAL("Radial"),
        HERO("Hero"),
        STACK("Stack");

        companion object {
            fun fromName(raw: String?): Layout =
                entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GRID
        }
    }

    /** Normalized preview icon center `(cx, cy)` and relative scale in `[0f, 1f]`. */
    data class Slot(val cx: Float, val cy: Float, val scale: Float, val alpha: Float = 1f)

    data class BackdropStyle(
        val blurRadiusDp: Float = 26f,
        val opacityPct: Int = 82,
        val shadowAlphaPct: Int = 22,
    )

    /** Resolves calibrated expanded-folder backdrop parameters for [layout]. */
    fun backdropStyleFor(layout: Layout): BackdropStyle = when (layout) {
        Layout.GRID -> BackdropStyle(blurRadiusDp = 24f, opacityPct = 82, shadowAlphaPct = 20)
        Layout.MAX_XL -> BackdropStyle(blurRadiusDp = 28f, opacityPct = 86, shadowAlphaPct = 24)
        Layout.ARC -> BackdropStyle(blurRadiusDp = 26f, opacityPct = 78, shadowAlphaPct = 18)
        Layout.RADIAL -> BackdropStyle(blurRadiusDp = 28f, opacityPct = 80, shadowAlphaPct = 20)
        Layout.HERO -> BackdropStyle(blurRadiusDp = 30f, opacityPct = 88, shadowAlphaPct = 26)
        Layout.STACK -> BackdropStyle(blurRadiusDp = 26f, opacityPct = 84, shadowAlphaPct = 22)
    }

    fun computeSlots(layout: Layout, count: Int): List<Slot> {
        val n = count.coerceIn(0, 6)
        if (n == 0) return emptyList()
        return when (layout) {
            Layout.GRID -> {
                val base = listOf(
                    Slot(0.32f, 0.32f, 0.34f),
                    Slot(0.68f, 0.32f, 0.34f),
                    Slot(0.32f, 0.68f, 0.34f),
                    Slot(0.68f, 0.68f, 0.34f),
                )
                base.take(n)
            }
            Layout.MAX_XL -> {
                val base = listOf(
                    Slot(0.28f, 0.28f, 0.42f),
                    Slot(0.72f, 0.28f, 0.42f),
                    Slot(0.28f, 0.72f, 0.42f),
                    Slot(0.72f, 0.72f, 0.42f),
                )
                base.take(n)
            }
            Layout.ARC -> {
                val shown = n.coerceAtMost(4)
                (0 until shown).map { i ->
                    val t = if (shown == 1) 0.5f else i.toFloat() / (shown - 1)
                    val angle = PI * (0.18 + 0.64 * (1.0 - t))
                    val cx = (0.5 + cos(angle) * 0.30).toFloat().coerceIn(0.18f, 0.82f)
                    val cy = (0.68 - sin(angle) * 0.34).toFloat().coerceIn(0.20f, 0.82f)
                    Slot(cx, cy, 0.30f)
                }
            }
            Layout.RADIAL -> {
                val shown = n.coerceAtMost(6)
                if (shown == 1) {
                    listOf(Slot(0.50f, 0.50f, 0.44f))
                } else {
                    (0 until shown).map { i ->
                        val angle = -PI / 2.0 + (2.0 * PI * i) / shown
                        val cx = (0.5 + cos(angle) * 0.28).toFloat().coerceIn(0.18f, 0.82f)
                        val cy = (0.5 + sin(angle) * 0.28).toFloat().coerceIn(0.18f, 0.82f)
                        Slot(cx, cy, 0.28f)
                    }
                }
            }
            Layout.HERO -> {
                val out = mutableListOf(Slot(0.36f, 0.50f, 0.48f))
                val minis = listOf(
                    Slot(0.76f, 0.27f, 0.24f),
                    Slot(0.76f, 0.52f, 0.24f),
                    Slot(0.76f, 0.77f, 0.24f),
                )
                out.addAll(minis.take((n - 1).coerceAtLeast(0)))
                out
            }
            Layout.STACK -> {
                val shown = n.coerceAtMost(3)
                (0 until shown).map { i ->
                    val reverse = shown - 1 - i
                    Slot(
                        cx = (0.44f + reverse * 0.08f).coerceIn(0.2f, 0.8f),
                        cy = (0.44f + reverse * 0.08f).coerceIn(0.2f, 0.8f),
                        scale = (0.44f - reverse * 0.05f).coerceAtLeast(0.24f),
                        alpha = (1f - reverse * 0.24f).coerceIn(0.4f, 1f),
                    )
                }
            }
        }
    }
}
