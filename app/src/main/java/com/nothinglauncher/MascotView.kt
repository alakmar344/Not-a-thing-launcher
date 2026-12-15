package com.nothinglauncher

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.core.content.res.use
import androidx.dynamicanimation.animation.FloatPropertyCompat
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.nothinglauncher.perf.HomeSurfaceVisibility
import com.nothinglauncher.perf.VisualTier
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * "Pip" — the cute & smart pocket hardware companion of Not a Thing Launcher.
 *
 * Redesigned from the Nano Banana industrial-design concept (`docs/assets/pip_concept_sheet.jpg`):
 * - Distinctive satin Mineral Steel-Teal chassis with brushed titanium ear-nubs & precision antenna LED
 * - Recessed Obsidian OLED visor with luminous warm-ivory expressive eyes, sparkles, and cheek blush
 * - 14 moods + 12 transient micro-interactions (tap, double-tap, pet/rub, fling dizzy, scroll curiosity,
 *   dot-wave scrub tracking, search thinking, smart command aha, habit/timer celebration, beacon flare)
 * - Zero allocations inside [onDraw] and strict [HomeSurfaceVisibility] / [VisualTier] sleep gating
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
        GUARDIAN,
        SMART,
        THINKING,
        PROUD,
        LOVE,
        DIZZY,
        STARTLED
    }

    enum class Reaction {
        TAP_HAPPY,
        DOUBLE_TAP_LOVE,
        PET_BLISS,
        SCROLL_CURIOUS,
        FLING_DIZZY,
        SEARCH_THINK,
        SMART_AHA,
        CELEBRATE,
        STARTLED,
        WINK,
        FLASH_BEACON,
        NOD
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
                lastHaloR = -1f
                invalidate()
            }
        }

    var interactive: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                isClickable = value
                isFocusable = value
            }
        }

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
            if (field != v) {
                field = v
                invalidate()
            }
        }
    var lookY: Float = 0f
        set(value) {
            val v = value.coerceIn(-1f, 1f)
            if (field != v) {
                field = v
                invalidate()
            }
        }

    var onMascotTap: (() -> Unit)? = null
    var onMascotDoubleTap: (() -> Unit)? = null
    var onMascotLongPress: (() -> Unit)? = null
    var onMascotReaction: ((Reaction) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val longPressTimeoutMs = ViewConfiguration.getLongPressTimeout().toLong()

    // Pre-allocated Paints (zero allocation in onDraw)
    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val earCollarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF283641.toInt() }
    private val earCapPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val earRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x55FFFFFF
    }
    private val antennaStemPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = 0xFFA2B0BA.toInt()
    }
    private val antennaBasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF9AA8B3.toInt() }
    private val visorPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val visorBevelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x7005070B.toInt()
    }
    private val visorRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = 0x26FFFFFF
    }
    private val visorGlarePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x10FFFFFF }
    private val speakerDotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF212E38.toInt() }

    private val eyeGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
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
    private val sparklePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    private val mouthPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val beaconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    private val beaconSpecPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xD8FFFFFF.toInt() }
    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    private val cheekPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val detailAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    // Pre-allocated Paths & RectFs
    private val bodyPath = Path()
    private val visorPath = Path()
    private val glarePath = Path()
    private val mouthPath = Path()
    private val eyePathL = Path()
    private val eyePathR = Path()
    private val glyphPath = Path()
    private val sparklePath = Path()
    private val bodyBounds = RectF()
    private val eyeRect = RectF()
    private val earRect = RectF()

    private var lastBodyW = -1f
    private var lastBodyH = -1f
    private var lastCircle = false
    private var lastShadeW = -1
    private var lastShadeH = -1
    private var lastNight = false
    private var lastHaloR = -1f
    private var lastHaloColor = 0

    // Motion & expression state
    private var blinkFactor = 0f
    private var doubleBlinkPending = false
    private var animPhase = 0f
    private var bounceOffset = 0f
    private var wobbleDeg = 0f
    private var touchSquish = 0f
    private var idleGlanceX = 0f
    private var idleGlanceY = 0f
    private var idleTickCount = 0

    private var activeReaction: Reaction? = null
    private var reactionStartMs = 0L
    private var reactionDurationMs = 0L
    private var beaconFlare = 0f
    private var scrollCuriousTilt = 0f

    private var springAnim: SpringAnimation? = null
    private var wobbleSpring: SpringAnimation? = null
    private var running = false
    private var blinking = false
    private var blinkProgress = 0f
    private var lastFrameMs = 0L

    // Touch gesture tracking
    private var downX = 0f
    private var downY = 0f
    private var lastMoveX = 0f
    private var lastMoveY = 0f
    private var downTimeMs = 0L
    private var movedPastSlop = false
    private var petTravelPx = 0f
    private var petTriggered = false
    private var flingTriggered = false
    private var longPressHandled = false
    private var tapComboCount = 0
    private var lastTapMs = 0L

    private val visibilityListener = { updateAnimationLoop() }

    private object BounceProp : FloatPropertyCompat<MascotView>("mascotBounce") {
        override fun getValue(v: MascotView): Float = v.bounceOffset
        override fun setValue(v: MascotView, value: Float) {
            v.bounceOffset = value
            v.invalidate()
        }
    }

    private object WobbleProp : FloatPropertyCompat<MascotView>("mascotWobble") {
        override fun getValue(v: MascotView): Float = v.wobbleDeg
        override fun setValue(v: MascotView, value: Float) {
            v.wobbleDeg = value
            v.invalidate()
        }
    }

    private val longPressRunnable = Runnable {
        if (!interactive || !isPressed) return@Runnable
        longPressHandled = true
        touchSquish = 0f
        reactLongPress()
        onMascotLongPress?.invoke()
    }

    private val frameRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            val now = SystemClock.uptimeMillis()
            val dt = ((now - lastFrameMs).coerceIn(16L, 120L)) / 1000f
            lastFrameMs = now

            if (blinking) {
                blinkProgress += dt * 7.6f
                if (blinkProgress >= 1f) {
                    if (doubleBlinkPending) {
                        doubleBlinkPending = false
                        blinkProgress = 0f
                        blinkFactor = 0f
                    } else {
                        blinking = false
                        blinkFactor = 0f
                        blinkProgress = 0f
                    }
                } else {
                    blinkFactor = sin(blinkProgress * Math.PI).toFloat().coerceIn(0f, 1f)
                }
            }

            if (beaconFlare > 0f) {
                beaconFlare = (beaconFlare - dt * 1.4f).coerceAtLeast(0f)
            }

            val reactionActive = activeReaction != null && (now - reactionStartMs < reactionDurationMs)
            if (activeReaction != null && !reactionActive) {
                activeReaction = null
                scrollCuriousTilt = 0f
                idleGlanceX = 0f
                idleGlanceY = 0f
            }

            val continuous = needsContinuousLoop()
            if (continuous || reactionActive || beaconFlare > 0f) {
                animPhase = (animPhase + dt * 2.6f) % (Math.PI.toFloat() * 200f)
            }

            invalidate()
            if (blinking || continuous || reactionActive || beaconFlare > 0f) {
                postDelayed(this, 36L)
            } else {
                scheduleNextBlink()
            }
        }
    }

    private val blinkTriggerRunnable = Runnable {
        if (!running || blinking) return@Runnable
        blinking = true
        blinkProgress = 0f
        idleTickCount++
        doubleBlinkPending = (idleTickCount % 4 == 0)
        // Subtle autonomous curiosity glance on idle cycles
        when (idleTickCount % 5) {
            1 -> { idleGlanceX = 0.28f; idleGlanceY = -0.08f }
            2 -> { idleGlanceX = -0.24f; idleGlanceY = 0.05f }
            else -> { idleGlanceX = 0f; idleGlanceY = 0f }
        }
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
        setOnClickListener {
            handlePrimaryTap()
        }
        if (contentDescription.isNullOrBlank()) {
            contentDescription = context.getString(R.string.nt_mascot_name)
        }
        circleShape = NothingPrefs.get(context).iconShape == NothingPrefs.IconShape.CIRCLE
    }

    private fun handlePrimaryTap() {
        val now = SystemClock.uptimeMillis()
        if (now - lastTapMs <= 700L) {
            tapComboCount++
        } else {
            tapComboCount = 1
        }
        lastTapMs = now
        when {
            tapComboCount >= 5 -> {
                tapComboCount = 0
                reactCelebrate()
                onMascotTap?.invoke()
            }
            tapComboCount == 3 || tapComboCount == 4 -> {
                reactStartled()
                onMascotTap?.invoke()
            }
            tapComboCount == 2 -> {
                reactDoubleTap()
                onMascotDoubleTap?.invoke() ?: onMascotTap?.invoke()
            }
            else -> {
                reactTap()
                onMascotTap?.invoke()
            }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!interactive) return super.onTouchEvent(event)
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastMoveX = event.x
                lastMoveY = event.y
                downTimeMs = event.eventTime
                movedPastSlop = false
                petTravelPx = 0f
                petTriggered = false
                flingTriggered = false
                longPressHandled = false
                isPressed = true
                touchSquish = 1f
                lookX = ((event.x / w) - 0.5f) * 2f
                lookY = ((event.y / h) - 0.5f) * 2f
                removeCallbacks(longPressRunnable)
                postDelayed(longPressRunnable, longPressTimeoutMs)
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dxTotal = event.x - downX
                val dyTotal = event.y - downY
                val stepDist = hypot(event.x - lastMoveX, event.y - lastMoveY)
                petTravelPx += stepDist
                lastMoveX = event.x
                lastMoveY = event.y

                lookX = ((event.x / w) - 0.5f) * 2f
                lookY = ((event.y / h) - 0.5f) * 2f

                if (!movedPastSlop && hypot(dxTotal, dyTotal) > touchSlop) {
                    movedPastSlop = true
                    removeCallbacks(longPressRunnable)
                }

                // Fast straight swipe/fling across Pip -> dizzy spin; back-and-forth rubbing -> blissful pet
                val elapsed = (event.eventTime - downTimeMs).coerceAtLeast(1L)
                val netDist = hypot(dxTotal, dyTotal)
                val straightSwipe = petTravelPx <= netDist * 1.25f + 1f
                if (!flingTriggered && !petTriggered && straightSwipe && elapsed < 260L && netDist > touchSlop * 2.4f) {
                    flingTriggered = true
                    val dir = if (dxTotal >= 0f) 1f else -1f
                    reactDizzy(dir * 18f)
                } else if (!flingTriggered && !petTriggered && petTravelPx > 26f * density) {
                    petTriggered = true
                    reactPet()
                }
                invalidate()
                return true
            }
            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressRunnable)
                isPressed = false
                touchSquish = 0f
                lookX = 0f
                lookY = 0f
                val inside = event.x in 0f..w && event.y in 0f..h
                if (!longPressHandled && !petTriggered && !flingTriggered && !movedPastSlop && inside) {
                    performClick()
                } else {
                    invalidate()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                isPressed = false
                touchSquish = 0f
                lookX = 0f
                lookY = 0f
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onHoverEvent(event: MotionEvent): Boolean {
        if (!interactive) return super.onHoverEvent(event)
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        when (event.actionMasked) {
            MotionEvent.ACTION_HOVER_ENTER, MotionEvent.ACTION_HOVER_MOVE -> {
                lookX = ((event.x / w) - 0.5f) * 2f
                lookY = ((event.y / h) - 0.5f) * 2f
            }
            MotionEvent.ACTION_HOVER_EXIT -> {
                lookX = 0f
                lookY = 0f
            }
        }
        return super.onHoverEvent(event)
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

    fun triggerReaction(reaction: Reaction, durationMs: Long = defaultDurationFor(reaction)) {
        activeReaction = reaction
        reactionStartMs = SystemClock.uptimeMillis()
        reactionDurationMs = durationMs
        if (reaction == Reaction.FLASH_BEACON || reaction == Reaction.SMART_AHA || reaction == Reaction.CELEBRATE) {
            beaconFlare = 1f
        }
        onMascotReaction?.invoke(reaction)
        if (!staticPreview && VisualTier.motionAllowed(context) && isAttachedToWindow) {
            lastFrameMs = SystemClock.uptimeMillis()
            removeCallbacks(frameRunnable)
            post(frameRunnable)
        } else {
            invalidate()
        }
    }

    private fun defaultDurationFor(r: Reaction): Long = when (r) {
        Reaction.TAP_HAPPY -> 1100L
        Reaction.DOUBLE_TAP_LOVE -> 1600L
        Reaction.PET_BLISS -> 1500L
        Reaction.SCROLL_CURIOUS -> 900L
        Reaction.FLING_DIZZY -> 1500L
        Reaction.SEARCH_THINK -> 1200L
        Reaction.SMART_AHA -> 1600L
        Reaction.CELEBRATE -> 1700L
        Reaction.STARTLED -> 1000L
        Reaction.WINK -> 1000L
        Reaction.FLASH_BEACON -> 1100L
        Reaction.NOD -> 750L
    }

    fun reactTap() {
        if (interactive) Tactile.tick(this)
        triggerReaction(Reaction.TAP_HAPPY)
        playBounce(startVal = 1f, startVel = -3.6f, wobbleTarget = 4.5f)
        triggerBlink()
    }

    fun reactDoubleTap() {
        if (interactive) Tactile.confirm(this)
        triggerReaction(Reaction.DOUBLE_TAP_LOVE)
        playBounce(startVal = 1.25f, startVel = -4.2f, wobbleTarget = -5f)
    }

    fun reactLongPress() {
        if (interactive) Tactile.confirm(this)
        triggerReaction(Reaction.SMART_AHA)
        playBounce(startVal = 0.8f, startVel = -2.6f, wobbleTarget = 0f)
    }

    fun reactPet() {
        if (interactive) Tactile.tick(this)
        triggerReaction(Reaction.PET_BLISS)
        playBounce(startVal = 0.55f, startVel = -1.6f, wobbleTarget = 3.5f)
    }

    fun reactScroll(dx: Float, dy: Float, fast: Boolean = false) {
        if (staticPreview || !VisualTier.motionAllowed(context)) return
        if (abs(dx) > 0.01f) {
            lookX = (dx / 32f).coerceIn(-0.9f, 0.9f)
            scrollCuriousTilt = (dx / 24f).coerceIn(-1f, 1f) * 6f
        }
        if (abs(dy) > 0.01f) {
            lookY = (dy / 32f).coerceIn(-0.9f, 0.9f)
            if (abs(dx) < 0.01f) {
                scrollCuriousTilt = (dy / 40f).coerceIn(-1f, 1f) * 4.5f
            }
        }
        if (fast) {
            triggerReaction(Reaction.STARTLED, 700L)
            playBounce(startVal = 0.7f, startVel = -2.8f, wobbleTarget = scrollCuriousTilt)
        } else {
            triggerReaction(Reaction.SCROLL_CURIOUS, 850L)
        }
    }

    fun reactScrub(normX: Float, normY: Float) {
        lookX = normX.coerceIn(-1f, 1f)
        lookY = normY.coerceIn(-1f, 1f)
        triggerReaction(Reaction.SMART_AHA, 700L)
    }

    fun reactSearch(queryLen: Int, hasSmartMatch: Boolean, emptyResults: Boolean) {
        when {
            queryLen == 0 -> {
                lookX = 0f
                lookY = 0f
                if (activeReaction == Reaction.SEARCH_THINK || activeReaction == Reaction.SMART_AHA) {
                    activeReaction = null
                }
                invalidate()
            }
            hasSmartMatch -> {
                lookX = 0.25f
                lookY = -0.15f
                triggerReaction(Reaction.SMART_AHA, 1500L)
                playBounce(startVal = 0.5f, startVel = -2.2f, wobbleTarget = 0f)
            }
            emptyResults -> {
                lookX = -0.4f
                lookY = 0f
                triggerReaction(Reaction.SCROLL_CURIOUS, 1100L)
            }
            else -> {
                lookX = ((queryLen % 5) - 2) * 0.22f
                lookY = -0.22f
                triggerReaction(Reaction.SEARCH_THINK, 1000L)
            }
        }
    }

    fun reactCelebrate() {
        if (interactive) Tactile.confirm(this)
        triggerReaction(Reaction.CELEBRATE)
        playBounce(startVal = 1.3f, startVel = -4.5f, wobbleTarget = -6f)
    }

    fun reactWink() {
        triggerReaction(Reaction.WINK)
        playBounce(startVal = 0.65f, startVel = -2.0f, wobbleTarget = 3f)
    }

    fun reactNod() {
        triggerReaction(Reaction.NOD)
        playBounce(startVal = 0.55f, startVel = 2.6f, wobbleTarget = 0f)
    }

    fun reactBeaconFlare() {
        triggerReaction(Reaction.FLASH_BEACON)
        playBounce(startVal = 0.45f, startVel = -1.8f, wobbleTarget = 0f)
    }

    fun reactDizzy(impulseDeg: Float = 16f) {
        if (interactive) Tactile.tick(this)
        triggerReaction(Reaction.FLING_DIZZY)
        playBounce(startVal = 0.85f, startVel = -3.0f, wobbleTarget = impulseDeg)
    }

    fun reactStartled() {
        if (interactive) Tactile.tick(this)
        triggerReaction(Reaction.STARTLED)
        playBounce(startVal = 1.15f, startVel = -4.2f, wobbleTarget = -7f)
    }

    private fun triggerBlink() {
        if (!staticPreview && VisualTier.motionAllowed(context) && isAttachedToWindow) {
            blinking = true
            blinkProgress = 0f
            doubleBlinkPending = false
        }
    }

    private fun playBounce(startVal: Float, startVel: Float, wobbleTarget: Float) {
        if (staticPreview || !VisualTier.motionAllowed(context) || !isAttachedToWindow) {
            invalidate()
            return
        }
        val anim = springAnim ?: SpringAnimation(this, BounceProp, 0f).apply {
            spring = SpringForce(0f).apply {
                stiffness = 380f
                dampingRatio = 0.46f
            }
            springAnim = this
        }
        anim.setStartValue(startVal)
        anim.setStartVelocity(startVel)
        anim.animateToFinalPosition(0f)

        if (abs(wobbleTarget) > 0.1f) {
            val wob = wobbleSpring ?: SpringAnimation(this, WobbleProp, 0f).apply {
                spring = SpringForce(0f).apply {
                    stiffness = 260f
                    dampingRatio = 0.40f
                }
                wobbleSpring = this
            }
            wob.setStartValue(wobbleTarget)
            wob.animateToFinalPosition(0f)
        }

        lastFrameMs = SystemClock.uptimeMillis()
        removeCallbacks(frameRunnable)
        post(frameRunnable)
    }

    private fun resolveDarkSurface(): Boolean = when (surfaceTone) {
        SurfaceTone.DARK -> true
        SurfaceTone.LIGHT -> false
        SurfaceTone.AUTO -> LiquidGlassDrawable.isNight(context)
    }

    private fun resolveEffectiveMood(): Mood {
        val r = activeReaction
        if (r != null) {
            val now = SystemClock.uptimeMillis()
            if (now - reactionStartMs < reactionDurationMs) {
                return when (r) {
                    Reaction.TAP_HAPPY -> Mood.HAPPY
                    Reaction.DOUBLE_TAP_LOVE, Reaction.PET_BLISS -> Mood.LOVE
                    Reaction.SCROLL_CURIOUS -> Mood.CURIOUS
                    Reaction.FLING_DIZZY -> Mood.DIZZY
                    Reaction.SEARCH_THINK -> Mood.THINKING
                    Reaction.SMART_AHA -> Mood.SMART
                    Reaction.CELEBRATE, Reaction.WINK -> Mood.PROUD
                    Reaction.STARTLED -> Mood.STARTLED
                    Reaction.FLASH_BEACON, Reaction.NOD -> mood
                }
            }
        }
        return mood
    }

    private fun needsContinuousLoop(): Boolean {
        val em = resolveEffectiveMood()
        return em == Mood.FOCUS || em == Mood.JAMMING || em == Mood.CHARGING ||
            em == Mood.SLEEPY || em == Mood.THINKING || em == Mood.DIZZY ||
            em == Mood.LOVE || em == Mood.PROUD || em == Mood.SMART
    }

    private fun scheduleNextBlink() {
        removeCallbacks(blinkTriggerRunnable)
        if (!running) return
        val em = resolveEffectiveMood()
        if (em == Mood.CALM || em == Mood.CURIOUS || em == Mood.HAPPY || em == Mood.GUARDIAN || em == Mood.STARTLED) {
            postDelayed(blinkTriggerRunnable, 4200L)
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
            val activeReactionLive = activeReaction != null &&
                (lastFrameMs - reactionStartMs < reactionDurationMs)
            if (needsContinuousLoop() || blinking || activeReactionLive || beaconFlare > 0f) {
                post(frameRunnable)
            } else {
                scheduleNextBlink()
            }
        } else {
            blinking = false
            blinkFactor = 0f
            blinkProgress = 0f
            doubleBlinkPending = false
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
        removeCallbacks(longPressRunnable)
        running = false
        blinking = false
        doubleBlinkPending = false
        removeCallbacks(frameRunnable)
        removeCallbacks(blinkTriggerRunnable)
        springAnim?.cancel()
        springAnim = null
        wobbleSpring?.cancel()
        wobbleSpring = null
        bounceOffset = 0f
        wobbleDeg = 0f
        touchSquish = 0f
        activeReaction = null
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

    private fun fillSuperellipsePath(out: Path, cx: Float, cy: Float, rx: Float, ry: Float, exp: Float) {
        out.reset()
        val power = 2.0 / exp
        for (i in 0 until BODY_STEPS) {
            val theta = (2.0 * Math.PI * i) / BODY_STEPS
            val c = cos(theta)
            val s = sin(theta)
            val x = cx + (rx * sign(c) * abs(c).pow(power)).toFloat()
            val y = cy + (ry * sign(s) * abs(s).pow(power)).toFloat()
            if (i == 0) out.moveTo(x, y) else out.lineTo(x, y)
        }
        out.close()
    }

    private fun ensurePaths(bodyW: Float, bodyH: Float) {
        if (abs(lastBodyW - bodyW) < 0.2f && abs(lastBodyH - bodyH) < 0.2f && lastCircle == circleShape) {
            return
        }
        lastBodyW = bodyW
        lastBodyH = bodyH
        lastCircle = circleShape

        val exp = if (circleShape) 2.15f else 3.25f
        fillSuperellipsePath(bodyPath, 0f, 0f, bodyW * 0.5f, bodyH * 0.5f, exp)

        // Recessed OLED Visor (slightly shifted up to leave room for the speaker chin)
        val visorCY = -bodyH * 0.045f
        val visorRx = bodyW * (if (circleShape) 0.37f else 0.385f)
        val visorRy = bodyH * (if (circleShape) 0.345f else 0.34f)
        fillSuperellipsePath(visorPath, 0f, visorCY, visorRx, visorRy, if (circleShape) 2.3f else 3.5f)

        // Subtle diagonal frosted glass reflection across top-right of visor
        glarePath.reset()
        glarePath.moveTo(-visorRx * 0.15f, visorCY - visorRy * 1.05f)
        glarePath.lineTo(visorRx * 1.05f, visorCY - visorRy * 1.05f)
        glarePath.lineTo(visorRx * 1.05f, visorCY + visorRy * 0.18f)
        glarePath.close()
    }

    private fun ensureShaders(bodyW: Float, bodyH: Float, isDark: Boolean) {
        val w = bodyW.toInt()
        val h = bodyH.toInt()
        if (lastShadeW == w && lastShadeH == h && lastNight == isDark) return
        lastShadeW = w
        lastShadeH = h
        lastNight = isDark

        val halfH = bodyH * 0.5f
        val bodyColors = chassisColorsForTone(isDark)
        bodyPaint.shader = LinearGradient(
            0f, -halfH, 0f, halfH,
            bodyColors, floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        sheenPaint.shader = LinearGradient(
            0f, -halfH, 0f, 0f,
            if (isDark) 0x2CFFFFFF else 0x36FFFFFF,
            0x00FFFFFF,
            Shader.TileMode.CLAMP
        )

        val rimColors = if (isDark) {
            intArrayOf(0xAAFFFFFF.toInt(), 0x26FFFFFF, 0x32070B10)
        } else {
            intArrayOf(0xCCFFFFFF.toInt(), 0x34FFFFFF, 0x44101820)
        }
        rimPaint.shader = LinearGradient(
            -bodyW * 0.35f, -halfH, bodyW * 0.35f, halfH,
            rimColors, floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        // Brushed Titanium ear-nubs
        earCapPaint.shader = LinearGradient(
            0f, -bodyH * 0.22f, 0f, bodyH * 0.16f,
            intArrayOf(0xFFD5DDE3.toInt(), 0xFF9AA7B2.toInt(), 0xFF6F7D89.toInt()),
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        // Deep Obsidian OLED Visor
        visorPaint.shader = LinearGradient(
            0f, -bodyH * 0.38f, 0f, bodyH * 0.30f,
            0xFF10141B.toInt(), 0xFF1B212D.toInt(),
            Shader.TileMode.CLAMP
        )
    }

    private fun ensureHaloShader(radius: Float) {
        if (abs(lastHaloR - radius) < 0.25f && lastHaloColor == accentColor) return
        lastHaloR = radius
        lastHaloColor = accentColor
        val rgb = accentColor and 0x00FFFFFF
        haloPaint.shader = RadialGradient(
            0f, 0f, radius.coerceAtLeast(1f),
            intArrayOf(rgb or 0xA8000000.toInt(), rgb or 0x38000000, rgb),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )
    }

    private fun addFourPointSparkle(path: Path, cx: Float, cy: Float, r: Float) {
        val inner = r * 0.28f
        path.moveTo(cx, cy - r)
        path.quadTo(cx + inner * 0.35f, cy - inner * 0.35f, cx + r, cy)
        path.quadTo(cx + inner * 0.35f, cy + inner * 0.35f, cx, cy + r)
        path.quadTo(cx - inner * 0.35f, cy + inner * 0.35f, cx - r, cy)
        path.quadTo(cx - inner * 0.35f, cy - inner * 0.35f, cx, cy - r)
        path.close()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val availW = (width - paddingLeft - paddingRight).toFloat()
        val availH = (height - paddingTop - paddingBottom).toFloat()
        val size = min(availW, availH)
        if (size <= 2f) return

        val isDark = resolveDarkSurface()
        val em = resolveEffectiveMood()
        val cx = paddingLeft + availW * 0.5f
        val cy = paddingTop + availH * 0.5f

        val bodyW = size * (if (circleShape) 0.61f else 0.67f)
        val bodyH = size * (if (circleShape) 0.61f else 0.57f)
        ensurePaths(bodyW, bodyH)
        ensureShaders(bodyW, bodyH, isDark)

        val effLookX = (lookX + idleGlanceX).coerceIn(-1f, 1f)
        val effLookY = (lookY + idleGlanceY).coerceIn(-1f, 1f)

        // Motion offsets
        val bobY = when (em) {
            Mood.JAMMING -> -abs(sin(animPhase * 1.6f)) * size * 0.048f
            Mood.FOCUS -> sin(animPhase * 0.55f) * size * 0.018f
            Mood.LOVE, Mood.PROUD -> -abs(sin(animPhase * 1.4f)) * size * 0.028f - abs(bounceOffset) * size * 0.06f
            Mood.HAPPY -> -abs(bounceOffset) * size * 0.068f
            Mood.STARTLED -> -abs(bounceOffset) * size * 0.08f
            else -> -abs(bounceOffset) * size * 0.052f
        }
        val tiltDeg = wobbleDeg + when (em) {
            Mood.JAMMING -> sin(animPhase * 1.6f) * 5.2f
            Mood.CURIOUS -> (if (abs(scrollCuriousTilt) > 0.1f) scrollCuriousTilt else -5.5f) + effLookX * 3.5f
            Mood.THINKING -> 3.2f + sin(animPhase * 0.8f) * 1.2f
            Mood.DIZZY -> sin(animPhase * 3.5f) * 7.5f
            Mood.PROUD -> -3.5f + bounceOffset * 2.5f
            else -> bounceOffset * 3.2f
        }
        val squishScaleX = 1f + touchSquish * 0.075f + bounceOffset * 0.06f
        val squishScaleY = 1f - touchSquish * 0.085f - bounceOffset * 0.075f

        val bodyCenterY = cy + size * 0.085f + bobY
        val visorCY = -bodyH * 0.045f

        val eyeIvory = 0xFFF6F4EC.toInt()
        val eyeColor = when (em) {
            Mood.CHARGING -> 0xFFECFBF2.toInt()
            Mood.SMART -> 0xFFF2F6FF.toInt()
            else -> eyeIvory
        }
        eyePaint.color = eyeColor
        eyeStrokePaint.color = eyeColor
        mouthPaint.color = eyeColor
        glyphPaint.color = if (em == Mood.SLEEPY) 0xFFB8C0CC.toInt() else eyeColor
        beaconPaint.color = accentColor
        cheekPaint.color = accentColor
        detailAccentPaint.color = accentColor
        detailAccentPaint.style = Paint.Style.FILL

        val save = canvas.save()
        canvas.translate(cx, bodyCenterY)
        if (tiltDeg != 0f) canvas.rotate(tiltDeg)
        if (squishScaleX != 1f || squishScaleY != 1f) canvas.scale(squishScaleX, squishScaleY)

        // 1. Brushed Titanium Ear-Nubs (subtle 3D shift with horizontal gaze)
        val earShiftX = -effLookX * bodyW * 0.025f
        val earH = bodyH * 0.34f
        val earHalfH = earH * 0.5f
        val earProtrude = bodyW * 0.082f
        val earR = earProtrude * 0.72f
        val earTop = visorCY - earHalfH
        val earBot = visorCY + earHalfH
        val rimW = (size * 0.015f).coerceIn(0.6f * density, 1.3f * density)
        earRimPaint.strokeWidth = rimW

        // Left ear-nub
        val leftOuter = -bodyW * 0.5f - earProtrude + earShiftX
        earRect.set(leftOuter + earProtrude * 0.32f, earTop - 0.5f * density, -bodyW * 0.44f + earShiftX, earBot + 0.5f * density)
        canvas.drawRoundRect(earRect, earR, earR, earCollarPaint)
        earRect.set(leftOuter, earTop, -bodyW * 0.47f + earShiftX, earBot)
        canvas.drawRoundRect(earRect, earR, earR, earCapPaint)
        canvas.drawRoundRect(earRect, earR, earR, earRimPaint)

        // Right ear-nub
        val rightOuter = bodyW * 0.5f + earProtrude + earShiftX
        earRect.set(bodyW * 0.44f + earShiftX, earTop - 0.5f * density, rightOuter - earProtrude * 0.32f, earBot + 0.5f * density)
        canvas.drawRoundRect(earRect, earR, earR, earCollarPaint)
        earRect.set(bodyW * 0.47f + earShiftX, earTop, rightOuter, earBot)
        canvas.drawRoundRect(earRect, earR, earR, earCapPaint)
        canvas.drawRoundRect(earRect, earR, earR, earRimPaint)

        // 2. Connected Precision Antenna + Glowing Accent LED Beacon
        val antennaSway = when (em) {
            Mood.JAMMING -> sin(animPhase * 2.8f) * bodyW * 0.055f
            Mood.DIZZY -> sin(animPhase * 4.0f) * bodyW * 0.08f
            Mood.CURIOUS -> bodyW * 0.05f
            else -> effLookX * bodyW * 0.03f + bounceOffset * bodyW * 0.04f
        }
        val collarY = -bodyH * 0.49f
        val stalkLen = size * 0.145f + (if (em == Mood.STARTLED) size * 0.025f else 0f)
        val beaconX = antennaSway
        val beaconY = collarY - stalkLen
        val beaconPulse = when (em) {
            Mood.FOCUS -> 0.45f + 0.55f * sin(animPhase * 0.7f)
            Mood.CHARGING -> 0.45f + 0.55f * sin(animPhase * 2.1f)
            Mood.JAMMING -> 0.4f + 0.6f * sin(animPhase * 3.1f)
            Mood.LOVE, Mood.PROUD, Mood.SMART -> 0.75f + 0.25f * sin(animPhase * 2.0f)
            Mood.HAPPY -> 0.75f
            else -> 0.25f
        }
        val effectiveFlare = maxOf(beaconPulse, beaconFlare)

        // Antenna collar & stem
        val collarW = bodyW * 0.115f
        val collarH = size * 0.036f
        earRect.set(-collarW, collarY - collarH, collarW, collarY + collarH * 0.4f)
        canvas.drawRoundRect(earRect, collarH, collarH, earCollarPaint)
        earRect.set(-collarW * 0.76f, collarY - collarH * 1.1f, collarW * 0.76f, collarY + collarH * 0.1f)
        canvas.drawRoundRect(earRect, collarH, collarH, antennaBasePaint)
        antennaStemPaint.strokeWidth = (size * 0.030f).coerceIn(1.1f * density, 2.3f * density)
        canvas.drawLine(0f, collarY - collarH * 0.6f, beaconX, beaconY, antennaStemPaint)

        // Glowing LED Beacon Orb + Radial Halo + Specular Dot
        val beaconR = (size * 0.056f).coerceAtLeast(1.8f * density)
        val haloR = beaconR * (1.85f + 0.55f * effectiveFlare)
        if (em != Mood.SLEEPY) {
            ensureHaloShader(haloR)
            val hSave = canvas.save()
            canvas.translate(beaconX, beaconY)
            haloPaint.alpha = (110 + 135 * effectiveFlare).toInt().coerceIn(0, 255)
            canvas.drawCircle(0f, 0f, haloR, haloPaint)
            canvas.restoreToCount(hSave)
        }
        beaconPaint.alpha = if (em == Mood.SLEEPY) 145 else 248
        canvas.drawCircle(beaconX, beaconY, beaconR, beaconPaint)
        if (em != Mood.SLEEPY) {
            beaconSpecPaint.alpha = 210
            canvas.drawCircle(beaconX - beaconR * 0.30f, beaconY - beaconR * 0.30f, beaconR * 0.28f, beaconSpecPaint)
        }

        // 3. Outer Mineral Steel-Teal Chassis + Top Catchlight Sheen + Crisp Rim
        canvas.drawPath(bodyPath, bodyPaint)
        val clipSave = canvas.save()
        canvas.clipPath(bodyPath)
        bodyBounds.set(-bodyW * 0.5f, -bodyH * 0.5f, bodyW * 0.5f, 0f)
        canvas.drawRect(bodyBounds, sheenPaint)
        canvas.restoreToCount(clipSave)

        rimPaint.strokeWidth = (size * 0.022f).coerceIn(0.8f * density, 1.9f * density)
        canvas.drawPath(bodyPath, rimPaint)

        // Subtle chin micro-speaker grille & bezel sensor pinhole
        if (size >= 28f * density) {
            val spY = bodyH * 0.382f
            val dotR = (size * 0.012f).coerceIn(0.65f * density, 1.4f * density)
            val stepX = dotR * 3.3f
            speakerDotPaint.alpha = 185
            for (row in 0..1) {
                val count = if (row == 0) 5 else 4
                val ry = spY + (row - 0.5f) * dotR * 2.8f
                val startX = -((count - 1) * stepX) * 0.5f
                for (i in 0 until count) {
                    canvas.drawCircle(startX + i * stepX, ry, dotR, speakerDotPaint)
                }
            }
            if (size >= 40f * density) {
                speakerDotPaint.alpha = 140
                canvas.drawCircle(bodyW * 0.34f, bodyH * 0.36f, dotR * 1.15f, speakerDotPaint)
            }
        }

        // 4. Recessed Dark Obsidian OLED Visor + Glass Glare
        canvas.drawPath(visorPath, visorPaint)
        visorBevelPaint.strokeWidth = (size * 0.022f).coerceIn(0.8f * density, 1.8f * density)
        canvas.drawPath(visorPath, visorBevelPaint)
        visorRimPaint.strokeWidth = (size * 0.012f).coerceIn(0.5f * density, 1.1f * density)
        canvas.drawPath(visorPath, visorRimPaint)

        val visorClip = canvas.save()
        canvas.clipPath(visorPath)
        canvas.drawPath(glarePath, visorGlarePaint)

        // 5. Expressive Smart & Cute OLED Face inside Visor
        val visorW = bodyW * 0.74f
        val visorH = bodyH * 0.67f
        val eyeSpan = visorW * 0.245f
        val eyeY = visorCY - visorH * 0.045f + effLookY * visorH * 0.075f
        val gazeDx = effLookX * visorW * 0.085f
        val eyeW = visorW * 0.095f
        val eyeH = visorH * 0.17f * (1f - blinkFactor * 0.86f)
        val strokeW = (size * 0.036f).coerceIn(1.2f * density, 2.9f * density)
        eyeStrokePaint.strokeWidth = strokeW
        mouthPaint.strokeWidth = strokeW * 0.84f
        glyphPaint.strokeWidth = strokeW * 0.68f

        // Soft ambient eye glow (Rich/Balanced tiers)
        if (em != Mood.SLEEPY && size >= 30f * density) {
            eyeGlowPaint.color = eyeColor
            eyeGlowPaint.alpha = 20
            canvas.drawCircle(-eyeSpan + gazeDx, eyeY, eyeW * 2.0f, eyeGlowPaint)
            canvas.drawCircle(eyeSpan + gazeDx, eyeY, eyeW * 2.0f, eyeGlowPaint)
        }

        // Rosy blush cheeks
        val showBlush = em == Mood.CALM || em == Mood.HAPPY || em == Mood.LOVE ||
            em == Mood.JAMMING || em == Mood.CHARGING || em == Mood.PROUD
        if (showBlush) {
            cheekPaint.alpha = when (em) {
                Mood.LOVE -> 125
                Mood.HAPPY, Mood.PROUD -> 92
                Mood.JAMMING, Mood.CHARGING -> 78
                else -> 44
            }
            val cheekR = visorW * 0.078f
            val cheekY = eyeY + visorH * 0.18f
            canvas.drawOval(
                -eyeSpan * 1.42f + gazeDx - cheekR * 1.25f, cheekY - cheekR * 0.75f,
                -eyeSpan * 1.42f + gazeDx + cheekR * 1.25f, cheekY + cheekR * 0.75f,
                cheekPaint
            )
            canvas.drawOval(
                eyeSpan * 1.42f + gazeDx - cheekR * 1.25f, cheekY - cheekR * 0.75f,
                eyeSpan * 1.42f + gazeDx + cheekR * 1.25f, cheekY + cheekR * 0.75f,
                cheekPaint
            )
        }

        when (em) {
            Mood.HAPPY -> {
                val arcW = eyeW * 1.32f
                val arcH = visorH * 0.12f * (1f - blinkFactor * 0.6f)
                eyePathL.reset()
                eyePathL.moveTo(-eyeSpan - arcW, eyeY + arcH * 0.35f)
                eyePathL.quadTo(-eyeSpan, eyeY - arcH, -eyeSpan + arcW, eyeY + arcH * 0.35f)
                eyePathR.reset()
                eyePathR.moveTo(eyeSpan - arcW, eyeY + arcH * 0.35f)
                eyePathR.quadTo(eyeSpan, eyeY - arcH, eyeSpan + arcW, eyeY + arcH * 0.35f)
                canvas.drawPath(eyePathL, eyeStrokePaint)
                canvas.drawPath(eyePathR, eyeStrokePaint)
            }
            Mood.LOVE -> {
                // Cozy blissful glowing heart / squint arcs + floating accent mini-heart
                val arcW = eyeW * 1.36f
                val arcH = visorH * 0.13f
                eyePathL.reset()
                eyePathL.moveTo(-eyeSpan - arcW, eyeY + arcH * 0.4f)
                eyePathL.quadTo(-eyeSpan, eyeY - arcH * 1.1f, -eyeSpan + arcW, eyeY + arcH * 0.4f)
                eyePathR.reset()
                eyePathR.moveTo(eyeSpan - arcW, eyeY + arcH * 0.4f)
                eyePathR.quadTo(eyeSpan, eyeY - arcH * 1.1f, eyeSpan + arcW, eyeY + arcH * 0.4f)
                canvas.drawPath(eyePathL, eyeStrokePaint)
                canvas.drawPath(eyePathR, eyeStrokePaint)
                if (size >= 28f * density) {
                    val drift = 0.5f + 0.5f * sin(animPhase * 2.2f)
                    val hx = visorW * 0.33f
                    val hy = visorCY - visorH * 0.25f - drift * 1.8f * density
                    val hr = visorW * 0.055f
                    detailAccentPaint.alpha = 235
                    glyphPath.reset()
                    glyphPath.moveTo(hx, hy + hr * 0.9f)
                    glyphPath.cubicTo(hx - hr * 1.8f, hy - hr * 0.3f, hx - hr * 0.9f, hy - hr * 1.4f, hx, hy - hr * 0.4f)
                    glyphPath.cubicTo(hx + hr * 0.9f, hy - hr * 1.4f, hx + hr * 1.8f, hy - hr * 0.3f, hx, hy + hr * 0.9f)
                    glyphPath.close()
                    canvas.drawPath(glyphPath, detailAccentPaint)
                }
            }
            Mood.SLEEPY -> {
                val arcW = eyeW * 1.25f
                val arcH = visorH * 0.085f
                eyePathL.reset()
                eyePathL.moveTo(-eyeSpan - arcW, eyeY)
                eyePathL.quadTo(-eyeSpan, eyeY + arcH, -eyeSpan + arcW, eyeY)
                eyePathR.reset()
                eyePathR.moveTo(eyeSpan - arcW, eyeY)
                eyePathR.quadTo(eyeSpan, eyeY + arcH, eyeSpan + arcW, eyeY)
                canvas.drawPath(eyePathL, eyeStrokePaint)
                canvas.drawPath(eyePathR, eyeStrokePaint)

                if (size >= 30f * density) {
                    val drift = 0.5f + 0.5f * sin(animPhase * 0.9f)
                    val zx = visorW * 0.27f
                    val zy = visorCY - visorH * 0.24f - drift * 1.8f * density
                    val zs = visorW * 0.065f
                    glyphPaint.alpha = (155 + 80 * drift).toInt().coerceIn(0, 255)
                    glyphPath.reset()
                    glyphPath.moveTo(zx - zs, zy - zs)
                    glyphPath.lineTo(zx + zs, zy - zs)
                    glyphPath.lineTo(zx - zs, zy + zs)
                    glyphPath.lineTo(zx + zs, zy + zs)
                    canvas.drawPath(glyphPath, glyphPaint)
                }
            }
            Mood.FOCUS -> {
                // Smart concentrated visor brow bar + half-lidded eyes (from Nano Banana FOCUS thumbnail)
                val barL = -eyeSpan + gazeDx * 0.4f - eyeW * 1.4f
                val barR = eyeSpan + gazeDx * 0.4f + eyeW * 1.4f
                val browY = eyeY - visorH * 0.08f
                canvas.drawLine(barL, browY, barR, browY, eyeStrokePaint)

                val halfH = visorH * 0.085f
                eyeRect.set(-eyeSpan + gazeDx - eyeW, browY, -eyeSpan + gazeDx + eyeW, browY + halfH * 1.35f)
                canvas.drawRoundRect(eyeRect, eyeW * 0.55f, eyeW * 0.55f, eyePaint)
                eyeRect.set(eyeSpan + gazeDx - eyeW, browY, eyeSpan + gazeDx + eyeW, browY + halfH * 1.35f)
                canvas.drawRoundRect(eyeRect, eyeW * 0.55f, eyeW * 0.55f, eyePaint)
            }
            Mood.CURIOUS -> {
                // Asymmetric O o eyes + cute '?' glyph (from Nano Banana CURIOUS thumbnail)
                val bigR = eyeW * 1.32f
                val smallR = eyeW * 0.72f
                eyeStrokePaint.strokeWidth = strokeW * 0.92f
                canvas.drawCircle(-eyeSpan + gazeDx, eyeY, bigR, eyeStrokePaint)
                canvas.drawCircle(eyeSpan + gazeDx, eyeY + visorH * 0.015f, smallR, eyePaint)
                if (size >= 28f * density) {
                    val qx = visorW * 0.30f
                    val qy = visorCY - visorH * 0.22f
                    val qs = visorW * 0.055f
                    glyphPaint.alpha = 225
                    glyphPath.reset()
                    glyphPath.moveTo(qx - qs * 0.7f, qy - qs * 0.5f)
                    glyphPath.cubicTo(qx - qs * 0.7f, qy - qs * 1.4f, qx + qs, qy - qs * 1.4f, qx + qs * 0.6f, qy - qs * 0.3f)
                    glyphPath.quadTo(qx + qs * 0.2f, qy + qs * 0.2f, qx, qy + qs * 0.45f)
                    canvas.drawPath(glyphPath, glyphPaint)
                    canvas.drawCircle(qx, qy + qs * 1.05f, qs * 0.22f, eyePaint)
                }
            }
            Mood.SMART -> {
                // Smart spectacles/visor lenses + glowing eyes + genius sparkle
                val eyeCorner = eyeW
                eyeRect.set(-eyeSpan + gazeDx - eyeW * 0.88f, eyeY - eyeH * 0.86f, -eyeSpan + gazeDx + eyeW * 0.88f, eyeY + eyeH * 0.86f)
                canvas.drawRoundRect(eyeRect, eyeCorner, eyeCorner, eyePaint)
                eyeRect.set(eyeSpan + gazeDx - eyeW * 0.88f, eyeY - eyeH * 0.86f, eyeSpan + gazeDx + eyeW * 0.88f, eyeY + eyeH * 0.86f)
                canvas.drawRoundRect(eyeRect, eyeCorner, eyeCorner, eyePaint)

                // Sleek bridge & spectacle frames
                val frameW = eyeW * 1.55f
                val frameH = visorH * 0.20f
                glyphPaint.alpha = 215
                eyeRect.set(-eyeSpan + gazeDx - frameW, eyeY - frameH, -eyeSpan + gazeDx + frameW, eyeY + frameH)
                canvas.drawRoundRect(eyeRect, eyeW * 0.75f, eyeW * 0.75f, glyphPaint)
                eyeRect.set(eyeSpan + gazeDx - frameW, eyeY - frameH, eyeSpan + gazeDx + frameW, eyeY + frameH)
                canvas.drawRoundRect(eyeRect, eyeW * 0.75f, eyeW * 0.75f, glyphPaint)
                canvas.drawLine(-eyeSpan + gazeDx + frameW, eyeY - frameH * 0.15f, eyeSpan + gazeDx - frameW, eyeY - frameH * 0.15f, glyphPaint)

                if (size >= 28f * density) {
                    detailAccentPaint.alpha = 240
                    sparklePath.reset()
                    addFourPointSparkle(sparklePath, visorW * 0.33f, visorCY - visorH * 0.24f, visorW * 0.068f)
                    canvas.drawPath(sparklePath, detailAccentPaint)
                }
            }
            Mood.THINKING -> {
                // Upward-looking eyes + 3 animated pulsing thinking dots
                val upY = eyeY - visorH * 0.06f
                val cornerR = eyeW
                eyeRect.set(-eyeSpan + gazeDx - eyeW * 0.9f, upY - eyeH * 0.8f, -eyeSpan + gazeDx + eyeW * 0.9f, upY + eyeH * 0.8f)
                canvas.drawRoundRect(eyeRect, cornerR, cornerR, eyePaint)
                eyeRect.set(eyeSpan + gazeDx - eyeW * 0.9f, upY - eyeH * 0.8f, eyeSpan + gazeDx + eyeW * 0.9f, upY + eyeH * 0.8f)
                canvas.drawRoundRect(eyeRect, cornerR, cornerR, eyePaint)

                if (size >= 24f * density) {
                    val dotY = visorCY + visorH * 0.21f
                    val dotR = visorW * 0.032f
                    for (i in -1..1) {
                        val pulse = 0.5f + 0.5f * sin(animPhase * 2.4f - i * 0.9f)
                        detailAccentPaint.alpha = (110 + 140 * pulse).toInt().coerceIn(0, 255)
                        canvas.drawCircle(i * visorW * 0.10f, dotY - pulse * density, dotR * (0.85f + 0.3f * pulse), detailAccentPaint)
                    }
                }
            }
            Mood.PROUD -> {
                // Joyful wink (^ left eye + bright sparkling right eye) + star sparkle
                val arcW = eyeW * 1.25f
                val arcH = visorH * 0.105f
                eyePathL.reset()
                eyePathL.moveTo(-eyeSpan - arcW, eyeY + arcH * 0.35f)
                eyePathL.quadTo(-eyeSpan, eyeY - arcH, -eyeSpan + arcW, eyeY + arcH * 0.35f)
                canvas.drawPath(eyePathL, eyeStrokePaint)

                eyeRect.set(eyeSpan + gazeDx - eyeW, eyeY - eyeH, eyeSpan + gazeDx + eyeW, eyeY + eyeH)
                canvas.drawRoundRect(eyeRect, eyeW, eyeW, eyePaint)

                if (size >= 28f * density) {
                    sparklePath.reset()
                    addFourPointSparkle(sparklePath, eyeSpan + gazeDx - eyeW * 0.22f, eyeY - eyeH * 0.25f, eyeW * 0.45f)
                    sparklePaint.color = 0xFF141820.toInt()
                    canvas.drawPath(sparklePath, sparklePaint)

                    detailAccentPaint.alpha = 240
                    sparklePath.reset()
                    addFourPointSparkle(sparklePath, -visorW * 0.32f, visorCY - visorH * 0.24f, visorW * 0.062f)
                    canvas.drawPath(sparklePath, detailAccentPaint)
                }
            }
            Mood.DIZZY -> {
                // Cute spinning spiral / swirl eyes
                val r = eyeW * 1.15f
                val spin = animPhase * 3.0f
                val dxL = cos(spin) * r * 0.25f
                val dyL = sin(spin) * r * 0.25f
                canvas.drawCircle(-eyeSpan, eyeY, r, eyeStrokePaint)
                canvas.drawCircle(-eyeSpan + dxL, eyeY + dyL, r * 0.36f, eyePaint)
                canvas.drawCircle(eyeSpan, eyeY, r, eyeStrokePaint)
                canvas.drawCircle(eyeSpan - dxL, eyeY - dyL, r * 0.36f, eyePaint)
            }
            Mood.STARTLED -> {
                // Big wide O O surprised eyes with tiny inner pupils
                val bigR = eyeW * 1.38f
                canvas.drawCircle(-eyeSpan + gazeDx, eyeY, bigR, eyePaint)
                canvas.drawCircle(eyeSpan + gazeDx, eyeY, bigR, eyePaint)
                sparklePaint.color = 0xFF12161E.toInt()
                canvas.drawCircle(-eyeSpan + gazeDx, eyeY, bigR * 0.35f, sparklePaint)
                canvas.drawCircle(eyeSpan + gazeDx, eyeY, bigR * 0.35f, sparklePaint)
            }
            Mood.CALM,
            Mood.JAMMING,
            Mood.CHARGING,
            Mood.GUARDIAN -> {
                val cornerR = eyeW
                val hScale = if (em == Mood.JAMMING) 0.85f + 0.18f * abs(sin(animPhase * 2.2f)) else 1f
                eyeRect.set(-eyeSpan + gazeDx - eyeW, eyeY - eyeH * hScale, -eyeSpan + gazeDx + eyeW, eyeY + eyeH * hScale)
                canvas.drawRoundRect(eyeRect, cornerR, cornerR, eyePaint)
                eyeRect.set(eyeSpan + gazeDx - eyeW, eyeY - eyeH * hScale, eyeSpan + gazeDx + eyeW, eyeY + eyeH * hScale)
                canvas.drawRoundRect(eyeRect, cornerR, cornerR, eyePaint)

                // Cute Nano Banana eye catchlight sparkles
                if (blinkFactor < 0.35f && size >= 28f * density) {
                    sparklePaint.color = 0xFFFFFFFF.toInt()
                    val spR = eyeW * 0.34f
                    canvas.drawCircle(-eyeSpan + gazeDx + eyeW * 0.26f, eyeY - eyeH * 0.34f, spR, sparklePaint)
                    canvas.drawCircle(eyeSpan + gazeDx + eyeW * 0.26f, eyeY - eyeH * 0.34f, spR, sparklePaint)
                }

                if (em == Mood.GUARDIAN) {
                    val browY = eyeY - eyeH * 1.15f
                    detailAccentPaint.alpha = 220
                    detailAccentPaint.strokeWidth = strokeW * 0.72f
                    detailAccentPaint.style = Paint.Style.STROKE
                    detailAccentPaint.strokeCap = Paint.Cap.ROUND
                    canvas.drawLine(-eyeSpan - eyeW * 1.1f, browY - visorH * 0.05f, -eyeSpan + eyeW * 0.9f, browY + visorH * 0.05f, detailAccentPaint)
                    canvas.drawLine(eyeSpan + eyeW * 1.1f, browY - visorH * 0.05f, eyeSpan - eyeW * 0.9f, browY + visorH * 0.05f, detailAccentPaint)
                    detailAccentPaint.style = Paint.Style.FILL
                }

                if (em == Mood.CHARGING && size >= 28f * density) {
                    // Crisp micro lightning bolt badge at top center of visor
                    val bx = 0f
                    val by = visorCY - visorH * 0.26f
                    val bs = visorW * 0.052f
                    detailAccentPaint.alpha = 240
                    glyphPath.reset()
                    glyphPath.moveTo(bx + bs * 0.35f, by - bs)
                    glyphPath.lineTo(bx - bs * 0.65f, by + bs * 0.1f)
                    glyphPath.lineTo(bx + bs * 0.08f, by + bs * 0.1f)
                    glyphPath.lineTo(bx - bs * 0.35f, by + bs)
                    glyphPath.lineTo(bx + bs * 0.65f, by - bs * 0.1f)
                    glyphPath.lineTo(bx - bs * 0.08f, by - bs * 0.1f)
                    glyphPath.close()
                    canvas.drawPath(glyphPath, detailAccentPaint)
                }

                if (em == Mood.JAMMING && size >= 32f * density) {
                    // Animated 3-bar mini equalizer on left corner of visor
                    detailAccentPaint.alpha = 220
                    detailAccentPaint.style = Paint.Style.STROKE
                    detailAccentPaint.strokeCap = Paint.Cap.ROUND
                    val eqX = -visorW * 0.31f
                    val eqBaseY = visorCY - visorH * 0.17f
                    val barW = visorW * 0.025f
                    detailAccentPaint.strokeWidth = barW
                    for (b in 0..2) {
                        val bh = visorH * (0.045f + 0.06f * abs(sin(animPhase * 2.8f + b * 1.1f)))
                        val bx = eqX + b * barW * 1.7f
                        canvas.drawLine(bx, eqBaseY, bx, eqBaseY - bh, detailAccentPaint)
                    }
                    detailAccentPaint.style = Paint.Style.FILL
                }
            }
        }

        // 6. Mouth expression (visible down to 22dp cleanly; skipped in THINKING where animated dots occupy chin)
        if (size >= 22f * density && em != Mood.THINKING) {
            mouthPaint.alpha = if (em == Mood.SLEEPY) 135 else 230
            val mouthY = eyeY + visorH * 0.21f
            when (em) {
                Mood.CURIOUS, Mood.STARTLED -> {
                    mouthPaint.style = Paint.Style.FILL
                    canvas.drawCircle(gazeDx * 0.45f, mouthY, visorW * (if (em == Mood.STARTLED) 0.045f else 0.032f), mouthPaint)
                    mouthPaint.style = Paint.Style.STROKE
                }
                Mood.DIZZY -> {
                    val mw = visorW * 0.11f
                    val md = visorH * 0.045f
                    mouthPath.reset()
                    mouthPath.moveTo(-mw, mouthY)
                    mouthPath.quadTo(-mw * 0.5f, mouthY - md, 0f, mouthY)
                    mouthPath.quadTo(mw * 0.5f, mouthY + md, mw, mouthY)
                    canvas.drawPath(mouthPath, mouthPaint)
                }
                Mood.GUARDIAN, Mood.FOCUS, Mood.SLEEPY -> {
                    val mw = visorW * 0.085f
                    canvas.drawLine(-mw + gazeDx * 0.25f, mouthY, mw + gazeDx * 0.25f, mouthY, mouthPaint)
                }
                else -> {
                    val mw = visorW * (if (em == Mood.HAPPY || em == Mood.LOVE || em == Mood.PROUD) 0.125f else 0.105f)
                    val md = visorH * (if (em == Mood.HAPPY || em == Mood.LOVE || em == Mood.PROUD) 0.085f else 0.065f)
                    mouthPath.reset()
                    mouthPath.moveTo(-mw + gazeDx * 0.35f, mouthY - md * 0.25f)
                    mouthPath.quadTo(gazeDx * 0.35f, mouthY + md, mw + gazeDx * 0.35f, mouthY - md * 0.25f)
                    canvas.drawPath(mouthPath, mouthPaint)
                }
            }
        }

        canvas.restoreToCount(visorClip)
        canvas.restoreToCount(save)
    }

    @androidx.annotation.VisibleForTesting
    internal fun chassisColorsForTone(isDark: Boolean): IntArray = if (isDark) {
        intArrayOf(0xFF6B8495.toInt(), 0xFF4C6373.toInt(), 0xFF334553.toInt())
    } else {
        intArrayOf(0xFF627B8B.toInt(), 0xFF455C6C.toInt(), 0xFF2F414E.toInt())
    }

    private companion object {
        const val BODY_STEPS = 56
    }
}
