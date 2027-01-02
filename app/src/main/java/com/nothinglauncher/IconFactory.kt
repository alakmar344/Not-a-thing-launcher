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
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.InsetDrawable
import android.os.Build
import androidx.collection.LruCache
import com.nothinglauncher.perf.VisualTier
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Turns any app icon (adaptive, legacy raster, OEM-framed, monochrome, or icon-pack) into a crisp
 * optical Squircle or Circle icon without double-shrinking, legacy solid blobs, or vanishing hues.
 *
 * Styles:
 * - **COLOR ("Pure"):** Native artwork framed edge-to-edge with a subtle optical glass rim.
 * - **MONO ("Ink"):** Multi-channel perceptual silhouette extraction (luminance + 3D chroma + Sobel edges)
 *   on a matte obsidian or alabaster ceramic housing.
 * - **GLASS ("Glass"):** Smoked translucent Crystal Glass lens with directional catchlight & rim + crisp glyph.
 * - **DOTS ("Matrix"):** 3x3 supersampled 13x13 tactile dot-matrix glyph.
 */
object IconFactory {

    private const val DISC_COLOR_DARK = 0xFF20242D.toInt()
    private const val DISC_COLOR_DARK_BOT = 0xFF171A22.toInt()
    private const val GLYPH_COLOR_DARK = 0xFFECEBE6.toInt()
    private const val DOT_OFF_DARK = 0xFF343946.toInt()

    private const val DISC_COLOR_LIGHT = 0xFFFCFBF8.toInt()
    private const val DISC_COLOR_LIGHT_BOT = 0xFFEFEDE6.toInt()
    private const val GLYPH_COLOR_LIGHT = 0xFF1F222A.toInt()
    private const val DOT_OFF_LIGHT = 0xFFD5D2C9.toInt()

    private const val DOT_GRID = 13
    private const val DOT_SUB = 3
    private const val DOT_HI = DOT_GRID * DOT_SUB // 39x39 supersampled probe
    private const val SPARSE_PROBE = 48
    private const val STENCIL_RES = 96
    private const val MAX_SCRATCH_BMP_PX = 384

    private fun defaultCacheMaxBytes(): Int =
        (Runtime.getRuntime().maxMemory() / 32).coerceAtMost(Int.MAX_VALUE.toLong()).toInt().coerceAtLeast(2 * 1024 * 1024)

    private val iconCache = object : LruCache<String, Bitmap>(defaultCacheMaxBytes()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.allocationByteCount
    }

    private val MONO_TINT_DARK = PorterDuffColorFilter(GLYPH_COLOR_DARK, PorterDuff.Mode.SRC_IN)
    private val MONO_TINT_LIGHT = PorterDuffColorFilter(GLYPH_COLOR_LIGHT, PorterDuff.Mode.SRC_IN)

    private val DOT_MASK_13 = BooleanArray(DOT_GRID * DOT_GRID).apply {
        val center = (DOT_GRID - 1) / 2f
        val maxDistSq = (DOT_GRID * 0.51f) * (DOT_GRID * 0.51f)
        for (row in 0 until DOT_GRID) {
            for (col in 0 until DOT_GRID) {
                val dx = col - center
                val dy = row - center
                this[row * DOT_GRID + col] = dx * dx + dy * dy <= maxDistSq
            }
        }
    }

    private class ThreadScratch {
        val paintFill = Paint(Paint.ANTI_ALIAS_FLAG)
        val paintStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val paintBitmap = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val paintLegacy = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val paintDotOn = Paint(Paint.ANTI_ALIAS_FLAG)
        val paintDotMid = Paint(Paint.ANTI_ALIAS_FLAG)
        val paintDotOff = Paint(Paint.ANTI_ALIAS_FLAG)

        val dotProbe: Bitmap = Bitmap.createBitmap(DOT_HI, DOT_HI, Bitmap.Config.ARGB_8888)
        val dotPixels = IntArray(DOT_HI * DOT_HI)
        val dotCellAlpha = IntArray(DOT_GRID * DOT_GRID)
        val dotCellLum = IntArray(DOT_GRID * DOT_GRID)
        val dotCellR = IntArray(DOT_GRID * DOT_GRID)
        val dotCellG = IntArray(DOT_GRID * DOT_GRID)
        val dotCellB = IntArray(DOT_GRID * DOT_GRID)
        val sparseProbe: Bitmap = Bitmap.createBitmap(SPARSE_PROBE, SPARSE_PROBE, Bitmap.Config.ARGB_8888)
        val sparsePixels = IntArray(SPARSE_PROBE * SPARSE_PROBE)
        val stencilProbe: Bitmap = Bitmap.createBitmap(STENCIL_RES, STENCIL_RES, Bitmap.Config.ARGB_8888)
        val stencilPixels = IntArray(STENCIL_RES * STENCIL_RES)
        val stencilOutAlpha = IntArray(STENCIL_RES * STENCIL_RES)
        val stencilRawContrast = FloatArray(STENCIL_RES * STENCIL_RES)
        val paintGlassBody = Paint(Paint.ANTI_ALIAS_FLAG)
        val paintGlassSheen = Paint(Paint.ANTI_ALIAS_FLAG)
        val paintGlassRim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        val rectTmp = RectF()

        var scratchBitmap: Bitmap? = null
        var scratchSize: Int = 0
        var lastShapeSize: Int = -1
        var lastShapeType: NothingPrefs.IconShape? = null
        var lastRimInset: Float = -1f
        val shapePath = Path()
        val rimPath = Path()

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

        fun shapePath(size: Int, shape: NothingPrefs.IconShape): Path {
            if (lastShapeSize != size || lastShapeType != shape) {
                buildContour(shapePath, size.toFloat(), 0f, shape)
                lastShapeSize = size
                lastShapeType = shape
                lastRimInset = -1f
            }
            return shapePath
        }

        fun rimPath(size: Int, inset: Float, shape: NothingPrefs.IconShape): Path {
            if (lastShapeSize != size || lastShapeType != shape || abs(lastRimInset - inset) > 0.05f) {
                buildContour(rimPath, size.toFloat(), inset, shape)
                lastRimInset = inset
            }
            return rimPath
        }

        private fun buildContour(out: Path, sizeF: Float, inset: Float, shape: NothingPrefs.IconShape) {
            out.reset()
            val half = sizeF * 0.5f
            if (shape == NothingPrefs.IconShape.CIRCLE) {
                out.addCircle(half, half, (half - inset).coerceAtLeast(1f), Path.Direction.CW)
                return
            }
            val end = (sizeF - inset).coerceAtLeast(inset + 2f)
            OpticalShapes.buildSquirclePath(out, inset, inset, end, end, arcScratch = rectTmp)
        }
    }

    private val scratchTL = object : ThreadLocal<ThreadScratch>() {
        override fun initialValue(): ThreadScratch = ThreadScratch()
    }

    fun configureForTier(context: Context) {
        val maxMem = Runtime.getRuntime().maxMemory()
        val lite = VisualTier.current(context) == VisualTier.Tier.LITE
        val divisor = if (lite) 64 else 32
        val minBytes = if (lite) 1 * 1024 * 1024 else 2 * 1024 * 1024
        val target = (maxMem / divisor).coerceAtMost(Int.MAX_VALUE.toLong()).toInt().coerceAtLeast(minBytes)
        iconCache.resize(target)
    }

    fun trimMemory(level: Int) {
        @Suppress("DEPRECATION")
        val evictAll = level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        when {
            evictAll -> iconCache.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN -> iconCache.trimToSize((iconCache.maxSize() / 2).coerceAtLeast(1))
        }
        if (evictAll) {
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
        scratchTL.remove()
    }

    class Layers(val background: Drawable?, val foreground: Drawable?, val monochrome: Drawable?)

    private fun isLightMode(resources: Resources): Boolean = when (com.nothinglauncher.core.data.BootPrefs.snapshot.themeMode) {
        com.nothinglauncher.core.data.BootPrefs.ThemeMode.LIGHT -> true
        com.nothinglauncher.core.data.BootPrefs.ThemeMode.DARK,
        com.nothinglauncher.core.data.BootPrefs.ThemeMode.BLACK -> false
        com.nothinglauncher.core.data.BootPrefs.ThemeMode.SYSTEM ->
            (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) !=
                android.content.res.Configuration.UI_MODE_NIGHT_YES
    }

    private fun softwareSafe(drawable: Drawable): Drawable {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && drawable is BitmapDrawable) {
            val bmp = drawable.bitmap
            if (bmp != null && bmp.config == Bitmap.Config.HARDWARE) {
                val copy = bmp.copy(Bitmap.Config.ARGB_8888, false)
                if (copy != null) {
                    return BitmapDrawable(copy).apply { bounds = drawable.copyBounds() }
                }
            }
        }
        return drawable
    }

    fun getCached(
        resources: Resources,
        style: NothingPrefs.IconStyle,
        sizePx: Int,
        cacheKey: String,
        shape: NothingPrefs.IconShape = NothingPrefs.IconShape.SQUIRCLE
    ): BitmapDrawable? {
        val isLight = isLightMode(resources)
        val fullKey = "${cacheKey}_${style.name}_${shape.name}_${sizePx}_$isLight"
        val cached = iconCache.get(fullKey) ?: return null
        return if (!cached.isRecycled) BitmapDrawable(resources, cached) else null
    }

    /**
     * Unwraps synthetic [AdaptiveIconDrawable] wrappers created by AOSP's
     * `BaseIconFactory.wrapToAdaptiveIcon()` (`ColorDrawable(WHITE)` + `InsetDrawable`) so legacy
     * raster icons render with identical scale, optical framing, and stencil extraction as native
     * adaptive icons instead of showing white margins or double-shrunk glyphs.
     */
    internal fun unwrapSyntheticAdaptive(source: Drawable): Drawable {
        if (source !is AdaptiveIconDrawable) return source
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && source.monochrome != null) {
            return source
        }
        val bg = source.background
        val fg = source.foreground
        if (bg is ColorDrawable && bg.color == Color.WHITE && fg is InsetDrawable) {
            val inner = fg.drawable
            if (inner != null) return inner
        }
        return source
    }

    fun render(
        resources: Resources,
        source: Drawable,
        style: NothingPrefs.IconStyle,
        sizePx: Int,
        cacheKey: String? = null,
        shape: NothingPrefs.IconShape = NothingPrefs.IconShape.SQUIRCLE
    ): Drawable {
        val isLight = isLightMode(resources)
        val fullKey = if (cacheKey != null) "${cacheKey}_${style.name}_${shape.name}_${sizePx}_$isLight" else null
        if (fullKey != null) {
            val cached = iconCache.get(fullKey)
            if (cached != null && !cached.isRecycled) {
                return BitmapDrawable(resources, cached)
            }
        }
        val normalized = unwrapSyntheticAdaptive(source)
        val layers = if (normalized is AdaptiveIconDrawable) {
            Layers(
                normalized.background,
                normalized.foreground,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) normalized.monochrome else null
            )
        } else null
        val drawable = renderInternal(resources, normalized, layers, style, shape, sizePx, isLight)
        if (fullKey != null && drawable is BitmapDrawable && drawable.bitmap != null) {
            iconCache.put(fullKey, drawable.bitmap)
        }
        return drawable
    }

    fun renderLayers(
        resources: Resources,
        layers: Layers,
        style: NothingPrefs.IconStyle,
        sizePx: Int,
        shape: NothingPrefs.IconShape = NothingPrefs.IconShape.SQUIRCLE
    ): Drawable {
        val isLight = isLightMode(resources)
        return renderInternal(resources, layers.foreground ?: layers.background ?: ColorDrawable(0), layers, style, shape, sizePx, isLight)
    }

    private fun renderInternal(
        resources: Resources,
        source: Drawable,
        layers: Layers?,
        style: NothingPrefs.IconStyle,
        shape: NothingPrefs.IconShape,
        sizePx: Int,
        isLight: Boolean
    ): Drawable {
        @Suppress("NAME_SHADOWING")
        val sizePx = sizePx.coerceAtLeast(1)
        val bitmap = try {
            when (style) {
                NothingPrefs.IconStyle.MONO -> renderMono(source, layers, shape, sizePx, isLight)
                NothingPrefs.IconStyle.DOTS -> renderDotGlyph(source, layers, shape, sizePx, isLight)
                NothingPrefs.IconStyle.COLOR -> renderColor(source, layers, shape, sizePx, isLight)
                NothingPrefs.IconStyle.GLASS -> renderGlass(source, layers, shape, sizePx, isLight)
            }
        } catch (_: Exception) {
            renderFallback(source, shape, sizePx, isLight)
        }
        return BitmapDrawable(resources, bitmap)
    }

    private fun drawHousing(canvas: Canvas, size: Int, shape: NothingPrefs.IconShape, isLight: Boolean, s: ThreadScratch) {
        val sizeF = size.toFloat()
        val topCol = if (isLight) DISC_COLOR_LIGHT else DISC_COLOR_DARK
        val botCol = if (isLight) DISC_COLOR_LIGHT_BOT else DISC_COLOR_DARK_BOT
        s.paintGlassBody.shader = LinearGradient(0f, 0f, 0f, sizeF, topCol, botCol, Shader.TileMode.CLAMP)
        canvas.drawPath(s.shapePath(size, shape), s.paintGlassBody)
        val save = canvas.save()
        canvas.clipPath(s.shapePath(size, shape))
        s.paintGlassSheen.shader = LinearGradient(
            0f, 0f, 0f, sizeF * 0.30f,
            if (isLight) 0x22FFFFFF else 0x0BFFFFFF,
            0x00FFFFFF,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, sizeF, sizeF * 0.30f, s.paintGlassSheen)
        canvas.restoreToCount(save)
        drawOpticalRim(canvas, size, shape, isLight, s)
    }

    private fun drawOpticalRim(canvas: Canvas, size: Int, shape: NothingPrefs.IconShape, isLight: Boolean, s: ThreadScratch) {
        val sizeF = size.toFloat()
        val strokeW = (size / 112f).coerceAtLeast(1f)
        val colors = if (isLight) {
            intArrayOf(0x28FFFFFF, 0x1A1A1E28, 0x241A1E28)
        } else {
            intArrayOf(0x24FFFFFF, 0x10FFFFFF, 0x07FFFFFF)
        }
        s.paintGlassRim.strokeWidth = strokeW
        s.paintGlassRim.shader = LinearGradient(
            0f, 0f, 0f, sizeF,
            colors, floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(s.rimPath(size, strokeW * 0.5f, shape), s.paintGlassRim)
    }

    private fun drawLayer(canvas: Canvas, layer: Drawable, size: Int, filterPaint: Paint? = null, s: ThreadScratch? = null) {
        val extra = size / 4
        val d = softwareSafe(layer).mutate()
        val prevBounds = d.copyBounds()
        try {
            d.setBounds(-extra, -extra, size + extra, size + extra)
            if (filterPaint != null) {
                val scratch = s ?: scratchTL.get()!!
                val tmp = scratch.acquireBitmap(size)
                d.draw(Canvas(tmp))
                canvas.drawBitmap(tmp, 0f, 0f, filterPaint)
                scratch.releaseTemp(tmp)
            } else {
                d.draw(canvas)
            }
        } finally {
            d.bounds = prevBounds
        }
    }

    private fun renderMono(
        source: Drawable,
        layers: Layers?,
        shape: NothingPrefs.IconShape,
        size: Int,
        isLight: Boolean
    ): Bitmap {
        val s = scratchTL.get()!!
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawHousing(canvas, size, shape, isLight, s)
        val save = canvas.save()
        canvas.clipPath(s.shapePath(size, shape))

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
                extractDuotoneStencil(source, layers, isLight, s)
                s.paintBitmap.colorFilter = null
                s.rectTmp.set(0f, 0f, size.toFloat(), size.toFloat())
                canvas.drawBitmap(s.stencilProbe, null, s.rectTmp, s.paintBitmap)
            }
        }
        canvas.restoreToCount(save)
        return bmp
    }

    private fun renderGlass(
        source: Drawable,
        layers: Layers?,
        shape: NothingPrefs.IconShape,
        size: Int,
        isLight: Boolean
    ): Bitmap {
        val s = scratchTL.get()!!
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val sizeF = size.toFloat()

        // Smoked translucent Crystal Glass lens body
        val topCol = if (isLight) 0xF4FFFFFF.toInt() else 0xDA272B38.toInt()
        val botCol = if (isLight) 0xD6E9E6DC.toInt() else 0xBC13151C.toInt()
        s.paintGlassBody.shader = LinearGradient(0f, 0f, 0f, sizeF, topCol, botCol, Shader.TileMode.CLAMP)
        canvas.drawPath(s.shapePath(size, shape), s.paintGlassBody)

        val save = canvas.save()
        canvas.clipPath(s.shapePath(size, shape))

        val monochrome = layers?.monochrome
        val foreground = layers?.foreground
        val prevAlpha = s.paintBitmap.alpha
        s.paintBitmap.alpha = 242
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
                s.rectTmp.set(0f, 0f, sizeF, sizeF)
                canvas.drawBitmap(s.stencilProbe, null, s.rectTmp, s.paintBitmap)
            }
        }
        s.paintBitmap.alpha = prevAlpha

        // Upper catchlight strictly inside clipped shapePath
        s.paintGlassSheen.shader = LinearGradient(
            0f, 0f, sizeF * 0.14f, sizeF * 0.45f,
            if (isLight) 0x42FFFFFF else 0x22FFFFFF,
            0x00FFFFFF,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, sizeF, sizeF * 0.45f, s.paintGlassSheen)
        canvas.restoreToCount(save)

        val strokeW = (size / 100f).coerceAtLeast(1f)
        val rimColors = if (isLight) {
            intArrayOf(0x36FFFFFF, 0x121A1E28, 0x1A1A1E28)
        } else {
            intArrayOf(0x28FFFFFF, 0x10FFFFFF, 0x06FFFFFF)
        }
        s.paintGlassRim.strokeWidth = strokeW
        s.paintGlassRim.shader = LinearGradient(
            0f, 0f, 0f, sizeF,
            rimColors, floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
        canvas.drawPath(s.rimPath(size, strokeW * 0.5f, shape), s.paintGlassRim)
        return bmp
    }

    private fun extractDuotoneStencil(source: Drawable, layers: Layers?, isLight: Boolean, s: ThreadScratch) {
        val probe = s.stencilProbe
        probe.eraseColor(Color.TRANSPARENT)
        val pc = Canvas(probe)
        if (layers != null) {
            layers.background?.let { drawLayer(pc, it, STENCIL_RES, null, s) }
            layers.foreground?.let { drawLayer(pc, it, STENCIL_RES, null, s) }
        } else {
            val inner = (STENCIL_RES * 0.78f).toInt().coerceAtLeast(1)
            val off = (STENCIL_RES - inner) / 2
            val d = softwareSafe(source).mutate()
            val prevBounds = d.copyBounds()
            try {
                d.setBounds(off, off, off + inner, off + inner)
                d.draw(pc)
            } finally {
                d.bounds = prevBounds
            }
        }
        val pixels = s.stencilPixels
        probe.getPixels(pixels, 0, STENCIL_RES, 0, 0, STENCIL_RES, STENCIL_RES)
        computeDuotoneStencilPixels(pixels, isLight, s.stencilOutAlpha, s.stencilRawContrast)
        probe.setPixels(pixels, 0, STENCIL_RES, 0, 0, STENCIL_RES, STENCIL_RES)
    }

    /**
     * Unified perimeter-aware perceptual glyph extractor:
     * 1) Detects tight opaque content bounding box (fixes legacy/OEM icons shrunk at 0.70–0.78x).
     * 2) Samples background RGB + luminance along the true outer border of the content.
     * 3) Scores each interior pixel using max(luminanceDiff, 3D chromaDistance) + local edge cue,
     *    preserving multi-color / equal-luminance app symbols cleanly without solid-blob collapse.
     */
    internal fun computeDuotoneStencilPixels(
        pixels: IntArray,
        isLight: Boolean,
        outAlpha: IntArray = IntArray(pixels.size),
        rawContrast: FloatArray = FloatArray(pixels.size)
    ) {
        val res = STENCIL_RES
        val total = pixels.size
        var minX = res
        var maxX = -1
        var minY = res
        var maxY = -1
        for (i in 0 until total) {
            if ((pixels[i] ushr 24) >= 0x30) {
                val x = i % res
                val y = i / res
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
        if (maxX <= minX || maxY <= minY) return

        val bw = maxX - minX + 1
        val bh = maxY - minY + 1
        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f
        val rx = bw * 0.5f
        val ry = bh * 0.5f

        var borderTotal = 0
        var borderOpaque = 0
        var bgRSum = 0L
        var bgGSum = 0L
        var bgBSum = 0L
        var bgLSum = 0L

        for (y in minY..maxY) {
            val rowOff = y * res
            val ny = abs(y - cy) / ry.coerceAtLeast(1f)
            for (x in minX..maxX) {
                val nx = abs(x - cx) / rx.coerceAtLeast(1f)
                val radial = max(nx, ny)
                if (radial < 0.72f || radial > 0.96f) continue
                borderTotal++
                val p = pixels[rowOff + x]
                val a = p ushr 24
                if (a >= 0x60) {
                    borderOpaque++
                    val r = (p ushr 16) and 0xFF
                    val g = (p ushr 8) and 0xFF
                    val b = p and 0xFF
                    bgRSum += r
                    bgGSum += g
                    bgBSum += b
                    bgLSum += (r * 77 + g * 150 + b * 29) shr 8
                }
            }
        }

        val glyphRgb = (if (isLight) GLYPH_COLOR_LIGHT else GLYPH_COLOR_DARK) and 0x00FFFFFF
        // Transparent shaped logo (no opaque background card): preserve crisp alpha silhouette.
        if (borderTotal == 0 || borderOpaque == 0 || borderOpaque < (borderTotal * 0.35f).toInt()) {
            for (i in 0 until total) {
                val a = pixels[i] ushr 24
                val outA = if (a > 0x20) ((a - 0x20) * 255 / (255 - 0x20)).coerceIn(0, 255) else 0
                pixels[i] = (outA shl 24) or glyphRgb
            }
            return
        }

        val bgR = (bgRSum / borderOpaque).toFloat()
        val bgG = (bgGSum / borderOpaque).toFloat()
        val bgB = (bgBSum / borderOpaque).toFloat()
        val bgL = (bgLSum / borderOpaque).toFloat()

        // Precompute grayscale luminance for fast edge gradient pass without extra allocation.
        var interiorOpaque = 0
        var litOut = 0
        java.util.Arrays.fill(outAlpha, 0)

        for (y in minY..maxY) {
            val rowOff = y * res
            for (x in minX..maxX) {
                val idx = rowOff + x
                val p = pixels[idx]
                val a = p ushr 24
                if (a < 0x28) continue
                interiorOpaque++
                val r = (p ushr 16) and 0xFF
                val g = (p ushr 8) and 0xFF
                val b = p and 0xFF
                val lum = ((r * 77 + g * 150 + b * 29) shr 8).toFloat()
                val lumDiff = abs(lum - bgL)

                val dR = r - bgR
                val dG = g - bgG
                val dB = b - bgB
                val rBar = (r + bgR) * 0.5f
                val chromaDist = sqrt(
                    (2f + rBar / 256f) * dR * dR +
                        4f * dG * dG +
                        (2f + (255f - rBar) / 256f) * dB * dB
                ) * 0.42f

                // Local 1-px neighbor edge magnitude helps separate chromatic strokes cleanly.
                var edge = 0f
                if (x > minX && y > minY) {
                    val left = pixels[idx - 1]
                    val top = pixels[idx - res]
                    val dLx = abs(((left ushr 16) and 0xFF) - r) +
                        abs(((left ushr 8) and 0xFF) - g) +
                        abs((left and 0xFF) - b)
                    val dTx = abs(((top ushr 16) and 0xFF) - r) +
                        abs(((top ushr 8) and 0xFF) - g) +
                        abs((top and 0xFF) - b)
                    edge = (dLx + dTx) * 0.14f
                }

                val sig = max(lumDiff, chromaDist) + edge
                rawContrast[idx] = sig
                val norm = ((sig - 15f) / 42f).coerceIn(0f, 1f)
                val smooth = norm * norm * (3f - 2f * norm)
                val outA = ((smooth * 255f).toInt() * a / 255).coerceIn(0, 255)
                outAlpha[idx] = outA
                if (outA >= 0x58) litOut++
            }
        }

        // Guard against unusual gradient cards collapsing to an empty icon or a >78% solid blob.
        val coverage = if (interiorOpaque > 0) litOut.toFloat() / interiorOpaque else 0f
        if (interiorOpaque > 0 && (coverage > 0.78f || coverage < 0.025f)) {
            val scale = if (coverage > 0.78f) 0.55f else 1.8f
            for (y in minY..maxY) {
                val rowOff = y * res
                for (x in minX..maxX) {
                    val idx = rowOff + x
                    val a = pixels[idx] ushr 24
                    if (a < 0x28) {
                        pixels[idx] = 0
                        continue
                    }
                    val adj = rawContrast[idx] * scale
                    val norm = ((adj - 18f) / 38f).coerceIn(0f, 1f)
                    val smooth = norm * norm * (3f - 2f * norm)
                    val outA = ((smooth * 255f).toInt() * a / 255).coerceIn(0, 255)
                    pixels[idx] = if (outA > 6) (outA shl 24) or glyphRgb else 0
                }
            }
            return
        }

        for (i in 0 until total) {
            val a = outAlpha[i]
            pixels[i] = if (a > 6) (a shl 24) or glyphRgb else 0
        }
    }

    private fun renderDotGlyph(
        source: Drawable,
        layers: Layers?,
        shape: NothingPrefs.IconShape,
        size: Int,
        isLight: Boolean
    ): Bitmap {
        val s = scratchTL.get()!!
        val grid = DOT_GRID
        val hi = DOT_HI
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawHousing(canvas, size, shape, isLight, s)

        val probe = s.dotProbe
        probe.eraseColor(Color.TRANSPARENT)
        val pc = Canvas(probe)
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
            else -> drawLegacyCentered(pc, source, hi, null, s)
        }

        val pixels = s.dotPixels
        probe.getPixels(pixels, 0, hi, 0, 0, hi, hi)
        val cellTiers = s.dotCellAlpha
        computeDotTiersFromPixels(pixels, maskMode, cellTiers, s.dotCellLum, s.dotCellR, s.dotCellG, s.dotCellB)

        val pad = size * 0.165f
        val pitch = (size - 2f * pad) / grid
        val dotR = pitch * 0.39f
        val midR = dotR * 0.80f
        val dimR = dotR * 0.66f
        val offR = dotR * 0.50f
        val onColor = if (isLight) GLYPH_COLOR_LIGHT else GLYPH_COLOR_DARK
        val onPaint = s.paintDotOn
        onPaint.color = onColor
        val midPaint = s.paintDotMid
        midPaint.color = onColor
        midPaint.alpha = 175
        val offPaint = s.paintDotOff
        offPaint.color = if (isLight) DOT_OFF_LIGHT else DOT_OFF_DARK
        offPaint.alpha = 95

        val clipSave = canvas.save()
        canvas.clipPath(s.shapePath(size, shape))
        var cy = pad + 0.5f * pitch
        for (row in 0 until grid) {
            val rowOff = row * grid
            var cx = pad + 0.5f * pitch
            for (col in 0 until grid) {
                val idx = rowOff + col
                if (shape == NothingPrefs.IconShape.SQUIRCLE || DOT_MASK_13[idx]) {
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
        canvas.restoreToCount(clipSave)
        return bmp
    }

    /**
     * 3x3 supersampled box-filter quantization onto a 13x13 4-level LED matrix (`0..3`).
     * Transparent-margin legacy silhouettes fall back to alpha coverage; filled cards extract
     * perceptual chromatic + luminance contrast relative to border colors.
     */
    internal fun computeDotTiersFromPixels(
        pixels: IntArray,
        forceAlphaMask: Boolean,
        outTiers: IntArray,
        scratchLum: IntArray = IntArray(DOT_GRID * DOT_GRID),
        cellR: IntArray = IntArray(DOT_GRID * DOT_GRID),
        cellG: IntArray = IntArray(DOT_GRID * DOT_GRID),
        cellB: IntArray = IntArray(DOT_GRID * DOT_GRID)
    ) {
        val grid = DOT_GRID
        val hi = DOT_HI
        var opaqueCells = 0
        var borderR = 0L
        var borderG = 0L
        var borderB = 0L
        var borderL = 0L
        var borderCells = 0

        for (row in 0 until grid) {
            val baseY = row * DOT_SUB
            val outRow = row * grid
            for (col in 0 until grid) {
                val baseX = col * DOT_SUB
                var aSum = 0
                var rSum = 0
                var gSum = 0
                var bSum = 0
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
                            rSum += r
                            gSum += g
                            bSum += b
                            lSum += (r * 77 + g * 150 + b * 29) shr 8
                            visCount++
                        }
                    }
                }
                val avgA = aSum / (DOT_SUB * DOT_SUB)
                val outIdx = outRow + col
                outTiers[outIdx] = avgA
                val avgR = if (visCount > 0) rSum / visCount else 0
                val avgG = if (visCount > 0) gSum / visCount else 0
                val avgB = if (visCount > 0) bSum / visCount else 0
                val avgL = if (visCount > 0) lSum / visCount else 0
                cellR[outIdx] = avgR
                cellG[outIdx] = avgG
                cellB[outIdx] = avgB
                scratchLum[outIdx] = avgL
                if (!forceAlphaMask && avgA > 0x50) {
                    opaqueCells++
                    val onBorder = row <= 1 || row >= grid - 2 || col <= 1 || col >= grid - 2
                    if (onBorder) {
                        borderR += avgR
                        borderG += avgG
                        borderB += avgB
                        borderL += avgL
                        borderCells++
                    }
                }
            }
        }

        val useAlphaMask = forceAlphaMask || opaqueCells < (grid * grid) / 2 || borderCells == 0
        val bgR = if (borderCells > 0) (borderR / borderCells).toFloat() else 0f
        val bgG = if (borderCells > 0) (borderG / borderCells).toFloat() else 0f
        val bgB = if (borderCells > 0) (borderB / borderCells).toFloat() else 0f
        val bgL = if (borderCells > 0) (borderL / borderCells).toFloat() else 0f

        for (i in 0 until grid * grid) {
            val a = outTiers[i]
            outTiers[i] = if (useAlphaMask) {
                when {
                    a > 0x88 -> 3
                    a > 0x3A -> 2
                    a > 0x16 -> 1
                    else -> 0
                }
            } else if (a > 0x48) {
                val l = scratchLum[i].toFloat()
                val lumDiff = abs(l - bgL)
                val dR = cellR[i] - bgR
                val dG = cellG[i] - bgG
                val dB = cellB[i] - bgB
                val rBar = (cellR[i] + bgR) * 0.5f
                val chromaDist = sqrt(
                    (2f + rBar / 256f) * dR * dR +
                        4f * dG * dG +
                        (2f + (255f - rBar) / 256f) * dB * dB
                ) * 0.42f
                val sig = max(lumDiff, chromaDist)
                when {
                    sig > 44f -> 3
                    sig > 26f -> 2
                    sig > 14f -> 1
                    else -> 0
                }
            } else {
                0
            }
        }
    }

    private fun renderColor(
        source: Drawable,
        layers: Layers?,
        shape: NothingPrefs.IconShape,
        size: Int,
        isLight: Boolean
    ): Bitmap {
        val s = scratchTL.get()!!
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (layers != null) {
            val save = canvas.save()
            canvas.clipPath(s.shapePath(size, shape))
            layers.background?.let { drawLayer(canvas, it, size, null, s) }
            layers.foreground?.let { drawLayer(canvas, it, size, null, s) }
            canvas.restoreToCount(save)
        } else {
            val opaqueCard = isLegacyCardOpaque(source, size, s)
            if (opaqueCard) {
                val save = canvas.save()
                canvas.clipPath(s.shapePath(size, shape))
                // Slightly crop outer 4% edge to clear OEM launcher pre-rounded fringes.
                val pad = -(size * 0.04f).toInt()
                val d = softwareSafe(source).mutate()
                val prevBounds = d.copyBounds()
                try {
                    d.setBounds(pad, pad, size - pad, size - pad)
                    d.draw(canvas)
                } finally {
                    d.bounds = prevBounds
                }
                canvas.restoreToCount(save)
            } else {
                drawHousing(canvas, size, shape, isLight, s)
                val save = canvas.save()
                canvas.clipPath(s.shapePath(size, shape))
                drawLegacyCentered(canvas, source, size, null, s)
                canvas.restoreToCount(save)
            }
        }
        val saveSheen = canvas.save()
        canvas.clipPath(s.shapePath(size, shape))
        s.paintGlassSheen.shader = LinearGradient(
            0f, 0f, 0f, size * 0.28f,
            if (isLight) 0x1EFFFFFF else 0x10FFFFFF,
            0x00FFFFFF,
            Shader.TileMode.CLAMP
        )
        canvas.drawRect(0f, 0f, size.toFloat(), size * 0.28f, s.paintGlassSheen)
        canvas.restoreToCount(saveSheen)
        drawOpticalRim(canvas, size, shape, isLight, s)
        return bmp
    }

    private fun isLegacyCardOpaque(source: Drawable, size: Int, s: ThreadScratch): Boolean {
        val probe = s.sparseProbe
        probe.eraseColor(Color.TRANSPARENT)
        val tc = Canvas(probe)
        val d = softwareSafe(source).mutate()
        val prevBounds = d.copyBounds()
        try {
            d.setBounds(0, 0, SPARSE_PROBE, SPARSE_PROBE)
            d.draw(tc)
        } finally {
            d.bounds = prevBounds
        }
        val pixels = s.sparsePixels
        probe.getPixels(pixels, 0, SPARSE_PROBE, 0, 0, SPARSE_PROBE, SPARSE_PROBE)
        val minBand = SPARSE_PROBE / 5
        val maxBand = SPARSE_PROBE - minBand
        var checked = 0
        var opaque = 0
        for (y in minBand until maxBand) {
            val rowOff = y * SPARSE_PROBE
            for (x in minBand until maxBand) {
                checked++
                if ((pixels[rowOff + x] ushr 24) > 0xD0) opaque++
            }
        }
        return checked > 0 && opaque.toFloat() / checked > 0.84f
    }

    private fun renderFallback(source: Drawable, shape: NothingPrefs.IconShape, size: Int, isLight: Boolean): Bitmap {
        val s = scratchTL.get()!!
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawHousing(canvas, size, shape, isLight, s)
        val save = canvas.save()
        canvas.clipPath(s.shapePath(size, shape))
        try {
            drawLegacyCentered(canvas, source, size, null, s)
        } catch (_: Exception) {
        }
        canvas.restoreToCount(save)
        drawOpticalRim(canvas, size, shape, isLight, s)
        return bmp
    }

    private fun drawLegacyCentered(canvas: Canvas, source: Drawable, size: Int, paint: Paint?, s: ThreadScratch) {
        val inner = (size * 0.72f).toInt().coerceAtLeast(1)
        val offset = (size - inner) / 2
        val tmp = s.acquireBitmap(size)
        val tc = Canvas(tmp)
        val d = softwareSafe(source).mutate()
        val prevBounds = d.copyBounds()
        try {
            d.setBounds(offset, offset, offset + inner, offset + inner)
            d.draw(tc)
            canvas.drawBitmap(tmp, 0f, 0f, paint ?: s.paintLegacy)
        } finally {
            d.bounds = prevBounds
            s.releaseTemp(tmp)
        }
    }

    private fun isSparse(layer: Drawable, size: Int, s: ThreadScratch): Boolean {
        val probe = SPARSE_PROBE
        val tmp = s.sparseProbe
        tmp.eraseColor(Color.TRANSPARENT)
        val tc = Canvas(tmp)
        val extra = probe / 4
        val d = softwareSafe(layer).mutate()
        val prevBounds = d.copyBounds()
        try {
            d.setBounds(-extra, -extra, probe + extra, probe + extra)
            d.draw(tc)
        } finally {
            d.bounds = prevBounds
        }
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
        return inside > 0 && opaque.toFloat() / inside < 0.50f
    }
}
