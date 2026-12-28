package com.nothinglauncher.home

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.FocusSoundEngine
import com.nothinglauncher.FocusTimerRepository
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.MascotView
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipCompanionSheet
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.drawer.HiddenVaultSheet
import com.nothinglauncher.widgets.HabitMatrixWidget
import java.util.Calendar

/**
 * v28.0 compact centered `Search` pill hovering above the grounded Dock (iOS Spotlight pattern).
 * - Tapping opens the App Drawer focused directly on the bottom Search bar with the keyboard up.
 * - Long-pressing opens the Hidden Vault.
 * - Zero Pip mascot or 9-dot button clutter by default; Pip remains opt-in from Settings (`PILL`).
 */
class HotseatSearchPill @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private var glassBg: LiquidGlassDrawable? = null
    private var lastGlassNight: Boolean? = null
    private val timerListener: () -> Unit = { post { if (isAttachedToWindow) refreshAccent() } }
    private val soundListener: (FocusSoundEngine.Profile) -> Unit = { post { if (isAttachedToWindow) refreshAccent() } }

    override fun onFinishInflate() {
        super.onFinishInflate()
        Tactile.press(this, 0.96f)
        setOnClickListener { openDrawer(search = true) }
        setOnLongClickListener {
            Tactile.confirm(it)
            val launcher = try {
                Launcher.getLauncher(context)
            } catch (_: RuntimeException) {
                null
            }
            if (launcher != null) {
                HiddenVaultSheet.openWithAuth(launcher) {
                    (launcher as? NothingLauncher)?.refreshHiddenApps()
                }
            }
            true
        }
        findViewById<MascotView?>(R.id.pillMascot)?.apply {
            onMascotTap = { PipCompanionSheet.show(context) }
            onMascotLongPress = { PipCompanionSheet.show(context) }
        }
        findViewById<View?>(R.id.pillApps)?.setOnClickListener { openDrawer(search = false) }
        refreshVisibility()
        refreshAccent()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        findViewById<MascotView?>(R.id.pillMascot)?.let {
            PipInteractions.register(it, PipInteractions.Scope.HOME)
        }
        FocusTimerRepository.addListener(timerListener)
        FocusSoundEngine.addListener(soundListener)
        refreshVisibility()
        refreshAccent()
    }

    override fun onDetachedFromWindow() {
        findViewById<MascotView?>(R.id.pillMascot)?.let { PipInteractions.unregister(it) }
        FocusTimerRepository.removeListener(timerListener)
        FocusSoundEngine.removeListener(soundListener)
        super.onDetachedFromWindow()
    }

    override fun setVisibility(visibility: Int) {
        val resolved = if (visibility == View.VISIBLE && !NothingPrefs.get(context).showSearchPill) {
            View.GONE
        } else {
            visibility
        }
        super.setVisibility(resolved)
    }

    fun refreshVisibility() {
        isVisible = NothingPrefs.get(context).showSearchPill
    }

    fun refreshAccent() {
        val isNight = LiquidGlassDrawable.isNight(context)
        val cached = glassBg
        val radiusPx = 19f * resources.displayMetrics.density
        if (cached != null && lastGlassNight == isNight && background === cached) {
            cached.invalidateSelf()
        } else {
            val drawable = LiquidGlassDrawable.forPill(context, darkMode = isNight, radiusPx = radiusPx)
            glassBg = drawable
            lastGlassNight = isNight
            background = drawable
        }
        val prefs = NothingPrefs.get(context)
        val timerRunning = FocusTimerRepository.snapshot(context).running
        findViewById<View?>(R.id.pillAccentDot)?.let { dot ->
            AccentTheme.tintDot(dot, context)
            dot.isVisible = timerRunning || FocusSoundEngine.isPlaying()
        }
        val showPillMascot = prefs.showMascot && prefs.pipPresenceMode == NothingPrefs.PipPresenceMode.PILL
        findViewById<View?>(R.id.pillSearchIcon)?.isVisible = !showPillMascot
        findViewById<View?>(R.id.pillApps)?.isVisible = false
        findViewById<MascotView?>(R.id.pillMascot)?.let { mascot ->
            mascot.isVisible = showPillMascot
            if (showPillMascot) {
                mascot.syncFromPrefs(context)
                val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                val isLate = prefs.nightDimDots && (hour >= 22 || hour < 6)
                val effMode = com.nothinglauncher.mindful.FocusModes.resolveEffectiveMode(prefs)
                mascot.mood = when {
                    effMode == com.nothinglauncher.mindful.FocusModes.HomeMode.DEEP_WORK ||
                        prefs.focusMode || timerRunning -> MascotView.Mood.FOCUS
                    FocusSoundEngine.isPlaying() -> MascotView.Mood.JAMMING
                    isLate -> MascotView.Mood.SLEEPY
                    HabitMatrixWidget.isDoneToday(prefs) -> MascotView.Mood.HAPPY
                    else -> MascotView.Mood.CALM
                }
            }
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val density = resources.displayMetrics.density
        val dp = try {
            Launcher.getLauncher(context).deviceProfile
        } catch (_: RuntimeException) {
            null
        }
        if (dp == null || dp.isQsbInline) {
            super.onMeasure(
                if (dp == null) MeasureSpec.makeMeasureSpec((220f * density).toInt(), MeasureSpec.AT_MOST) else widthMeasureSpec,
                heightMeasureSpec
            )
            return
        }
        // Compact centered Spotlight pill: measure natural content width, clamped cleanly.
        val minW = (106f * density).toInt()
        val maxW = (200f * density).toInt()
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST),
            heightMeasureSpec
        )
        val desiredW = measuredWidth.coerceIn(minW, maxW)
        if (desiredW != measuredWidth) {
            super.onMeasure(
                MeasureSpec.makeMeasureSpec(desiredW, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY)
            )
        }
    }

    private fun openDrawer(search: Boolean) {
        val launcher = try {
            Launcher.getLauncher(context)
        } catch (_: RuntimeException) {
            return
        }
        launcher.stateManager.goToState(LauncherState.ALL_APPS)
        if (search) {
            val edit = launcher.appsView.searchUiManager.editText ?: return
            var attempts = 0
            val focusWhenReady = object : Runnable {
                override fun run() {
                    if (!edit.isAttachedToWindow || launcher.isInState(LauncherState.NORMAL)) return
                    if (edit.isShown) {
                        edit.requestFocus()
                        edit.showKeyboard()
                    } else if (attempts++ < 15) {
                        edit.postDelayed(this, 32L)
                    }
                }
            }
            edit.postOnAnimation(focusWhenReady)
        }
    }
}
