package com.nothinglauncher.space

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.dynamicanimation.animation.SpringAnimation
import com.android.launcher3.Insettable
import com.android.launcher3.InsettableFrameLayout
import com.android.launcher3.Launcher
import com.android.launcher3.Utilities
import com.android.systemui.plugins.shared.LauncherOverlayManager
import com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlayCallbacks
import com.android.systemui.plugins.shared.LauncherOverlayManager.LauncherOverlayTouchProxy
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DayRolloverWatcher
import com.nothinglauncher.DotBarView
import com.nothinglauncher.DotGridDrawable
import com.nothinglauncher.DotMatrixView
import com.nothinglauncher.FocusSoundEngine
import com.nothinglauncher.FocusTimerRepository
import com.nothinglauncher.HardwareControlRepository
import com.nothinglauncher.Intents
import com.nothinglauncher.MediaArtDotsView
import com.nothinglauncher.MediaDotsView
import com.nothinglauncher.MediaSessionRepository
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.NotificationDigestRepository
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.VoiceMemoRepository
import com.nothinglauncher.WeatherRepository
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.widgets.HabitMatrixWidget
import com.nothinglauncher.widgets.HabitPegboardView
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * In-process -1 "Essential Space" overlay wired directly into Launcher3's
 * [LauncherOverlayManager] + [LauncherOverlayTouchProxy] contract.
 *
 * Swiping right from page 0 reveals Essential Space 1:1 with the finger:
 * daily briefing, hardware switchboard (torch, focus mode, caffeine, ringer),
 * scratchpad note + voice memos, live focus timer, and device vitals.
 */
class EssentialSpaceOverlay(
    private val launcher: Launcher,
    private val onRequestRecordPermission: () -> Unit = {},
    private val onFocusModeToggled: () -> Unit = {}
) : LauncherOverlayManager, LauncherOverlayTouchProxy {

    private var callbacks: LauncherOverlayCallbacks? = null
    private var rootView: View? = null
    private var progress: Float = 0f
    private var flingVelocity: Float = 0f
    private var settleAnimator: SpringAnimation? = null
    private var attached = false
    private val isRtl get() = Utilities.isRtl(launcher.resources)

    private val handler = Handler(Looper.getMainLooper())
    private var tickerRunning = false
    private val tickRunnable = object : Runnable {
        override fun run() {
            if (!tickerRunning || progress <= 0f) {
                tickerRunning = false
                return
            }
            refreshDynamicCounters()
            if (shouldKeepTicking()) {
                handler.postDelayed(this, if (VoiceMemoRepository.isRecording) 500L else 1000L)
            } else {
                tickerRunning = false
            }
        }
    }

    private fun shouldKeepTicking(): Boolean =
        VoiceMemoRepository.isRecording || FocusTimerRepository.snapshot(launcher).running

    private var hardwareLayerActive = false
    private var lastDigestSig: String? = null
    private val cal = Calendar.getInstance()
    private val memoListener: () -> Unit = {
        bindMemoRow()
        if (progress > 0f && VoiceMemoRepository.isRecording) startTickers()
    }
    private val timerListener: () -> Unit = {
        refreshDynamicCounters()
        if (progress > 0f && shouldKeepTicking()) startTickers()
    }
    private val torchListener: (Boolean) -> Unit = { bindHardwarePills() }
    private val weatherListener: (WeatherRepository.Weather?) -> Unit = { bindBriefing() }
    private val mediaListener: (MediaSessionRepository.State) -> Unit = { bindMedia(it) }
    private val digestListener: (NotificationDigestRepository.Snapshot) -> Unit = { bindDigest(it) }
    private val soundscapeListener: (FocusSoundEngine.Profile) -> Unit = { bindSoundscape() }
    private var listenersRegistered = false
    private var applyInsetRect: ((Rect) -> Unit)? = null

    val isShown: Boolean get() = progress > 0.01f

    @androidx.annotation.VisibleForTesting
    internal fun isViewMounted(): Boolean = rootView != null

    override fun onAttachedToWindow() {
        attached = true
        launcher.workspace?.setLauncherOverlay(this)
    }

    override fun onDetachedFromWindow() {
        attached = false
        stopTickers()
        unregisterListeners()
        settleAnimator?.cancel()
        setOverlayHardwareLayer(false)
        launcher.workspace?.setLauncherOverlay(null)
        rootView?.let { v -> (v.parent as? ViewGroup)?.removeView(v) }
        rootView = null
        lastDigestSig = null
    }

    private fun setOverlayHardwareLayer(enabled: Boolean) {
        if (hardwareLayerActive == enabled) return
        hardwareLayerActive = enabled
        val type = if (enabled) View.LAYER_TYPE_HARDWARE else View.LAYER_TYPE_NONE
        rootView?.setLayerType(type, null)
    }

    override fun setOverlayCallbacks(callbacks: LauncherOverlayCallbacks?) {
        this.callbacks = callbacks
        callbacks?.onOverlayScrollChanged(progress)
    }

    override fun onFlingVelocity(velocity: Float) {
        flingVelocity = velocity
    }

    override fun onOverlayMotionEvent(ev: MotionEvent, scrollProgress: Float) {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                settleAnimator?.cancel()
                flingVelocity = 0f
                ensureViewMounted()
            }
            MotionEvent.ACTION_MOVE -> {
                applyProgress(scrollProgress.coerceIn(0f, 1f))
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val open = shouldSettleOpen(progress, flingVelocity)
                animateTo(if (open) 1f else 0f)
            }
        }
    }

    override fun openOverlay() {
        ensureViewMounted()
        animateTo(1f)
    }

    override fun hideOverlay(duration: Int) {
        if (progress <= 0f && rootView?.visibility != View.VISIBLE) return
        if (duration <= 0) {
            settleAnimator?.cancel()
            applyProgress(0f)
        } else {
            animateTo(0f, duration.toLong())
        }
    }

    /** Predictive back gesture scrub (`0` = untouched/open, `1` = fully pulled back). */
    fun scrubBackProgress(backFraction: Float) {
        if (progress <= 0f && rootView?.visibility != View.VISIBLE) return
        settleAnimator?.cancel()
        val f = backFraction.coerceIn(0f, 1f)
        applyProgress((1f - f * 0.65f).coerceIn(0.05f, 1f))
    }

    /** Snaps -1 Space smoothly back open when a predictive back gesture is cancelled. */
    fun cancelBackScrub() {
        if (progress <= 0f && rootView?.visibility != View.VISIBLE) return
        animateTo(1f, 220L)
    }

    override fun onActivityResumed() {
        applyCaffeineFlag()
        if (progress > 0f) {
            registerListeners()
            bindAll()
            startTickers()
        }
    }

    override fun onActivityPaused() {
        stopTickers()
        unregisterListeners()
        VoiceMemoRepository.stopPlayback()
    }

    override fun onActivityDestroyed() {
        stopTickers()
        collectorScope.cancel()
        VoiceMemoRepository.releaseAll()
        unregisterListeners()
    }

    private fun registerListeners() {
        if (listenersRegistered) return
        listenersRegistered = true
        HardwareControlRepository.addTorchListener(launcher, torchListener)
        VoiceMemoRepository.addListener(memoListener)
        FocusTimerRepository.addListener(timerListener)
        WeatherRepository.addListener(NothingPrefs.get(launcher), weatherListener)
        if (rootView?.findViewById<View?>(R.id.spaceMediaCard) != null) {
            MediaSessionRepository.start(launcher.applicationContext)
            MediaSessionRepository.addListener(mediaListener)
        }
        FocusSoundEngine.addListener(soundscapeListener)
        NotificationDigestRepository.addListener(launcher, digestListener)
    }

    private fun unregisterListeners() {
        if (!listenersRegistered) return
        listenersRegistered = false
        HardwareControlRepository.removeTorchListener(torchListener)
        VoiceMemoRepository.removeListener(memoListener)
        FocusTimerRepository.removeListener(timerListener)
        WeatherRepository.removeListener(weatherListener)
        MediaSessionRepository.removeListener(mediaListener)
        FocusSoundEngine.removeListener(soundscapeListener)
        NotificationDigestRepository.removeListener(digestListener)
    }

    private fun shouldSettleOpen(p: Float, velocity: Float): Boolean {
        val threshold = ViewConfiguration.get(launcher).scaledMinimumFlingVelocity * 1.4f
        val towardOpen = if (isRtl) velocity < -threshold else velocity > threshold
        val towardClose = if (isRtl) velocity > threshold else velocity < -threshold
        return when {
            towardOpen -> true
            towardClose -> false
            else -> p >= 0.30f
        }
    }

    private fun animateTo(target: Float, durationMs: Long = 260L) {
        settleAnimator?.cancel()
        val start = progress
        if (start == target) {
            applyProgress(target)
            return
        }
        val stiffness = if (durationMs <= 200L) SpringMotion.SHEET_STIFFNESS else SpringMotion.CALM_STIFFNESS
        val damping = if (durationMs <= 200L) SpringMotion.SHEET_DAMPING else SpringMotion.CALM_DAMPING
        settleAnimator = SpringMotion.springFloat(
            context = launcher,
            start = start,
            target = target,
            stiffness = stiffness,
            dampingRatio = damping,
            onUpdate = { v -> applyProgress(v.coerceIn(0f, 1f)) },
            onEnd = { cancelled -> if (!cancelled) applyProgress(target) }
        )
    }

    private fun ensureViewMounted(): View {
        rootView?.let { return it }
        val dragLayer = launcher.dragLayer
        // DragLayer registers as a LauncherOverlayCallbacks and fades itself to alpha=0 / +width on
        // overlay progress, so the -1 overlay must sit as a sibling above DragLayer (in LauncherRootView).
        val host: ViewGroup = (dragLayer?.parent as? ViewGroup) ?: launcher.rootView ?: dragLayer
        val slop = ViewConfiguration.get(launcher).scaledTouchSlop
        val wrapper = object : FrameLayout(launcher), Insettable {
            private var downX = 0f
            private var downY = 0f
            private var activePointerId = MotionEvent.INVALID_POINTER_ID
            private var dragging = false
            private var tracker: VelocityTracker? = null

            override fun setInsets(insets: Rect) {
                applyInsetRect?.invoke(insets)
            }

            override fun onDetachedFromWindow() {
                tracker?.recycle()
                tracker = null
                activePointerId = MotionEvent.INVALID_POINTER_ID
                super.onDetachedFromWindow()
            }

            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        activePointerId = ev.getPointerId(0)
                        downX = ev.getX(0)
                        downY = ev.getY(0)
                        dragging = false
                        tracker?.recycle()
                        tracker = VelocityTracker.obtain().apply { addMovement(ev) }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if (dragging) return true
                        val idx = ev.findPointerIndex(activePointerId)
                        if (idx < 0) return super.onInterceptTouchEvent(ev)
                        tracker?.addMovement(ev)
                        val dx = ev.getX(idx) - downX
                        val dy = ev.getY(idx) - downY
                        val closingDrag = if (isRtl) dx > slop else dx < -slop
                        if (closingDrag && abs(dx) > abs(dy) * 1.4f) {
                            dragging = true
                            settleAnimator?.cancel()
                            return true
                        }
                    }
                    MotionEvent.ACTION_POINTER_UP -> {
                        val upIdx = ev.actionIndex
                        if (ev.getPointerId(upIdx) == activePointerId && ev.pointerCount > 1) {
                            val newIdx = if (upIdx == 0) 1 else 0
                            activePointerId = ev.getPointerId(newIdx)
                            downX = ev.getX(newIdx)
                            downY = ev.getY(newIdx)
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                        if (!dragging) {
                            tracker?.recycle()
                            tracker = null
                        }
                    }
                }
                return super.onInterceptTouchEvent(ev)
            }

            override fun onTouchEvent(ev: MotionEvent): Boolean {
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        activePointerId = ev.getPointerId(0)
                        downX = ev.getX(0)
                        downY = ev.getY(0)
                        dragging = false
                        tracker?.recycle()
                        tracker = VelocityTracker.obtain().apply { addMovement(ev) }
                        return true
                    }
                    MotionEvent.ACTION_POINTER_UP -> {
                        val upIdx = ev.actionIndex
                        if (ev.getPointerId(upIdx) == activePointerId && ev.pointerCount > 1) {
                            val newIdx = if (upIdx == 0) 1 else 0
                            activePointerId = ev.getPointerId(newIdx)
                            downX = ev.getX(newIdx)
                            downY = ev.getY(newIdx)
                        }
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val idx = ev.findPointerIndex(activePointerId)
                        if (idx < 0) return true
                        tracker?.addMovement(ev)
                        val dx = ev.getX(idx) - downX
                        val dy = ev.getY(idx) - downY
                        val closingDrag = if (isRtl) dx > slop else dx < -slop
                        if (!dragging && closingDrag && abs(dx) > abs(dy) * 1.4f) {
                            dragging = true
                            settleAnimator?.cancel()
                        }
                        if (dragging) {
                            val w = width.coerceAtLeast(1).toFloat()
                            val fraction = (if (isRtl) 1f - dx / w else 1f + dx / w).coerceIn(0f, 1f)
                            applyProgress(fraction)
                            return true
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        val wasDragging = dragging
                        val vx = if (wasDragging) {
                            tracker?.computeCurrentVelocity(1000)
                            tracker?.xVelocity ?: 0f
                        } else 0f
                        tracker?.recycle()
                        tracker = null
                        dragging = false
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                        if (wasDragging) {
                            val keepOpen = shouldSettleOpen(progress, vx)
                            animateTo(if (keepOpen) 1f else 0f)
                            return true
                        }
                        if (ev.actionMasked == MotionEvent.ACTION_UP) performClick()
                    }
                }
                return super.onTouchEvent(ev)
            }

            override fun performClick(): Boolean = super.performClick()
        }
        val content = LayoutInflater.from(launcher).inflate(R.layout.essential_space_overlay, wrapper, false)
        mountedWideLayout = launcher.resources.configuration.screenWidthDp >= 600
        wrapper.addView(
            content,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        applyBackdropSurface(wrapper)
        wrapper.isClickable = true
        wrapper.isFocusable = true
        wrapper.visibility = View.GONE
        applyInsetRect = setupInsets(wrapper)
        setupButtons(wrapper)
        DayRolloverWatcher.attach(wrapper) {
            if (progress > 0f) bindAll()
        }
        com.nothinglauncher.BigScreenUi.applyMaxWidth(wrapper.findViewById(R.id.essentialColumn), 980)
        val hostLp: ViewGroup.LayoutParams = if (host is InsettableFrameLayout) {
            InsettableFrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply { ignoreInsets = true }
        } else {
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }
        host.addView(wrapper, hostLp)
        rootView = wrapper
        return wrapper
    }


    private fun setupInsets(view: View): (Rect) -> Unit {
        val column = view.findViewById<View>(R.id.essentialColumn)
        val baseTop = column.paddingTop
        val baseBottom = column.paddingBottom
        val baseLeft = column.paddingLeft
        val baseRight = column.paddingRight
        val applyPadding: (Int, Int, Int, Int) -> Unit = { left, top, right, bottom ->
            column.updatePadding(
                left = baseLeft + left,
                top = baseTop + top,
                right = baseRight + right,
                bottom = baseBottom + bottom
            )
        }
        ViewCompat.setOnApplyWindowInsetsListener(view) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            applyPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        return { r -> applyPadding(r.left, r.top, r.right, r.bottom) }
    }

    private fun setupButtons(view: View) {
        view.findViewById<View>(R.id.essentialCloseBtn).setOnClickListener {
            Tactile.tick(it)
            hideOverlay(260)
        }
        view.findViewById<View>(R.id.essentialDeskBtn)?.apply {
            Tactile.press(this)
            setOnClickListener {
                Tactile.confirm(it)
                hideOverlay(0)
                com.nothinglauncher.DeskHudActivity.launch(launcher)
            }
        }
        val prefs = NothingPrefs.get(launcher)

        val torch = view.findViewById<View>(R.id.spaceTorchBtn)
        val focus = view.findViewById<View>(R.id.spaceFocusBtn)
        val caffeine = view.findViewById<View>(R.id.spaceCaffeineBtn)
        val sound = view.findViewById<View>(R.id.spaceSoundBtn)
        listOf(torch, focus, caffeine, sound).forEach { Tactile.press(it) }

        torch.setOnClickListener {
            Tactile.confirm(it)
            HardwareControlRepository.toggleTorch(launcher)
            bindHardwarePills()
        }
        focus.setOnClickListener {
            Tactile.confirm(it)
            prefs.focusMode = !prefs.focusMode
            onFocusModeToggled()
            bindAll()
        }
        caffeine.setOnClickListener {
            Tactile.confirm(it)
            prefs.caffeineEnabled = !prefs.caffeineEnabled
            applyCaffeineFlag()
            bindHardwarePills()
        }
        sound.setOnClickListener {
            Tactile.confirm(it)
            HardwareControlRepository.cycleRingerOrOpenSettings(launcher)
            bindHardwarePills()
        }

        view.findViewById<View>(R.id.spaceNoteBody).setOnClickListener {
            Tactile.tick(it)
            Sheets.showTextInput(
                launcher,
                launcher.getString(R.string.essential_note_title),
                launcher.getString(R.string.quick_note_hint),
                prefs.essentialNote,
                maxLength = 180
            ) { updated ->
                prefs.essentialNote = updated
                bindNote()
            }
        }

        view.findViewById<View>(R.id.spaceVoiceBtn).setOnClickListener {
            Tactile.confirm(it)
            if (VoiceMemoRepository.isRecording) {
                VoiceMemoRepository.stopRecording()
            } else if (!VoiceMemoRepository.hasRecordPermission(launcher)) {
                onRequestRecordPermission()
            } else {
                VoiceMemoRepository.startRecording(launcher)
            }
            bindMemoRow()
        }

        view.findViewById<View>(R.id.spaceMemoPlay).setOnClickListener { clicked ->
            Tactile.tick(clicked)
            val appCtx = launcher.applicationContext ?: launcher
            com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                val latest = VoiceMemoRepository.listMemos(appCtx).firstOrNull() ?: return@execute
                com.android.launcher3.util.Executors.MAIN_EXECUTOR.execute {
                    if (launcher.isFinishing || launcher.isDestroyed) return@execute
                    VoiceMemoRepository.togglePlayback(latest, appCtx)
                    bindMemoRow()
                }
            }
        }

        view.findViewById<View>(R.id.spaceMemoDelete).setOnClickListener { clicked ->
            Tactile.confirm(clicked)
            val appCtx = launcher.applicationContext ?: launcher
            com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                val latest = VoiceMemoRepository.listMemos(appCtx).firstOrNull() ?: return@execute
                VoiceMemoRepository.deleteMemo(latest, appCtx)
                com.android.launcher3.util.Executors.MAIN_EXECUTOR.execute {
                    if (launcher.isFinishing || launcher.isDestroyed) return@execute
                    bindMemoRow()
                }
            }
        }

        view.findViewById<View>(R.id.spaceTimerMode).setOnClickListener {
            Tactile.tick(it)
            FocusTimerRepository.toggleMode(launcher)
            refreshDynamicCounters()
        }
        view.findViewById<View>(R.id.spaceTimerReset).setOnClickListener {
            Tactile.tick(it)
            FocusTimerRepository.reset(launcher)
            refreshDynamicCounters()
        }
        view.findViewById<View>(R.id.spaceTimerToggle).setOnClickListener {
            Tactile.confirm(it)
            FocusTimerRepository.toggleStartPause(launcher)
            refreshDynamicCounters()
        }
        view.findViewById<View?>(R.id.spaceSoundscapeBtn)?.apply {
            Tactile.press(this)
            setOnClickListener {
                Tactile.confirm(it)
                val next = FocusSoundEngine.cycle()
                if (next != FocusSoundEngine.Profile.OFF) {
                    prefs.soundscapePreset = next.ordinal
                }
                bindSoundscape()
            }
        }

        // Optional Big-Screen Bento Cards (Habit Matrix Check-in + Media Deck)
        val habitAction = View.OnClickListener {
            Tactile.confirm(it)
            val added = HabitMatrixWidget.toggleToday(prefs)
            bindHabit()
        }
        view.findViewById<View?>(R.id.spaceHabitToggle)?.apply {
            Tactile.press(this)
            setOnClickListener(habitAction)
        }
        view.findViewById<HabitPegboardView?>(R.id.spaceHabitGrid)?.apply {
            setOnClickListener(habitAction)
            onDateCellSelected = { dateKey ->
                Tactile.confirm(this)
                val added = HabitMatrixWidget.toggleDate(prefs, dateKey)
                bindHabit()
            }
        }
        view.findViewById<View?>(R.id.spaceHabitStreak)?.setOnClickListener {
            Tactile.tick(it)
            HabitMatrixWidget.showHistorySheet(launcher) { bindHabit() }
        }
        view.findViewById<View?>(R.id.spaceHabitTitle)?.setOnClickListener {
            Tactile.tick(it)
            Sheets.showTextInput(
                launcher,
                launcher.getString(R.string.habit_rename_title),
                launcher.getString(R.string.habit_rename_hint),
                prefs.habitTitle,
                maxLength = 20
            ) { name ->
                if (name.isNotBlank()) prefs.habitTitle = name.uppercase(Locale.getDefault())
                bindHabit()
            }
        }
        view.findViewById<View?>(R.id.spaceMediaPrev)?.setOnClickListener {
            Tactile.tick(it)
            MediaSessionRepository.previous()
        }
        view.findViewById<View?>(R.id.spaceMediaPlayPause)?.setOnClickListener {
            Tactile.confirm(it)
            MediaSessionRepository.playPause()
        }
        view.findViewById<View?>(R.id.spaceMediaNext)?.setOnClickListener {
            Tactile.tick(it)
            MediaSessionRepository.next()
        }
    }

    private fun applyProgress(newProgress: Float) {
        val clamped = newProgress.coerceIn(0f, 1f)
        val wasOpen = progress > 0f
        progress = clamped
        callbacks?.onOverlayScrollChanged(clamped)
        (launcher as? com.nothinglauncher.home.NothingLauncher)?.onEssentialSpaceTransition(clamped)

        val view = rootView ?: return
        val w = (
            view.width.takeIf { it > 0 }
                ?: (view.parent as? View)?.width?.takeIf { it > 0 }
                ?: launcher.dragLayer?.width?.takeIf { it > 0 }
                ?: launcher.resources.displayMetrics.widthPixels
            ).coerceAtLeast(1)
        if (clamped <= 0f) {
            setOverlayHardwareLayer(false)
            view.visibility = View.GONE
            view.translationX = if (isRtl) w.toFloat() else -w.toFloat()
            stopTickers()
            unregisterListeners()
            return
        }

        setOverlayHardwareLayer(clamped < 1f)
        if (view.visibility != View.VISIBLE) {
            view.visibility = View.VISIBLE
            bindAll()
            startTickers()
        }
        view.alpha = 1f
        view.translationX = if (isRtl) w * (1f - clamped) else -w * (1f - clamped)
        if (clamped < 0.98f) {
        } else if (!wasOpen || clamped >= 0.99f) {
        }
        if (!wasOpen && clamped > 0f) {
            registerListeners()
        }
    }

    private fun startTickers() {
        if (!shouldKeepTicking()) {
            refreshDynamicCounters()
            return
        }
        if (tickerRunning) return
        tickerRunning = true
        handler.post(tickRunnable)
    }

    private fun stopTickers() {
        tickerRunning = false
        handler.removeCallbacks(tickRunnable)
    }

    private fun applyCaffeineFlag() {
        val keepOn = NothingPrefs.get(launcher).caffeineEnabled
        if (keepOn) {
            launcher.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            launcher.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    fun refreshAfterPermission() {
        if (progress > 0f) bindAll()
    }

    private fun applyBackdropSurface(target: View? = rootView) {
        val v = target ?: return
        val prefs = NothingPrefs.get(launcher)
        v.background = if (prefs.background == NothingPrefs.Background.BLACK) {
            ColorDrawable(launcher.getColor(R.color.nothing_bg))
        } else {
            DotGridDrawable.forTier(launcher)
        }
    }

    fun bindAll() {
        val view = rootView ?: return
        applyBackdropSurface(view)
        listOf(
            R.id.spaceTimerCard,
            R.id.spaceCaptureCard,
            R.id.spaceDigestCard,
            R.id.spaceMediaCard,
            R.id.spaceHabitCard
        ).forEach { id ->
            view.findViewById<View?>(id)?.let { card ->
                AccentTheme.applyWidgetSurface(card, launcher, "desk", defaultLight = false)
            }
        }
        val accent = AccentTheme.accentColor(launcher)
        AccentTheme.tintDot(view.findViewById(R.id.essentialBriefingDot), launcher)
        AccentTheme.tintDot(view.findViewById(R.id.spaceRecDot), launcher)
        view.findViewById<View?>(R.id.spaceDigestDot)?.let { AccentTheme.tintDot(it, launcher) }
        view.findViewById<DotMatrixView>(R.id.spaceTimerDots).accentColor = accent
        bindBriefing()
        bindHardwarePills()
        bindNote()
        bindMemoRow()
        refreshDynamicCounters()
        bindSoundscape()
        bindDigest(NotificationDigestRepository.current(launcher))
        bindVitals()
        bindHabit()
        bindMedia(MediaSessionRepository.state)
        ensureAndBindCollectorCard(view)
    }

    private var collectorCardRef: View? = null

    private fun ensureAndBindCollectorCard(root: View) {
        val anchor = root.findViewById<View?>(R.id.spaceHabitCard) ?: return
        val parent = anchor.parent as? LinearLayout ?: return
        val d = launcher.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val card = collectorCardRef?.takeIf { it.parent === parent } ?: LinearLayout(launcher).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(12) }
            val idx = parent.indexOfChild(anchor) + 1
            parent.addView(this, idx, lp)
            collectorCardRef = this
        }
        AccentTheme.applyWidgetSurface(card, launcher, "desk", defaultLight = false)
        val sc = AccentTheme.surfaceColors(launcher, "desk", defaultLight = false)
        (card as LinearLayout).removeAllViews()

        val header = LinearLayout(launcher).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val titleTv = TextView(launcher).apply {
            setText(R.string.nt_element_collector)
            textSize = 14f
            setTextColor(sc.textPrimary)
            com.nothinglauncher.core.FontHelper.applySelected(this)
        }
        val manageBtn = TextView(launcher).apply {
            setText(R.string.nt_collector_manage)
            textSize = 11.5f
            gravity = android.view.Gravity.CENTER
            setTextColor(sc.textSecondary)
            setBackgroundResource(R.drawable.bg_pill_outline)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            isClickable = true
            isFocusable = true
            com.nothinglauncher.core.FontHelper.applySelected(this)
            Tactile.press(this, 0.94f)
            setOnClickListener { v ->
                Tactile.tick(v)
                CollectorSheet.show(launcher) { ensureAndBindCollectorCard(root) }
            }
        }
        header.addView(titleTv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(manageBtn)
        card.addView(header)

        val statusTv = TextView(launcher).apply {
            setText(R.string.nt_collector_empty_space)
            textSize = 12f
            setTextColor(sc.textSecondary)
            com.nothinglauncher.core.FontHelper.applySelected(this)
            setPadding(0, dp(6), 0, 0)
        }
        card.addView(statusTv)
        val strip = LinearLayout(launcher).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }
        card.addView(strip)
        card.isClickable = true
        card.isFocusable = true
        Tactile.press(card, 0.985f)
        card.setOnClickListener { v ->
            Tactile.tick(v)
            CollectorSheet.show(launcher) { ensureAndBindCollectorCard(root) }
        }

        val appCtx = launcher.applicationContext ?: launcher
        val reqGen = ++collectorBindGen
        collectorScope.launch {
            val loaded = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching {
                    val items = com.nothinglauncher.feature.space.CollectorStore.listItems(appCtx)
                    val thumbs = items.take(4).mapNotNull {
                        com.nothinglauncher.feature.space.CollectorStore.loadBitmap(appCtx, it, maxDimPx = 192)
                    }
                    items.size to thumbs
                }.getOrDefault(0 to emptyList())
            }
            if (!card.isAttachedToWindow || reqGen != collectorBindGen) return@launch
            val (count, thumbs) = loaded
            strip.removeAllViews()
            if (count == 0 || thumbs.isEmpty()) {
                statusTv.setText(R.string.nt_collector_empty_space)
                strip.visibility = View.GONE
            } else {
                statusTv.text = launcher.getString(R.string.nt_widget_collector_count_fmt, count)
                strip.visibility = View.VISIBLE
                thumbs.forEachIndexed { i, bmp ->
                    val iv = ImageView(launcher).apply {
                        setImageBitmap(bmp)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        contentDescription = launcher.getString(R.string.nt_element_collector)
                    }
                    strip.addView(
                        iv,
                        LinearLayout.LayoutParams(dp(42), dp(42)).apply {
                            if (i > 0) marginStart = dp(8)
                        }
                    )
                }
            }
        }
    }

    private var collectorBindGen = 0
    private val collectorScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main.immediate
    )


    private fun bindBriefing() {
        val view = rootView ?: return
        val prefs = NothingPrefs.get(launcher)
        cal.timeZone = java.util.TimeZone.getDefault()
        cal.timeInMillis = System.currentTimeMillis()
        val localTime = java.time.LocalTime.of(
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE)
        )
        view.findViewById<TextView>(R.id.essentialGreeting).text =
            DateFormat.format("EEEE, MMM d", cal).toString()


        val weather = WeatherRepository.cached(prefs)
        view.findViewById<TextView>(R.id.essentialWeatherPill).text =
            if (weather != null) "  ${weather.temperature}\u00B0 ${weather.city}" else ""

        val alarm = (launcher.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.nextAlarmClock
        val alarmStr = alarm?.let {
            val pattern = if (DateFormat.is24HourFormat(launcher)) "EEE HH:mm" else "EEE h:mm a"
            launcher.getString(R.string.nt_desk_alarm_fmt, DateFormat.format(pattern, it.triggerTime))
        }
        val timerSnap = FocusTimerRepository.snapshot(launcher)
        val focusMinsLeft = if (timerSnap.running && !timerSnap.isStopwatch) {
            ((1f - timerSnap.progress01) * timerSnap.durationMinutes).toInt().coerceAtLeast(1)
        } else {
            0
        }
        val (checkDone, checkTotal) = com.nothinglauncher.feature.space.ChecklistLogic.progress(prefs.essentialNote)
        val priorityCount = NotificationDigestRepository.current(launcher).priorityCount

        fun renderDeck(target: View, eventTitle: String?, eventWhen: String?) {
            val deck = com.nothinglauncher.feature.space.NowBriefEngine.compose(
                com.nothinglauncher.feature.space.NowBriefEngine.BriefInput(
                    localTime = localTime,
                    nextEventTitle = eventTitle,
                    nextEventWhen = eventWhen,
                    weatherTempC = weather?.temperature,
                    weatherCondition = weather?.condition,
                    rainChancePct = weather?.hourlyRainProbs?.maxOrNull(),
                    priorityDigestCount = priorityCount,
                    activeFocusTimerMinutesLeft = focusMinsLeft,
                    dailyIntention = prefs.dailyIntention.takeIf { it.isNotBlank() },
                    checklistDone = checkDone,
                    checklistTotal = checkTotal,
                )
            )
            target.findViewById<TextView>(R.id.essentialBriefingHeadline).text = deck.greeting
            val subView = target.findViewById<TextView>(R.id.essentialBriefingSub)
            val deckLine = deck.items.take(2).joinToString("   ·   ") {
                if (it.detail.isNotBlank() && it.badge == "NEXT") "${it.detail} · ${it.title}" else it.title
            }
            val sub = listOfNotNull(deckLine.takeIf { it.isNotBlank() }, alarmStr).joinToString("   ·   ")
            subView.text = sub
            subView.isVisible = sub.isNotBlank()
        }

        renderDeck(view, null, null)
        val appCtx = launcher.applicationContext ?: launcher
        val viewRef = java.lang.ref.WeakReference(view)
        com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
            val event = HardwareControlRepository.queryNextCalendarEvent(appCtx)
            com.android.launcher3.util.Executors.MAIN_EXECUTOR.execute {
                val target = viewRef.get()
                if (target != null && !launcher.isFinishing && !launcher.isDestroyed) {
                    renderDeck(target, event?.title, event?.timeLabel)
                }
            }
        }
    }

    private fun bindHardwarePills() {
        val view = rootView ?: return
        val prefs = NothingPrefs.get(launcher)
        val accent = AccentTheme.accentColor(launcher)

        fun styleTile(id: Int, iconId: Int, labelId: Int, active: Boolean) {
            val tile = view.findViewById<View>(id)
            val icon = view.findViewById<ImageView>(iconId)
            val label = view.findViewById<TextView>(labelId)
            val tileColors = AccentTheme.applySurfaceTile(tile, launcher, "desk", active, defaultLight = false)
            val tint = if (active) accent else tileColors.textPrimary
            icon.setColorFilter(tint)
            label.setTextColor(if (active) tileColors.textPrimary else tileColors.textSecondary)
            tile.isSelected = active
            androidx.core.view.ViewCompat.setStateDescription(
                tile,
                launcher.getString(if (active) R.string.nt_state_on else R.string.nt_state_off)
            )
        }

        styleTile(R.id.spaceTorchBtn, R.id.spaceTorchIcon, R.id.spaceTorchLabel, HardwareControlRepository.torchOn)
        styleTile(R.id.spaceFocusBtn, R.id.spaceFocusIcon, R.id.spaceFocusLabel, prefs.focusMode)
        styleTile(R.id.spaceCaffeineBtn, R.id.spaceCaffeineIcon, R.id.spaceCaffeineLabel, prefs.caffeineEnabled)
        val ringer = HardwareControlRepository.ringerMode(launcher)
        val silentOrVibrate = ringer != AudioManager.RINGER_MODE_NORMAL
        styleTile(R.id.spaceSoundBtn, R.id.spaceSoundIcon, R.id.spaceSoundLabel, silentOrVibrate)
        view.findViewById<TextView>(R.id.spaceSoundLabel).setText(
            when (ringer) {
                AudioManager.RINGER_MODE_VIBRATE -> R.string.sound_vibrate
                AudioManager.RINGER_MODE_SILENT -> R.string.sound_silent
                else -> R.string.toggle_sound
            }
        )
    }

    private fun bindNote() {
        val view = rootView ?: return
        val prefs = NothingPrefs.get(launcher)
        val rawNote = prefs.essentialNote
        val tv = view.findViewById<TextView>(R.id.spaceNoteBody)
        val checklistContainer = view.findViewById<LinearLayout?>(R.id.spaceChecklistContainer)

        val lines = if (rawNote.isBlank()) emptyList() else rawNote.lines()
        val hasChecklist = checklistContainer != null && lines.any { parseChecklistLine(it) != null }
        if (!hasChecklist) {
            checklistContainer?.visibility = View.GONE
            checklistContainer?.removeAllViews()
            tv.visibility = View.VISIBLE
            tv.textSize = 14f
            tv.text = if (rawNote.isBlank()) launcher.getString(R.string.note_empty_hint) else rawNote
            tv.setTextColor(launcher.getColor(if (rawNote.isBlank()) R.color.text_secondary else R.color.text_primary))
            return
        }

        checklistContainer!!.visibility = View.VISIBLE
        checklistContainer.removeAllViews()
        val d = launcher.resources.displayMetrics.density
        val accent = AccentTheme.accentColor(launcher)
        val proseLines = ArrayList<String>()

        lines.forEachIndexed { lineIdx, line ->
            val parsed = parseChecklistLine(line)
            if (parsed == null) {
                if (line.isNotBlank()) proseLines += line
                return@forEachIndexed
            }
            val (checked, bodyText) = parsed
            val row = LinearLayout(launcher).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                setBackgroundResource(R.drawable.fg_ripple_card)
                setPadding(0, (5 * d).toInt(), 0, (5 * d).toInt())
                Tactile.press(this, 0.98f)
                setOnClickListener {
                    Tactile.tick(it)
                    prefs.essentialNote = toggleChecklistLine(prefs.essentialNote, lineIdx)
                    bindNote()
                }
                androidx.core.view.ViewCompat.setAccessibilityDelegate(this, object : androidx.core.view.AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(
                        host: View,
                        info: androidx.core.view.accessibility.AccessibilityNodeInfoCompat
                    ) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.isCheckable = true
                        info.isChecked = checked
                    }
                })
            }
            val dot = View(launcher).apply {
                val sz = (14 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(sz, sz).apply { marginEnd = (10 * d).toInt() }
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    if (checked) {
                        setColor(accent)
                    } else {
                        setColor(android.graphics.Color.TRANSPARENT)
                        setStroke((1.5f * d).toInt().coerceAtLeast(1), launcher.getColor(R.color.text_secondary))
                    }
                }
            }
            val label = TextView(launcher).apply {
                text = bodyText
                textSize = 14f
                setTextColor(launcher.getColor(if (checked) R.color.text_tertiary else R.color.text_primary))
                if (checked) {
                    paintFlags = paintFlags or android.graphics.Paint.STRIKE_THRU_TEXT_FLAG
                }
            }
            row.addView(dot)
            row.addView(label, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            checklistContainer.addView(row)
        }

        if (proseLines.isEmpty()) {
            tv.text = launcher.getString(R.string.nt_space_checklist_hint)
            tv.setTextColor(launcher.getColor(R.color.text_tertiary))
            tv.textSize = 12f
        } else {
            tv.text = proseLines.joinToString("\n")
            tv.setTextColor(launcher.getColor(R.color.text_primary))
            tv.textSize = 14f
        }
    }

    private fun bindMemoRow() {
        val view = rootView ?: return
        val voiceBtn = view.findViewById<TextView>(R.id.spaceVoiceBtn)
        val memoRow = view.findViewById<View>(R.id.spaceMemoRow)
        val playBtn = view.findViewById<ImageView>(R.id.spaceMemoPlay)
        val memoLabel = view.findViewById<TextView>(R.id.spaceMemoLabel)

        val rec = VoiceMemoRepository.isRecording
        voiceBtn.setText(if (rec) R.string.memo_stop else R.string.nt_space_voice_short)
        voiceBtn.setTextColor(if (rec) AccentTheme.accentColor(launcher) else launcher.getColor(R.color.text_primary))
        if (rec) {
            memoRow.isVisible = false
            return
        }
        val appCtx = launcher.applicationContext ?: launcher
        val rowRef = java.lang.ref.WeakReference(memoRow)
        val playRef = java.lang.ref.WeakReference(playBtn)
        val labelRef = java.lang.ref.WeakReference(memoLabel)
        com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
            val latest = VoiceMemoRepository.listMemos(appCtx).firstOrNull()
            com.android.launcher3.util.Executors.MAIN_EXECUTOR.execute {
                if (launcher.isFinishing || launcher.isDestroyed || VoiceMemoRepository.isRecording) return@execute
                val mr = rowRef.get() ?: return@execute
                mr.isVisible = latest != null
                if (latest != null) {
                    val playing = VoiceMemoRepository.activePlayingPath == latest.file.absolutePath
                    playRef.get()?.apply {
                        setImageResource(if (playing) R.drawable.ic_pause else R.drawable.ic_play)
                        contentDescription = launcher.getString(if (playing) R.string.media_pause_cd else R.string.media_play_cd)
                    }
                    labelRef.get()?.text = latest.label
                }
            }
        }
    }

    private fun refreshDynamicCounters() {
        val view = rootView ?: return
        val timer = FocusTimerRepository.snapshot(launcher)
        view.findViewById<TextView>(R.id.spaceTimerMode).setText(
            if (timer.isStopwatch) R.string.stopwatch_label else R.string.timer_label
        )
        view.findViewById<DotMatrixView>(R.id.spaceTimerDots).text = timer.display
        view.findViewById<TextView>(R.id.spaceTimerToggle).setText(
            if (timer.running) R.string.timer_pause else R.string.timer_start
        )
        view.findViewById<TextView?>(R.id.spaceFocusStats)?.apply {
            isVisible = timer.completedToday > 0
            if (timer.completedToday > 0) {
                text = launcher.getString(R.string.nt_focus_sessions_fmt, timer.completedToday, timer.focusMinutesToday)
            }
        }
        if (VoiceMemoRepository.isRecording) {
            val bars = ((VoiceMemoRepository.amplitude01() * 6).toInt()).coerceIn(1, 6)
            view.findViewById<TextView>(R.id.spaceVoiceBtn).text =
                launcher.getString(R.string.nt_space_rec_fmt, "●".repeat(bars))
        }
    }

    private fun bindVitals() {
        val view = rootView ?: return
        val card = view.findViewById<View?>(R.id.spaceVitalsCard)
        if (card != null && card.visibility != View.VISIBLE) return
        val appCtx = launcher.applicationContext ?: launcher
        val accent = AccentTheme.accentColor(launcher)
        val viewRef = java.lang.ref.WeakReference(view)
        com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
            val v = HardwareControlRepository.readVitals(appCtx)
            val bat = HardwareControlRepository.readBattery(appCtx)
            com.android.launcher3.util.Executors.MAIN_EXECUTOR.execute {
                val root = viewRef.get() ?: return@execute
                if (launcher.isFinishing || launcher.isDestroyed) return@execute
                val storage = launcher.getString(R.string.nt_vitals_storage_fmt, v.freeStorageGb, v.totalStorageGb)
                val ram = launcher.getString(R.string.nt_vitals_ram_fmt, v.availRamGb, v.totalRamGb)
                val screen = v.screenTimeMinutesToday?.let { mins ->
                    launcher.getString(R.string.nt_vitals_screen_fmt, mins / 60, mins % 60)
                } ?: ""
                root.findViewById<TextView?>(R.id.spaceVitalsText)?.text = "$storage  ·  $ram$screen"
                root.findViewById<TextView?>(R.id.spaceBatteryBadge)?.apply {
                    val known = bat.levelPct in 0..100
                    text = when {
                        !known -> "--%"
                        bat.charging -> launcher.getString(R.string.nt_hero_charging_fmt, bat.levelPct)
                        else -> launcher.getString(R.string.nt_vitals_battery_fmt, bat.levelPct)
                    }
                    setTextColor(if (bat.charging || (known && bat.levelPct <= 20)) accent else launcher.getColor(R.color.text_secondary))
                }
                root.findViewById<DotBarView?>(R.id.spaceStorageBar)?.apply {
                    accentColor = accent
                    progress01 = v.storageUsedPct / 100f
                }
                root.findViewById<DotBarView?>(R.id.spaceRamBar)?.apply {
                    accentColor = accent
                    progress01 = v.ramUsedPct / 100f
                }
            }
        }
    }

    private fun bindHabit() {
        val view = rootView ?: return
        val grid = view.findViewById<HabitPegboardView?>(R.id.spaceHabitGrid) ?: return
        val prefs = NothingPrefs.get(launcher)
        val accent = AccentTheme.accentColor(launcher)
        view.findViewById<View?>(R.id.spaceHabitDot)?.let { AccentTheme.tintDot(it, launcher) }
        grid.accentColor = accent
        val dates = prefs.habitDates
        val streak = HabitMatrixWidget.computeStreak(dates)
        val doneToday = HabitMatrixWidget.isDoneToday(prefs)
        view.findViewById<TextView?>(R.id.spaceHabitTitle)?.text =
            prefs.habitTitle.trim().lowercase(Locale.getDefault())
                .replaceFirstChar { it.titlecase(Locale.getDefault()) }
        view.findViewById<TextView?>(R.id.spaceHabitStreak)?.text =
            launcher.getString(R.string.nt_habit_streak_short_fmt, streak)
        view.findViewById<TextView?>(R.id.spaceHabitToggle)?.apply {
            setText(if (doneToday) R.string.habit_done else R.string.habit_log)
            setBackgroundResource(if (doneToday) R.drawable.bg_pill_white else R.drawable.bg_pill_outline)
            setTextColor(
                launcher.getColor(if (doneToday) R.color.pill_active_text else R.color.text_primary)
            )
            isSelected = doneToday
            androidx.core.view.ViewCompat.setStateDescription(
                this,
                launcher.getString(if (doneToday) R.string.habit_done else R.string.habit_log)
            )
        }
        grid.refreshForCurrentDay(dates)
    }

    private fun bindMedia(state: MediaSessionRepository.State) {
        val view = rootView ?: return
        if (view.findViewById<View?>(R.id.spaceMediaCard) == null) return
        val canControl = state.permissionGranted && state.hasSession
        val accent = AccentTheme.accentColor(launcher)
        view.findViewById<View?>(R.id.spaceMediaDot)?.let { AccentTheme.tintDot(it, launcher) }

        view.findViewById<MediaDotsView?>(R.id.spaceMediaBars)?.apply {
            accentColor = accent
            isPlaying = canControl && state.isPlaying
        }
        val art = view.findViewById<MediaArtDotsView?>(R.id.spaceMediaArt)
        val showArt = VisualTier.current(launcher) != VisualTier.Tier.LITE &&
            canControl && state.artHalftone != null
        art?.apply {
            accentColor = accent
            isVisible = showArt
            if (showArt) matrix = state.artHalftone
        }
        view.findViewById<TextView?>(R.id.spaceMediaRoute)?.apply {
            text = if (canControl) state.outputRoute else ""
            isVisible = canControl && state.outputRoute.isNotBlank()
        }
        view.findViewById<TextView?>(R.id.spaceMediaTitle)?.text = when {
            !state.permissionGranted -> launcher.getString(R.string.media_permission_needed)
            !state.hasSession -> launcher.getString(R.string.media_no_session)
            state.title.isBlank() -> launcher.getString(R.string.media_connect_hint)
            else -> state.title
        }
        view.findViewById<TextView?>(R.id.spaceMediaArtist)?.apply {
            text = if (canControl) state.artist else ""
            isVisible = canControl && state.artist.isNotBlank()
        }

        val playPause = view.findViewById<ImageView?>(R.id.spaceMediaPlayPause)
        playPause?.setImageResource(if (state.isPlaying) R.drawable.ic_pause else R.drawable.ic_play)
        playPause?.contentDescription = launcher.getString(if (state.isPlaying) R.string.media_pause_cd else R.string.media_play_cd)
        val prev = view.findViewById<View?>(R.id.spaceMediaPrev)
        val next = view.findViewById<View?>(R.id.spaceMediaNext)
        listOfNotNull(playPause, prev, next).forEach {
            it.isEnabled = canControl
            it.alpha = if (canControl) 1f else 0.4f
        }
    }

    private fun bindSoundscape() {
        val btn = rootView?.findViewById<TextView?>(R.id.spaceSoundscapeBtn) ?: return
        val profile = FocusSoundEngine.current
        val active = profile != FocusSoundEngine.Profile.OFF
        btn.setText(profile.labelRes)
        btn.setBackgroundResource(if (active) R.drawable.bg_pill_white else R.drawable.bg_pill_outline)
        btn.setTextColor(
            launcher.getColor(if (active) R.color.pill_active_text else R.color.text_secondary)
        )
        btn.isSelected = active
        androidx.core.view.ViewCompat.setStateDescription(
            btn,
            launcher.getString(if (active) R.string.nt_state_on else R.string.nt_state_off)
        )
    }

    private fun bindDigest(snap: NotificationDigestRepository.Snapshot) {
        val view = rootView ?: return
        view.findViewById<View?>(R.id.spaceDigestDot)?.let { AccentTheme.tintDot(it, launcher) }
        val countView = view.findViewById<TextView?>(R.id.spaceDigestCount)
        val container = view.findViewById<LinearLayout?>(R.id.spaceDigestContainer) ?: return

        val prefs = NothingPrefs.get(launcher)
        val accent = AccentTheme.accentColor(launcher)
        val sig = buildString(128) {
            append(snap.permissionGranted).append('|')
                .append(snap.totalCount).append('|')
                .append(snap.priorityCount).append('|')
                .append(prefs.focusMode).append('|')
                .append(accent).append('|')
            for (i in 0 until snap.entries.size) {
                val e = snap.entries[i]
                append(e.key).append(':').append(e.postTime).append(':').append(e.countInPkg)
                    .append(':').append(e.isPriority)
                    .append(':').append(e.title)
                    .append(':').append(e.text).append(';')
            }
        }
        if (sig == lastDigestSig && container.childCount > 0) return
        lastDigestSig = sig
        container.removeAllViews()

        val d = launcher.resources.displayMetrics.density

        if (!snap.permissionGranted) {
            countView?.text = ""
            val row = LinearLayout(launcher).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                minimumHeight = (48 * d).toInt()
                isClickable = true
                isFocusable = true
                setBackgroundResource(R.drawable.fg_ripple_card)
                setPadding(0, (4 * d).toInt(), 0, (4 * d).toInt())
                addView(LinearLayout(launcher).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    addView(TextView(launcher).apply {
                        text = launcher.getString(R.string.nt_digest_grant)
                        textSize = 12.5f
                        setTextColor(launcher.getColor(R.color.text_primary))
                    })
                    val subText = launcher.getString(R.string.nt_digest_grant_sub)
                    if (subText.isNotBlank()) {
                        addView(TextView(launcher).apply {
                            text = subText
                            textSize = 11f
                            setTextColor(launcher.getColor(R.color.text_secondary))
                            setPadding(0, (2 * d).toInt(), 0, 0)
                        })
                    }
                })
                addView(TextView(launcher).apply {
                    text = launcher.getString(R.string.nt_action_enable)
                    textSize = 11f
                    setTextColor(launcher.getColor(R.color.text_primary))
                    setBackgroundResource(R.drawable.bg_pill_outline)
                    setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply { marginStart = (10 * d).toInt() }
                })
                setOnClickListener {
                    Tactile.tick(it)
                    Intents.openNotificationAccess(launcher, it)
                }
            }
            container.addView(row)
            return
        }

        val digestCard = view.findViewById<View?>(R.id.spaceDigestCard)
        val visibleEntries = if (prefs.focusMode) {
            snap.entries.filter { it.isPriority }
        } else {
            snap.entries
        }
        if (visibleEntries.isEmpty() && snap.totalCount == 0) {
            lastDigestSig = "HIDDEN"
            digestCard?.isVisible = false
            return
        }
        digestCard?.isVisible = true
        countView?.text = when {
            prefs.focusMode && visibleEntries.isEmpty() -> ""
            prefs.focusMode -> "${snap.totalCount}"
            snap.totalCount > 0 -> "${snap.totalCount}"
            else -> ""
        }

        if (visibleEntries.isEmpty()) {
            container.addView(TextView(launcher).apply {
                text = if (prefs.focusMode && snap.totalCount > 0) {
                    launcher.getString(R.string.nt_digest_shielded, snap.totalCount)
                } else {
                    launcher.getString(R.string.nt_digest_empty)
                }
                textSize = 11.5f
                setTextColor(launcher.getColor(R.color.text_secondary))
            })
            return
        }

        visibleEntries.take(4).forEachIndexed { idx, entry ->
            val row = LinearLayout(launcher).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                isClickable = true
                isFocusable = true
                setBackgroundResource(R.drawable.fg_ripple_card)
                setPadding(0, if (idx == 0) 0 else (6 * d).toInt(), 0, (6 * d).toInt())
            }
            val marker = View(launcher).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    cornerRadius = 3f * d
                    setColor(if (entry.isPriority) accent else launcher.getColor(R.color.text_secondary))
                }
            }
            row.addView(marker, LinearLayout.LayoutParams((6 * d).toInt(), (6 * d).toInt()))

            val col = LinearLayout(launcher).apply {
                orientation = LinearLayout.VERTICAL
            }
            val meta = if (entry.countInPkg > 1) {
                "${entry.appLabel} · ${entry.countInPkg}"
            } else {
                entry.appLabel
            }
            col.addView(TextView(launcher).apply {
                text = meta
                textSize = 9.5f
                letterSpacing = 0.08f
                setTextColor(if (entry.isPriority) accent else launcher.getColor(R.color.text_secondary))
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            val body = listOf(entry.title, entry.text).filter { it.isNotBlank() }.joinToString(" — ")
                .ifEmpty { entry.appLabel }
            col.addView(TextView(launcher).apply {
                text = body
                textSize = 12f
                setTextColor(launcher.getColor(R.color.text_primary))
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
            })
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = (10 * d).toInt()
            })
            val age = NotificationDigestRepository.formatRelativeAge(entry.postTime)
            row.addView(TextView(launcher).apply {
                text = age
                textSize = 9f
                letterSpacing = 0.08f
                setTextColor(launcher.getColor(R.color.text_secondary))
                setPadding((8 * d).toInt(), 0, 0, 0)
            })
            row.setOnClickListener { clicked ->
                Tactile.tick(clicked)
                val proceed = {
                    val pi = entry.contentIntent
                    val sent = try {
                        if (pi != null) {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                val opts = android.app.ActivityOptions.makeBasic().apply {
                                    @Suppress("DEPRECATION")
                                    val mode = if (android.os.Build.VERSION.SDK_INT >= 36) {
                                        android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_ALWAYS
                                    } else {
                                        android.app.ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                                    }
                                    pendingIntentBackgroundActivityStartMode = mode
                                }
                                pi.send(launcher, 0, null, null, null, null, opts.toBundle())
                            } else {
                                pi.send()
                            }
                            true
                        } else {
                            false
                        }
                    } catch (_: Throwable) {
                        false
                    }
                    if (!sent) Intents.openApp(launcher, entry.packageName, clicked)
                }
                if (!com.nothinglauncher.core.LauncherBridge.maybeInterceptLaunch(launcher, entry.packageName, proceed)) {
                    proceed()
                }
            }
            container.addView(row)
        }
    }

    private var mountedWideLayout: Boolean? = null

    // Re-inflates essential_space_overlay inside wrapper, so looking up essentialScroll again reads the new instance.
    @android.annotation.SuppressLint("CutPasteId")
    fun onPostureChanged(snapshot: com.nothinglauncher.core.DevicePostureManager.PostureSnapshot) {
        val wrapper = rootView as? ViewGroup ?: return
        val wantWide = snapshot.windowWidthDp >= 600
        if (mountedWideLayout != null && mountedWideLayout != wantWide) {
            // Re-inflate inside the existing wrapper so open/closed animation state stays intact.
            val prevScroll = wrapper.findViewById<androidx.core.widget.NestedScrollView?>(R.id.essentialScroll)?.scrollY ?: 0
            mountedWideLayout = wantWide
            collectorCardRef = null
            lastDigestSig = null
            wrapper.removeAllViews()
            val content = LayoutInflater.from(launcher).inflate(R.layout.essential_space_overlay, wrapper, false)
            wrapper.addView(
                content,
                FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            )
            applyBackdropSurface(wrapper)
            applyInsetRect = setupInsets(wrapper)
            setupButtons(wrapper)
            com.nothinglauncher.core.FontHelper.applyRecursivePreservingWeight(wrapper)
            if (isShown) bindAll()
            val scroll = wrapper.findViewById<androidx.core.widget.NestedScrollView?>(R.id.essentialScroll)
            scroll?.post { scroll.scrollTo(0, prevScroll) }
        } else if (mountedWideLayout == null) {
            mountedWideLayout = wantWide
        }
        wrapper.findViewById<View?>(R.id.essentialColumn)?.let { column ->
            val maxW = if (snapshot.foldPosture == com.nothinglauncher.core.DevicePostureManager.FoldPosture.BOOK) {
                snapshot.windowWidthDp
            } else {
                980
            }
            com.nothinglauncher.BigScreenUi.applyMaxWidth(column, maxW)
        }
        // In foldable BOOK posture, keep subtle breathing room around the central vertical crease.
        val hingeGap = if (snapshot.foldPosture == com.nothinglauncher.core.DevicePostureManager.FoldPosture.BOOK &&
            snapshot.hingeWidthPx > 0
        ) {
            snapshot.hingeWidthPx + (16 * snapshot.density).toInt()
        } else {
            0
        }
        val essentialCol = wrapper.findViewById<ViewGroup?>(R.id.essentialColumn)
        if (essentialCol != null) {
            val bentoRow = (0 until essentialCol.childCount)
                .map { essentialCol.getChildAt(it) }
                .firstOrNull { it is LinearLayout && it.orientation == LinearLayout.HORIZONTAL && it.childCount >= 3 }
                as? LinearLayout
            if (bentoRow != null) {
                val spacer = bentoRow.getChildAt(1)
                if (spacer is android.widget.Space) {
                    val baseW = (16 * snapshot.density).toInt()
                    val targetW = if (hingeGap > 0) maxOf(baseW, hingeGap) else baseW
                    val lp = spacer.layoutParams
                    if (lp != null && lp.width != targetW) {
                        lp.width = targetW
                        spacer.layoutParams = lp
                    }
                }
            }
        }
    }

    companion object {
        @androidx.annotation.VisibleForTesting
        fun parseChecklistLine(line: String): Pair<Boolean, String>? =
            com.nothinglauncher.EssentialChecklist.parseLine(line)

        @androidx.annotation.VisibleForTesting
        fun toggleChecklistLine(raw: String, lineIndex: Int): String =
            com.nothinglauncher.EssentialChecklist.toggleLine(raw, lineIndex)
    }
}
