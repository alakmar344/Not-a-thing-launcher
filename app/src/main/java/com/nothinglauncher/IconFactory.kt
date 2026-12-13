package com.nothinglauncher

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.collection.LruCache
import com.nothinglauncher.perf.VisualTier

/**
 * Turns any app icon into a consistent circular launcher icon in the Nothing OS design language.
 *
 * Styles:
 * - **MONO:** Android 13+ monochrome layer or sparse adaptive foreground as crisp glyph in disc;
 *   colorful non-sparse icons extract high-contrast monochrome silhouettes rather than muddy grey.
 * - **DOTS:** Hardware LED dot-matrix glyph — samples the app's monochrome/silhouette mask onto
 *   a 13x13 circular dot grid inside the disc!
 * - **COLOR:** Original artwork uniformly clipped to a circle.
 */
object IconFactory {

    private const val DISC_COLOR_DARK = 0xFF1C1C1F.toInt()
    private const val GLYPH_COLOR_DARK = 0xFFF2F2F0.toInt()
    private const val RIM_COLOR_DARK = 0xFF2C2C31.toInt()

    private const val DISC_COLOR_LIGHT = 0xFFECECE8.toInt()
    private const val GLYPH_COLOR_LIGHT = 0xFF0E0E10.toInt()
    private const val RIM_COLOR_LIGHT = 0xFFD8D8D4.toInt()

    private const val DOT_GRID = 13
    private const val DOT_SUB = 3
    private const val DOT_HI = DOT_GRID * DOT_SUB // 39x39 supersampled probe
    private const val SPARSE_PROBE = 48
    private const val STENCIL_RES = 96
    private const val MAX_SCRATCH_BMP_PX = 384

    private fun defaultCacheMaxBytes(): Int =
        (Runtime.getRuntime().maxMemory() / 16).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()

    private val iconCache = object : LruCache<String, Bitmap>(defaultCacheMaxBytes()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    // Immutable shared ColorFilters eliminate per-icon native filter allocations.
    private val MONO_TINT_DARK = PorterDuffColorFilter(GLYPH_COLOR_DARK, PorterDuff.Mode.SRC_IN)
    private val MONO_TINT_LIGHT = PorterDuffColorFilter(GLYPH_COLOR_LIGHT, PorterDuff.Mode.SRC_IN)
    private val GREY_ADAPTIVE_DARK = buildGreyFilter(1.05f, 12f)
    private val GREY_ADAPTIVE_LIGHT = buildGreyFilter(1.05f, -14f)
    private val GREY_LEGACY_DARK = buildGreyFilter(1.05f, 18f)
    private val GREY_LEGACY_LIGHT = buildGreyFilter(1.05f, -15f)

    // Precomputed 13x13 circular dot mask (skip diagonal corners without per-pixel sqrt/mul).
    private val DOT_MASK_13 = BooleanArray(DOT_GRID * DOT_GRID).apply {
        val center = (DOT_GRID - 1) / 2f
        val maxDistSq = (DOT_GRID * 0.50f) * (DOT_GRID * 0.50f)
        for (row in 0 until DOT_GRID) {
            for (col in 0 until DOT_GRID) {
                val dx = col - center
                val dy = row - center
                this[row * DOT_GRID + col] = dx * dx + dy * dy <= maxDistSq
            }
        }
    }

    /** Per-thread reusable scratch buffers so icon rendering creates zero temp Bitmaps/Paints/Arrays. */
    private class ThreadScratch {
        val paintFill = Paint(Paint.ANTI_ALIAS_FLAG)
        val paintStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val paintBitmap = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val paintLegacy = Paint(Paint.FILTER_BITMAP_FLAG)
        val paintDotOn = Paint(Paint.ANTI_ALIAS_FLAG)
        val paintDotMid = Paint(Paint.ANTI_ALIAS_FLAG)
        val paintDotOff = Paint(Paint.ANTI_ALIAS_FLAG)
        val canvas = Canvas()
        val auxCanvas = Canvas()

        val dotProbe: Bitmap = Bitmap.createBitmap(DOT_HI, DOT_HI, Bitmap.Config.ARGB_8888)
        val dotPixels = IntArray(DOT_HI * DOT_HI)
        val dotCellAlpha = IntArray(DOT_GRID * DOT_GRID)
        val dotCellLum = IntArray(DOT_GRID * DOT_GRID)
        val sparseProbe: Bitmap = Bitmap.createBitmap(SPARSE_PROBE, SPARSE_PROBE, Bitmap.Config.ARGB_8888)
        val sparsePixels = IntArray(SPARSE_PROBE * SPARSE_PROBE)
        val stencilProbe: Bitmap = Bitmap.createBitmap(STENCIL_RES, STENCIL_RES, Bitmap.Config.ARGB_8888)
        val stencilPixels = IntArray(STENCIL_RES * STENCIL_RES)
        val paintGlassBody = Paint(Paint.ANTI_ALIAS_FLAG)
        val paintGlassSheen = Paint(Paint.ANTI_ALIAS_FLAG)
        val paintGlassRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        var scratchBitmap: Bitmap? = null
        var scratchSize: Int = 0
        var lastCircleSize: Int = -1
        val circlePath = Path()

        fun acquireBitmap(size: Int): Bitmap {
            val existing = scratchBitmap
            if (existing != null && !existing.isRecycled && scratchSize == size) {
                existing.eraseColor(Color.TRANSPARENT)
                return existing
            }
            val created = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            if (size <= MAX_SCRATCH_BMP_PX) {
                scratchBitmap?.recycle()
                scratchBitmap = created
                scratchSize = size
            }
            return created
        }

        fun releaseTemp(bmp: Bitmap) {
            if (bmp !== scratchBitmap) {
                bmp.recycle()
            }
        }

        fun circlePath(size: Int): Path {
            if (lastCircleSize != size) {
                circlePath.reset()
                circlePath.addCircle(size / 2f, size / 2f, size / 2f, Path.Direction.CW)
                lastCircleSize = size
            }
            return circlePath
        }
    }

    private val scratchTL = object : ThreadLocal<ThreadScratch>() {
        override fun initialValue(): ThreadScratch = ThreadScratch()
    }

    fun configureForTier(context: Context) {
        val maxMem = Runtime.getRuntime().maxMemory()
        val divisor = if (VisualTier.current(context) == VisualTier.Tier.LITE) 20 else 12
        val target = (maxMem / divisor).coerceAtMost(Int.MAX_VALUE.toLong()).toInt().coerceAtLeast(2 * 1024 * 1024)
        iconCache.resize(target)
    }

    fun trimMemory(level: Int) {
        @Suppress("DEPRECATION")
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> iconCache.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> iconCache.trimToSize((iconCache.maxSize() / 2).coerceAtLeast(1))
        }
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            val s = scratchTL.get()
            if (s != null) {
                s.scratchBitmap?.recycle()
                s.scratchBitmap = null
                s.scratchSize = 0
            }
        }
    }

    fun clearCache() {
        iconCache.evictAll()
    }

    class Layers(val background: Drawable?, val foreground: Drawable?, val monochrome: Drawable?)

    fun getCached(
        resources: Resources,
        style: NothingPrefs.IconStyle,
        sizePx: Int,
        cacheKey: String
    ): BitmapDrawable? {
        val isLight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_NO
        val fullKey = "${cacheKey}_${style.name}_${sizePx}_$isLight"
        val cached = iconCache.get(fullKey) ?: return null
        return if (!cached.isRecycled) BitmapDrawable(resources, cached) else null
    }

    fun render(
        resources: Resources,
        source: Drawable,
        style: NothingPrefs.IconStyle,
        sizePx: Int,
        cacheKey: String? = null
    ): Drawable {
        val isLight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_NO
        val fullKey = if (cacheKey != null) "${cacheKey}_${style.name}_${sizePx}_$isLight" else null
        if (fullKey != null) {
            val cached = iconCache.get(fullKey)
            if (cached != null && !cached.isRecycled) {
                return BitmapDrawable(resources, cached)
            }
        }
        val layers = if (source is AdaptiveIconDrawable) {
            Layers(
                source.background,
                source.foreground,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) source.monochrome else null
            )
        } else null
        val drawable = renderInternal(resources, source, layers, style, sizePx, isLight)
        if (fullKey != null && drawable is BitmapDrawable && drawable.bitmap != null) {
            iconCache.put(fullKey, drawable.bitmap)
        }
        return drawable
    }

    fun renderLayers(resources: Resources, layers: Layers, style: NothingPrefs.IconStyle, sizePx: Int): Drawable {
        val isLight = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_NO
        return renderInternal(resources, layers.foreground ?: layers.background ?: ColorDrawable(0), layers, style, sizePx, isLight)
    }

    private fun renderInternal(
        resources: Resources,
        source: Drawable,
        layers: Layers?,
        style: NothingPrefs.IconStyle,
        sizePx: Int,
        isLight: Boolean
    ): Drawable {
        @Suppress("NAME_SHADOWING")
        val sizePx = sizePx.coerceAtLeast(1)
        val bitmap = try {
            when (style) {
                NothingPrefs.IconStyle.MONO -> renderMono(source, layers, sizePx, isLight)
                NothingPrefs.IconStyle.DOTS -> renderDotGlyph(source, layers, sizePx, isLight)
                NothingPrefs.IconStyle.COLOR -> renderColor(source, layers, sizePx, isLight)
                NothingPrefs.IconStyle.GLASS -> renderGlass(source, layers, sizePx, isLight)
            }
        } catch (_: Exception) {
            renderFallback(source, sizePx, isLight)
        }
        return BitmapDrawable(resources, bitmap)
    }

    private fun drawDisc(canvas: Canvas, size: Int, isLight: Boolean, s: ThreadScratch) {
        val discColor = if (isLight) DISC_COLOR_LIGHT else DISC_COLOR_DARK
        val rimColor = if (isLight) RIM_COLOR_LIGHT else RIM_COLOR_DARK
        val half = size / 2f
        val fill = s.paintFill
        fill.color = discColor
        canvas.drawCircle(half, half, half, fill)
        val strokeW = size / 56f
        val rim = s.paintStroke
        rim.color = rimColor
        rim.strokeWidth = strokeW
        canvas.drawCircle(half, half, half - strokeW / 2f, rim)
    }

    private fun drawLayer(canvas: Canvas, layer: Drawable, size: Int, filterPaint: Paint? = null, s: ThreadScratch? = null) {
        val extra = size / 4
        val d = layer.mutate()
        d.setBounds(-extra, -extra, size + extra, size + extra)
        if (filterPaint != null) {
            val scratch = s ?: scratchTL.get()!!
            val tmp = scratch.acquireBitmap(size)
            scratch.canvas.setBitmap(tmp)
            d.draw(scratch.canvas)
            canvas.drawBitmap(tmp, 0f, 0f, filterPaint)
            scratch.releaseTemp(tmp)
        } else {
            d.draw(canvas)
        }
    }

    private fun renderMono(source: Drawable, layers: Layers?, size: Int, isLight: Boolean): Bitmap {
        val s = scratchTL.get()!!
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawDisc(canvas, size, isLight, s)
        canvas.save()
        canvas.clipPath(s.circlePath(size))

        val monochrome = layers?.monochrome
        val foreground = layers?.foreground
        when {
            monochrome != null -> {
                s.paintBitmap.colorFilter = if (isLight) MONO_TINT_LIGHT else MONO_TINT_DARK
                drawLayer(canvas, monochrome, size, s.paintBitmap, s)
                s.paintBitmap.colorFilter = null
            }
            foreground != null && isSparse(foreground, size, s) -> {
                s.paintBitmap.colorFilter = if (isLight) MONO_TINT_LIGHT else MONO_TINT_DARK
                drawLayer(canvas, foreground, size, s.paintBitmap, s)
                s.paintBitmap.colorFilter = null
            }
            else -> {
                // High-contrast duotone luminance stencil extraction: turns colored app artwork
                // into a crisp white/ink symbol inside the disc rather than washed-out grey.
                extractDuotoneStencil(source, layers, isLight, s)
                s.paintBitmap.colorFilter = null
                canvas.drawBitmap(
                    s.stencilProbe,
                    null,
                    android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat()),
                    s.paintBitmap
                )
            }
        }
        canvas.restore()
        return bmp
    }

    private fun renderGlass(source: Drawable, layers: Layers?, size: Int, isLight: Boolean): Bitmap {
        val s = scratchTL.get()!!
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val half = size / 2f
        val sizeF = size.toFloat()

        // Smoked translucent Liquid Glass disc body
        val topCol = if (isLight) 0xEBFFFFFF.toInt() else 0xC224242C.toInt()
        val botCol = if (isLight) 0xCCEDEAE3.toInt() else 0xA0111116.toInt()
        s.paintGlassBody.shader = LinearGradient(0f, 0f, 0f, sizeF, topCol, botCol, Shader.TileMode.CLAMP)
        canvas.drawCircle(half, half, half, s.paintGlassBody)

        canvas.save()
        canvas.clipPath(s.circlePath(size))

        // Crisp white/ink glyph inside the glass disc
        val monochrome = layers?.monochrome
        val foreground = layers?.foreground
        val prevAlpha = s.paintBitmap.alpha
        s.paintBitmap.alpha = 238
        when {
            monochrome != null -> {
                s.paintBitmap.colorFilter = if (isLight) MONO_TINT_LIGHT else MONO_TINT_DARK
                drawLayer(canvas, monochrome, size, s.paintBitmap, s)
                s.paintBitmap.colorFilter = null
            }
            foreground != null && isSparse(foreground, size, s) -> {
                s.paintBitmap.colorFilter = if (isLight) MONO_TINT_LIGHT else MONO_TINT_DARK
                drawLayer(canvas, foreground, size, s.paintBitmap, s)
                s.paintBitmap.colorFilter = null
            }
            else -> {
                extractDuotoneStencil(source, layers, isLight, s)
                s.paintBitmap.colorFilter = null
                canvas.drawBitmap(
                    s.stencilProbe,
                    null,
                    android.graphics.RectF(0f, 0f, sizeF, sizeF),
                    s.paintBitmap
                )
            }
        }
        s.paintBitmap.alpha = prevAlpha

        // Soft upper catchlight wash inside top 35% of the glass lens
        s.paintGlassSheen.shader = LinearGradient(
            0f, 0f, 0f, sizeF * 0.42f,
            if (isLight) 0x52FFFFFF else 0x22FFFFFF,
            0x00FFFFFF,
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(half, half, half, s.paintGlassSheen)
        canvas.restore()

        // 1px directional specular rim stroke (top-left catchlight -> bottom-right shadow)
        val strokeW = (size / 34f).coerceAtLeast(1.4f)
        val rimColors = if (isLight) {
            intArrayOf(0xE8FFFFFF.toInt(), 0x70D4D2CC, 0x3AC0BEB8)
        } else {
            intArrayOf(0x66FFFFFF, 0x24FFFFFF, 0x10FFFFFF)
        }
        s.paintGlassRim.strokeWidth = strokeW
        s.paintGlassRim.shader = LinearGradient(
            0f, 0f, sizeF, sizeF,
            rimColors, floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawCircle(half, half, half - strokeW * 0.5f, s.paintGlassRim)
        return bmp
    }

    /**
     * Reuses per-thread [STENCIL_RES] buffers to convert any colored adaptive/legacy icon into
     * a crisp anti-aliased duotone glyph mask matching the outer icon's contrast polarity.
     */
    private fun extractDuotoneStencil(source: Drawable, layers: Layers?, isLight: Boolean, s: ThreadScratch) {
        val probe = s.stencilProbe
        probe.eraseColor(Color.TRANSPARENT)
        val pc = s.auxCanvas
        pc.setBitmap(probe)
        if (layers != null) {
            layers.background?.let { drawLayer(pc, it, STENCIL_RES, null, s) }
            layers.foreground?.let { drawLayer(pc, it, STENCIL_RES, null, s) }
        } else {
            val inner = (STENCIL_RES * 0.70f).toInt().coerceAtLeast(1)
            val off = (STENCIL_RES - inner) / 2
            val d = source.mutate()
            d.setBounds(off, off, off + inner, off + inner)
            d.draw(pc)
        }
        val pixels = s.stencilPixels
        probe.getPixels(pixels, 0, STENCIL_RES, 0, 0, STENCIL_RES, STENCIL_RES)
        computeDuotoneStencilPixels(pixels, isLight)
        probe.setPixels(pixels, 0, STENCIL_RES, 0, 0, STENCIL_RES, STENCIL_RES)
    }

    internal fun computeDuotoneStencilPixels(pixels: IntArray, isLight: Boolean) {
        val total = pixels.size
        var bgLumSum = 0L
        var bgCount = 0
        val ringRMinSq = (STENCIL_RES * 0.36f) * (STENCIL_RES * 0.36f)
        val ringRMaxSq = (STENCIL_RES * 0.48f) * (STENCIL_RES * 0.48f)
        val center = STENCIL_RES / 2f

        for (i in 0 until total) {
            val p = pixels[i]
            val a = p ushr 24
            if (a < 0x30) continue
            val x = i % STENCIL_RES
            val y = i / STENCIL_RES
            val dx = x - center
            val dy = y - center
            val rSq = dx * dx + dy * dy
            if (rSq in ringRMinSq..ringRMaxSq) {
                val r = (p ushr 16) and 0xFF
                val g = (p ushr 8) and 0xFF
                val b = p and 0xFF
                bgLumSum += (r * 77 + g * 150 + b * 29) shr 8
                bgCount++
            }
        }

        val glyphRgb = (if (isLight) GLYPH_COLOR_LIGHT else GLYPH_COLOR_DARK) and 0x00FFFFFF
        // If most outer ring is transparent -> shaped legacy icon: preserve pure alpha silhouette.
        if (bgCount < (STENCIL_RES * STENCIL_RES) / 14) {
            for (i in 0 until total) {
                val a = pixels[i] ushr 24
                val outA = if (a > 0x20) ((a - 0x20) * 255 / (255 - 0x20)).coerceIn(0, 255) else 0
                pixels[i] = (outA shl 24) or glyphRgb
            }
            return
        }

        val bgLum = (bgLumSum / bgCount).toInt()
        for (i in 0 until total) {
            val p = pixels[i]
            val a = p ushr 24
            if (a < 0x28) {
                pixels[i] = 0
                continue
            }
            val r = (p ushr 16) and 0xFF
            val g = (p ushr 8) and 0xFF
            val b = p and 0xFF
            val lum = (r * 77 + g * 150 + b * 29) shr 8
            val diff = kotlin.math.abs(lum - bgLum)
            // Soft threshold ramp [16..56] yields smooth anti-aliased crisp glyphs without jagged edges.
            val norm = ((diff - 16) / 40f).coerceIn(0f, 1f)
            val smooth = norm * norm * (3f - 2f * norm)
            val outA = ((smooth * 255f).toInt() * a / 255).coerceIn(0, 255)
            pixels[i] = if (outA > 4) (outA shl 24) or glyphRgb else 0
        }
    }

    /**
     * Procedural LED dot-matrix icon renderer: samples the icon's glyph or luminance silhouette
     * at 3x supersampling (39x39) and box-filters each 3x3 block onto a 3-tier intensity 13x13
     * circular LED grid inside the disc, preserving fine strokes with zero per-icon allocations.
     */
    private fun renderDotGlyph(source: Drawable, layers: Layers?, size: Int, isLight: Boolean): Bitmap {
        val s = scratchTL.get()!!
        val grid = DOT_GRID
        val hi = DOT_HI
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawDisc(canvas, size, isLight, s)

        val probe = s.dotProbe
        probe.eraseColor(Color.TRANSPARENT)
        val pc = s.canvas
        pc.setBitmap(probe)
        val monochrome = layers?.monochrome
        val foreground = layers?.foreground
        var maskMode = false
        when {
            monochrome != null -> {
                maskMode = true
                drawLayer(pc, monochrome, hi, null, s)
            }
            foreground != null && isSparse(foreground, size, s) -> {
                maskMode = true
                drawLayer(pc, foreground, hi, null, s)
            }
            layers != null -> {
                layers.background?.let { drawLayer(pc, it, hi, null, s) }
                layers.foreground?.let { drawLayer(pc, it, hi, null, s) }
            }
            else -> drawLegacy(pc, source, hi, null, s)
        }

        val pixels = s.dotPixels
        probe.getPixels(pixels, 0, hi, 0, 0, hi, hi)
        val cellTiers = s.dotCellAlpha
        computeDotTiersFromPixels(pixels, maskMode, cellTiers, s.dotCellLum)

        val pad = size * 0.165f
        val pitch = (size - 2f * pad) / grid
        val dotR = pitch * 0.39f
        val midR = dotR * 0.80f
        val dimR = dotR * 0.66f
        val offR = dotR * 0.52f
        val onColor = if (isLight) GLYPH_COLOR_LIGHT else GLYPH_COLOR_DARK
        val onPaint = s.paintDotOn
        onPaint.color = onColor
        val midPaint = s.paintDotMid
        midPaint.color = onColor
        midPaint.alpha = 175
        val offPaint = s.paintDotOff
        offPaint.color = if (isLight) RIM_COLOR_LIGHT else RIM_COLOR_DARK
        offPaint.alpha = 105

        var cy = pad + 0.5f * pitch
        for (row in 0 until grid) {
            val rowOff = row * grid
            var cx = pad + 0.5f * pitch
            for (col in 0 until grid) {
                val idx = rowOff + col
                if (DOT_MASK_13[idx]) {
                    when (cellTiers[idx]) {
                        3 -> canvas.drawCircle(cx, cy, dotR, onPaint)
                        2 -> canvas.drawCircle(cx, cy, midR, midPaint)
                        1 -> {
                            midPaint.alpha = 115
                            canvas.drawCircle(cx, cy, dimR, midPaint)
                            midPaint.alpha = 175
                        }
                        else -> canvas.drawCircle(cx, cy, offR, offPaint)
                    }
                }
                cx += pitch
            }
            cy += pitch
        }
        return bmp
    }

    /**
     * 3x3 supersampled box-filter quantization onto a 13x13 4-level LED matrix (`0..3`).
     * Transparent-margin legacy silhouettes automatically fall back to alpha coverage.
     */
    internal fun computeDotTiersFromPixels(
        pixels: IntArray,
        forceAlphaMask: Boolean,
        outTiers: IntArray,
        scratchLum: IntArray = IntArray(DOT_GRID * DOT_GRID)
    ) {
        val grid = DOT_GRID
        val hi = DOT_HI
        var lumSum = 0L
        var lumCount = 0
        var minLum = 255
        var maxLum = 0

        for (row in 0 until grid) {
            val baseY = row * DOT_SUB
            val outRow = row * grid
            for (col in 0 until grid) {
                val baseX = col * DOT_SUB
                var aSum = 0
                var lSum = 0
                var visCount = 0
                for (sy in 0 until DOT_SUB) {
                    val yOff = (baseY + sy) * hi + baseX
                    for (sx in 0 until DOT_SUB) {
                        val p = pixels[yOff + sx]
                        val a = p ushr 24
                        aSum += a
                        if (a > 0x30) {
                            val r = (p ushr 16) and 0xFF
                            val g = (p ushr 8) and 0xFF
                            val b = p and 0xFF
                            lSum += (r * 77 + g * 150 + b * 29) shr 8
                            visCount++
                        }
                    }
                }
                val avgA = aSum / (DOT_SUB * DOT_SUB)
                val outIdx = outRow + col
                outTiers[outIdx] = avgA
                val avgL = if (visCount > 0) lSum / visCount else 0
                scratchLum[outIdx] = avgL
                if (!forceAlphaMask && avgA > 0x40) {
                    lumSum += avgL
                    lumCount++
                    if (avgL < minLum) minLum = avgL
                    if (avgL > maxLum) maxLum = avgL
                }
            }
        }
        val avgLum = if (lumCount > 0) (lumSum / lumCount).toInt() else 128
        // If foreground pixels sit on transparency or share uniform luminance, alpha is the glyph.
        val useAlphaMask = forceAlphaMask || lumCount < 90 || (maxLum - minLum < 20 && lumCount < 120)
        for (i in 0 until grid * grid) {
            val a = outTiers[i]
            outTiers[i] = if (useAlphaMask) {
                when {
                    a > 0x88 -> 3
                    a > 0x3A -> 2
                    a > 0x16 -> 1
                    else -> 0
                }
            } else if (a > 0x50) {
                val l = scratchLum[i]
                val diff = kotlin.math.abs(l - avgLum)
                val polarityOk = if (avgLum > 128) l < avgLum + 12 else l > avgLum - 12
                when {
                    polarityOk && diff > 32 -> 3
                    polarityOk && diff > 18 -> 2
                    polarityOk && diff > 9 -> 1
                    else -> 0
                }
            } else {
                0
            }
        }
    }

    private fun renderColor(source: Drawable, layers: Layers?, size: Int, isLight: Boolean): Bitmap {
        val s = scratchTL.get()!!
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (layers != null) {
            canvas.save()
            canvas.clipPath(s.circlePath(size))
            layers.background?.let { drawLayer(canvas, it, size, null, s) }
            layers.foreground?.let { drawLayer(canvas, it, size, null, s) }
            canvas.restore()
        } else {
            drawDisc(canvas, size, isLight, s)
            canvas.save()
            canvas.clipPath(s.circlePath(size))
            drawLegacy(canvas, source, size, null, s)
            canvas.restore()
        }
        return bmp
    }

    private fun renderFallback(source: Drawable, size: Int, isLight: Boolean): Bitmap {
        val s = scratchTL.get()!!
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawDisc(canvas, size, isLight, s)
        try {
            drawLegacy(canvas, source, size, null, s)
        } catch (_: Exception) {
        }
        return bmp
    }

    private fun drawLegacy(canvas: Canvas, source: Drawable, size: Int, paint: Paint?, s: ThreadScratch) {
        val inner = (size * 0.70f).toInt().coerceAtLeast(1)
        val offset = (size - inner) / 2
        val tmp = s.acquireBitmap(size)
        val tc = s.auxCanvas
        tc.setBitmap(tmp)
        val d = source.mutate()
        d.setBounds(offset, offset, offset + inner, offset + inner)
        d.draw(tc)
        canvas.drawBitmap(tmp, 0f, 0f, paint ?: s.paintLegacy)
        s.releaseTemp(tmp)
    }

    private fun isSparse(layer: Drawable, size: Int, s: ThreadScratch): Boolean {
        val probe = SPARSE_PROBE
        val tmp = s.sparseProbe
        tmp.eraseColor(Color.TRANSPARENT)
        val tc = s.auxCanvas
        tc.setBitmap(tmp)
        val extra = probe / 4
        val d = layer.mutate()
        d.setBounds(-extra, -extra, probe + extra, probe + extra)
        d.draw(tc)
        val pixels = s.sparsePixels
        tmp.getPixels(pixels, 0, probe, 0, 0, probe, probe)
        var inside = 0
        var opaque = 0
        val c = probe / 2f
        val cSq = c * c
        for (y in 0 until probe) {
            val dy = y + 0.5f - c
            val dySq = dy * dy
            val rowOff = y * probe
            for (x in 0 until probe) {
                val dx = x + 0.5f - c
                if (dx * dx + dySq > cSq) continue
                inside++
                if ((pixels[rowOff + x] ushr 24) > 0x80) opaque++
            }
        }
        d.setBounds(-size / 4, -size / 4, size + size / 4, size + size / 4)
        return inside > 0 && opaque.toFloat() / inside < 0.55f
    }

    private fun buildGreyFilter(contrast: Float, lift: Float): ColorMatrixColorFilter {
        val m = ColorMatrix().apply { setSaturation(0f) }
        val c = ColorMatrix(
            floatArrayOf(
                contrast, 0f, 0f, 0f, lift,
                0f, contrast, 0f, 0f, lift,
                0f, 0f, contrast, 0f, lift,
                0f, 0f, 0f, 1f, 0f
            )
        )
        m.postConcat(c)
        return ColorMatrixColorFilter(m)
    }
}
