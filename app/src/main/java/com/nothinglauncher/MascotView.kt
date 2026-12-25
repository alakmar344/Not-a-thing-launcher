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
        STARTLED,
        HELPING,
        EXCITED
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
        NOD,
        GREET_WAVE,
        HELPING_PULSE,
        CHEEK_BLUSH
    }

    enum class IdleBeat {
        GLANCE,
        EAR_WIGGLE,
        STRETCH,
        RADAR_PING,
        COZY_DOZE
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

    var finish: NothingPrefs.PipFinish = NothingPrefs.PipFinish.STEEL
        set(value) {
            if (field != value) {
                field = value
                lastShadeW = -1
                invalidate()
            }
        }

    var flair: NothingPrefs.PipFlair = NothingPrefs.PipFlair.BEACON
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    var accentColor: Int = AccentTheme.accentColor(context)
        set(value) {
            if (field != value) {
                field = value
                beaconPaint.color = value
                haloPaint.color = value
                haloRingPaint.color = value
                cheekPaint.color = value
                lastHaloR = -1f
                lastCheekR = -1f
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

    var ambientIdleEnabled: Boolean = true
        set(value) {
            if (field != value) {
                field = value
                if (!value) {
                    cozyDoze = false
                    idleGlanceX = 0f
                    idleGlanceY = 0f
                    earWiggleTimer = 0f
                    blinking = false
                    blinkFactor = 0f
                    blinkProgress = 0f
                }
                updateAnimationLoop()
                invalidate()
            }
        }

    var groundedShadow: Boolean = false
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    /** Normalized carry/drag elevation (`0..1`), reveals tiny playful feet & shrinks dock shadow. */
    var liftFactor: Float = 0f
        set(value) {
            val v = value.coerceIn(0f, 1f)
            if (field != v) {
                field = v
                if (v > 0.05f) wakeFromDoze()
                updateAnimationLoop()
                invalidate()
            }
        }

    /** Continuous horizontal velocity tilt (`-16..16` deg), smoothly damped in the animation loop. */
    var windLeanDeg: Float = 0f
        set(value) {
            val v = value.coerceIn(-18f, 18f)
            if (field != v) {
                antennaLagVel += (field - v) * 4.5f
                field = v
                updateAnimationLoop()
                invalidate()
            }
        }

    /** Screen/folder edge-peek posture: `-1` = left bezel, `+1` = right bezel, `0` = normal stage. */
    var edgePeekSide: Int = 0
        set(value) {
            val v = value.coerceIn(-1, 1)
            if (field != v) {
                field = v
                invalidate()
            }
        }

    var edgePeekAmount: Float = 0f
        set(value) {
            val v = value.coerceIn(0f, 1f)
            if (field != v) {
                field = v
                invalidate()
            }
        }

    /** Normalized gaze offset (-1..1). */
    var lookX: Float = 0f
        set(value) {
            val v = value.coerceIn(-1f, 1f)
            if (field != v) {
                field = v
                onLookTargetChanged()
            }
        }
    var lookY: Float = 0f
        set(value) {
            val v = value.coerceIn(-1f, 1f)
            if (field != v) {
                field = v
                onLookTargetChanged()
            }
        }

    private fun onLookTargetChanged() {
        if (staticPreview || !running || !VisualTier.motionAllowed(context) || isInEditMode) {
            renderLookX = (lookX + idleGlanceX).coerceIn(-1f, 1f)
            renderLookY = (lookY + idleGlanceY).coerceIn(-1f, 1f)
            invalidate()
        } else {
            lastFrameMs = SystemClock.uptimeMillis()
            removeCallbacks(frameRunnable)
            post(frameRunnable)
        }
    }

    var onMascotTap: (() -> Unit)? = null
    var onMascotDoubleTap: (() -> Unit)? = null
    var onMascotLongPress: (() -> Unit)? = null
    var onAntennaTap: (() -> Unit)? = null
    var onMascotReaction: ((Reaction) -> Unit)? = null
    var onIdleBeat: ((IdleBeat) -> Unit)? = null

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
        color = 0x3AFFFFFF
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
    private val haloRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        color = accentColor
    }
    private val sproutPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF64B481.toInt() }
    private val sproutDarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF3E845A.toInt() }
    private val cheekPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accentColor }
    private val glyphPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val detailAccentPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val pawPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF06080D.toInt() }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

    // Pre-allocated Paths & RectFs
    private val bodyPath = Path()
    private val visorPath = Path()
    private val glarePath = Path()
    private val mouthPath = Path()
    private val eyePathL = Path()
    private val eyePathR = Path()
    private val glyphPath = Path()
    private val sparklePath = Path()
    private val particlePath = Path()
    private val sproutPathL = Path()
    private val sproutPathR = Path()
    private val antennaPath = Path()
    private val bodyBounds = RectF()
    private val eyeRect = RectF()
    private val earRect = RectF()
    private val shadowRect = RectF()
    private val tmpScreenLoc = IntArray(2)

    // Pre-allocated Particle Pool (zero allocations in onDraw)
    private val pActive = BooleanArray(MAX_PARTICLES)
    private val pKind = IntArray(MAX_PARTICLES)
    private val pX = FloatArray(MAX_PARTICLES)
    private val pY = FloatArray(MAX_PARTICLES)
    private val pVx = FloatArray(MAX_PARTICLES)
    private val pVy = FloatArray(MAX_PARTICLES)
    private val pAge = FloatArray(MAX_PARTICLES)
    private val pMaxAge = FloatArray(MAX_PARTICLES)
    private val pColor = IntArray(MAX_PARTICLES)
    private var ambientParticleTimer = 0f

    private var lastBodyW = -1f
    private var lastBodyH = -1f
    private var lastCircle = false
    private var lastShadeW = -1
    private var lastShadeH = -1
    private var lastNight = false
    private var lastFinish = NothingPrefs.PipFinish.STEEL
    private var lastHaloR = -1f
    private var lastHaloColor = 0
    private var lastCheekR = -1f
    private var lastCheekColor = 0

    // Motion & expression state
    private var blinkFactor = 0f
    private var doubleBlinkPending = false
    private var animPhase = 0f
    private var bounceOffset = 0f
    private var wobbleDeg = 0f
    private var spinDeg = 0f
    private var touchSquish = 0f
    private var antennaLagDeg = 0f
    private var antennaLagVel = 0f
    private var lastTotalTiltDeg = 0f
    private var earWiggleL = 0f
    private var earWiggleR = 0f
    private var earWiggleTimer = 0f
    private var idleGlanceX = 0f
    private var idleGlanceY = 0f
    private var renderLookX = 0f
    private var renderLookY = 0f
    private var waveFactor = 0f
    private var idleTickCount = 0
    private var lastInteractionMs = SystemClock.uptimeMillis()
    private var nextIdleTickAtMs = SystemClock.uptimeMillis() + IDLE_BLINK_INTERVAL_MS
    private var cozyDoze = false

    private var activeReaction: Reaction? = null
    private var reactionStartMs = 0L
    private var reactionDurationMs = 0L
    private var beaconFlare = 0f
    private var scrollCuriousTilt = 0f

    private var springAnim: SpringAnimation? = null
    private var wobbleSpring: SpringAnimation? = null
    private var flipSpring: SpringAnimation? = null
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
    private var downOnAntenna = false
    private var movedPastSlop = false
    private var petTravelPx = 0f
    private var petTriggered = false
    private var flingTriggered = false
    private var longPressHandled = false
    private var tapComboCount = 0
    private var lastTapMs = 0L

    private object SpinProp : FloatPropertyCompat<MascotView>("mascotSpin") {
        override fun getValue(v: MascotView): Float = v.spinDeg
        override fun setValue(v: MascotView, value: Float) {
            v.spinDeg = value
            v.invalidate()
        }
    }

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
                beaconFlare = (beaconFlare - dt * 1.35f).coerceAtLeast(0f)
            }

            if (abs(windLeanDeg) > 0.08f) {
                windLeanDeg *= (1f - (dt * 7.5f).coerceAtMost(0.85f))
                if (abs(windLeanDeg) <= 0.08f) windLeanDeg = 0f
            } else {
                windLeanDeg = 0f
            }

            if (earWiggleTimer > 0f) {
                earWiggleTimer = (earWiggleTimer - dt).coerceAtLeast(0f)
                val wave = sin((0.65f - earWiggleTimer) * 26f)
                earWiggleL = wave * 0.85f
                earWiggleR = -wave * 0.85f
                if (earWiggleTimer == 0f) {
                    earWiggleL = 0f
                    earWiggleR = 0f
                }
            }

            // Secondary antenna whip spring ODE
            if (abs(antennaLagDeg) > 0.05f || abs(antennaLagVel) > 0.05f) {
                val accel = -145f * antennaLagDeg - 13.5f * antennaLagVel
                antennaLagVel += accel * dt
                antennaLagDeg = (antennaLagDeg + antennaLagVel * dt).coerceIn(-34f, 34f)
            } else {
                antennaLagDeg = 0f
                antennaLagVel = 0f
            }

            // Smooth gaze easing (zero sudden eye teleports)
            val targetLookX = (lookX + idleGlanceX).coerceIn(-1f, 1f)
            val targetLookY = (lookY + idleGlanceY).coerceIn(-1f, 1f)
            val gazeLerp = (dt * 15f).coerceAtMost(1f)
            renderLookX += (targetLookX - renderLookX) * gazeLerp
            renderLookY += (targetLookY - renderLookY) * gazeLerp
            if (abs(targetLookX - renderLookX) < 0.008f) renderLookX = targetLookX
            if (abs(targetLookY - renderLookY) < 0.008f) renderLookY = targetLookY

            val hasLiveParticles = updateParticles(dt)
            val reactionActive = activeReaction != null && (now - reactionStartMs < reactionDurationMs)
            if (activeReaction != null && !reactionActive) {
                activeReaction = null
                scrollCuriousTilt = 0f
                idleGlanceX = 0f
                idleGlanceY = 0f
            }

            val wantsWave = reactionActive && (
                activeReaction == Reaction.GREET_WAVE ||
                    activeReaction == Reaction.CELEBRATE ||
                    activeReaction == Reaction.DOUBLE_TAP_LOVE
                ) || resolveEffectiveMood() == Mood.EXCITED
            val targetWave = if (wantsWave) 1f else 0f
            waveFactor += (targetWave - waveFactor) * (dt * 10f).coerceAtMost(1f)
            if (abs(targetWave - waveFactor) < 0.01f) waveFactor = targetWave

            val em = resolveEffectiveMood()
            if (ambientIdleEnabled && !blinking && now >= nextIdleTickAtMs && isIdleBlinkMood(em)) {
                triggerIdleBeatAndBlink(now)
            }

            // Re-check visibility/alpha inside the runnable so occluded or faded hosts drop straight to 0 fps.
            val parentAlpha = (parent as? View)?.alpha ?: 1f
            if (!HomeSurfaceVisibility.isActive(this@MascotView) || alpha <= 0.01f || parentAlpha <= 0.01f) {
                running = false
                blinking = false
                blinkFactor = 0f
                blinkProgress = 0f
                doubleBlinkPending = false
                return
            }

            val continuous = needsContinuousLoop()
            val hasDynamicPhase = continuous || reactionActive || beaconFlare > 0f || liftFactor > 0.02f
            if (hasDynamicPhase) {
                animPhase = (animPhase + dt * 2.6f) % (Math.PI.toFloat() * 200f)
                if (ambientIdleEnabled) spawnAmbientLoopParticles(em, dt)
            }

            invalidate()
            val gazeMoving = abs(targetLookX - renderLookX) > 0.008f || abs(targetLookY - renderLookY) > 0.008f
            val activeMotion = blinking || reactionActive || beaconFlare > 0f ||
                hasLiveParticles || earWiggleTimer > 0f || liftFactor > 0.02f ||
                abs(windLeanDeg) > 0.1f || abs(antennaLagDeg) > 0.1f || abs(antennaLagVel) > 0.2f ||
                gazeMoving || waveFactor > 0.01f
            when {
                activeMotion -> postDelayed(this, 32L)
                continuous -> postDelayed(this, 100L) // Calm 10 fps only while actively jamming/dizzy/excited
                else -> scheduleNextBlink() // True 0 fps resting idle!
            }
        }
    }

    private val blinkTriggerRunnable = Runnable {
        if (!running || blinking) return@Runnable
        triggerIdleBeatAndBlink(SystemClock.uptimeMillis())
        lastFrameMs = SystemClock.uptimeMillis()
        removeCallbacks(frameRunnable)
        post(frameRunnable)
    }

    private fun triggerIdleBeatAndBlink(now: Long) {
        blinking = true
        blinkProgress = 0f
        idleTickCount++
        doubleBlinkPending = (idleTickCount % 4 == 0)
        nextIdleTickAtMs = now + IDLE_BLINK_INTERVAL_MS

        if (ambientIdleEnabled && activeReaction == null && liftFactor < 0.05f) {
            val idleMs = now - lastInteractionMs
            if (idleMs > COZY_DOZE_IDLE_MS && mood == Mood.CALM && !cozyDoze) {
                cozyDoze = true
                onIdleBeat?.invoke(IdleBeat.COZY_DOZE)
            } else if (!cozyDoze) {
                when (idleTickCount % 6) {
                    1 -> {
                        idleGlanceX = 0.08f
                        idleGlanceY = -0.58f
                        onIdleBeat?.invoke(IdleBeat.GLANCE)
                    }
                    2 -> {
                        idleGlanceX = -0.44f
                        idleGlanceY = 0.08f
                        earWiggleTimer = 0.58f
                        onIdleBeat?.invoke(IdleBeat.EAR_WIGGLE)
                    }
                    3 -> {
                        idleGlanceX = 0.44f
                        idleGlanceY = 0.06f
                        beaconFlare = 0.70f
                        spawnParticle(PK_PING, 0f, -0.58f, 0f, 0f, 0.72f, accentColor)
                        onIdleBeat?.invoke(IdleBeat.RADAR_PING)
                    }
                    4 -> {
                        idleGlanceX = 0f
                        idleGlanceY = 0f
                        if (idleMs > 9_000L) {
                            playBounce(startVal = 0.38f, startVel = -1.3f, wobbleTarget = 2.8f)
                            onIdleBeat?.invoke(IdleBeat.STRETCH)
                        }
                    }
                    else -> {
                        idleGlanceX = 0f
                        idleGlanceY = 0f
                    }
                }
            }
        }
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
                reactFlip()
                onMascotTap?.invoke()
            }
            tapComboCount == 3 || tapComboCount == 4 -> {
                reactCheekBlush()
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
                wakeFromDoze()
                downX = event.x
                downY = event.y
                lastMoveX = event.x
                lastMoveY = event.y
                downTimeMs = event.eventTime
                downOnAntenna = width >= (40f * density) && event.y < h * 0.28f
                movedPastSlop = false
                petTravelPx = 0f
                petTriggered = false
                flingTriggered = false
                longPressHandled = false
                isPressed = true
                touchSquish = 1f
                if (downOnAntenna) {
                    antennaLagVel += if (event.x < w * 0.5f) -26f else 26f
                }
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
                    if (downOnAntenna && onAntennaTap != null) {
                        reactAntennaPoke()
                        onAntennaTap?.invoke()
                    } else if (downOnAntenna && event.y < h * 0.28f && (tapComboCount == 0 || SystemClock.uptimeMillis() - lastTapMs > 700L)) {
                        tapComboCount = 0
                        reactAntennaPoke()
                        onMascotTap?.invoke()
                    } else {
                        performClick()
                    }
                } else {
                    invalidate()
                }
                downOnAntenna = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                isPressed = false
                downOnAntenna = false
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
        finish = prefs.pipFinish
        flair = prefs.pipFlair
        ambientIdleEnabled = prefs.pipAmbientEnabled
    }

    fun wakeFromDoze() {
        val now = SystemClock.uptimeMillis()
        lastInteractionMs = now
        if (cozyDoze) {
            cozyDoze = false
            nextIdleTickAtMs = now + IDLE_BLINK_INTERVAL_MS
            invalidate()
        }
    }

    /** Aims Pip's eyes and subtle head-lean directly at a raw screen coordinate. */
    fun lookAtScreenPoint(rawX: Float, rawY: Float, tiltToward: Boolean = false) {
        wakeFromDoze()
        getLocationOnScreen(tmpScreenLoc)
        val cx = tmpScreenLoc[0] + width * 0.5f
        val cy = tmpScreenLoc[1] + height * 0.5f
        val refDist = 210f * density
        val nx = ((rawX - cx) / refDist).coerceIn(-1f, 1f)
        val ny = ((rawY - cy) / refDist).coerceIn(-1f, 1f)
        lookX = nx
        lookY = ny
        if (tiltToward) {
            windLeanDeg = (nx * 7.5f).coerceIn(-10f, 10f)
        }
    }

    /** Continuously leans chassis + whips antenna during workspace swipes or drawer flings. */
    fun applyWindMomentum(dxVelocityNorm: Float, dyVelocityNorm: Float = 0f) {
        wakeFromDoze()
        if (staticPreview || !VisualTier.motionAllowed(context)) return
        val lean = (dxVelocityNorm * 11f).coerceIn(-14f, 14f)
        windLeanDeg = lean
        if (abs(dxVelocityNorm) > 0.05f || abs(dyVelocityNorm) > 0.05f) {
            lookX = dxVelocityNorm.coerceIn(-0.95f, 0.95f)
            lookY = (dyVelocityNorm * 0.5f).coerceIn(-0.6f, 0.6f)
        }
    }

    fun triggerReaction(reaction: Reaction, durationMs: Long = defaultDurationFor(reaction)) {
        wakeFromDoze()
        activeReaction = reaction
        reactionStartMs = SystemClock.uptimeMillis()
        reactionDurationMs = durationMs
        when (reaction) {
            Reaction.FLASH_BEACON -> {
                beaconFlare = 1f
                spawnParticle(PK_PING, 0f, -0.58f, 0f, 0f, 0.72f, accentColor)
            }
            Reaction.SMART_AHA -> {
                beaconFlare = 1f
                spawnParticle(PK_SPARK, 0.34f, -0.46f, 0.08f, -0.45f, 0.85f, accentColor)
            }
            Reaction.CELEBRATE -> {
                beaconFlare = 1f
                spawnBurstParticles()
            }
            Reaction.DOUBLE_TAP_LOVE, Reaction.PET_BLISS -> {
                spawnParticle(PK_HEART, -0.22f, -0.44f, -0.10f, -0.55f, 0.95f, accentColor)
                spawnParticle(PK_HEART, 0.24f, -0.40f, 0.12f, -0.62f, 1.05f, accentColor)
            }
            Reaction.STARTLED -> {
                antennaLagVel += 38f
                spawnParticle(PK_QUERY, 0.36f, -0.52f, 0.05f, -0.30f, 0.65f, 0xFFF6F4EC.toInt())
            }
            Reaction.FLING_DIZZY -> {
                antennaLagVel -= 48f
                spawnParticle(PK_SPARK, -0.34f, -0.42f, -0.18f, -0.35f, 0.85f, accentColor)
                spawnParticle(PK_SPARK, 0.34f, -0.36f, 0.18f, -0.30f, 0.85f, 0xFFF6F4EC.toInt())
            }
            Reaction.GREET_WAVE -> {
                beaconFlare = 0.85f
                earWiggleTimer = 0.55f
                spawnParticle(PK_SPARK, 0.36f, -0.38f, 0.12f, -0.42f, 0.85f, accentColor)
            }
            Reaction.HELPING_PULSE -> {
                beaconFlare = 0.90f
                spawnParticle(PK_PING, 0f, -0.58f, 0f, 0f, 0.72f, accentColor)
            }
            Reaction.CHEEK_BLUSH -> {
                earWiggleTimer = 0.50f
                spawnParticle(PK_HEART, 0f, -0.45f, 0f, -0.48f, 0.90f, accentColor)
            }
            else -> Unit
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
        Reaction.GREET_WAVE -> 1650L
        Reaction.HELPING_PULSE -> 1350L
        Reaction.CHEEK_BLUSH -> 1350L
    }

    private fun canEmitCue(): Boolean = interactive && isAttachedToWindow && isShown

    fun reactTap() {
        if (canEmitCue()) {
            Tactile.tick(this)
            PipChirpEngine.play(context, PipChirpEngine.Chirp.HAPPY)
        }
        triggerReaction(Reaction.TAP_HAPPY)
        playBounce(startVal = 1f, startVel = -3.6f, wobbleTarget = 4.5f)
        triggerBlink()
    }

    fun reactDoubleTap() {
        if (canEmitCue()) {
            Tactile.confirm(this)
            PipChirpEngine.play(context, PipChirpEngine.Chirp.LOVE)
        }
        triggerReaction(Reaction.DOUBLE_TAP_LOVE)
        playBounce(startVal = 1.25f, startVel = -4.2f, wobbleTarget = -5f)
    }

    fun reactLongPress() {
        if (canEmitCue()) Tactile.confirm(this)
        triggerReaction(Reaction.SMART_AHA)
        playBounce(startVal = 0.8f, startVel = -2.6f, wobbleTarget = 0f)
    }

    fun reactPet() {
        if (canEmitCue()) {
            Tactile.tick(this)
            PipChirpEngine.play(context, PipChirpEngine.Chirp.LOVE)
        }
        triggerReaction(Reaction.PET_BLISS)
        playBounce(startVal = 0.55f, startVel = -1.6f, wobbleTarget = 3.5f)
    }

    fun reactAntennaPoke() {
        if (canEmitCue()) {
            Tactile.confirm(this)
            PipChirpEngine.play(context, PipChirpEngine.Chirp.PING)
        }
        antennaLagVel += 64f
        triggerReaction(Reaction.FLASH_BEACON)
        playBounce(startVal = 0.68f, startVel = -2.4f, wobbleTarget = -3.5f)
    }

    fun reactFlip() {
        if (canEmitCue()) {
            Tactile.confirm(this)
            PipChirpEngine.play(context, PipChirpEngine.Chirp.CELEBRATE)
        }
        triggerReaction(Reaction.CELEBRATE, 1400L)
        if (!staticPreview && VisualTier.motionAllowed(context) && isAttachedToWindow) {
            val anim = flipSpring ?: SpringAnimation(this, SpinProp, 0f).apply {
                spring = SpringForce(0f).apply {
                    stiffness = 220f
                    dampingRatio = 0.52f
                }
                flipSpring = this
            }
            anim.setStartValue(-360f)
            anim.animateToFinalPosition(0f)
            playBounce(startVal = 1.15f, startVel = -4.2f, wobbleTarget = 0f)
        } else {
            invalidate()
        }
    }

    fun reactDance() {
        if (canEmitCue()) {
            Tactile.confirm(this)
            PipChirpEngine.play(context, PipChirpEngine.Chirp.CELEBRATE)
        }
        spawnParticle(PK_NOTE, -0.28f, -0.45f, -0.12f, -0.52f, 1.05f, accentColor)
        spawnParticle(PK_NOTE, 0.30f, -0.42f, 0.14f, -0.58f, 1.05f, 0xFFF6F4EC.toInt())
        triggerReaction(Reaction.CELEBRATE, 1800L)
        playBounce(startVal = 1.25f, startVel = -4.5f, wobbleTarget = 7f)
    }

    fun reactScroll(dx: Float, dy: Float, fast: Boolean = false) {
        wakeFromDoze()
        if (staticPreview || !VisualTier.motionAllowed(context)) return
        if (abs(dx) > 0.01f) {
            lookX = (dx / 32f).coerceIn(-0.9f, 0.9f)
            scrollCuriousTilt = (dx / 24f).coerceIn(-1f, 1f) * 6f
            windLeanDeg = (dx / 18f).coerceIn(-11f, 11f)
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
        if (interactive) {
            Tactile.confirm(this)
            PipChirpEngine.play(context, PipChirpEngine.Chirp.CELEBRATE)
        }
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
        if (interactive) PipChirpEngine.play(context, PipChirpEngine.Chirp.PING)
        triggerReaction(Reaction.FLASH_BEACON)
        playBounce(startVal = 0.45f, startVel = -1.8f, wobbleTarget = 0f)
    }

    fun reactDizzy(impulseDeg: Float = 16f) {
        if (interactive) {
            Tactile.tick(this)
            PipChirpEngine.play(context, PipChirpEngine.Chirp.DIZZY)
        }
        triggerReaction(Reaction.FLING_DIZZY)
        playBounce(startVal = 0.85f, startVel = -3.0f, wobbleTarget = impulseDeg)
    }

    fun reactStartled() {
        if (interactive) {
            Tactile.tick(this)
            PipChirpEngine.play(context, PipChirpEngine.Chirp.STARTLED)
        }
        triggerReaction(Reaction.STARTLED)
        playBounce(startVal = 1.15f, startVel = -4.2f, wobbleTarget = -7f)
    }

    fun reactGreetWave() {
        if (interactive) {
            Tactile.tick(this)
            PipChirpEngine.play(context, PipChirpEngine.Chirp.HAPPY)
        }
        triggerReaction(Reaction.GREET_WAVE)
        playBounce(startVal = 0.9f, startVel = -3.4f, wobbleTarget = 4f)
        triggerBlink()
    }

    fun reactHelping() {
        if (interactive) {
            PipChirpEngine.play(context, PipChirpEngine.Chirp.PING)
        }
        triggerReaction(Reaction.HELPING_PULSE)
        playBounce(startVal = 0.6f, startVel = -2.2f, wobbleTarget = -2.5f)
    }

    fun reactCheekBlush() {
        if (interactive) {
            Tactile.tick(this)
            PipChirpEngine.play(context, PipChirpEngine.Chirp.LOVE)
        }
        triggerReaction(Reaction.CHEEK_BLUSH)
        playBounce(startVal = 0.7f, startVel = -2.4f, wobbleTarget = 4f)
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
                    Reaction.GREET_WAVE -> Mood.EXCITED
                    Reaction.HELPING_PULSE -> Mood.HELPING
                    Reaction.CHEEK_BLUSH -> Mood.LOVE
                    Reaction.FLASH_BEACON, Reaction.NOD -> mood
                }
            }
        }
        return if (cozyDoze && mood == Mood.CALM) Mood.SLEEPY else mood
    }

    private fun spawnParticle(
        kind: Int,
        nx: Float,
        ny: Float,
        vx: Float,
        vy: Float,
        maxAgeSec: Float,
        color: Int
    ) {
        if (staticPreview && kind == PK_PING) return
        var slot = -1
        var oldestAge = -1f
        var oldestIdx = 0
        for (i in 0 until MAX_PARTICLES) {
            if (!pActive[i]) {
                slot = i
                break
            }
            val ratio = pAge[i] / pMaxAge[i].coerceAtLeast(0.1f)
            if (ratio > oldestAge) {
                oldestAge = ratio
                oldestIdx = i
            }
        }
        val idx = if (slot >= 0) slot else oldestIdx
        pActive[idx] = true
        pKind[idx] = kind
        pX[idx] = nx
        pY[idx] = ny
        pVx[idx] = vx
        pVy[idx] = vy
        pAge[idx] = 0f
        pMaxAge[idx] = maxAgeSec
        pColor[idx] = color
    }

    private fun spawnBurstParticles() {
        val c1 = accentColor
        val c2 = 0xFFF6F4EC.toInt()
        spawnParticle(PK_SPARK, -0.32f, -0.36f, -0.26f, -0.62f, 0.90f, c1)
        spawnParticle(PK_SPARK, 0.34f, -0.36f, 0.28f, -0.60f, 0.90f, c2)
        spawnParticle(PK_CONFETTI, -0.16f, -0.50f, -0.14f, -0.78f, 0.95f, c2)
        spawnParticle(PK_CONFETTI, 0.18f, -0.50f, 0.16f, -0.76f, 0.95f, c1)
        spawnParticle(PK_PING, 0f, -0.58f, 0f, 0f, 0.72f, c1)
    }

    private fun spawnAmbientLoopParticles(em: Mood, dt: Float) {
        if (staticPreview || !ambientIdleEnabled || VisualTier.current(context) == VisualTier.Tier.LITE) return
        ambientParticleTimer += dt
        val interval = when (em) {
            Mood.JAMMING -> 0.85f
            Mood.CHARGING -> 1.15f
            Mood.SLEEPY -> 1.95f
            Mood.LOVE -> 0.95f
            else -> return
        }
        if (ambientParticleTimer >= interval) {
            ambientParticleTimer = 0f
            when (em) {
                Mood.JAMMING -> {
                    val side = if ((idleTickCount and 1) == 0) 0.34f else -0.34f
                    spawnParticle(PK_NOTE, side, -0.38f, side * 0.22f, -0.45f, 1.05f, accentColor)
                    idleTickCount++
                }
                Mood.CHARGING -> {
                    val side = if ((idleTickCount and 1) == 0) 0.28f else -0.28f
                    spawnParticle(PK_SPARK, side, -0.32f, 0f, -0.52f, 0.85f, 0xFFECFBF2.toInt())
                    idleTickCount++
                }
                Mood.SLEEPY -> {
                    spawnParticle(PK_SLEEP_DOT, 0.26f, -0.36f, 0.08f, -0.32f, 1.25f, 0xFFB8C0CC.toInt())
                }
                Mood.LOVE -> {
                    val side = if ((idleTickCount and 1) == 0) -0.25f else 0.25f
                    spawnParticle(PK_HEART, side, -0.40f, side * 0.15f, -0.48f, 0.95f, accentColor)
                    idleTickCount++
                }
                else -> Unit
            }
        }
    }

    private fun updateParticles(dt: Float): Boolean {
        var any = false
        for (i in 0 until MAX_PARTICLES) {
            if (!pActive[i]) continue
            pAge[i] += dt
            if (pAge[i] >= pMaxAge[i]) {
                pActive[i] = false
                continue
            }
            pX[i] += pVx[i] * dt
            pY[i] += pVy[i] * dt
            any = true
        }
        return any
    }

    private fun drawParticles(canvas: Canvas, cx: Float, cy: Float, size: Float) {
        val unit = size.coerceAtLeast(16f)
        for (i in 0 until MAX_PARTICLES) {
            if (!pActive[i]) continue
            val t = (pAge[i] / pMaxAge[i].coerceAtLeast(0.1f)).coerceIn(0f, 1f)
            val alpha = ((1f - t) * (if (t < 0.15f) t / 0.15f else 1f) * 235f).toInt().coerceIn(0, 255)
            val px = cx + pX[i] * unit
            val py = cy + pY[i] * unit
            particlePaint.color = pColor[i]
            particlePaint.alpha = alpha
            when (pKind[i]) {
                PK_PING -> {
                    particlePaint.style = Paint.Style.STROKE
                    particlePaint.strokeWidth = (1.6f * density) * (1f - t * 0.55f)
                    val r = unit * (0.06f + 0.24f * t)
                    canvas.drawCircle(px, py, r, particlePaint)
                }
                PK_HEART -> {
                    particlePaint.style = Paint.Style.FILL
                    val hr = unit * (0.045f + 0.015f * (1f - t))
                    particlePath.reset()
                    particlePath.moveTo(px, py + hr * 0.9f)
                    particlePath.cubicTo(px - hr * 1.8f, py - hr * 0.3f, px - hr * 0.9f, py - hr * 1.4f, px, py - hr * 0.4f)
                    particlePath.cubicTo(px + hr * 0.9f, py - hr * 1.4f, px + hr * 1.8f, py - hr * 0.3f, px, py + hr * 0.9f)
                    particlePath.close()
                    canvas.drawPath(particlePath, particlePaint)
                }
                PK_NOTE -> {
                    particlePaint.style = Paint.Style.FILL
                    val nr = unit * 0.036f
                    canvas.drawCircle(px - nr * 0.5f, py + nr * 0.8f, nr, particlePaint)
                    particlePaint.style = Paint.Style.STROKE
                    particlePaint.strokeWidth = (1.4f * density).coerceAtLeast(1f)
                    canvas.drawLine(px + nr * 0.4f, py + nr * 0.7f, px + nr * 0.4f, py - nr * 1.9f, particlePaint)
                    canvas.drawLine(px + nr * 0.4f, py - nr * 1.9f, px + nr * 1.9f, py - nr * 1.3f, particlePaint)
                }
                PK_SLEEP_DOT -> {
                    particlePaint.style = Paint.Style.FILL
                    canvas.drawCircle(px, py, unit * (0.024f + 0.016f * t), particlePaint)
                }
                PK_QUERY -> {
                    particlePaint.style = Paint.Style.FILL
                    val r = unit * 0.025f
                    canvas.drawRoundRect(
                        px - r * 0.55f, py - r * 2.4f,
                        px + r * 0.55f, py - r * 0.3f,
                        r * 0.5f, r * 0.5f, particlePaint
                    )
                    canvas.drawCircle(px, py + r * 0.55f, r * 0.55f, particlePaint)
                }
                PK_CONFETTI -> {
                    particlePaint.style = Paint.Style.FILL
                    val r = unit * 0.028f
                    canvas.drawCircle(px, py, r, particlePaint)
                }
                else -> {
                    particlePaint.style = Paint.Style.FILL
                    particlePath.reset()
                    addFourPointSparkle(particlePath, px, py, unit * (0.048f * (1f - t * 0.35f)))
                    canvas.drawPath(particlePath, particlePaint)
                }
            }
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun activeParticleCount(): Int {
        var count = 0
        for (active in pActive) if (active) count++
        return count
    }

    @androidx.annotation.VisibleForTesting
    internal fun isDozing(): Boolean = cozyDoze

    @androidx.annotation.VisibleForTesting
    internal fun forceIdleTickForTests() {
        lastInteractionMs -= (COZY_DOZE_IDLE_MS + 5_000L)
        cozyDoze = mood == Mood.CALM && ambientIdleEnabled
        idleTickCount++
        invalidate()
    }

    private fun isIdleBlinkMood(em: Mood): Boolean =
        em == Mood.CALM || em == Mood.CURIOUS || em == Mood.HAPPY ||
            em == Mood.GUARDIAN || em == Mood.STARTLED || em == Mood.HELPING

    private fun needsGentleIdleLoop(): Boolean = false

    private fun needsContinuousLoop(): Boolean {
        if (!ambientIdleEnabled || NothingPrefs.get(context).ultraEcoMode) return false
        val em = resolveEffectiveMood()
        // Only genuinely active motion moods animate continuously; resting, focus, charging, and doze stay at 0 fps.
        return em == Mood.JAMMING || em == Mood.DIZZY || em == Mood.EXCITED
    }

    private fun scheduleNextBlink() {
        removeCallbacks(blinkTriggerRunnable)
        if (!running || !ambientIdleEnabled || NothingPrefs.get(context).ultraEcoMode) return
        val em = resolveEffectiveMood()
        if (isIdleBlinkMood(em)) {
            postDelayed(blinkTriggerRunnable, IDLE_BLINK_INTERVAL_MS)
        }
    }

    private fun updateAnimationLoop() {
        val tierOk = VisualTier.current(context) != VisualTier.Tier.LITE
        val motionOk = !staticPreview && !isInEditMode && VisualTier.motionAllowed(context) && tierOk
        val shouldRun = motionOk && alpha > 0.01f && HomeSurfaceVisibility.isActive(this)
        if (shouldRun == running) return
        running = shouldRun
        removeCallbacks(frameRunnable)
        removeCallbacks(blinkTriggerRunnable)
        if (running) {
            val now = SystemClock.uptimeMillis()
            lastFrameMs = now
            nextIdleTickAtMs = now + IDLE_BLINK_INTERVAL_MS
            val activeReactionLive = activeReaction != null &&
                (now - reactionStartMs < reactionDurationMs)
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
            renderLookX = (lookX + idleGlanceX).coerceIn(-1f, 1f)
            renderLookY = (lookY + idleGlanceY).coerceIn(-1f, 1f)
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
        cozyDoze = false
        removeCallbacks(frameRunnable)
        removeCallbacks(blinkTriggerRunnable)
        springAnim?.cancel()
        springAnim = null
        wobbleSpring?.cancel()
        wobbleSpring = null
        flipSpring?.cancel()
        flipSpring = null
        bounceOffset = 0f
        wobbleDeg = 0f
        spinDeg = 0f
        windLeanDeg = 0f
        antennaLagDeg = 0f
        antennaLagVel = 0f
        earWiggleL = 0f
        earWiggleR = 0f
        earWiggleTimer = 0f
        touchSquish = 0f
        activeReaction = null
        pActive.fill(false)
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

        val exp = if (circleShape) 2.1f else 2.85f
        fillSuperellipsePath(bodyPath, 0f, 0f, bodyW * 0.5f, bodyH * 0.5f, exp)

        // Recessed plush OLED Visor with warm soft corners
        val visorCY = -bodyH * 0.025f
        val visorRx = bodyW * (if (circleShape) 0.385f else 0.405f)
        val visorRy = bodyH * (if (circleShape) 0.37f else 0.365f)
        fillSuperellipsePath(visorPath, 0f, visorCY, visorRx, visorRy, if (circleShape) 2.15f else 3.05f)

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
        if (lastShadeW == w && lastShadeH == h && lastNight == isDark && lastFinish == finish) return
        lastShadeW = w
        lastShadeH = h
        lastNight = isDark
        lastFinish = finish

        val halfH = bodyH * 0.5f
        val bodyColors = chassisColorsForTone(isDark)
        bodyPaint.shader = LinearGradient(
            0f, -halfH, 0f, halfH,
            bodyColors, floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        val lightChassis = finish == NothingPrefs.PipFinish.CERAMIC
        sheenPaint.shader = LinearGradient(
            0f, -halfH, 0f, 0f,
            if (lightChassis) 0x45FFFFFF else if (isDark) 0x2CFFFFFF else 0x36FFFFFF,
            0x00FFFFFF,
            Shader.TileMode.CLAMP
        )

        val rimColors = when {
            lightChassis -> intArrayOf(0xE8FFFFFF.toInt(), 0x558B8477, 0x805A5349.toInt())
            isDark -> intArrayOf(0xD8FFFFFF.toInt(), 0x52FFFFFF, 0x3C070B10)
            else -> intArrayOf(0xE0FFFFFF.toInt(), 0x48FFFFFF, 0x58101820)
        }
        rimPaint.shader = LinearGradient(
            -bodyW * 0.35f, -halfH, bodyW * 0.35f, halfH,
            rimColors, floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        pawPaint.color = bodyColors[1]
        earCollarPaint.color = bodyColors[2]
        antennaBasePaint.color = bodyColors[0]
        antennaStemPaint.color = bodyColors[0]

        // Soft plush ear-pods matching companion finish
        earCapPaint.shader = LinearGradient(
            0f, -bodyH * 0.22f, 0f, bodyH * 0.16f,
            bodyColors,
            floatArrayOf(0f, 0.55f, 1f),
            Shader.TileMode.CLAMP
        )

        // Warm midnight OLED Visor
        visorPaint.shader = LinearGradient(
            0f, -bodyH * 0.40f, 0f, bodyH * 0.34f,
            0xFF0E131D.toInt(), 0xFF1A2232.toInt(),
            Shader.TileMode.CLAMP
        )
    }

    private val blushHsv = FloatArray(3)

    private fun resolveBlushColor(): Int {
        Color.colorToHSV(accentColor, blushHsv)
        val warmRose = 0xFFFF889E.toInt()
        if (blushHsv[1] < 0.20f) return warmRose
        val r = ((Color.red(accentColor) * 0.45f) + (Color.red(warmRose) * 0.55f)).toInt()
        val g = ((Color.green(accentColor) * 0.35f) + (Color.green(warmRose) * 0.65f)).toInt()
        val b = ((Color.blue(accentColor) * 0.35f) + (Color.blue(warmRose) * 0.65f)).toInt()
        return Color.rgb(r, g, b)
    }

    private fun ensureCheekShader(radius: Float) {
        val blush = resolveBlushColor()
        if (abs(lastCheekR - radius) < 0.25f && lastCheekColor == blush) return
        lastCheekR = radius
        lastCheekColor = blush
        val rgb = blush and 0x00FFFFFF
        cheekPaint.shader = RadialGradient(
            0f, 0f, radius.coerceAtLeast(1f),
            intArrayOf(rgb or 0xD8000000.toInt(), rgb or 0x62000000, rgb),
            floatArrayOf(0f, 0.55f, 1f),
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
        val cy = paddingTop + availH * 0.525f

        val bodyW = size * (if (circleShape) 0.65f else 0.72f)
        val bodyH = size * (if (circleShape) 0.65f else 0.62f)
        ensurePaths(bodyW, bodyH)
        ensureShaders(bodyW, bodyH, isDark)

        val effLookX = if (running && !staticPreview) renderLookX else (lookX + idleGlanceX).coerceIn(-1f, 1f)
        val effLookY = if (running && !staticPreview) renderLookY else (lookY + idleGlanceY).coerceIn(-1f, 1f)

        // Gentle living breath only while actively animating (never loops at rest -> 0 fps idle).
        val breathPhase = if (ambientIdleEnabled && !staticPreview && running && !cozyDoze && needsContinuousLoop()) {
            sin(animPhase * 0.85f)
        } else 0f
        val liftDp = liftFactor * size * 0.075f
        val bobY = when (em) {
            Mood.JAMMING -> -abs(sin(animPhase * 1.6f)) * size * 0.048f
            Mood.FOCUS -> sin(animPhase * 0.55f) * size * 0.018f
            Mood.EXCITED -> -abs(sin(animPhase * 2.2f)) * size * 0.042f - abs(bounceOffset) * size * 0.06f
            Mood.LOVE, Mood.PROUD -> -abs(sin(animPhase * 1.4f)) * size * 0.028f - abs(bounceOffset) * size * 0.06f
            Mood.HAPPY -> -abs(bounceOffset) * size * 0.068f - breathPhase * size * 0.012f
            Mood.HELPING -> -abs(bounceOffset) * size * 0.055f - breathPhase * size * 0.011f
            Mood.STARTLED -> -abs(bounceOffset) * size * 0.08f
            Mood.SLEEPY -> sin(animPhase * 0.45f) * size * 0.012f
            else -> -abs(bounceOffset) * size * 0.052f - breathPhase * size * 0.010f
        } - liftDp
        val idleTilt = when (em) {
            Mood.JAMMING -> sin(animPhase * 1.6f) * 5.2f
            Mood.CURIOUS -> (if (abs(scrollCuriousTilt) > 0.1f) scrollCuriousTilt else -5.5f) + effLookX * 3.5f
            Mood.THINKING -> 3.2f + sin(animPhase * 0.8f) * 1.2f
            Mood.DIZZY -> sin(animPhase * 3.5f) * 7.5f
            Mood.PROUD, Mood.EXCITED -> -3.5f + bounceOffset * 2.5f
            Mood.SLEEPY -> 2.8f + sin(animPhase * 0.45f) * 1.6f
            else -> bounceOffset * 3.2f + breathPhase * 0.9f
        }
        val dragDangle = if (liftFactor > 0.04f) sin(animPhase * 3.2f) * 5.5f * liftFactor else 0f
        val peekTilt = edgePeekSide * -22f * edgePeekAmount
        val tiltDeg = wobbleDeg + windLeanDeg + idleTilt + dragDangle + peekTilt + spinDeg
        if (running && abs(tiltDeg - lastTotalTiltDeg) > 0.25f) {
            antennaLagVel += (lastTotalTiltDeg - tiltDeg) * 1.8f
        }
        lastTotalTiltDeg = tiltDeg

        // Volume-preserving squash & stretch (+ subtle organic breath)
        val breathScale = breathPhase * 0.009f
        val jumpStretch = (abs(bounceOffset) * 0.055f + liftFactor * 0.03f).coerceAtMost(0.08f)
        val squishScaleX = (1f + touchSquish * 0.075f - jumpStretch * 0.7f + bounceOffset.coerceAtMost(0f) * -0.05f - breathScale * 0.4f)
            .coerceIn(0.86f, 1.15f)
        val squishScaleY = (1f - touchSquish * 0.085f + jumpStretch + bounceOffset.coerceAtMost(0f) * 0.06f + breathScale)
            .coerceIn(0.86f, 1.15f)

        val peekShiftX = edgePeekSide * size * 0.26f * edgePeekAmount
        val bodyCenterX = cx + peekShiftX
        val bodyCenterY = cy + size * 0.085f + bobY
        val visorCY = -bodyH * 0.025f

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
        cheekPaint.color = resolveBlushColor()
        detailAccentPaint.color = accentColor
        detailAccentPaint.style = Paint.Style.FILL

        // 0. Grounded contact shadow (only on Home Stage or floating perches)
        if (groundedShadow && edgePeekAmount < 0.45f) {
            val elevNorm = (abs(bobY) / (size * 0.14f)).coerceIn(0f, 1f)
            val shW = bodyW * (0.44f - 0.14f * elevNorm)
            val shH = bodyH * (0.105f - 0.035f * elevNorm)
            val shY = cy + size * 0.085f + bodyH * 0.54f
            shadowPaint.alpha = ((if (isDark) 82 else 46) * (1f - 0.62f * elevNorm) * (1f - edgePeekAmount * 2f))
                .toInt().coerceIn(0, 255)
            shadowRect.set(cx - shW, shY - shH, cx + shW, shY + shH)
            canvas.drawOval(shadowRect, shadowPaint)
        }

        val save = canvas.save()
        canvas.translate(bodyCenterX, bodyCenterY)
        if (tiltDeg != 0f) canvas.rotate(tiltDeg)
        if (squishScaleX != 1f || squishScaleY != 1f) canvas.scale(squishScaleX, squishScaleY)

        // Tiny retractable feet shown ONLY while picked up or mid-air jumping
        if (liftFactor > 0.06f || abs(bounceOffset) > 0.45f) {
            val footVis = maxOf(liftFactor, ((abs(bounceOffset) - 0.45f) / 0.65f).coerceIn(0f, 1f))
            val footW = bodyW * 0.14f
            val footH = bodyH * 0.11f * footVis
            val footY = bodyH * 0.47f
            val kickL = sin(animPhase * 4.5f) * footH * 0.45f * liftFactor
            val kickR = -kickL
            earCollarPaint.alpha = (230 * footVis).toInt().coerceIn(0, 255)
            earRect.set(-bodyW * 0.25f - footW * 0.5f, footY + kickL, -bodyW * 0.25f + footW * 0.5f, footY + footH + kickL)
            canvas.drawRoundRect(earRect, footW * 0.45f, footW * 0.45f, earCollarPaint)
            earRect.set(bodyW * 0.25f - footW * 0.5f, footY + kickR, bodyW * 0.25f + footW * 0.5f, footY + footH + kickR)
            canvas.drawRoundRect(earRect, footW * 0.45f, footW * 0.45f, earCollarPaint)
            earCollarPaint.alpha = 255
        }

        // Expressive companion wave paws shown during greeting, love, or joyful celebrations
        if (waveFactor > 0.02f && edgePeekAmount < 0.2f && size >= 30f * density) {
            val pawVis = waveFactor.coerceIn(0f, 1f)
            val pawW = bodyW * 0.12f
            val pawH = bodyH * 0.17f
            val waveSwing = sin(animPhase * 4.4f) * 26f * pawVis
            // Left resting/cheer paw
            val lpSave = canvas.save()
            canvas.translate(-bodyW * 0.50f, bodyH * 0.20f)
            canvas.rotate(18f * pawVis - waveSwing * 0.3f)
            earRect.set(-pawW * 0.85f, -pawH * 0.3f, pawW * 0.35f, pawH * 0.75f)
            pawPaint.alpha = (240 * pawVis).toInt().coerceIn(0, 255)
            canvas.drawRoundRect(earRect, pawW * 0.6f, pawW * 0.6f, pawPaint)
            canvas.drawRoundRect(earRect, pawW * 0.6f, pawW * 0.6f, earRimPaint)
            canvas.restoreToCount(lpSave)

            // Right waving paw
            val rpSave = canvas.save()
            canvas.translate(bodyW * 0.50f, bodyH * 0.14f - pawH * 0.28f * pawVis)
            canvas.rotate(-128f * pawVis + waveSwing)
            earRect.set(-pawW * 0.35f, -pawH * 0.3f, pawW * 0.85f, pawH * 0.75f)
            canvas.drawRoundRect(earRect, pawW * 0.6f, pawW * 0.6f, pawPaint)
            canvas.drawRoundRect(earRect, pawW * 0.6f, pawW * 0.6f, earRimPaint)
            canvas.restoreToCount(rpSave)
            pawPaint.alpha = 255
        }

        // 1. Brushed Titanium Ear-Nubs (perks up/down per mood + 3D parallax + idle wiggle)
        val earMoodLift = when (em) {
            Mood.STARTLED, Mood.CURIOUS, Mood.SMART, Mood.HELPING -> -bodyH * 0.055f
            Mood.HAPPY, Mood.PROUD, Mood.LOVE, Mood.EXCITED -> -bodyH * 0.036f
            Mood.SLEEPY, Mood.DIZZY -> bodyH * 0.045f
            Mood.JAMMING -> sin(animPhase * 3.2f) * bodyH * 0.038f
            else -> 0f
        }
        val earShiftX = -effLookX * bodyW * 0.025f
        val earH = bodyH * 0.36f
        val earHalfH = earH * 0.5f
        val earProtrude = bodyW * 0.092f
        val earR = earProtrude * 0.96f
        val earTop = visorCY - earHalfH
        val earBot = visorCY + earHalfH
        val rimW = (size * 0.015f).coerceIn(0.6f * density, 1.3f * density)
        earRimPaint.strokeWidth = rimW

        // Left plush ear-pod
        val liftLY = earMoodLift - earWiggleL * bodyH * 0.05f
        val leftOuter = -bodyW * 0.5f - earProtrude + earShiftX
        earRect.set(leftOuter + earProtrude * 0.30f, earTop + liftLY, -bodyW * 0.44f + earShiftX, earBot + liftLY)
        canvas.drawRoundRect(earRect, earR, earR, earCollarPaint)
        earRect.set(leftOuter, earTop + liftLY, -bodyW * 0.47f + earShiftX, earBot + liftLY)
        canvas.drawRoundRect(earRect, earR, earR, earCapPaint)
        canvas.drawRoundRect(earRect, earR, earR, earRimPaint)

        // Right plush ear-pod
        val liftRY = (if (em == Mood.JAMMING) -earMoodLift else earMoodLift) - earWiggleR * bodyH * 0.05f
        val rightOuter = bodyW * 0.5f + earProtrude + earShiftX
        earRect.set(bodyW * 0.44f + earShiftX, earTop + liftRY, rightOuter - earProtrude * 0.30f, earBot + liftRY)
        canvas.drawRoundRect(earRect, earR, earR, earCollarPaint)
        earRect.set(bodyW * 0.47f + earShiftX, earTop + liftRY, rightOuter, earBot + liftRY)
        canvas.drawRoundRect(earRect, earR, earR, earCapPaint)
        canvas.drawRoundRect(earRect, earR, earR, earRimPaint)

        // 2. Connected Precision Antenna + Secondary Spring Whip + Glowing Accent LED Beacon
        val antennaSway = when (em) {
            Mood.JAMMING -> sin(animPhase * 2.8f) * bodyW * 0.055f
            Mood.DIZZY -> sin(animPhase * 4.0f) * bodyW * 0.08f
            Mood.CURIOUS -> bodyW * 0.05f
            else -> effLookX * bodyW * 0.03f + bounceOffset * bodyW * 0.04f
        }
        val collarY = -bodyH * 0.49f
        val stalkLen = size * 0.145f + (if (em == Mood.STARTLED) size * 0.025f else 0f)
        val collarW = bodyW * 0.115f
        val collarH = size * 0.036f
        earRect.set(-collarW, collarY - collarH, collarW, collarY + collarH * 0.4f)
        canvas.drawRoundRect(earRect, collarH, collarH, earCollarPaint)
        earRect.set(-collarW * 0.76f, collarY - collarH * 1.1f, collarW * 0.76f, collarY + collarH * 0.1f)
        canvas.drawRoundRect(earRect, collarH, collarH, antennaBasePaint)

        val antSave = canvas.save()
        canvas.translate(0f, collarY - collarH * 0.55f)
        if (abs(antennaLagDeg) > 0.05f) canvas.rotate(antennaLagDeg)
        val beaconX = antennaSway
        val beaconY = -stalkLen
        val beaconPulse = when (em) {
            Mood.FOCUS -> 0.48f + 0.52f * sin(animPhase * 0.7f)
            Mood.CHARGING -> 0.48f + 0.52f * sin(animPhase * 2.1f)
            Mood.JAMMING -> 0.45f + 0.55f * sin(animPhase * 3.1f)
            Mood.LOVE, Mood.PROUD, Mood.SMART, Mood.EXCITED -> 0.78f + 0.22f * sin(animPhase * 2.0f)
            Mood.HELPING -> 0.65f + 0.35f * sin(animPhase * 1.4f)
            Mood.HAPPY -> 0.78f + 0.14f * sin(animPhase * 1.1f)
            else -> 0.42f + 0.18f * sin(animPhase * 0.85f)
        }
        val effectiveFlare = maxOf(beaconPulse, beaconFlare)

        antennaStemPaint.strokeWidth = (size * 0.030f).coerceIn(1.2f * density, 2.4f * density)
        antennaPath.reset()
        antennaPath.moveTo(0f, 0f)
        antennaPath.quadTo(beaconX * 0.25f, beaconY * 0.52f, beaconX, beaconY)
        canvas.drawPath(antennaPath, antennaStemPaint)

        // Signature Antenna Flair (Beacon, Botanical Sprout, Star, or Orbital Halo)
        val beaconR = (size * 0.062f).coerceAtLeast(2.0f * density)
        val haloR = beaconR * (1.85f + 0.55f * effectiveFlare)
        when (flair) {
            NothingPrefs.PipFlair.SPROUT -> {
                val leafLen = beaconR * 2.15f
                val leafW = beaconR * 1.05f
                val sway = sin(animPhase * 1.2f) * 0.16f
                sproutPaint.alpha = if (em == Mood.SLEEPY) 175 else 255
                sproutDarkPaint.alpha = sproutPaint.alpha

                sproutPathL.reset()
                sproutPathL.moveTo(beaconX, beaconY)
                sproutPathL.quadTo(beaconX - leafLen * (0.65f + sway), beaconY - leafW * 1.15f, beaconX - leafLen, beaconY - leafW * 0.25f)
                sproutPathL.quadTo(beaconX - leafLen * 0.45f, beaconY + leafW * 0.48f, beaconX, beaconY)
                sproutPathL.close()
                canvas.drawPath(sproutPathL, sproutDarkPaint)

                sproutPathR.reset()
                sproutPathR.moveTo(beaconX, beaconY)
                sproutPathR.quadTo(beaconX + leafLen * (0.65f - sway), beaconY - leafW * 1.25f, beaconX + leafLen * 1.05f, beaconY - leafW * 0.40f)
                sproutPathR.quadTo(beaconX + leafLen * 0.50f, beaconY + leafW * 0.40f, beaconX, beaconY)
                sproutPathR.close()
                canvas.drawPath(sproutPathR, sproutPaint)

                // Tiny accent bud at the base of the sprout
                beaconPaint.alpha = if (em == Mood.SLEEPY) 140 else 230
                canvas.drawCircle(beaconX, beaconY, beaconR * 0.52f, beaconPaint)
            }
            NothingPrefs.PipFlair.STAR -> {
                if (em != Mood.SLEEPY) {
                    ensureHaloShader(haloR * 1.1f)
                    val hSave = canvas.save()
                    canvas.translate(beaconX, beaconY)
                    haloPaint.alpha = (115 + 130 * effectiveFlare).toInt().coerceIn(0, 255)
                    canvas.drawCircle(0f, 0f, haloR * 1.08f, haloPaint)
                    canvas.restoreToCount(hSave)
                }
                beaconPaint.alpha = if (em == Mood.SLEEPY) 150 else 250
                sparklePath.reset()
                addFourPointSparkle(sparklePath, beaconX, beaconY, beaconR * 1.55f)
                canvas.drawPath(sparklePath, beaconPaint)
                if (em != Mood.SLEEPY) {
                    beaconSpecPaint.alpha = 225
                    canvas.drawCircle(beaconX, beaconY, beaconR * 0.38f, beaconSpecPaint)
                }
            }
            NothingPrefs.PipFlair.HALO -> {
                if (em != Mood.SLEEPY) {
                    ensureHaloShader(haloR)
                    val hSave = canvas.save()
                    canvas.translate(beaconX, beaconY)
                    haloPaint.alpha = (95 + 135 * effectiveFlare).toInt().coerceIn(0, 255)
                    canvas.drawCircle(0f, 0f, haloR, haloPaint)
                    canvas.restoreToCount(hSave)
                }
                beaconPaint.alpha = if (em == Mood.SLEEPY) 140 else 245
                canvas.drawCircle(beaconX, beaconY, beaconR * 0.72f, beaconPaint)
                val ringSave = canvas.save()
                canvas.translate(beaconX, beaconY)
                canvas.rotate(-14f + sin(animPhase * 1.1f) * 6f)
                haloRingPaint.strokeWidth = (beaconR * 0.28f).coerceAtLeast(1.1f * density)
                haloRingPaint.alpha = if (em == Mood.SLEEPY) 140 else 235
                earRect.set(-beaconR * 1.55f, -beaconR * 0.62f, beaconR * 1.55f, beaconR * 0.62f)
                canvas.drawOval(earRect, haloRingPaint)
                canvas.restoreToCount(ringSave)
            }
            NothingPrefs.PipFlair.BEACON -> {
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
            }
        }
        canvas.restoreToCount(antSave)

        // 3. Outer Mineral Steel-Teal Chassis + Top Catchlight Sheen + Crisp Rim
        canvas.drawPath(bodyPath, bodyPaint)
        val clipSave = canvas.save()
        canvas.clipPath(bodyPath)
        bodyBounds.set(-bodyW * 0.5f, -bodyH * 0.5f, bodyW * 0.5f, 0f)
        canvas.drawRect(bodyBounds, sheenPaint)
        canvas.restoreToCount(clipSave)

        rimPaint.strokeWidth = (size * 0.022f).coerceIn(0.8f * density, 1.9f * density)
        canvas.drawPath(bodyPath, rimPaint)

        // Subtle plush heart/gem charm at chin during joyful moods (replaces robotic intercom holes)
        if (size >= 34f * density && (em == Mood.LOVE || em == Mood.EXCITED || em == Mood.HELPING)) {
            val spY = bodyH * 0.415f
            val dotR = (size * 0.017f).coerceIn(1.0f * density, 2.0f * density)
            detailAccentPaint.alpha = 185
            canvas.drawCircle(0f, spY, dotR, detailAccentPaint)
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

        // 5. Expressive Cute OLED Face inside Visor
        val visorW = bodyW * 0.80f
        val visorH = bodyH * 0.72f
        val eyeSpan = visorW * 0.245f
        val eyeY = visorCY - visorH * 0.045f + effLookY * visorH * 0.075f
        val gazeDx = effLookX * visorW * 0.085f
        val eyeW = visorW * 0.110f
        val eyeH = visorH * 0.192f * (1f - blinkFactor * 0.86f)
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

        // Soft luminous rosy cheek blush (warm across all palettes)
        val showBlush = em == Mood.CALM || em == Mood.HAPPY || em == Mood.LOVE ||
            em == Mood.JAMMING || em == Mood.CHARGING || em == Mood.PROUD ||
            em == Mood.EXCITED || em == Mood.HELPING || em == Mood.CURIOUS
        if (showBlush) {
            val cheekR = visorW * 0.13f
            ensureCheekShader(cheekR)
            cheekPaint.alpha = when (em) {
                Mood.LOVE, Mood.EXCITED -> 225
                Mood.HAPPY, Mood.PROUD -> 185
                Mood.JAMMING, Mood.CHARGING, Mood.HELPING -> 160
                else -> 125
            }
            val cheekY = eyeY + visorH * 0.18f
            val cSaveL = canvas.save()
            canvas.translate(-eyeSpan * 1.40f + gazeDx, cheekY)
            canvas.scale(1.25f, 0.78f)
            canvas.drawCircle(0f, 0f, cheekR, cheekPaint)
            canvas.restoreToCount(cSaveL)

            val cSaveR = canvas.save()
            canvas.translate(eyeSpan * 1.40f + gazeDx, cheekY)
            canvas.scale(1.25f, 0.78f)
            canvas.drawCircle(0f, 0f, cheekR, cheekPaint)
            canvas.restoreToCount(cSaveR)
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
            Mood.EXCITED -> {
                // Joyful star-sparkle eyes!
                val starR = eyeW * 1.48f * (1f - blinkFactor * 0.6f)
                sparklePath.reset()
                addFourPointSparkle(sparklePath, -eyeSpan + gazeDx, eyeY, starR)
                canvas.drawPath(sparklePath, eyePaint)
                sparklePath.reset()
                addFourPointSparkle(sparklePath, eyeSpan + gazeDx, eyeY, starR)
                canvas.drawPath(sparklePath, eyePaint)
                if (size >= 28f * density) {
                    detailAccentPaint.alpha = 240
                    sparklePath.reset()
                    addFourPointSparkle(sparklePath, visorW * 0.34f, visorCY - visorH * 0.25f, visorW * 0.056f)
                    canvas.drawPath(sparklePath, detailAccentPaint)
                }
            }
            Mood.CALM,
            Mood.JAMMING,
            Mood.CHARGING,
            Mood.GUARDIAN,
            Mood.HELPING -> {
                val cornerR = eyeW
                val hScale = if (em == Mood.JAMMING) 0.85f + 0.18f * abs(sin(animPhase * 2.2f)) else 1f
                eyeRect.set(-eyeSpan + gazeDx - eyeW, eyeY - eyeH * hScale, -eyeSpan + gazeDx + eyeW, eyeY + eyeH * hScale)
                canvas.drawRoundRect(eyeRect, cornerR, cornerR, eyePaint)
                eyeRect.set(eyeSpan + gazeDx - eyeW, eyeY - eyeH * hScale, eyeSpan + gazeDx + eyeW, eyeY + eyeH * hScale)
                canvas.drawRoundRect(eyeRect, cornerR, cornerR, eyePaint)

                // Dual cute liquid catchlight sparkles for lively eyes
                if (blinkFactor < 0.35f && size >= 26f * density) {
                    sparklePaint.color = 0xFFFFFFFF.toInt()
                    val spR = eyeW * 0.52f
                    sparklePath.reset()
                    addFourPointSparkle(sparklePath, -eyeSpan + gazeDx + eyeW * 0.25f, eyeY - eyeH * 0.34f, spR)
                    canvas.drawPath(sparklePath, sparklePaint)
                    sparklePath.reset()
                    addFourPointSparkle(sparklePath, eyeSpan + gazeDx + eyeW * 0.25f, eyeY - eyeH * 0.34f, spR)
                    canvas.drawPath(sparklePath, sparklePaint)
                    canvas.drawCircle(-eyeSpan + gazeDx - eyeW * 0.28f, eyeY + eyeH * 0.30f, eyeW * 0.19f, sparklePaint)
                    canvas.drawCircle(eyeSpan + gazeDx - eyeW * 0.28f, eyeY + eyeH * 0.30f, eyeW * 0.19f, sparklePaint)
                }

                if (em == Mood.HELPING && size >= 28f * density) {
                    // Crisp check-pulse indicator in top-right visor corner
                    detailAccentPaint.alpha = 235
                    detailAccentPaint.style = Paint.Style.STROKE
                    detailAccentPaint.strokeCap = Paint.Cap.ROUND
                    detailAccentPaint.strokeJoin = Paint.Join.ROUND
                    detailAccentPaint.strokeWidth = strokeW * 0.65f
                    val cxBadge = visorW * 0.30f
                    val cyBadge = visorCY - visorH * 0.23f
                    val rBadge = visorW * 0.055f
                    glyphPath.reset()
                    glyphPath.moveTo(cxBadge - rBadge, cyBadge)
                    glyphPath.lineTo(cxBadge - rBadge * 0.2f, cyBadge + rBadge * 0.75f)
                    glyphPath.lineTo(cxBadge + rBadge * 1.05f, cyBadge - rBadge * 0.7f)
                    canvas.drawPath(glyphPath, detailAccentPaint)
                    detailAccentPaint.style = Paint.Style.FILL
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
                    val wide = em == Mood.HAPPY || em == Mood.LOVE || em == Mood.PROUD || em == Mood.EXCITED
                    val mw = visorW * (if (wide) 0.125f else 0.105f)
                    val md = visorH * (if (wide) 0.085f else 0.065f)
                    mouthPath.reset()
                    mouthPath.moveTo(-mw + gazeDx * 0.35f, mouthY - md * 0.25f)
                    mouthPath.quadTo(gazeDx * 0.35f, mouthY + md, mw + gazeDx * 0.35f, mouthY - md * 0.25f)
                    canvas.drawPath(mouthPath, mouthPaint)
                }
            }
        }

        canvas.restoreToCount(visorClip)
        canvas.restoreToCount(save)
        drawParticles(canvas, bodyCenterX, bodyCenterY, size)
    }

    @androidx.annotation.VisibleForTesting
    internal fun chassisColorsForTone(isDark: Boolean): IntArray = when (finish) {
        NothingPrefs.PipFinish.STEEL -> if (isDark) {
            intArrayOf(0xFFA2C2D6.toInt(), 0xFF7496AC.toInt(), 0xFF4F6F84.toInt())
        } else {
            intArrayOf(0xFF7EA1B8.toInt(), 0xFF5A7E96.toInt(), 0xFF3C5C72.toInt())
        }
        NothingPrefs.PipFinish.OBSIDIAN -> if (isDark) {
            intArrayOf(0xFF565E6D.toInt(), 0xFF393F4B.toInt(), 0xFF222730.toInt())
        } else {
            intArrayOf(0xFF454C59.toInt(), 0xFF2E343F.toInt(), 0xFF1C2028.toInt())
        }
        NothingPrefs.PipFinish.CERAMIC -> if (isDark) {
            intArrayOf(0xFFF4F1E9.toInt(), 0xFFDCD6CA.toInt(), 0xFFB8B1A3.toInt())
        } else {
            intArrayOf(0xFFEBE7DC.toInt(), 0xFFD0C9BC.toInt(), 0xFFA9A294.toInt())
        }
        NothingPrefs.PipFinish.COPPER -> if (isDark) {
            intArrayOf(0xFFD2A174.toInt(), 0xFFA26E45.toInt(), 0xFF6E472A.toInt())
        } else {
            intArrayOf(0xFFBA8456.toInt(), 0xFF8C5B35.toInt(), 0xFF5D3B20.toInt())
        }
        NothingPrefs.PipFinish.SAGE -> if (isDark) {
            intArrayOf(0xFF9EC0B1.toInt(), 0xFF6D9283.toInt(), 0xFF45665A.toInt())
        } else {
            intArrayOf(0xFF7CA192.toInt(), 0xFF557A6B.toInt(), 0xFF365549.toInt())
        }
    }

    private companion object {
        const val BODY_STEPS = 56
        const val MAX_PARTICLES = 8
        const val IDLE_BLINK_INTERVAL_MS = 12_000L
        const val COZY_DOZE_IDLE_MS = 45_000L
        const val PK_NOTE = 0
        const val PK_HEART = 1
        const val PK_SPARK = 2
        const val PK_SLEEP_DOT = 3
        const val PK_PING = 4
        const val PK_CONFETTI = 5
        const val PK_QUERY = 6
    }
}
