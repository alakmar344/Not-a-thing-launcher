package com.nothinglauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ComposeShader
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.dynamicanimation.animation.SpringAnimation
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.perf.VisualTier
import java.util.Calendar
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * The signature dot-matrix backdrop: a fine, evenly spaced dot grid like the unlit face of an LED panel.
 *
 * v13 additions:
 * - Scroll-reactive light pool parallax (`setParallax`) via zero-allocation Shader `LocalMatrix`.
 * - Touch-reactive dot ripple (`triggerRipple`) on empty-space taps (`BALANCED` and `RICH`).
 * - Bedtime night-dimming (`nightDim`) lowering ambient dot brightness during late hours or Focus Mode.
 */
class DotGridDrawable(
    private val density: Float,
    private val backgroundColor: Int = Color.BLACK,
    dotColor: Int = 0xFF1A1A1D.toInt(),
    pitchDp: Float = 18f,
        val dotRadiusDp: Float = 0.85f,
    private val vignette: Boolean = true,
    lightDotColor: Int = 0,
    private val rippleEnabled: Boolean = false,
    private val rippleColor: Int = 0xFFC41926.toInt(),
    private val dimDots: Boolean = false,
    private val silkGradient: Boolean = false,
    private val silkBottomColor: Int = backgroundColor,
    private val ambientWarmTint: Int = 0
) : Drawable() {

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val vignettePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ambientWarmPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ripplePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backgroundPaint = Paint().apply { color = backgroundColor }
    private val lightTile: BitmapShader?
    private val rippleTile: BitmapShader?
    private val lightMatrix = Matrix()
    private var lightMask: RadialGradient? = null

    private var parallaxOffsetX = 0f
    private var drawerFade = 0f

    private var rippleX = 0f
    private var rippleY = 0f
    private var rippleProgress = 0f
    private var rippleActive = false
    private var rippleAnimator: SpringAnimation? = null

    private var drawableAlpha = 255

    init {
        val pitch = max(4, (pitchDp * density).roundToInt())
        val tilePaint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (!silkGradient) {
            gridPaint.shader = tileShader(pitch, dotRadiusDp * density, dotColor, tilePaint)
            gridPaint.alpha = if (dimDots) 76 else 132
        }
        lightTile = if (!silkGradient && lightDotColor != 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            tileShader(pitch, dotRadiusDp * density * 1.25f, lightDotColor, tilePaint)
        } else null
        rippleTile = if (!silkGradient && rippleEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            tileShader(pitch, dotRadiusDp * density * 1.4f, rippleColor, tilePaint)
        } else null
    }

    private fun tileShader(pitch: Int, radius: Float, color: Int, tilePaint: Paint): BitmapShader {
        val key = "$pitch:${(radius * 100f).roundToInt()}:$color"
        synchronized(cachedTiles) {
            cachedTiles[key]?.let { return it }
        }
        val tile = Bitmap.createBitmap(pitch, pitch, Bitmap.Config.ARGB_8888)
        tilePaint.color = color
        Canvas(tile).drawCircle(pitch / 2f, pitch / 2f, radius, tilePaint)
        return BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).also {
            synchronized(cachedTiles) {
                if (cachedTiles.size < 16) cachedTiles[key] = it
            }
        }
    }

    private var lastRippleStep = -1

    fun setParallax(fractionX: Float, drawerProgress: Float = 0f) {
        val clampedX = fractionX.coerceIn(-1f, 1f)
        val clampedDrawer = drawerProgress.coerceIn(0f, 1f)
        if (clampedX == parallaxOffsetX && clampedDrawer == drawerFade) return
        parallaxOffsetX = clampedX
        drawerFade = clampedDrawer
        updateLightMatrix()
        invalidateSelf()
    }

    private fun updateLightMatrix() {
        val mask = lightMask ?: return
        val w = bounds.width().toFloat()
        if (w <= 0f) return
        lightMatrix.setTranslate(parallaxOffsetX * w * 0.16f, -drawerFade * bounds.height() * 0.12f)
        mask.setLocalMatrix(lightMatrix)
        val baseLight = (1f - drawerFade * 0.7f) * (if (dimDots) 140f else 255f)
        lightPaint.alpha = (baseLight * (drawableAlpha / 255f)).roundToInt().coerceIn(0, 255)
    }

    fun triggerRipple(x: Float, y: Float) {
        if (rippleTile == null || bounds.isEmpty) return
        rippleX = x
        rippleY = y
        rippleAnimator?.cancel()
        rippleActive = true
        lastRippleStep = -1
        rippleAnimator = SpringMotion.springFloat(
            context = null,
            start = 0f,
            target = 1f,
            stiffness = SpringMotion.CALM_STIFFNESS,
            dampingRatio = SpringMotion.CALM_DAMPING,
            minVisibleChange = 0.004f,
            onUpdate = { v ->
                rippleProgress = v.coerceIn(0f, 1f)
                val step = (rippleProgress * 24f).roundToInt()
                if (step != lastRippleStep) {
                    lastRippleStep = step
                    updateRippleShader()
                    invalidateSelf()
                }
            },
            onEnd = {
                rippleActive = false
                rippleProgress = 0f
                lastRippleStep = -1
                ripplePaint.shader = null
                invalidateSelf()
            }
        )
    }

    private fun updateRippleShader() {
        val tile = rippleTile ?: return
        val maxR = max(bounds.width(), bounds.height()) * 0.42f
        val radius = (24f * density + maxR * rippleProgress).coerceAtLeast(1f)
        val alpha = ((1f - rippleProgress) * 185f).roundToInt().coerceIn(0, 255)
        val innerEdge = (rippleProgress * 0.65f).coerceIn(0f, 0.85f)
        val midEdge = (innerEdge + 0.14f).coerceIn(innerEdge + 0.01f, 0.98f)
        val ringMask = RadialGradient(
            rippleX, rippleY, radius,
            intArrayOf(
                Color.TRANSPARENT,
                Color.argb(alpha, 0, 0, 0),
                Color.argb((alpha * 0.4f).roundToInt(), 0, 0, 0),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, innerEdge, midEdge, 1f),
            Shader.TileMode.CLAMP
        )
        ripplePaint.shader = ComposeShader(tile, ringMask, PorterDuff.Mode.DST_IN)
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        if (bounds.isEmpty) return
        if (silkGradient) {
            backgroundPaint.shader = android.graphics.LinearGradient(
                0f, bounds.top.toFloat(), 0f, bounds.bottom.toFloat(),
                backgroundColor, silkBottomColor, Shader.TileMode.CLAMP
            )
        }
        if (ambientWarmTint != 0) {
            ambientWarmPaint.shader = RadialGradient(
                bounds.exactCenterX(), bounds.top + bounds.height() * 0.16f,
                max(bounds.width(), bounds.height()) * 0.72f,
                intArrayOf(ambientWarmTint, Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        if (vignette) {
            vignettePaint.shader = RadialGradient(
                bounds.exactCenterX(), bounds.top + bounds.height() * 0.38f,
                max(bounds.width(), bounds.height()) * 0.80f,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, (backgroundColor and 0x00FFFFFF) or 0x7A000000),
                floatArrayOf(0f, 0.50f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        lightTile?.let { tile ->
            val mask = RadialGradient(
                bounds.exactCenterX(), bounds.top + bounds.height() * 0.32f,
                max(bounds.width(), bounds.height()) * 0.62f,
                intArrayOf(0xFF000000.toInt(), 0x80000000.toInt(), Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
            lightMask = mask
            updateLightMatrix()
            lightPaint.shader = ComposeShader(tile, mask, PorterDuff.Mode.DST_IN)
        }
    }

    override fun draw(canvas: Canvas) {
        if (drawableAlpha <= 0) return
        val b = bounds
        canvas.drawRect(b, backgroundPaint)
        if (!silkGradient && gridPaint.shader != null && gridPaint.alpha > 0) canvas.drawRect(b, gridPaint)
        if (ambientWarmPaint.shader != null && ambientWarmPaint.alpha > 0) canvas.drawRect(b, ambientWarmPaint)
        if (!silkGradient && lightPaint.shader != null && lightPaint.alpha > 0) canvas.drawRect(b, lightPaint)
        if (rippleActive && ripplePaint.shader != null && ripplePaint.alpha > 0) canvas.drawRect(b, ripplePaint)
        if (vignette && vignettePaint.shader != null && vignettePaint.alpha > 0) canvas.drawRect(b, vignettePaint)
    }

    private fun baseGridAlpha(): Int = if (dimDots) 76 else 132

    override fun setVisible(visible: Boolean, restart: Boolean): Boolean {
        val changed = super.setVisible(visible, restart)
        if (!visible) {
            cancelAnimations()
        }
        return changed
    }

    override fun setAlpha(alpha: Int) {
        drawableAlpha = alpha.coerceIn(0, 255)
        gridPaint.alpha = (baseGridAlpha() * drawableAlpha / 255f).roundToInt().coerceIn(0, 255)
        backgroundPaint.alpha = drawableAlpha
        ambientWarmPaint.alpha = drawableAlpha
        vignettePaint.alpha = drawableAlpha
        ripplePaint.alpha = drawableAlpha
        updateLightMatrix()
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        gridPaint.colorFilter = colorFilter
        lightPaint.colorFilter = colorFilter
        backgroundPaint.colorFilter = colorFilter
        ambientWarmPaint.colorFilter = colorFilter
        vignettePaint.colorFilter = colorFilter
        ripplePaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int =
        if (Color.alpha(backgroundColor) == 0xFF) PixelFormat.OPAQUE else PixelFormat.TRANSLUCENT

    companion object {
        private fun isNightDimActive(context: Context): Boolean {
            val prefs = NothingPrefs.get(context)
            if (prefs.focusMode || com.nothinglauncher.mindful.FocusModes.shouldDimDots(prefs)) return true
            if (!prefs.nightDimDots) return false
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            return hour >= 22 || hour < 7
        }

        /** The backdrop for [context] at its current visual tier, canvas style, and hardware accent. */
        fun forTier(context: Context): DotGridDrawable {
            val prefs = NothingPrefs.get(context)
            val fx = VisualTier.effects(context)
            val tier = VisualTier.current(context)
            val snap = LucentSurfaces.snapshot(context)
            val night = snap.isDark
            val isSilk = prefs.background == NothingPrefs.Background.SILK
            val accent = snap.accent
            val baseBg = snap.surface
            val silkBot = when {
                snap.isAmoled -> com.nothinglauncher.core.design.DesignTokens.AMOLED_BLACK
                night -> 0xFF0A0C10.toInt()
                else -> com.nothinglauncher.core.design.DesignTokens.PAPER_DOCK_BOT
            }
            val warmGlow = when {
                !fx.vignette || snap.isAmoled -> 0
                isSilk && night -> 0x101C222D
                isSilk -> 0x56FFFFFF
                night -> 0x14181C24
                else -> 0x3EFFFFFF
            }
            val ambientDot = if (night) 0xFF4A505F.toInt() else 0xFFB8B6AE.toInt()
            return DotGridDrawable(
                density = context.resources.displayMetrics.density,
                backgroundColor = baseBg,
                dotColor = snap.dotOff,
                pitchDp = 19f,
                dotRadiusDp = 0.62f,
                vignette = fx.vignette && !isSilk && !snap.isAmoled,
                lightDotColor = if (fx.backdropLight && !isSilk) ambientDot else 0,
                rippleEnabled = !isSilk && tier != VisualTier.Tier.LITE && VisualTier.motionAllowed(context),
                rippleColor = accent,
                dimDots = isNightDimActive(context),
                silkGradient = isSilk && !snap.isAmoled,
                silkBottomColor = silkBot,
                ambientWarmTint = warmGlow
            )
        }

        private val cachedTiles = LinkedHashMap<String, android.graphics.BitmapShader>()

        fun clearTileCache() {
            synchronized(cachedTiles) {
                cachedTiles.clear()
            }
        }
    }

    fun cancelAnimations() {
        rippleAnimator?.cancel()
        rippleAnimator = null
        rippleActive = false
        rippleProgress = 0f
        ripplePaint.shader = null
    }
}
