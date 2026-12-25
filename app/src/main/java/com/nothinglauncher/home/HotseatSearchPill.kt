package com.nothinglauncher.home

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.LinearLayout
import androidx.core.view.isVisible
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.BigScreenUi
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
 * The v10/v13 "Search apps & web" pill under the dock, in the slot Launcher3 reserves for a hotseat
 * search bar. Tapping it opens the drawer with the keyboard; the grid button opens the drawer;
 * long-pressing opens the Hidden Vault.
 *
 * On phone grids Launcher3 measures this slot at width 0 (it is meant for scalable grids), so the
 * pill sizes itself to the icon area of the dock.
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
        Tactile.press(this, 0.98f)
        setOnClickListener { openDrawer(search = true) }
        setOnLongClickListener {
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
        findViewById<View>(R.id.pillApps).setOnClickListener { openDrawer(search = false) }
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
        // Hotseat.setInsets() unconditionally restores mQsb to VISIBLE on insets/rotation changes;
        // enforce the user's showSearchPill toggle so a hidden pill never re-appears.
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
        if (cached != null && lastGlassNight == isNight && background === cached) {
            cached.invalidateSelf()
        } else {
            val drawable = LiquidGlassDrawable.forPill(context, darkMode = isNight)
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
        val dp = try {
            Launcher.getLauncher(context).deviceProfile
        } catch (_: RuntimeException) {
            null // not hosted by the launcher (preview): use the offered size
        }
        if (dp == null) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        val offeredWidth = MeasureSpec.getSize(widthMeasureSpec)
        val offeredMode = MeasureSpec.getMode(widthMeasureSpec)
        // On tablets/landscape with inline QSB, Launcher3 already supplies the exact slot width.
        if (dp.isQsbInline && offeredWidth > 0) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        val hsPad = dp.getHotseatLayoutPadding(context)
        val widthPx = dp.deviceProperties.widthPx
        val hotseatContentWidth = (widthPx - hsPad.left - hsPad.right).coerceAtLeast(0)
        val rawWidth = if (offeredMode == MeasureSpec.EXACTLY && offeredWidth > 0) {
            offeredWidth
        } else if (hotseatContentWidth > 0) {
            hotseatContentWidth
        } else {
            val inset = dp.mWorkspaceProfile.workspacePadding.left + dp.mWorkspaceProfile.cellLayoutPaddingPx.left
            (widthPx - 2 * inset).coerceAtLeast(0)
        }
        val density = resources.displayMetrics.density
        val width = if (BigScreenUi.isLargeScreen(context)) {
            minOf(rawWidth, (580f * density).toInt())
        } else {
            rawWidth
        }
        super.onMeasure(
            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
            heightMeasureSpec
        )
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
            // With ALL_APPS_GONE_VISIBILITY enabled, EditText may still be GONE during transition (~500ms).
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
