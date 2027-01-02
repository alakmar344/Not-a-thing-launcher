package com.nothinglauncher.core.design

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build

/**
 * Lucent Glass 2.0 optical helper (API 33+ AGSL `RuntimeShader` + cached micro-grain dither).
 *
 * Strictly allocates shaders ONCE per process (never per frame) and falls back cleanly on
 * API 31–32 or software/layoutlib renderers (Paparazzi).
 */
object LucentGlassShader {

    /** Deterministic 64×64 subtle luminance grain preventing OLED banding in frosted dark gradients. */
    @Volatile private var cachedGrainShader: BitmapShader? = null
    @Volatile private var cachedContourShader: Any? = null // android.graphics.RuntimeShader on API 33+

    @Volatile var contourEnabled: Boolean = true

    private const val CONTOUR_AGSL = """
        uniform float2 iOrigin;
        uniform float2 iResolution;
        uniform float iRadius;
        uniform float iStrength;
        layout(color) uniform half4 iTint;

        half4 main(float2 fragCoord) {
            float2 uv = (fragCoord - iOrigin) / max(iResolution, float2(1.0));
            // Soft top-lit specular gradient with subtle diagonal sheen inspired by optical glass.
            float topGlow = pow(max(0.0, 1.0 - uv.y * 1.65), 2.2);
            float sideBias = 0.85 + 0.15 * (1.0 - abs(uv.x - 0.35));
            float edgeY = min(uv.y, 1.0 - uv.y);
            float edgeX = min(uv.x, 1.0 - uv.x);
            float rim = smoothstep(0.09, 0.0, min(edgeX, edgeY));
            float alpha = clamp((topGlow * sideBias * 0.14 + rim * 0.12) * iStrength, 0.0, 0.30);
            return half4(iTint.rgb * alpha, alpha);
        }
    """

    /** Returns a cached tiled noise shader (~2% alpha monochrome grain) for anti-banding glass surfaces. */
    fun grainShader(): BitmapShader? {
        cachedGrainShader?.let { return it }
        return synchronized(this) {
            cachedGrainShader ?: runCatching {
                val size = 64
                val pixels = IntArray(size * size)
                var seed = 0x5F3759DF
                for (i in pixels.indices) {
                    // Deterministic xorshift32: reproducible goldens, zero java.util.Random alloc.
                    seed = seed xor (seed shl 13)
                    seed = seed xor (seed ushr 17)
                    seed = seed xor (seed shl 5)
                    val luma = (seed ushr 24) and 0xFF
                    val a = if (luma > 128) 6 else 0
                    pixels[i] = Color.argb(a, 255, 255, 255)
                }
                val bmp = Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
                BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
            }.getOrNull()?.also { cachedGrainShader = it }
        }
    }

    /** Creates or updates the cached API 33+ AGSL contour highlight shader; returns null if unavailable. */
    fun contourShader(
        width: Float,
        height: Float,
        radius: Float,
        strength: Float,
        tintColor: Int,
        originX: Float = 0f,
        originY: Float = 0f,
    ): Shader? {
        if (!contourEnabled) return null
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        if (width <= 1f || height <= 1f) return null
        return try {
            val rs = (cachedContourShader as? RuntimeShader) ?: RuntimeShader(CONTOUR_AGSL).also {
                cachedContourShader = it
            }
            rs.setFloatUniform("iOrigin", originX, originY)
            rs.setFloatUniform("iResolution", width, height)
            rs.setFloatUniform("iRadius", radius)
            rs.setFloatUniform("iStrength", strength.coerceIn(0f, 1.5f))
            rs.setColorUniform("iTint", tintColor)
            rs
        } catch (_: Throwable) {
            null
        }
    }

    fun configureGrainPaint(paint: Paint, alpha: Int) {
        val shader = grainShader() ?: return
        paint.shader = shader
        paint.alpha = alpha.coerceIn(0, 255)
    }

    fun trimCaches() {
        cachedContourShader = null
    }
}
