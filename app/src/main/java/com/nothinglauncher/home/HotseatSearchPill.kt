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
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.drawer.HiddenVaultSheet

/**
 * Compact centered `Search` pill hovering above the grounded Dock.
 * - Tapping opens the App Drawer focused directly on the bottom Search bar with the keyboard up.
 * - Long-pressing opens the Hidden Vault.
 */
class HotseatSearchPill @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs) {

    private var glassBg: LucentSurfaceDrawable? = null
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
        findViewById<View?>(R.id.pillApps)?.setOnClickListener { openDrawer(search = false) }
        refreshVisibility()
        refreshAccent()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        FocusTimerRepository.addListener(timerListener)
        FocusSoundEngine.addListener(soundListener)
        refreshVisibility()
        refreshAccent()
    }

    override fun onDetachedFromWindow() {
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
        val isNight = LucentSurfaces.isNight(context)
        val cached = glassBg
        val radiusPx = resources.getDimension(R.dimen.pill_radius)
        if (cached != null && lastGlassNight == isNight && background === cached) {
            cached.invalidateSelf()
        } else {
            val drawable = LucentSurfaces.forPill(context, darkMode = isNight, radiusPx = radiusPx)
            glassBg = drawable
            lastGlassNight = isNight
            background = drawable
        }
        val timerRunning = FocusTimerRepository.snapshot(context).running
        findViewById<View?>(R.id.pillAccentDot)?.let { dot ->
            AccentTheme.tintDot(dot, context)
            dot.isVisible = timerRunning || FocusSoundEngine.isPlaying()
        }
        findViewById<View?>(R.id.pillSearchIcon)?.isVisible = true
        findViewById<View?>(R.id.pillApps)?.isVisible = false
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
        if (search) {
            val sm = launcher.stateManager
            val focusAction = {
                val edit = launcher.appsView.searchUiManager.editText
                if (edit != null && edit.isAttachedToWindow && !launcher.isInState(LauncherState.NORMAL)) {
                    edit.requestFocus()
                    edit.showKeyboard()
                }
            }
            if (launcher.isInState(LauncherState.ALL_APPS)) {
                focusAction()
                return
            }
            val listener = object : com.android.launcher3.statemanager.StateManager.StateListener<LauncherState> {
                override fun onStateTransitionComplete(finalState: LauncherState) {
                    sm.removeStateListener(this)
                    if (finalState == LauncherState.ALL_APPS) {
                        post { focusAction() }
                    }
                }
            }
            sm.addStateListener(listener)
            sm.goToState(LauncherState.ALL_APPS)
        } else {
            launcher.stateManager.goToState(LauncherState.ALL_APPS)
        }
    }
}
