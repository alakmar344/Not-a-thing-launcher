package com.nothinglauncher.share

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import kotlin.math.min

/**
 * ISO/IEC 18004 QR encoder backed by Apache-2.0 `com.google.zxing:core` (replacing 400+ LOC of
 * hand-rolled GF(256) Reed-Solomon math). Renders iconic Nothing-style dot-matrix modules with a
 * standard 4-module quiet zone onto Android [Canvas].
 */
object QrMatrixEncoder {

    private const val MAX_UTF8_BYTES = 213

    data class Matrix(val size: Int, val version: Int, val modules: BooleanArray) {
        fun get(x: Int, y: Int): Boolean = modules[y * size + x]
    }

    fun encode(text: String): Matrix {
        val bytes = text.toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_UTF8_BYTES) {
            "Payload too long (${bytes.size} bytes, max $MAX_UTF8_BYTES)"
        }
        val hints = mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")
        val qr = Encoder.encode(text, ErrorCorrectionLevel.M, hints)
        val bm = qr.matrix
            ?: throw IllegalStateException("ZXing returned an empty QR matrix")
        val size = bm.width
        val modules = BooleanArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                modules[y * size + x] = bm.get(x, y).toInt() != 0
            }
        }
        return Matrix(size = size, version = qr.version.versionNumber, modules = modules)
    }

    /**
     * Renders [matrix] with a standard ISO/IEC 18004 4-module quiet zone in crisp circular
     * dot-matrix style with accent-colored center finder eyes so it stays iconic AND scannable.
     */
    fun drawDotMatrixQr(
        canvas: Canvas,
        matrix: Matrix,
        bounds: RectF,
        darkColor: Int,
        accentColor: Int,
        cardBgColor: Int? = null
    ) {
        if (cardBgColor != null) {
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardBgColor }
            val r = min(bounds.width(), bounds.height()) * 0.08f
            canvas.drawRoundRect(bounds, r, r, bgPaint)
        }
        val quiet = 4
        val total = matrix.size + quiet * 2
        val side = min(bounds.width(), bounds.height())
        val cell = side / total
        val originX = bounds.centerX() - (total * cell) * 0.5f + quiet * cell
        val originY = bounds.centerY() - (total * cell) * 0.5f + quiet * cell

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkColor }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
        val bgCutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardBgColor ?: android.graphics.Color.WHITE }
        val radius = cell * 0.46f
        val n = matrix.size

        fun inFinder(x: Int, y: Int): Boolean =
            (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)

        // Draw crack-free solid finder eyes so every camera/ZXing 1:1:3:1:1 detector locks cleanly.
        val finderOrigins = arrayOf(0 to 0, (n - 7) to 0, 0 to (n - 7))
        val modRect = RectF()
        for ((fx, fy) in finderOrigins) {
            modRect.set(originX + fx * cell, originY + fy * cell, originX + (fx + 7) * cell, originY + (fy + 7) * cell)
            canvas.drawRoundRect(modRect, cell * 1.1f, cell * 1.1f, dotPaint)
            modRect.set(originX + (fx + 1) * cell, originY + (fy + 1) * cell, originX + (fx + 6) * cell, originY + (fy + 6) * cell)
            canvas.drawRoundRect(modRect, cell * 0.7f, cell * 0.7f, bgCutPaint)
            modRect.set(originX + (fx + 2) * cell, originY + (fy + 2) * cell, originX + (fx + 5) * cell, originY + (fy + 5) * cell)
            canvas.drawRoundRect(modRect, cell * 0.55f, cell * 0.55f, accentPaint)
        }

        for (y in 0 until n) {
            for (x in 0 until n) {
                if (!matrix.get(x, y) || inFinder(x, y)) continue
                val cx = originX + (x + 0.5f) * cell
                val cy = originY + (y + 0.5f) * cell
                canvas.drawCircle(cx, cy, radius, dotPaint)
            }
        }
    }
}
