package com.nothinglauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import androidx.core.content.res.use
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.nothinglauncher.perf.HomeSurfaceVisibility
import com.nothinglauncher.perf.VisualTier
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * "Pip" — the soft pebble-squircle companion mascot of Not a Thing Launcher.
 *
 * Crafted from the launcher's superellipse geometry and signature accent beacon dot:
 * - Zero allocations inside [onDraw]
 * - Strictly visibility-gated via [HomeSurfaceVisibility] and [VisualTier] (zero idle wakeups)
 * - Adapts seamlessly to dark, light, paper, and liquid-glass surfaces and icon geometry
 */
class MascotView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    enum class Mood {
        CALM,
        HAPPY,
        CURIOUS,
        FOCUS,
        SLEEPY,
        JAMMING,
        CHARGING,
        GUARDIAN
    }

    enum class SurfaceTone {
        AUTO,
        DARK,
        LIGHT
    }

    var mood: Mood = Mood.CALM
        set(value) {
            if (field != value) {
                field = value
                updateAnimationLoop()
                invalidate()
            }
        }

    var surfaceTone: SurfaceTone = SurfaceTone.AUTO
        set(value) {
            if (field != value) {
                field = value
                lastShadeW = -1
                invalidate()
            }
        }

    var circleShape: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                lastBodyW = -1f
                invalidate()
            }
        }

    var accentColor: Int = AccentTheme.accentColor(context)
        set(value) {
            if (field != value) {
                field = value
                beaconPaint.color = value
                haloPaint.color = value
                cheekPaint.color = value
                invalidate()
            }
        }

    var interactive: Boolean = true
    var staticPreview: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                updateAnimationLoop()
                invalidate()
            }
        }

    /** Normalized gaze offset (-1..1). */
    var lookX: Float = 0f
        set(value) {
            val v = value.coerceIn(-1f, 1f)
            if (field != v) { field = v; invalidate() }
        }
    var lookY: Float = 0f
        set(value) {
            val v = value.coerceIn(-1f, 1f)
            if (field != v) { field = v; invalidate() }
        }

    var onMascotTap: (() -> Unit)? = null

    private val density = resources.displayMetrics.density

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val eyePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val eyeStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val beaconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    private val cheekPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    private val zzzPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    private val bodyPath = Path()
    private val mouthPath = Path()
    private val eyePathL = Path()
    private val eyePathR = Path()
    private val zzzPath = Path()
    private val bodyBounds = RectF()
    private val eyeRect = RectF()

    private var lastBodyW = -1f
    private var lastBodyH = -1f
    private var lastCircle = false
    private var lastShadeW = -1
    private var lastShadeH = -1
    private var lastNight = false

    private var blinkFactor = 0f // 0 = open, 1 = closed
    private var animPhase = 0f
    private var bounceOffset = 0f // 0 = rest, positive = hop/squash
    private var springAnim: SpringAnimation? = null
    private var running = false
    private var blinking = false
    private var blinkProgress = 0f
    private var lastFrameMs = 0L

    private val visibilityListener = { updateAnimationLoop() }

    private object BounceProp : FloatPropertyCompat<MascotView>("mascotBounce") {
        override fun getValue(v: MascotView): Float = v.bounceOffset
        override fun setValue(v: MascotView, value: Float) {
            v.bounceOffset = value
            v.invalidate()
        }
    }

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            val now = SystemClock.uptimeMillis()
            val dt = ((now - lastFrameMs).coerceIn(16L, 120L)) / 1000f
            lastFrameMs = now

            if (blinking) {
                blinkProgress += dt * 7.2f
                if (blinkProgress >= 1f) {
                    blinking = false
                    blinkFactor = 0f
                    blinkProgress = 0f
                } else {
                    blinkFactor = sin(blinkProgress * Math.PI).toFloat().coerceIn(0f, 1f)
                }
            }

            val continuous = mood == Mood.FOCUS || mood == Mood.JAMMING || mood == Mood.CHARGING || mood == Mood.SLEEPY
            if (continuous) {
                animPhase = (animPhase + dt * 2.4f) % (Math.PI.toFloat() * 200f)
            }

            invalidate()
            if (blinking || continuous) {
                postDelayed(this, 40L)
            } else {
                scheduleNextBlink()
            }
        }
    }

    private val blinkTriggerRunnable = Runnable {
        if (!running || blinking) return@Runnable
        blinking = true
        blinkProgress = 0f
        lastFrameMs = SystemClock.uptimeMillis()
        removeCallbacks(frameRunnable)
        post(frameRunnable)
    }

    init {
        context.obtainStyledAttributes(attrs, R.styleable.MascotView, defStyleAttr, 0).use { a ->
            val mIdx = a.getInt(R.styleable.MascotView_mascotMood, 0)
            mood = Mood.entries.getOrElse(mIdx) { Mood.CALM }
            interactive = a.getBoolean(R.styleable.MascotView_mascotInteractive, true)
            staticPreview = a.getBoolean(R.styleable.MascotView_mascotStatic, false)
        }
        isClickable = interactive
        isFocusable = interactive
        if (interactive) {
            setOnClickListener {
                reactTap()
                onMascotTap?.invoke()
            }
        }
        if (contentDescription.isNullOrBlank()) {
            contentDescription = context.getString(R.string.nt_mascot_name)
        }
        circleShape = NothingPrefs.get(context).iconShape == NothingPrefs.IconShape.CIRCLE
    }

    fun applySurfaceColors(sc: AccentTheme.SurfaceColors) {
        val darkText = Color.luminance(sc.textPrimary) > 0.5f
        surfaceTone = if (darkText) SurfaceTone.DARK else SurfaceTone.LIGHT
        invalidate()
    }

    fun syncFromPrefs(context: Context = this.context) {
        val prefs = NothingPrefs.get(context)
        accentColor = AccentTheme.accentColor(context)
        circleShape = prefs.iconShape == NothingPrefs.IconShape.CIRCLE
    }

    fun reactTap() {
        if (interactive) Tactile.tick(this)
        if (!staticPreview && VisualTier.motionAllowed(context) && isAttachedToWindow) {
            blinking = true
            blinkProgress = 0f
            val anim = springAnim ?: SpringAnimation(this, BounceProp, 0f).apply {
                spring = SpringForce(0f).apply {
                    stiffness = 380f
                    dampingRatio = 0.45f
                }
                springAnim = this
            }
            anim.setStartValue(1f)
            anim.setStartVelocity(-3.2f)
            anim.animateToFinalPosition(0f)
            lastFrameMs = SystemClock.uptimeMillis()
            removeCallbacks(frameRunnable)
            post(frameRunnable)
        } else {
            invalidate()
        }
    }

    private fun resolveDarkSurface(): Boolean = when (surfaceTone) {
        SurfaceTone.DARK -> true
        SurfaceTone.LIGHT -> false
        SurfaceTone.AUTO -> LiquidGlassDrawable.isNight(context)
    }

    private fun scheduleNextBlink() {
        removeCallbacks(blinkTriggerRunnable)
        if (!running) return
        if (mood == Mood.CALM || mood == Mood.CURIOUS || mood == Mood.HAPPY || mood == Mood.GUARDIAN) {
            postDelayed(blinkTriggerRunnable, 4400L)
        }
    }

    private fun updateAnimationLoop() {
        val tierOk = VisualTier.current(context) != VisualTier.Tier.LITE
        val motionOk = !staticPreview && !isInEditMode && VisualTier.motionAllowed(context) && tierOk
        val shouldRun = motionOk && HomeSurfaceVisibility.isActive(this)
        if (shouldRun == running) return
        running = shouldRun
        removeCallbacks(frameRunnable)
        removeCallbacks(blinkTriggerRunnable)
        if (running) {
            lastFrameMs = SystemClock.uptimeMillis()
            val continuous = mood == Mood.FOCUS || mood == Mood.JAMMING || mood == Mood.CHARGING || mood == Mood.SLEEPY
            if (continuous || blinking) {
                post(frameRunnable)
            } else {
                scheduleNextBlink()
            }
        } else {
            blinking = false
            blinkFactor = 0f
            blinkProgress = 0f
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        HomeSurfaceVisibility.addListener(visibilityListener)
        syncFromPrefs()
        updateAnimationLoop()
    }

    override fun onDetachedFromWindow() {
        HomeSurfaceVisibility.removeListener(visibilityListener)
        running = false
        blinking = false
        removeCallbacks(frameRunnable)
        removeCallbacks(blinkTriggerRunnable)
        springAnim?.cancel()
        springAnim = null
        bounceOffset = 0f
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        updateAnimationLoop()
    }

    override fun onVisibilityChanged(changedView: View, visibility: Int) {
        super.onVisibilityChanged(changedView, visibility)
        updateAnimationLoop()
    }

    override fun onVisibilityAggregated(isVisible: Boolean) {
        super.onVisibilityAggregated(isVisible)
        updateAnimationLoop()
    }

    private fun ensureBodyPath(bodyW: Float, bodyH: Float) {
        if (abs(lastBodyW - bodyW) < 0.2f && abs(lastBodyH - bodyH) < 0.2f && lastCircle == circleShape) {
            return
        }
        lastBodyW = bodyW
        lastBodyH = bodyH
        lastCircle = circleShape
        bodyPath.reset()
        val rx = bodyW * 0.5f
        val ry = bodyH * 0.5f
        val exp = if (circleShape) 2.1f else 3.1f
        val power = 2.0 / exp
        for (i in 0 until BODY_STEPS) {
            val theta = (2.0 * Math.PI * i) / BODY_STEPS
            val c = cos(theta)
            val s = sin(theta)
            val x = (rx * sign(c) * abs(c).pow(power)).toFloat()
            val y = (ry * sign(s) * abs(s).pow(power)).toFloat()
            if (i == 0) bodyPath.moveTo(x, y) else bodyPath.lineTo(x, y)
        }
        bodyPath.close()
    }

    private fun ensureShaders(bodyW: Float, bodyH: Float, isDark: Boolean) {
        val w = bodyW.toInt()
        val h = bodyH.toInt()
        if (lastShadeW == w && lastShadeH == h && lastNight == isDark) return
        lastShadeW = w
        lastShadeH = h
        lastNight = isDark
        val halfH = bodyH * 0.5f
        val topCol = if (isDark) 0xFF2B2D39.toInt() else 0xFFF2EFE7.toInt()
        val botCol = if (isDark) 0xFF1D1F28.toInt() else 0xFFE5E1D6.toInt()
        bodyPaint.shader = LinearGradient(0f, -halfH, 0f, halfH, topCol, botCol, Shader.TileMode.CLAMP)

        sheenPaint.shader = LinearGradient(
            0f, -halfH, 0f, 0f,
            if (isDark) 0x0CFFFFFF else 0x28FFFFFF,
            0x00FFFFFF,
            Shader.TileMode.CLAMP
        )

        val rimColors = if (isDark) {
            intArrayOf(0x28FFFFFF, 0x10FFFFFF, 0x06FFFFFF)
        } else {
            intArrayOf(0x90FFFFFF.toInt(), 0x2C111114, 0x14111114)
        }
        rimPaint.shader = LinearGradient(
            -bodyW * 0.5f, -halfH, bodyW * 0.5f, halfH,
            rimColors, floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val availH = (height - paddingTop - paddingBottom).toFloat()
        val size = min(availW, availH)
        if (size <= 2f) return

        val isDark = resolveDarkSurface()
        val cx = paddingLeft + availW * 0.5f
        val cy = paddingTop + availH * 0.5f

        val bodyW = size * (if (circleShape) 0.64f else 0.70f)
        val bodyH = size * (if (circleShape) 0.64f else 0.60f)
        ensureBodyPath(bodyW, bodyH)
        ensureShaders(bodyW, bodyH, isDark)

        // Motion offsets
        val bobY = when (mood) {
            Mood.JAMMING -> -abs(sin(animPhase * 1.4f)) * size * 0.045f
            Mood.FOCUS -> sin(animPhase * 0.55f) * size * 0.025f
            Mood.HAPPY -> -abs(bounceOffset) * size * 0.07f
            else -> -abs(bounceOffset) * size * 0.055f
        }
        val tiltDeg = when (mood) {
            Mood.JAMMING -> sin(animPhase * 1.4f) * 4.5f
            Mood.CURIOUS -> -5.5f + lookX * 3.5f
            else -> bounceOffset * 3.5f
        }
        val squash = 1f - bounceOffset * 0.08f
        val stretch = 1f + bounceOffset * 0.06f

        val bodyCenterY = cy + size * 0.09f + bobY
        val eyeColor = if (isDark) 0xFFE6E5DF.toInt() else 0xFF282A31.toInt()
        eyePaint.color = eyeColor
        eyeStrokePaint.color = eyeColor
        mouthPaint.color = eyeColor
        zzzPaint.color = if (isDark) 0xFF9A9BA3.toInt() else 0xFF6B6A66.toInt()
        beaconPaint.color = accentColor
        haloPaint.color = accentColor
        cheekPaint.color = accentColor

        val save = canvas.save()
        canvas.translate(cx, bodyCenterY)
        if (tiltDeg != 0f) canvas.rotate(tiltDeg)
        if (squash != 1f || stretch != 1f) canvas.scale(stretch, squash)

        // 1. Soft pebble-squircle body + subtle top sheen + hairline rim
        canvas.drawPath(bodyPath, bodyPaint)
        val clipSave = canvas.save()
        canvas.clipPath(bodyPath)
        bodyBounds.set(-bodyW * 0.5f, -bodyH * 0.5f, bodyW * 0.5f, 0f)
        canvas.drawRect(bodyBounds, sheenPaint)
        canvas.restoreToCount(clipSave)

        rimPaint.strokeWidth = (size * 0.020f).coerceIn(0.8f * density, 1.8f * density)
        canvas.drawPath(bodyPath, rimPaint)

        // 2. Floating overhead accent beacon dot (signature identity)
        val beaconPulse = when (mood) {
            Mood.FOCUS -> 0.5f + 0.5f * sin(animPhase * 0.65f)
            Mood.CHARGING -> 0.5f + 0.5f * sin(animPhase * 1.8f)
            Mood.JAMMING -> 0.5f + 0.5f * sin(animPhase * 2.8f)
            Mood.HAPPY -> 0.7f
            else -> 0.2f
        }
        val beaconR = (size * 0.068f).coerceAtLeast(1.8f * density)
        val beaconX = if (mood == Mood.CURIOUS) bodyW * 0.06f else 0f
        val beaconY = -bodyH * 0.5f - size * 0.135f + bobY * 0.35f
        if (mood == Mood.FOCUS || mood == Mood.CHARGING || mood == Mood.JAMMING || mood == Mood.HAPPY || mood == Mood.GUARDIAN) {
            haloPaint.alpha = (28 + 44 * beaconPulse).toInt().coerceIn(0, 255)
            canvas.drawCircle(beaconX, beaconY, beaconR * (1.75f + 0.45f * beaconPulse), haloPaint)
        }
        beaconPaint.alpha = if (mood == Mood.SLEEPY) 165 else 240
        canvas.drawCircle(beaconX, beaconY, beaconR, beaconPaint)

        // 3. Expressive face (scaled cleanly from 20dp up to 120dp)
        val eyeSpan = bodyW * 0.185f
        val eyeY = -bodyH * 0.03f + lookY * bodyH * 0.045f
        val gazeDx = lookX * bodyW * 0.055f
        val eyeW = bodyW * 0.075f
        val eyeH = bodyH * 0.135f * (1f - blinkFactor * 0.85f)
        val strokeW = (size * 0.042f).coerceIn(1.3f * density, 3.2f * density)
        eyeStrokePaint.strokeWidth = strokeW
        mouthPaint.strokeWidth = strokeW * 0.85f

        when (mood) {
            Mood.HAPPY -> {
                // Soft rosy cheek dots
                cheekPaint.alpha = 52
                val cheekR = bodyW * 0.062f
                canvas.drawCircle(-eyeSpan * 1.45f, eyeY + bodyH * 0.13f, cheekR, cheekPaint)
                canvas.drawCircle(eyeSpan * 1.45f, eyeY + bodyH * 0.13f, cheekR, cheekPaint)

                // Happy ^ ^ crescent eyes
                val arcW = eyeW * 1.35f
                val arcH = bodyH * 0.09f * (1f - blinkFactor * 0.6f)
                eyePathL.reset()
                eyePathL.moveTo(-eyeSpan - arcW, eyeY + arcH * 0.4f)
                eyePathL.quadTo(-eyeSpan, eyeY - arcH, -eyeSpan + arcW, eyeY + arcH * 0.4f)
                eyePathR.reset()
                eyePathR.moveTo(eyeSpan - arcW, eyeY + arcH * 0.4f)
                eyePathR.quadTo(eyeSpan, eyeY - arcH, eyeSpan + arcW, eyeY + arcH * 0.4f)
                canvas.drawPath(eyePathL, eyeStrokePaint)
                canvas.drawPath(eyePathR, eyeStrokePaint)
            }
            Mood.SLEEPY -> {
                // Soft closed crescent eyes
                val arcW = eyeW * 1.25f
                val arcH = bodyH * 0.06f
                eyePathL.reset()
                eyePathL.moveTo(-eyeSpan - arcW, eyeY)
                eyePathL.quadTo(-eyeSpan, eyeY + arcH, -eyeSpan + arcW, eyeY)
                eyePathR.reset()
                eyePathR.moveTo(eyeSpan - arcW, eyeY)
                eyePathR.quadTo(eyeSpan, eyeY + arcH, eyeSpan + arcW, eyeY)
                canvas.drawPath(eyePathL, eyeStrokePaint)
                canvas.drawPath(eyePathR, eyeStrokePaint)

                // Quiet tiny sleepy dot trail when large enough
                if (size >= 34f * density) {
                    val drift = (sin(animPhase * 0.8f) * 0.5f + 0.5f)
                    zzzPaint.style = Paint.Style.FILL
                    zzzPaint.alpha = (90 + 70 * drift).toInt().coerceIn(0, 255)
                    canvas.drawCircle(bodyW * 0.36f, -bodyH * 0.42f - drift * 2f * density, size * 0.022f, zzzPaint)
                    zzzPaint.alpha = (60 + 50 * (1f - drift)).toInt().coerceIn(0, 255)
                    canvas.drawCircle(bodyW * 0.45f, -bodyH * 0.54f - drift * 3f * density, size * 0.017f, zzzPaint)
                }
            }
            Mood.FOCUS -> {
                // Calm zen horizontal lines
                val lineW = eyeW * 1.2f
                canvas.drawLine(-eyeSpan - lineW, eyeY, -eyeSpan + lineW, eyeY, eyeStrokePaint)
                canvas.drawLine(eyeSpan - lineW, eyeY, eyeSpan + lineW, eyeY, eyeStrokePaint)
            }
            Mood.CALM,
            Mood.CURIOUS,
            Mood.JAMMING,
            Mood.CHARGING,
            Mood.GUARDIAN -> {
                val leftScale = if (mood == Mood.CURIOUS) 1.15f else 1f
                val rightScale = if (mood == Mood.CURIOUS) 0.86f else 1f
                val cornerR = eyeW
                eyeRect.set(
                    -eyeSpan + gazeDx - eyeW * leftScale,
                    eyeY - eyeH * leftScale,
                    -eyeSpan + gazeDx + eyeW * leftScale,
                    eyeY + eyeH * leftScale
                )
                canvas.drawRoundRect(eyeRect, cornerR, cornerR, eyePaint)

                eyeRect.set(
                    eyeSpan + gazeDx - eyeW * rightScale,
                    eyeY - eyeH * rightScale,
                    eyeSpan + gazeDx + eyeW * rightScale,
                    eyeY + eyeH * rightScale
                )
                canvas.drawRoundRect(eyeRect, cornerR, cornerR, eyePaint)

                if (mood == Mood.JAMMING || mood == Mood.CHARGING) {
                    cheekPaint.alpha = 46
                    val cheekR = bodyW * 0.055f
                    canvas.drawCircle(-eyeSpan * 1.42f + gazeDx, eyeY + bodyH * 0.13f, cheekR, cheekPaint)
                    canvas.drawCircle(eyeSpan * 1.42f + gazeDx, eyeY + bodyH * 0.13f, cheekR, cheekPaint)
                }
            }
        }

        // Subtle calm mouth cue only when size allows breathing room (>= 26dp)
        if (size >= 26f * density) {
            mouthPaint.alpha = if (mood == Mood.SLEEPY) 95 else 155
            val mouthY = eyeY + bodyH * 0.17f
            when (mood) {
                Mood.CURIOUS -> {
                    mouthPaint.style = Paint.Style.FILL
                    canvas.drawCircle(gazeDx * 0.5f, mouthY, size * 0.022f, mouthPaint)
                    mouthPaint.style = Paint.Style.STROKE
                }
                Mood.GUARDIAN -> {
                    val mw = bodyW * 0.07f
                    canvas.drawLine(-mw, mouthY, mw, mouthY, mouthPaint)
                }
                Mood.FOCUS, Mood.SLEEPY -> {
                    val mw = bodyW * 0.06f
                    canvas.drawLine(-mw, mouthY, mw, mouthY, mouthPaint)
                }
                else -> {
                    val mw = bodyW * 0.085f
                    val md = bodyH * 0.055f
                    mouthPath.reset()
                    mouthPath.moveTo(-mw + gazeDx * 0.35f, mouthY - md * 0.25f)
                    mouthPath.quadTo(gazeDx * 0.35f, mouthY + md, mw + gazeDx * 0.35f, mouthY - md * 0.25f)
                    canvas.drawPath(mouthPath, mouthPaint)
                }
            }
        }

        canvas.restoreToCount(save)
    }

    private companion object {
        const val BODY_STEPS = 56
    }
}
