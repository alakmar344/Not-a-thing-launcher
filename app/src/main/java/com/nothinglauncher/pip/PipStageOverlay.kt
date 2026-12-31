package com.nothinglauncher.pip

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Rect
import android.os.BatteryManager
import android.os.SystemClock
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.VisibleForTesting
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.dynamicanimation.animation.DynamicAnimation
import androidx.dynamicanimation.animation.SpringAnimation
import androidx.dynamicanimation.animation.SpringForce
import com.android.launcher3.Insettable
import com.android.launcher3.Launcher
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DayRolloverWatcher
import com.nothinglauncher.EssentialChecklist
import com.nothinglauncher.FocusSoundEngine
import com.nothinglauncher.FocusTimerRepository
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.MascotView
import com.nothinglauncher.MediaSessionRepository
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.NotificationDigestRepository
import com.nothinglauncher.PipCompanionSheet
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.WeatherRepository
import com.nothinglauncher.home.NothingLauncher
import com.nothinglauncher.perf.HomeSurfaceVisibility
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.widgets.HabitMatrixWidget
import java.util.Calendar
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sign

/**
 * In-world floating & dock-perched Home stage for Pip, mounted directly inside Launcher3's
 * [com.android.launcher3.dragndrop.DragLayer] without altering upstream AOSP sources.
 *
 * - Renders hero-scale (68dp) [MascotView] with grounded shadow directly on top of the Hotseat rim
 *   (or tucked playfully along left/right screen edges), never stealing touches outside Pip/Whisper.
 * - Supports tap-to-play, double-tap LOVE, rub-to-pet, antenna-poke, drag-and-snap magnetic perches,
 *   drag-item & Danger-Bar awareness, folder/popup peeks, and zero-idle telemetry whispers.
 */
class PipStageOverlay @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr), Insettable {

    private lateinit var mascot: MascotView
    private lateinit var whisperCard: LinearLayout
    private lateinit var whisperText: TextView
    private lateinit var whisperAction: TextView

    private val prefs by lazy(LazyThreadSafetyMode.NONE) { NothingPrefs.get(context) }
    private val density: Float get() = resources.displayMetrics.density
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val dragStartSlop get() = maxOf(touchSlop * 0.75f, 6f * density)

    private val safeInsets = Rect()
    private val dockBounds = Rect()
    private val hitRect = Rect()
    private val tmpLoc = IntArray(2)
    private val selfLoc = IntArray(2)

    private var snapAnimX: SpringAnimation? = null
    private var snapAnimY: SpringAnimation? = null
    private var whisperBg: LiquidGlassDrawable? = null
    private var whisperActionBg: LiquidGlassDrawable? = null
    private var lastNight: Boolean? = null

    private var tapCycleIndex = 0
    private var lastWhisperMs = 0L
    private var currentWhisperAction: (() -> Unit)? = null
    private val hideWhisperRunnable = Runnable { hideWhisper() }

    private var hostStarted = false
    private var observersActive = false
    private var whisperObserversActive = false
    private var batteryRegistered = false

    // Telemetry state diffing
    private var lastBatteryCharging: Boolean? = null
    private var lastBatteryLevel = -1
    private var lastMediaPlaying = false
    private var lastMediaTitle = ""
    private var lastNotifCount = -1
    private var lastNotifPriority = -1
    private var lastTimerRunning = false
    private var lastFocusSessionCount = -1
    private var lastHabitCount = -1

    // Optical transitions
    private var drawerProgress = 0f
    private var spaceProgress = 0f
    private var customizeProgress = 0f
    private var folderProgress = 0f

    private var customDockProvider: (() -> Rect?)? = null

    private val prefListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            NothingPrefs.K_SHOW_MASCOT,
            NothingPrefs.K_PIP_PRESENCE,
            NothingPrefs.K_PIP_WHISPERS,
            NothingPrefs.K_PIP_AMBIENT,
            NothingPrefs.K_ICON_SHAPE,
            NothingPrefs.K_ACCENT_PALETTE,
            NothingPrefs.K_FOCUS_MODE,
            NothingPrefs.K_NIGHT_DIM,
            NothingPrefs.K_PIP_FINISH,
            NothingPrefs.K_PIP_FLAIR,
            NothingPrefs.K_PIP_SIZE,
            NothingPrefs.K_PIP_PINNED_MOOD,
            NothingPrefs.K_PIP_NAME,
            NothingPrefs.K_HOME_MODE,
            NothingPrefs.K_AUTO_SCHEDULE_MODES,
            NothingPrefs.K_ULTRA_ECO -> {
                if (isAttachedToWindow) refreshFromPrefs(reposition = true)
            }
            NothingPrefs.K_PIP_ANCHOR,
            NothingPrefs.K_PIP_ANCHOR_X,
            NothingPrefs.K_PIP_ANCHOR_Y -> {
                if (isAttachedToWindow) reposition(animate = true)
            }
            NothingPrefs.K_HABIT_DATES -> {
                val count = prefs.habitDates.size
                if (lastHabitCount >= 0 && count > lastHabitCount && hostStarted && isStageEnabled()) {
                    mascot.reactCelebrate()
                    val streak = HabitMatrixWidget.computeStreak(prefs.habitDates).coerceAtLeast(1)
                    showWhisper(context.getString(R.string.nt_pip_whisper_streak, streak))
                }
                lastHabitCount = count
            }
        }
    }

    private val themeListener: () -> Unit = {
        if (isAttachedToWindow) post { refreshAppearance() }
    }

    private val mediaListener: (MediaSessionRepository.State) -> Unit = { st ->
        if (isAttachedToWindow) post { handleMediaUpdate(st) }
    }

    private val notifListener: (NotificationDigestRepository.Snapshot) -> Unit = { snap ->
        if (isAttachedToWindow) post { handleNotificationSnapshot(snap) }
    }

    private val timerListener: () -> Unit = {
        if (isAttachedToWindow) post { handleTimerUpdate() }
    }

    private val soundListener: (FocusSoundEngine.Profile) -> Unit = { prof ->
        if (isAttachedToWindow) post {
            syncContextMood()
            if (prof != FocusSoundEngine.Profile.OFF && hostStarted) {
                mascot.reactTap()
            }
        }
    }

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            handleBatteryIntent(intent)
        }
    }

    private val visibilityListener = { syncTelemetryAttachment() }

    override fun onFinishInflate() {
        super.onFinishInflate()
        mascot = findViewById(R.id.pipStageMascot)
        whisperCard = findViewById(R.id.pipWhisperCard)
        whisperText = findViewById(R.id.pipWhisperText)
        whisperAction = findViewById(R.id.pipWhisperAction)

        mascot.groundedShadow = true
        mascot.onIdleBeat = { beat -> handleIdleBeat(beat) }

        whisperCard.setOnClickListener {
            Tactile.tick(it)
            val act = currentWhisperAction
            hideWhisper()
            if (act != null) {
                act.invoke()
            } else {
                PipCompanionSheet.show(context)
            }
        }
        whisperAction.setOnClickListener {
            Tactile.confirm(it)
            val act = currentWhisperAction
            hideWhisper()
            act?.invoke() ?: PipCompanionSheet.show(context)
        }

        ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            safeInsets.set(bars.left, bars.top, bars.right, bars.bottom)
            reposition(animate = false)
            insets
        }

        installStageTouchController()
        DayRolloverWatcher.attach(this) {
            if (isAttachedToWindow) refreshFromPrefs(reposition = false)
        }
        refreshFromPrefs(reposition = false)
    }

    override fun setInsets(insets: Rect) {
        if (insets != safeInsets) {
            safeInsets.set(insets)
            reposition(animate = false)
        }
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        if (changed) {
            reposition(animate = false)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        PipInteractions.register(mascot, PipInteractions.Scope.HOME)
        HomeSurfaceVisibility.addListener(visibilityListener)
        prefs.addListener(prefListener)
        AccentTheme.addThemeListener(themeListener)
        lastHabitCount = prefs.habitDates.size
        lastFocusSessionCount = FocusTimerRepository.todayStats(context).first
        lastTimerRunning = FocusTimerRepository.snapshot(context).running
        refreshFromPrefs(reposition = true)
        syncTelemetryAttachment()
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(hideWhisperRunnable)
        snapAnimX?.cancel()
        snapAnimY?.cancel()
        PipInteractions.unregister(mascot)
        HomeSurfaceVisibility.removeListener(visibilityListener)
        prefs.removeListener(prefListener)
        AccentTheme.removeThemeListener(themeListener)
        detachTelemetryObservers()
        super.onDetachedFromWindow()
    }

    fun setHostStarted(started: Boolean) {
        hostStarted = started
        syncTelemetryAttachment()
    }

    private fun isStageEnabled(): Boolean =
        prefs.showMascot && prefs.pipPresenceMode == NothingPrefs.PipPresenceMode.STAGE

    private fun syncTelemetryAttachment() {
        val want = isAttachedToWindow &&
            hostStarted &&
            isStageEnabled() &&
            HomeSurfaceVisibility.isHostVisible(this)
        val wantWhispers = want &&
            prefs.pipWhispersEnabled &&
            !prefs.focusMode &&
            !com.nothinglauncher.mindful.FocusModes.shouldMuteWhispers(prefs)
        if (want && !observersActive) {
            attachTelemetryObservers(wantWhispers)
        } else if (!want && observersActive) {
            detachTelemetryObservers()
        } else if (want && wantWhispers != whisperObserversActive) {
            syncWhisperObservers(wantWhispers)
        }
    }

    private fun syncWhisperObservers(wantWhispers: Boolean) {
        if (wantWhispers && !whisperObserversActive) {
            whisperObserversActive = true
            MediaSessionRepository.addListener(mediaListener)
            val initialNotifs = NotificationDigestRepository.addListener(context, notifListener)
            lastNotifCount = initialNotifs.totalCount
            lastNotifPriority = initialNotifs.priorityCount
        } else if (!wantWhispers && whisperObserversActive) {
            whisperObserversActive = false
            MediaSessionRepository.removeListener(mediaListener)
            NotificationDigestRepository.removeListener(notifListener)
        }
    }

    private fun attachTelemetryObservers(wantWhispers: Boolean) {
        observersActive = true
        syncWhisperObservers(wantWhispers)
        FocusTimerRepository.addListener(timerListener)
        FocusSoundEngine.addListener(soundListener)
        if (!batteryRegistered) {
            try {
                val sticky = context.registerReceiver(
                    batteryReceiver,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
                        addAction(Intent.ACTION_POWER_CONNECTED)
                        addAction(Intent.ACTION_POWER_DISCONNECTED)
                    }
                )
                batteryRegistered = true
                handleBatteryIntent(sticky, suppressWhisper = true)
            } catch (_: Throwable) {
            }
        }
    }

    private fun detachTelemetryObservers() {
        observersActive = false
        syncWhisperObservers(false)
        FocusTimerRepository.removeListener(timerListener)
        FocusSoundEngine.removeListener(soundListener)
        if (batteryRegistered) {
            try {
                context.unregisterReceiver(batteryReceiver)
            } catch (_: Throwable) {
            }
            batteryRegistered = false
        }
    }

    fun refreshFromPrefs(reposition: Boolean = true) {
        val visible = isStageEnabled()
        visibility = if (visible) View.VISIBLE else View.GONE
        if (!visible) {
            snapAnimX?.cancel()
            snapAnimY?.cancel()
            hideWhisper()
            syncTelemetryAttachment()
            return
        }
        if (!prefs.pipWhispersEnabled || prefs.focusMode || com.nothinglauncher.mindful.FocusModes.shouldMuteWhispers(prefs)) {
            hideWhisper()
        }
        mascot.syncFromPrefs(context)
        mascot.ambientIdleEnabled = prefs.pipAmbientEnabled && !prefs.ultraEcoMode
        val targetSizePx = (prefs.pipStageSize.dp * density + 0.5f).toInt()
        val lp = mascot.layoutParams
        if (lp != null && (lp.width != targetSizePx || lp.height != targetSizePx)) {
            lp.width = targetSizePx
            lp.height = targetSizePx
            mascot.layoutParams = lp
        }
        refreshAppearance()
        syncContextMood()
        if (reposition) reposition(animate = false)
        syncTelemetryAttachment()
    }

    /** True when raw screen coordinates fall on interactive Pip UI (mascot or visible whisper bubble). */
    fun isTouchTargetHit(rawX: Float, rawY: Float): Boolean {
        if (!isShown || alpha <= 0.05f || !::mascot.isInitialized) return false
        val rx = rawX.toInt()
        val ry = rawY.toInt()
        if (mascot.isShown) {
            mascot.getLocationOnScreen(tmpLoc)
            val pad = (6f * density).toInt()
            hitRect.set(
                tmpLoc[0] - pad,
                tmpLoc[1] - pad,
                tmpLoc[0] + mascot.width + pad,
                tmpLoc[1] + mascot.height + pad
            )
            if (hitRect.contains(rx, ry)) return true
        }
        if (::whisperCard.isInitialized && whisperCard.isVisible) {
            whisperCard.getLocationOnScreen(tmpLoc)
            hitRect.set(
                tmpLoc[0],
                tmpLoc[1],
                tmpLoc[0] + whisperCard.width,
                tmpLoc[1] + whisperCard.height
            )
            if (hitRect.contains(rx, ry)) return true
        }
        return false
    }

    private fun refreshAppearance() {
        val isNight = LiquidGlassDrawable.isNight(context)
        if (lastNight != isNight || whisperCard.background == null) {
            lastNight = isNight
            whisperBg = LiquidGlassDrawable.forPill(context, darkMode = isNight)
            whisperCard.background = whisperBg
            val actBg = LiquidGlassDrawable.forPill(
                context,
                darkMode = isNight,
                radiusPx = 12f * density
            )
            whisperActionBg = actBg
            whisperAction.background = actBg
        } else {
            whisperBg?.invalidateSelf()
            whisperActionBg?.invalidateSelf()
        }
        whisperText.setTextColor(ContextCompat.getColor(context, R.color.text_primary))
        whisperAction.setTextColor(AccentTheme.accentColor(context))
        mascot.syncFromPrefs(context)
    }

    fun syncContextMood() {
        val resolved = if (lastBatteryCharging == true &&
            !FocusTimerRepository.snapshot(context).running &&
            !prefs.focusMode
        ) {
            MascotView.Mood.CHARGING
        } else {
            PipCompanionSheet.resolveContextMood(context)
        }
        mascot.mood = resolved
    }

    fun setOpticalDepth(
        drawer: Float,
        space: Float,
        customize: Float,
        folder: Float
    ) {
        drawerProgress = drawer.coerceIn(0f, 1f)
        spaceProgress = space.coerceIn(0f, 1f)
        customizeProgress = customize.coerceIn(0f, 1f)
        folderProgress = folder.coerceIn(0f, 1f)
        if (!isStageEnabled()) return

        val fullOcclude = maxOf(drawerProgress, spaceProgress)
        val alphaVal = ((1f - fullOcclude * 1.45f).coerceIn(0f, 1f)) *
            (1f - customizeProgress * 0.85f) *
            (1f - folderProgress * 0.25f)
        alpha = alphaVal
        val scale = 1f - 0.08f * maxOf(fullOcclude, customizeProgress * 0.8f)
        mascot.scaleX = scale
        mascot.scaleY = scale
        if (fullOcclude > 0.15f) hideWhisper()
    }

    // --- Environmental Event Handlers ---

    fun onHomeReturnGreeting(awayMs: Long) {
        if (!isStageEnabled() || awayMs < 90_000L) return
        syncContextMood()
        mascot.wakeFromDoze()
        mascot.reactTap()
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greet = when {
            hour in 5..11 -> context.getString(R.string.nt_pip_greet_morning)
            hour in 12..16 -> context.getString(R.string.nt_pip_greet_afternoon)
            hour in 17..21 -> context.getString(R.string.nt_pip_greet_evening)
            else -> context.getString(R.string.nt_pip_greet_night)
        }
        showWhisper(
            text = greet,
            actionLabel = context.getString(R.string.nt_pip_hub_action),
            durationMs = 3400L
        ) { PipCompanionSheet.show(context) }
    }

    fun onEmptyCanvasTap(rawX: Float, rawY: Float) {
        if (!isStageEnabled()) return
        mascot.lookAtScreenPoint(rawX, rawY, tiltToward = true)
        mascot.reactNod()
    }

    fun onWorkspaceScroll(dx: Float, atEdge: Boolean = false) {
        if (!isStageEnabled()) return
        mascot.applyWindMomentum(dx / 24f, 0f)
        if (atEdge && abs(dx) > 4f) {
            mascot.reactScroll(dx, 0f, fast = false)
        }
    }

    fun onWorkspacePageSettled() {
        if (!isStageEnabled()) return
        mascot.lookX = 0f
        mascot.lookY = 0f
        mascot.reactNod()
    }

    private var dragHoverZone = 0

    fun onDragSessionStart() {
        if (!isStageEnabled()) return
        dragHoverZone = 0
        mascot.wakeFromDoze()
        mascot.reactStartled()
    }

    fun onDragMove(rawX: Float, rawY: Float, overDangerBar: Boolean) {
        if (!isStageEnabled()) return
        mascot.lookAtScreenPoint(rawX, rawY, tiltToward = true)
        mascot.getLocationOnScreen(tmpLoc)
        val overSelf = rawX in tmpLoc[0].toFloat()..(tmpLoc[0] + mascot.width).toFloat() &&
            rawY in tmpLoc[1].toFloat()..(tmpLoc[1] + mascot.height).toFloat()
        val zone = when {
            overDangerBar -> 1
            overSelf -> 2
            else -> 0
        }
        if (zone != dragHoverZone) {
            dragHoverZone = zone
            when (zone) {
                1 -> {
                    mascot.reactStartled()
                    showWhisper(context.getString(R.string.nt_pip_whisper_drag_danger), durationMs = 1600L, forceInteractive = true)
                }
                2 -> {
                    mascot.reactDoubleTap()
                    showWhisper(context.getString(R.string.nt_pip_whisper_drag_self), durationMs = 1600L, forceInteractive = true)
                }
            }
        }
    }

    fun onDragSessionEnd(dropped: Boolean) {
        if (!isStageEnabled()) return
        dragHoverZone = 0
        mascot.lookX = 0f
        mascot.lookY = 0f
        if (dropped) {
            mascot.reactNod()
            showWhisper(context.getString(R.string.nt_pip_whisper_drag_drop), durationMs = 1700L, forceInteractive = true)
        }
    }

    fun onFolderOverlayChanged(open: Boolean, targetX: Float, targetY: Float) {
        if (!isStageEnabled()) return
        if (open) {
            val loc = IntArray(2)
            mascot.getLocationOnScreen(loc)
            val mascotCenterX = loc[0] + mascot.width * 0.5f
            mascot.lookAtScreenPoint(targetX, targetY, tiltToward = true)
            mascot.reactScroll(if (targetX < mascotCenterX) -10f else 10f, 0f, fast = false)
        } else {
            mascot.lookX = 0f
            mascot.lookY = 0f
            mascot.reactNod()
        }
    }

    fun onAppLaunching(targetX: Float, targetY: Float) {
        if (!isStageEnabled()) return
        mascot.lookAtScreenPoint(targetX, targetY, tiltToward = true)
        mascot.reactWink()
    }

    // --- System Telemetry Handlers ---

    private fun handleBatteryIntent(intent: Intent?, suppressWhisper: Boolean = false) {
        if (intent == null) return
        val lvl = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val pct = if (lvl >= 0 && scale > 0) (lvl * 100 / scale).coerceIn(0, 100) else lastBatteryLevel
        val st = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
        val charging = plugged || st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL

        val prevCharging = lastBatteryCharging
        val prevLevel = lastBatteryLevel
        lastBatteryCharging = charging
        lastBatteryLevel = pct
        syncContextMood()

        if (suppressWhisper || !hostStarted) return

        when {
            prevCharging == false && charging -> {
                mascot.reactBeaconFlare()
                val msg = if (pct >= 0) context.getString(R.string.nt_pip_whisper_charging, pct)
                else context.getString(R.string.nt_pip_whisper_charged)
                showWhisper(msg, durationMs = 2600L)
            }
            charging && pct == 100 && prevLevel in 0..99 -> {
                mascot.reactCelebrate()
                showWhisper(context.getString(R.string.nt_pip_whisper_charged), durationMs = 2800L)
            }
            !charging && pct in 1..15 && (prevLevel > 15 || prevLevel < 0) -> {
                mascot.reactStartled()
                showWhisper(context.getString(R.string.nt_pip_whisper_low_battery, pct), durationMs = 3000L)
            }
        }
    }

    private fun handleMediaUpdate(state: MediaSessionRepository.State) {
        val nowPlaying = state.hasSession && state.isPlaying
        val title = state.title.trim()
        val trackChanged = nowPlaying && title.isNotBlank() && (!lastMediaPlaying || title != lastMediaTitle)
        lastMediaPlaying = nowPlaying
        lastMediaTitle = title
        syncContextMood()
        if (trackChanged && hostStarted) {
            mascot.reactTap()
            showWhisper(context.getString(R.string.nt_pip_whisper_media, title.take(22)), durationMs = 2800L)
        }
    }

    private fun handleNotificationSnapshot(snap: NotificationDigestRepository.Snapshot) {
        val prevTotal = lastNotifCount
        val prevPrio = lastNotifPriority
        lastNotifCount = snap.totalCount
        lastNotifPriority = snap.priorityCount
        if (prevTotal < 0 || !hostStarted) return

        if (snap.priorityCount > prevPrio || snap.totalCount > prevTotal) {
            mascot.wakeFromDoze()
            mascot.lookY = -0.95f
            mascot.reactBeaconFlare()
            val msg = if (snap.totalCount > 1) {
                context.getString(R.string.nt_pip_whisper_notif_multi, snap.totalCount)
            } else {
                context.getString(R.string.nt_pip_whisper_notif)
            }
            showWhisper(msg, durationMs = 2400L)
        }
    }

    private fun handleTimerUpdate() {
        val snap = FocusTimerRepository.snapshot(context)
        val todayCount = snap.completedToday
        if (lastFocusSessionCount in 0 until todayCount && hostStarted) {
            mascot.reactCelebrate()
            showWhisper(context.getString(R.string.nt_pip_whisper_focus_done), durationMs = 3400L)
        } else if (snap.running && !lastTimerRunning && hostStarted) {
            mascot.reactNod()
        }
        lastTimerRunning = snap.running
        lastFocusSessionCount = todayCount
        syncContextMood()
    }

    private fun handleIdleBeat(beat: MascotView.IdleBeat) {
        if (beat == MascotView.IdleBeat.COZY_DOZE && prefs.pipWhispersEnabled && !prefs.focusMode) {
            showWhisper(context.getString(R.string.nt_pip_whisper_doze), durationMs = 2000L)
        }
    }

    // --- Direct Touch & Drag-to-Anchor Controller ---

    private fun installStageTouchController() {
        var downRawX = 0f
        var downRawY = 0f
        var prevRawX = 0f
        var prevRawY = 0f
        var startTransX = 0f
        var startTransY = 0f
        var draggingStage = false
        var petTravel = 0f
        var lastDirX = 0
        var reversals = 0
        var petTriggered = false
        var longPressFired = false
        var downOnAntenna = false
        var lastTapUpMs = 0L
        var activePointerId = MotionEvent.INVALID_POINTER_ID
        var tracker: VelocityTracker? = null

        val holdRunnable = Runnable {
            if (!draggingStage && !petTriggered) {
                longPressFired = true
                Tactile.confirm(mascot)
                hideWhisper()
                PipCompanionSheet.show(context)
            }
        }

        mascot.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) {
                v.removeCallbacks(holdRunnable)
                tracker?.recycle()
                tracker = null
                activePointerId = MotionEvent.INVALID_POINTER_ID
            }
        })

        mascot.setOnTouchListener { v, ev ->
            val mascotW = v.width.coerceAtLeast(1).toFloat()
            val mascotH = v.height.coerceAtLeast(1).toFloat()
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    activePointerId = ev.getPointerId(0)
                    v.parent?.requestDisallowInterceptTouchEvent(true)
                    mascot.wakeFromDoze()
                    snapAnimX?.cancel()
                    snapAnimY?.cancel()
                    downRawX = ev.rawX
                    downRawY = ev.rawY
                    prevRawX = ev.rawX
                    prevRawY = ev.rawY
                    startTransX = mascot.translationX
                    startTransY = mascot.translationY
                    draggingStage = false
                    petTravel = 0f
                    lastDirX = 0
                    reversals = 0
                    petTriggered = false
                    longPressFired = false
                    downOnAntenna = ev.y < mascotH * 0.28f && mascot.edgePeekSide == 0
                    mascot.isPressed = true
                    mascot.lookX = ((ev.x / mascotW) - 0.5f) * 2f
                    mascot.lookY = ((ev.y / mascotH) - 0.5f) * 2f
                    tracker?.recycle()
                    tracker = VelocityTracker.obtain().apply { addMovement(ev) }
                    mascot.removeCallbacks(holdRunnable)
                    mascot.postDelayed(holdRunnable, 480L)
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val idx = ev.findPointerIndex(activePointerId)
                    if (idx < 0) return@setOnTouchListener true
                    tracker?.addMovement(ev)
                    val pLoc = IntArray(2)
                    v.getLocationOnScreen(pLoc)
                    val curRawX = pLoc[0] + ev.getX(idx)
                    val curRawY = pLoc[1] + ev.getY(idx)
                    val totalDx = curRawX - downRawX
                    val totalDy = curRawY - downRawY
                    val stepDx = curRawX - prevRawX
                    val stepDy = curRawY - prevRawY
                    val stepDist = hypot(stepDx, stepDy)
                    petTravel += stepDist
                    prevRawX = curRawX
                    prevRawY = curRawY

                    if (abs(stepDx) > 2.5f * density) {
                        val s = sign(stepDx).toInt()
                        if (lastDirX != 0 && s != lastDirX) reversals++
                        lastDirX = s
                    }

                    val dist = hypot(totalDx, totalDy)
                    if (dist > touchSlop * 0.65f) {
                        mascot.removeCallbacks(holdRunnable)
                    }
                    if (!draggingStage && !petTriggered && !longPressFired) {
                        val horizontalRub = reversals >= 2 &&
                            petTravel > 34f * density &&
                            dist < 34f * density &&
                            abs(totalDx) >= abs(totalDy) &&
                            mascot.edgePeekSide == 0
                        if (horizontalRub) {
                            petTriggered = true
                            mascot.removeCallbacks(holdRunnable)
                            mascot.reactPet()
                            showWhisper(context.getString(R.string.nt_pip_whisper_pet), durationMs = 2000L, forceInteractive = true)
                            return@setOnTouchListener true
                        }
                        if (dist > dragStartSlop) {
                            draggingStage = true
                            v.parent?.requestDisallowInterceptTouchEvent(true)
                            mascot.removeCallbacks(holdRunnable)
                            hideWhisper()
                            mascot.liftFactor = 1f
                            mascot.edgePeekSide = 0
                            mascot.edgePeekAmount = 0f
                            Tactile.tick(mascot)
                        }
                    }

                    if (draggingStage) {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                        val minX = safeInsets.left - mascotW * 0.35f
                        val maxX = width - safeInsets.right - mascotW * 0.65f
                        val minY = safeInsets.top + 8f * density
                        val maxY = (height - safeInsets.bottom - mascotH).coerceAtLeast(minY)
                        mascot.translationX = (startTransX + totalDx).coerceIn(minX, maxX)
                        mascot.translationY = (startTransY + totalDy).coerceIn(minY, maxY)
                        mascot.windLeanDeg = (stepDx * 0.45f).coerceIn(-15f, 15f)
                        mascot.lookX = (stepDx / (16f * density)).coerceIn(-0.9f, 0.9f)
                        mascot.lookY = (stepDy / (16f * density)).coerceIn(-0.9f, 0.9f)
                    } else {
                        mascot.lookX = ((ev.getX(idx) / mascotW) - 0.5f) * 2f
                        mascot.lookY = ((ev.getY(idx) / mascotH) - 0.5f) * 2f
                    }
                    true
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    val upIdx = ev.actionIndex
                    if (ev.getPointerId(upIdx) == activePointerId && ev.pointerCount > 1) {
                        val newIdx = if (upIdx == 0) 1 else 0
                        activePointerId = ev.getPointerId(newIdx)
                        val pLoc = IntArray(2)
                        v.getLocationOnScreen(pLoc)
                        downRawX = pLoc[0] + ev.getX(newIdx)
                        downRawY = pLoc[1] + ev.getY(newIdx)
                        prevRawX = downRawX
                        prevRawY = downRawY
                        startTransX = mascot.translationX
                        startTransY = mascot.translationY
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    activePointerId = MotionEvent.INVALID_POINTER_ID
                    v.parent?.requestDisallowInterceptTouchEvent(false)
                    mascot.removeCallbacks(holdRunnable)
                    mascot.isPressed = false
                    mascot.liftFactor = 0f
                    mascot.lookX = 0f
                    mascot.lookY = 0f

                    val vx = tracker?.run {
                        computeCurrentVelocity(1000)
                        xVelocity
                    } ?: 0f
                    val vy = tracker?.yVelocity ?: 0f
                    tracker?.recycle()
                    tracker = null

                    val dist = hypot(ev.rawX - downRawX, ev.rawY - downRawY)
                    when {
                        draggingStage -> finishDragAndSnap(vx, vy)
                        ev.actionMasked == MotionEvent.ACTION_UP && !longPressFired && !petTriggered && dist <= touchSlop * 1.3f -> {
                            v.performClick()
                            val now = SystemClock.uptimeMillis()
                            if (mascot.edgePeekSide != 0) {
                                prefs.resetPipPerch()
                                mascot.reactTap()
                                reposition(animate = true)
                                showWhisper(context.getString(R.string.nt_pip_whisper_peek_back), durationMs = 2200L, forceInteractive = true)
                            } else if (now - lastTapUpMs <= 320L) {
                                lastTapUpMs = 0L
                                mascot.reactDoubleTap()
                                showWhisper(context.getString(R.string.nt_pip_whisper_love), durationMs = 2000L, forceInteractive = true)
                            } else {
                                lastTapUpMs = now
                                handlePrimaryTap(fromAntenna = downOnAntenna)
                            }
                        }
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun finishDragAndSnap(vx: Float, vy: Float) {
        val w = width.coerceAtLeast(1).toFloat()
        val h = height.coerceAtLeast(1).toFloat()
        val pipW = mascot.width.coerceAtLeast((68f * density).toInt()).toFloat()
        val pipH = mascot.height.coerceAtLeast((68f * density).toInt()).toFloat()
        val dock = resolveDockBounds()

        val predCenterX = mascot.translationX + pipW * 0.5f + vx * 0.08f
        val predBottom = mascot.translationY + pipH + vy * 0.08f

        val fastFling = hypot(vx, vy) > 1550f * density
        val leftThreshold = safeInsets.left + 16f * density
        val rightThreshold = w - safeInsets.right - 16f * density

        when {
            predCenterX < leftThreshold -> {
                prefs.pipAnchor = NothingPrefs.PipAnchor.EDGE_PEEK_LEFT
                prefs.pipAnchorY01 = (mascot.translationY / h).coerceIn(0.14f, 0.78f)
            }
            predCenterX > rightThreshold -> {
                prefs.pipAnchor = NothingPrefs.PipAnchor.EDGE_PEEK_RIGHT
                prefs.pipAnchorY01 = (mascot.translationY / h).coerceIn(0.14f, 0.78f)
            }
            !dock.isEmpty &&
                mascot.translationY + pipH >= dock.top - 34f * density &&
                abs(predBottom - dock.top) <= 34f * density -> {
                val third = (dock.width().coerceAtLeast(1)) / 3f
                prefs.pipAnchor = when {
                    predCenterX < dock.left + third -> NothingPrefs.PipAnchor.DOCK_LEFT
                    predCenterX > dock.right - third -> NothingPrefs.PipAnchor.DOCK_RIGHT
                    else -> NothingPrefs.PipAnchor.DOCK_CENTER
                }
            }
            else -> {
                val usableW = (w - safeInsets.left - safeInsets.right - 16f * density - pipW).coerceAtLeast(1f)
                val maxTopY = ((if (dock.isEmpty) h - safeInsets.bottom - 142f * density else dock.top.toFloat()) - pipH)
                val minTopY = safeInsets.top + 16f * density
                val usableH = (maxTopY - minTopY).coerceAtLeast(1f)
                prefs.pipAnchor = NothingPrefs.PipAnchor.CUSTOM
                prefs.pipAnchorX01 = ((mascot.translationX - (safeInsets.left + 8f * density)) / usableW).coerceIn(0f, 1f)
                prefs.pipAnchorY01 = ((mascot.translationY - minTopY) / usableH).coerceIn(0f, 1f)
            }
        }

        reposition(animate = true)
        if (fastFling && mascot.edgePeekSide == 0) {
            mascot.reactDizzy(if (vx >= 0f) 16f else -16f)
            showWhisper(context.getString(R.string.nt_pip_whisper_dizzy), durationMs = 2000L)
        } else if (mascot.edgePeekSide == 0) {
            mascot.reactNod()
        }
    }

    // --- Smart Anchor Placement & Whisper Bubble Positioning ---

    fun setDockBoundsProviderForTests(provider: (() -> Rect?)?) {
        customDockProvider = provider
    }

    private fun resolveDockBounds(): Rect {
        customDockProvider?.invoke()?.let {
            dockBounds.set(it)
            return dockBounds
        }
        val launcher = try {
            Launcher.getLauncher(context)
        } catch (_: RuntimeException) {
            null
        }
        val dockView = launcher?.hotseat?.shortcutsAndWidgets ?: launcher?.hotseat?.qsb
        if (dockView != null && dockView.isAttachedToWindow && dockView.width > 0 && dockView.height > 0 && isAttachedToWindow) {
            getLocationInWindow(selfLoc)
            dockView.getLocationInWindow(tmpLoc)
            val l = tmpLoc[0] - selfLoc[0]
            val t = tmpLoc[1] - selfLoc[1]
            dockBounds.set(l, t, l + dockView.width, t + dockView.height)
            return dockBounds
        }
        dockBounds.setEmpty()
        return dockBounds
    }

    fun reposition(animate: Boolean) {
        if (!::mascot.isInitialized || width <= 0 || height <= 0) return
        val w = width.toFloat()
        val h = height.toFloat()
        val pipW = mascot.measuredWidth.takeIf { it > 0 }?.toFloat() ?: (68f * density)
        val pipH = mascot.measuredHeight.takeIf { it > 0 }?.toFloat() ?: (68f * density)
        val dock = resolveDockBounds()
        val defaultDockTop = if (!dock.isEmpty) dock.top.toFloat() else (h - safeInsets.bottom - 142f * density)
        val dockLeft = if (!dock.isEmpty) dock.left.toFloat() else (safeInsets.left + 16f * density)
        val dockRight = if (!dock.isEmpty) dock.right.toFloat() else (w - safeInsets.right - 16f * density)

        val anchor = prefs.pipAnchor
        var tx = 0f
        var ty = 0f
        var peekSide = 0
        var peekAmount = 0f

        when (anchor) {
            NothingPrefs.PipAnchor.DOCK_RIGHT -> {
                tx = dockRight - pipW - 8f * density
                ty = defaultDockTop - pipH - 2f * density
            }
            NothingPrefs.PipAnchor.DOCK_CENTER -> {
                tx = (dockLeft + dockRight) * 0.5f - pipW * 0.5f
                ty = defaultDockTop - pipH - 2f * density
            }
            NothingPrefs.PipAnchor.DOCK_LEFT -> {
                tx = dockLeft + 8f * density
                ty = defaultDockTop - pipH - 2f * density
            }
            NothingPrefs.PipAnchor.EDGE_PEEK_LEFT -> {
                tx = safeInsets.left - pipW * 0.16f
                ty = (h * prefs.pipAnchorY01).coerceIn(safeInsets.top + 48f * density, (defaultDockTop - pipH).coerceAtLeast(safeInsets.top + 48f * density))
                peekSide = -1
                peekAmount = 0.86f
            }
            NothingPrefs.PipAnchor.EDGE_PEEK_RIGHT -> {
                tx = w - safeInsets.right - pipW * 0.84f
                ty = (h * prefs.pipAnchorY01).coerceIn(safeInsets.top + 48f * density, (defaultDockTop - pipH).coerceAtLeast(safeInsets.top + 48f * density))
                peekSide = 1
                peekAmount = 0.86f
            }
            NothingPrefs.PipAnchor.CUSTOM -> {
                val usableW = (w - safeInsets.left - safeInsets.right - 16f * density - pipW).coerceAtLeast(1f)
                val minTopY = safeInsets.top + 16f * density
                val maxTopY = (defaultDockTop - pipH).coerceAtLeast(minTopY)
                val usableH = (maxTopY - minTopY).coerceAtLeast(1f)
                tx = safeInsets.left + 8f * density + usableW * prefs.pipAnchorX01
                ty = minTopY + usableH * prefs.pipAnchorY01
            }
        }

        if (peekSide == 0) {
            tx = tx.coerceIn(safeInsets.left + 4f * density, (w - safeInsets.right - pipW - 4f * density).coerceAtLeast(safeInsets.left + 4f * density))
            ty = ty.coerceIn(safeInsets.top + 8f * density, (h - safeInsets.bottom - pipH - 4f * density).coerceAtLeast(safeInsets.top + 8f * density))
        }

        mascot.edgePeekSide = peekSide
        mascot.edgePeekAmount = peekAmount

        if (animate && isAttachedToWindow && VisualTier.motionAllowed(context)) {
            val sx = snapAnimX ?: SpringAnimation(mascot, DynamicAnimation.TRANSLATION_X, tx).apply {
                spring = SpringForce(tx).apply { stiffness = 340f; dampingRatio = 0.68f }
                snapAnimX = this
            }
            sx.spring.finalPosition = tx
            sx.animateToFinalPosition(tx)

            val sy = snapAnimY ?: SpringAnimation(mascot, DynamicAnimation.TRANSLATION_Y, ty).apply {
                spring = SpringForce(ty).apply { stiffness = 340f; dampingRatio = 0.68f }
                snapAnimY = this
            }
            sy.spring.finalPosition = ty
            sy.animateToFinalPosition(ty)
        } else {
            snapAnimX?.cancel()
            snapAnimY?.cancel()
            mascot.translationX = tx
            mascot.translationY = ty
        }
        positionBubbleNearMascot(tx, ty, pipW, pipH)
    }

    private fun positionBubbleNearMascot(mx: Float, my: Float, pipW: Float, pipH: Float) {
        if (!whisperCard.isVisible) return
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        whisperCard.measure(
            MeasureSpec.makeMeasureSpec((w * 0.72f).toInt().coerceAtLeast(120), MeasureSpec.AT_MOST),
            MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED)
        )
        val bw = whisperCard.measuredWidth.toFloat()
        val bh = whisperCard.measuredHeight.toFloat()
        val minX = safeInsets.left + 10f * density
        val maxX = (w - safeInsets.right - 10f * density - bw).coerceAtLeast(minX)
        val preferredX = mx + pipW * 0.5f - bw * 0.5f
        val bx = preferredX.coerceIn(minX, maxX)
        val aboveY = my - bh - 6f * density
        val by = if (aboveY >= safeInsets.top + 8f * density) aboveY else (my + pipH + 6f * density)
        whisperCard.translationX = bx
        whisperCard.translationY = by.coerceIn(safeInsets.top + 8f * density, (h - safeInsets.bottom - bh - 8f * density).coerceAtLeast(0f))
    }

    private fun handlePrimaryTap(fromAntenna: Boolean) {
        if (fromAntenna) {
            mascot.reactAntennaPoke()
            showSmartContextWhisper(fromAntenna = true)
            return
        }
        when (prefs.pipTapAction) {
            NothingPrefs.PipTapAction.HUB -> {
                mascot.reactGreetWave()
                hideWhisper()
                PipCompanionSheet.show(context)
            }
            NothingPrefs.PipTapAction.FOCUS -> {
                val st = FocusTimerRepository.snapshot(context)
                if (!st.running && st.finished) FocusTimerRepository.setPresetMinutes(context, 25)
                FocusTimerRepository.toggleStartPause(context)
                mascot.reactNod()
                val nextSt = FocusTimerRepository.snapshot(context)
                showWhisper(
                    text = if (nextSt.running) {
                        context.getString(R.string.nt_companion_focus, nextSt.display)
                    } else {
                        context.getString(R.string.nt_pip_timer_paused)
                    },
                    actionLabel = context.getString(R.string.nt_pip_hub_action),
                    forceInteractive = true
                ) { PipCompanionSheet.show(context) }
            }
            NothingPrefs.PipTapAction.CHECKLIST -> {
                val pending = EssentialChecklist.nextPending(prefs.essentialNote)
                if (pending != null) {
                    mascot.reactHelping()
                    showWhisper(
                        text = context.getString(R.string.nt_pip_next_fmt, pending.text.take(26)),
                        actionLabel = context.getString(R.string.nt_pip_done_chip),
                        forceInteractive = true
                    ) {
                        prefs.essentialNote = EssentialChecklist.toggleLine(prefs.essentialNote, pending.lineIndex)
                        mascot.reactCelebrate()
                        showWhisper(
                            context.getString(R.string.nt_pip_checked_fmt, pending.text.take(22)),
                            durationMs = 2000L,
                            forceInteractive = true
                        )
                    }
                } else {
                    mascot.reactGreetWave()
                    PipCompanionSheet.show(context)
                }
            }
            NothingPrefs.PipTapAction.HABIT -> {
                if (!HabitMatrixWidget.isDoneToday(prefs)) {
                    HabitMatrixWidget.toggleToday(prefs)
                    mascot.reactCelebrate()
                    val streak = HabitMatrixWidget.computeStreak(prefs.habitDates).coerceAtLeast(1)
                    showWhisper(
                        text = "${HabitMatrixWidget.formattedHabitTitle(prefs)} · ${streak}d!",
                        actionLabel = context.getString(R.string.nt_pip_open_habit_log),
                        forceInteractive = true
                    ) { HabitMatrixWidget.showHistorySheet(context) }
                } else {
                    mascot.reactCelebrate()
                    HabitMatrixWidget.showHistorySheet(context)
                }
            }
            NothingPrefs.PipTapAction.WHISPER -> {
                mascot.reactTap()
                showSmartContextWhisper(fromAntenna = false)
            }
        }
    }

    private fun showSmartContextWhisper(fromAntenna: Boolean) {
        val timer = FocusTimerRepository.snapshot(context)
        val habitDone = HabitMatrixWidget.isDoneToday(prefs)
        val habitLabel = HabitMatrixWidget.formattedHabitTitle(prefs)
        val pendingTask = EssentialChecklist.nextPending(prefs.essentialNote)
        val media = MediaSessionRepository.state
        val weather = WeatherRepository.cached(prefs)

        if (fromAntenna) {
            val notifSnap = NotificationDigestRepository.current(context)
            when {
                notifSnap.totalCount > 0 -> showWhisper(
                    context.getString(R.string.nt_pip_whisper_notif_multi, notifSnap.totalCount),
                    actionLabel = context.getString(R.string.nt_pip_hub_action),
                    forceInteractive = true
                ) { PipCompanionSheet.show(context) }
                lastBatteryLevel in 0..20 && lastBatteryCharging != true -> showWhisper(
                    context.getString(R.string.nt_pip_whisper_low_battery, lastBatteryLevel),
                    actionLabel = context.getString(R.string.nt_pip_hub_action),
                    forceInteractive = true
                ) { PipCompanionSheet.show(context) }
                lastBatteryCharging == true && lastBatteryLevel >= 0 -> showWhisper(
                    context.getString(R.string.nt_pip_whisper_charging, lastBatteryLevel),
                    actionLabel = context.getString(R.string.nt_pip_hub_action),
                    forceInteractive = true
                ) { PipCompanionSheet.show(context) }
                weather != null -> showWhisper(
                    context.getString(R.string.nt_companion_weather, weather.temperature, weather.condition),
                    actionLabel = context.getString(R.string.nt_pip_hub_action),
                    forceInteractive = true
                ) { PipCompanionSheet.show(context) }
                else -> showWhisper(
                    "${prefs.pipName}: ${PipCompanionSheet.resolveSmartWhisper(context)}",
                    actionLabel = context.getString(R.string.nt_pip_hub_action),
                    forceInteractive = true
                ) { PipCompanionSheet.show(context) }
            }
            return
        }

        val slot = tapCycleIndex++ % 3
        when {
            timer.running -> showWhisper(
                context.getString(R.string.nt_companion_focus, timer.display),
                actionLabel = context.getString(R.string.nt_pip_pause_chip),
                forceInteractive = true
            ) { FocusTimerRepository.toggleStartPause(context) }
            pendingTask != null && slot != 1 -> showWhisper(
                context.getString(R.string.nt_pip_next_fmt, pendingTask.text.take(26)),
                actionLabel = context.getString(R.string.nt_pip_done_chip),
                forceInteractive = true
            ) {
                prefs.essentialNote = EssentialChecklist.toggleLine(prefs.essentialNote, pendingTask.lineIndex)
                mascot.reactCelebrate()
            }
            !habitDone && slot == 0 -> showWhisper(
                context.getString(R.string.nt_pip_habit_ready_fmt, habitLabel),
                actionLabel = context.getString(R.string.nt_companion_action_log),
                forceInteractive = true
            ) { HabitMatrixWidget.toggleToday(prefs) }
            media.hasSession && media.isPlaying && media.title.isNotBlank() && slot == 1 -> showWhisper(
                context.getString(R.string.nt_pip_whisper_media, media.title.take(18)),
                actionLabel = context.getString(R.string.nt_pip_hub_action),
                forceInteractive = true
            ) { PipCompanionSheet.show(context) }
            weather != null && slot == 2 -> showWhisper(
                context.getString(R.string.nt_companion_weather, weather.temperature, weather.condition),
                actionLabel = context.getString(R.string.nt_pip_hub_action),
                forceInteractive = true
            ) { PipCompanionSheet.show(context) }
            else -> showWhisper(
                PipCompanionSheet.resolveSmartWhisper(context),
                actionLabel = context.getString(R.string.nt_pip_hub_action),
                forceInteractive = true
            ) { PipCompanionSheet.show(context) }
        }
    }

    fun showWhisper(
        text: String,
        actionLabel: String? = null,
        durationMs: Long = 3200L,
        forceInteractive: Boolean = false,
        onAction: (() -> Unit)? = null
    ) {
        if (prefs.focusMode) return
        if (!forceInteractive && (com.nothinglauncher.mindful.FocusModes.shouldMuteWhispers(prefs) || !prefs.pipWhispersEnabled)) return
        val now = SystemClock.uptimeMillis()
        if (!forceInteractive && lastWhisperMs > 0L && now - lastWhisperMs < 950L) return
        lastWhisperMs = now

        refreshAppearance()
        whisperText.text = text
        currentWhisperAction = onAction
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            whisperAction.text = actionLabel
            whisperAction.isVisible = true
        } else {
            whisperAction.isVisible = false
        }

        whisperCard.isVisible = true
        val pipW = mascot.width.takeIf { it > 0 }?.toFloat() ?: (54f * density)
        val pipH = mascot.height.takeIf { it > 0 }?.toFloat() ?: (54f * density)
        positionBubbleNearMascot(mascot.translationX, mascot.translationY, pipW, pipH)

        whisperCard.animate().cancel()
        if (VisualTier.motionAllowed(context)) {
            whisperCard.alpha = 0f
            whisperCard.scaleX = 0.88f
            whisperCard.scaleY = 0.88f
            whisperCard.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(170L)
                .start()
        } else {
            whisperCard.alpha = 1f
            whisperCard.scaleX = 1f
            whisperCard.scaleY = 1f
        }
        removeCallbacks(hideWhisperRunnable)
        postDelayed(hideWhisperRunnable, durationMs)
    }

    fun hideWhisper() {
        removeCallbacks(hideWhisperRunnable)
        currentWhisperAction = null
        if (!::whisperCard.isInitialized || !whisperCard.isVisible) return
        whisperCard.animate().cancel()
        if (isAttachedToWindow && VisualTier.motionAllowed(context)) {
            whisperCard.animate()
                .alpha(0f)
                .scaleX(0.92f)
                .scaleY(0.92f)
                .setDuration(130L)
                .withEndAction { whisperCard.isVisible = false }
                .start()
        } else {
            whisperCard.isVisible = false
        }
    }

    @VisibleForTesting
    internal fun mascotViewForTests(): MascotView = mascot

    @VisibleForTesting
    internal fun isWhisperVisibleForTests(): Boolean = ::whisperCard.isInitialized && whisperCard.isVisible

    @VisibleForTesting
    internal fun whisperTextForTests(): String = if (::whisperText.isInitialized) whisperText.text.toString() else ""
}
