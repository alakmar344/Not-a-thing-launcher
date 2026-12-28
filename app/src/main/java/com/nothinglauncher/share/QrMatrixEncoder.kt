package com.nothinglauncher.share

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * Pure-Kotlin ISO/IEC 18004 QR encoder (Byte mode, ECC Level M, Versions 1..10, max 213 UTF-8 bytes)
 * with zero external dependencies (< 8 KB DEX). Renders either crisp square or Nothing-style circular
 * dot-matrix modules onto Android [Canvas].
 */
object QrMatrixEncoder {

    data class Matrix(val size: Int, val version: Int, val modules: BooleanArray) {
        fun get(x: Int, y: Int): Boolean = modules[y * size + x]
    }

    // GF(256) with primitive polynomial 0x11D
    private val GF_EXP = IntArray(512)
    private val GF_LOG = IntArray(256)

    init {
        var x = 1
        for (i in 0 until 255) {
            GF_EXP[i] = x
            GF_EXP[i + 255] = x
            GF_LOG[x] = i
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11D
        }
    }

    private fun gfMul(a: Int, b: Int): Int {
        if (a == 0 || b == 0) return 0
        return GF_EXP[GF_LOG[a] + GF_LOG[b]]
    }

    private fun rsGenerator(degree: Int): IntArray {
        var gen = intArrayOf(1)
        for (i in 0 until degree) {
            val next = IntArray(gen.size + 1)
            val root = GF_EXP[i]
            for (j in gen.indices) {
                next[j] = next[j] xor gen[j]
                next[j + 1] = next[j + 1] xor gfMul(gen[j], root)
            }
            gen = next
        }
        return gen
    }

    private fun rsRemainder(data: IntArray, ecLen: Int): IntArray {
        val gen = rsGenerator(ecLen)
        val rem = IntArray(ecLen)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, ecLen - 1)
            rem[ecLen - 1] = 0
            if (factor != 0) {
                for (i in 0 until ecLen) {
                    rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
                }
            }
        }
        return rem
    }

    private data class EcSpec(
        val version: Int,
        val totalCodewords: Int,
        val ecPerBlock: Int,
        val g1Blocks: Int,
        val g1Data: Int,
        val g2Blocks: Int = 0,
        val g2Data: Int = 0,
        val remBits: Int = 0
    ) {
        val totalDataBytes: Int get() = g1Blocks * g1Data + g2Blocks * g2Data
        val maxUtf8Bytes: Int get() = if (version <= 9) totalDataBytes - 2 else totalDataBytes - 3
    }

    // ISO 18004 ECC Level M parameters for Versions 1..10
    private val ECC_M = listOf(
        EcSpec(1, 26, 10, 1, 16, remBits = 0),
        EcSpec(2, 44, 16, 1, 28, remBits = 7),
        EcSpec(3, 70, 26, 1, 44, remBits = 7),
        EcSpec(4, 100, 18, 2, 32, remBits = 7),
        EcSpec(5, 134, 24, 2, 43, remBits = 7),
        EcSpec(6, 172, 16, 4, 27, remBits = 7),
        EcSpec(7, 196, 18, 4, 31, remBits = 0),
        EcSpec(8, 242, 22, 2, 38, 2, 39, remBits = 0),
        EcSpec(9, 292, 22, 3, 36, 2, 37, remBits = 0),
        EcSpec(10, 346, 26, 4, 43, 1, 44, remBits = 0)
    )

    private val ALIGN_COORDS = arrayOf(
        intArrayOf(),
        intArrayOf(6, 18),
        intArrayOf(6, 22),
        intArrayOf(6, 26),
        intArrayOf(6, 30),
        intArrayOf(6, 34),
        intArrayOf(6, 22, 38),
        intArrayOf(6, 24, 42),
        intArrayOf(6, 26, 46),
        intArrayOf(6, 28, 50)
    )

    fun encode(text: String): Matrix {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val spec = ECC_M.firstOrNull { bytes.size <= it.maxUtf8Bytes }
            ?: throw IllegalArgumentException("Payload too long (${bytes.size} bytes, max ${ECC_M.last().maxUtf8Bytes})")

        // 1. Build bit stream: Byte mode (0100) + byte length + payload + terminator + padding
        val totalBits = spec.totalDataBytes * 8
        val bb = BitBuffer()
        bb.appendBits(0b0100, 4)
        bb.appendBits(bytes.size, if (spec.version <= 9) 8 else 16)
        for (b in bytes) bb.appendBits(b.toInt() and 0xFF, 8)
        val termLen = min(4, totalBits - bb.bitLength)
        bb.appendBits(0, termLen)
        val alignZero = (8 - (bb.bitLength % 8)) % 8
        bb.appendBits(0, alignZero)
        val dataBytes = bb.toIntArray(spec.totalDataBytes)
        var padIdx = bb.byteLength
        var padSwitch = false
        while (padIdx < spec.totalDataBytes) {
            dataBytes[padIdx++] = if (padSwitch) 0x11 else 0xEC
            padSwitch = !padSwitch
        }

        // 2. Split into RS blocks + compute parity + interleave
        val blocks = ArrayList<Pair<IntArray, IntArray>>(spec.g1Blocks + spec.g2Blocks)
        var offset = 0
        repeat(spec.g1Blocks) {
            val d = dataBytes.copyOfRange(offset, offset + spec.g1Data)
            offset += spec.g1Data
            blocks += d to rsRemainder(d, spec.ecPerBlock)
        }
        repeat(spec.g2Blocks) {
            val d = dataBytes.copyOfRange(offset, offset + spec.g2Data)
            offset += spec.g2Data
            blocks += d to rsRemainder(d, spec.ecPerBlock)
        }

        val allBits = BitBuffer()
        val maxData = maxOf(spec.g1Data, spec.g2Data)
        for (i in 0 until maxData) {
            for ((d, _) in blocks) if (i < d.size) allBits.appendBits(d[i], 8)
        }
        for (i in 0 until spec.ecPerBlock) {
            for ((_, ec) in blocks) allBits.appendBits(ec[i], 8)
        }
        repeat(spec.remBits) { allBits.appendBits(0, 1) }

        // 3. Place function patterns + pick lowest penalty mask among 0..7
        val size = spec.version * 4 + 17
        val base = BooleanArray(size * size)
        val isFunc = BooleanArray(size * size)
        drawFunctionPatterns(spec.version, size, base, isFunc)
        drawCodewords(size, allBits, base, isFunc)

        var bestPenalty = Int.MAX_VALUE
        var bestModules = base
        for (mask in 0 until 8) {
            val candidate = base.clone()
            applyMask(size, candidate, isFunc, mask)
            drawFormatBits(size, candidate, mask)
            val p = penaltyScore(size, candidate)
            if (p < bestPenalty) {
                bestPenalty = p
                bestModules = candidate
            }
        }
        // Format already drawn in bestModules for bestMask
        if (spec.version >= 7) drawVersionBits(spec.version, size, bestModules)
        return Matrix(size, spec.version, bestModules)
    }

    private fun drawFunctionPatterns(version: Int, size: Int, m: BooleanArray, isFunc: BooleanArray) {
        fun setFunc(x: Int, y: Int, dark: Boolean) {
            if (x in 0 until size && y in 0 until size) {
                m[y * size + x] = dark
                isFunc[y * size + x] = true
            }
        }

        fun drawFinder(ox: Int, oy: Int) {
            for (dy in -1..7) {
                for (dx in -1..7) {
                    val x = ox + dx
                    val y = oy + dy
                    if (x !in 0 until size || y !in 0 until size) continue
                    val dist = maxOf(kotlin.math.abs(dx - 3), kotlin.math.abs(dy - 3))
                    val dark = dist == 0 || dist == 1 || dist == 3
                    setFunc(x, y, dark)
                }
            }
        }

        drawFinder(0, 0)
        drawFinder(size - 7, 0)
        drawFinder(0, size - 7)

        for (i in 8 until size - 8) {
            setFunc(i, 6, i % 2 == 0)
            setFunc(6, i, i % 2 == 0)
        }

        val coords = ALIGN_COORDS[version - 1]
        for (cy in coords) {
            for (cx in coords) {
                if ((cx <= 8 && cy <= 8) || (cx >= size - 9 && cy <= 8) || (cx <= 8 && cy >= size - 9)) {
                    continue
                }
                for (dy in -2..2) {
                    for (dx in -2..2) {
                        val d = maxOf(kotlin.math.abs(dx), kotlin.math.abs(dy))
                        setFunc(cx + dx, cy + dy, d == 0 || d == 2)
                    }
                }
            }
        }

        // Format info & dark module placeholders
        for (i in 0..8) {
            if (i != 6) {
                setFunc(8, i, false)
                setFunc(i, 8, false)
            }
        }
        for (i in size - 8 until size) setFunc(i, 8, false)
        for (i in size - 7 until size) setFunc(8, i, false)
        setFunc(8, size - 8, true)

        if (version >= 7) {
            for (i in 0 until 6) {
                for (j in 0 until 3) {
                    setFunc(size - 11 + j, i, false)
                    setFunc(i, size - 11 + j, false)
                }
            }
        }
    }

    private fun drawCodewords(size: Int, bits: BitBuffer, m: BooleanArray, isFunc: BooleanArray) {
        var bitIdx = 0
        var right = size - 1
        var upward = true
        while (right >= 1) {
            if (right == 6) right--
            for (step in 0 until size) {
                val y = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val x = right - dx
                    val idx = y * size + x
                    if (!isFunc[idx]) {
                        m[idx] = bits.getBit(bitIdx++)
                    }
                }
            }
            right -= 2
            upward = !upward
        }
    }

    private fun applyMask(size: Int, m: BooleanArray, isFunc: BooleanArray, mask: Int) {
        for (y in 0 until size) {
            for (x in 0 until size) {
                val idx = y * size + x
                if (isFunc[idx]) continue
                val invert = when (mask) {
                    0 -> (x + y) % 2 == 0
                    1 -> y % 2 == 0
                    2 -> x % 3 == 0
                    3 -> (x + y) % 3 == 0
                    4 -> (y / 2 + x / 3) % 2 == 0
                    5 -> ((x * y) % 2) + ((x * y) % 3) == 0
                    6 -> (((x * y) % 2) + ((x * y) % 3)) % 2 == 0
                    else -> (((x + y) % 2) + ((x * y) % 3)) % 2 == 0
                }
                if (invert) m[idx] = !m[idx]
            }
        }
    }

    private fun drawFormatBits(size: Int, m: BooleanArray, mask: Int) {
        // ECC M format indicator = 00
        val data = mask
        var rem = data
        repeat(10) {
            rem = (rem shl 1) xor (((rem ushr 9) and 1) * 0x537)
        }
        val bits = ((data shl 10) or rem) xor 0x5412
        for (i in 0..5) m[i * size + 8] = ((bits ushr i) and 1) != 0
        m[7 * size + 8] = ((bits ushr 6) and 1) != 0
        m[8 * size + 8] = ((bits ushr 7) and 1) != 0
        m[8 * size + 7] = ((bits ushr 8) and 1) != 0
        for (i in 9..14) m[8 * size + (14 - i)] = ((bits ushr i) and 1) != 0

        for (i in 0..7) m[8 * size + (size - 1 - i)] = ((bits ushr i) and 1) != 0
        for (i in 8..14) m[(size - 15 + i) * size + 8] = ((bits ushr i) and 1) != 0
    }

    private fun drawVersionBits(version: Int, size: Int, m: BooleanArray) {
        var rem = version
        repeat(12) {
            rem = (rem shl 1) xor (((rem ushr 11) and 1) * 0x1F25)
        }
        val bits = (version shl 12) or rem
        for (i in 0 until 18) {
            val bit = ((bits ushr i) and 1) != 0
            val a = size - 11 + (i % 3)
            val b = i / 3
            m[b * size + a] = bit
            m[a * size + b] = bit
        }
    }

    private fun penaltyScore(size: Int, m: BooleanArray): Int {
        var penalty = 0
        // N1 horizontal + vertical runs >= 5
        for (y in 0 until size) {
            var runColor = false
            var runLen = 0
            for (x in 0 until size) {
                val c = m[y * size + x]
                if (x == 0 || c != runColor) {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                } else {
                    runLen++
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        for (x in 0 until size) {
            var runColor = false
            var runLen = 0
            for (y in 0 until size) {
                val c = m[y * size + x]
                if (y == 0 || c != runColor) {
                    if (runLen >= 5) penalty += 3 + (runLen - 5)
                    runColor = c
                    runLen = 1
                } else {
                    runLen++
                }
            }
            if (runLen >= 5) penalty += 3 + (runLen - 5)
        }
        // N2 2x2 blocks
        for (y in 0 until size - 1) {
            for (x in 0 until size - 1) {
                val c = m[y * size + x]
                if (c == m[y * size + x + 1] && c == m[(y + 1) * size + x] && c == m[(y + 1) * size + x + 1]) {
                    penalty += 3
                }
            }
        }
        // N4 dark ratio away from 50%
        var darkCount = 0
        for (b in m) if (b) darkCount++
        val pct = (darkCount * 100) / (size * size)
        penalty += (kotlin.math.abs(pct - 50) / 5) * 10
        return penalty
    }

    private class BitBuffer {
        private val out = ByteArrayOutputStream()
        var bitLength = 0
            private set
        private var currentByte = 0

        val byteLength: Int get() = (bitLength + 7) / 8

        fun appendBits(value: Int, numBits: Int) {
            for (i in numBits - 1 downTo 0) {
                val bit = (value ushr i) and 1
                currentByte = (currentByte shl 1) or bit
                bitLength++
                if (bitLength % 8 == 0) {
                    out.write(currentByte)
                    currentByte = 0
                    cachedBytes = null
                }
            }
        }

        private var cachedBytes: ByteArray? = null

        fun getBit(index: Int): Boolean {
            if (index >= bitLength) return false
            val byteArr = cachedBytes ?: out.toByteArray().also { cachedBytes = it }
            val byteIdx = index / 8
            val b = if (byteIdx < byteArr.size) byteArr[byteIdx].toInt() and 0xFF else currentByte shl (8 - (bitLength % 8))
            return ((b ushr (7 - (index % 8))) and 1) != 0
        }

        fun toIntArray(size: Int): IntArray {
            val raw = out.toByteArray()
            return IntArray(size) { idx -> if (idx < raw.size) raw[idx].toInt() and 0xFF else 0 }
        }
    }

    /**
     * Renders [matrix] with standard 4-module quiet zone in crisp circular dot-matrix style
     * with Signal Red center accents in finder eyes so it stays iconic AND scannable.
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
        val radius = cell * 0.43f

        fun inFinder(x: Int, y: Int): Boolean {
            val n = matrix.size
            return (x < 7 && y < 7) || (x >= n - 7 && y < 7) || (x < 7 && y >= n - 7)
        }

        fun inFinderCenter(x: Int, y: Int): Boolean {
            val n = matrix.size
            return (x in 2..4 && y in 2..4) ||
                (x in (n - 5)..(n - 3) && y in 2..4) ||
                (x in 2..4 && y in (n - 5)..(n - 3))
        }

        val finderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = darkColor }
        val modRect = RectF()
        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (!matrix.get(x, y)) continue
                val cx = originX + (x + 0.5f) * cell
                val cy = originY + (y + 0.5f) * cell
                if (inFinder(x, y)) {
                    modRect.set(
                        originX + x * cell,
                        originY + y * cell,
                        originX + (x + 1) * cell,
                        originY + (y + 1) * cell
                    )
                    val corner = cell * 0.22f
                    canvas.drawRoundRect(
                        modRect,
                        corner,
                        corner,
                        if (inFinderCenter(x, y)) accentPaint else finderPaint
                    )
                } else {
                    canvas.drawCircle(cx, cy, radius, dotPaint)
                }
            }
        }
    }
}
