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
            float2 res = max(iResolution, float2(1.0));
            float2 local = fragCoord - iOrigin;
            float2 uv = local / res;
            float2 halfSize = res * 0.5;
            float r = min(max(iRadius, 0.0), min(halfSize.x, halfSize.y));
            float2 q = abs(local - halfSize) - halfSize + r;
            float sdf = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            float bevel = clamp(min(res.x, res.y) * 0.032, 1.5, 8.0);
            float rim = smoothstep(-bevel, -0.25, sdf) * smoothstep(1.0, -0.25, sdf);
            float topBias = 0.35 + 0.65 * clamp(1.0 - uv.y * 1.15, 0.0, 1.0);
            float topSheen = pow(max(0.0, 1.0 - uv.y * 2.2), 2.4) * 0.055;
            float alpha = clamp((topSheen + rim * topBias * 0.095) * iStrength, 0.0, 0.16);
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
