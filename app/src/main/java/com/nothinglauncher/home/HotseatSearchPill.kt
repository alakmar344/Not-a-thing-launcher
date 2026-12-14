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
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.MascotView
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.drawer.HiddenVaultSheet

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
        findViewById<View>(R.id.pillApps).setOnClickListener { openDrawer(search = false) }
        refreshVisibility()
        refreshAccent()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refreshVisibility()
        refreshAccent()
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
        findViewById<View?>(R.id.pillAccentDot)?.let { AccentTheme.tintDot(it, context) }
        val prefs = NothingPrefs.get(context)
        val showMascot = prefs.showMascot
        findViewById<View?>(R.id.pillSearchIcon)?.isVisible = !showMascot
        findViewById<MascotView?>(R.id.pillMascot)?.let { mascot ->
            mascot.isVisible = showMascot
            if (showMascot) {
                mascot.syncFromPrefs(context)
                mascot.mood = if (prefs.focusMode) MascotView.Mood.FOCUS else MascotView.Mood.CURIOUS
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
        val hotseatContentWidth = (dp.widthPx - hsPad.left - hsPad.right).coerceAtLeast(0)
        val rawWidth = if (offeredMode == MeasureSpec.EXACTLY && offeredWidth > 0) {
            offeredWidth
        } else if (hotseatContentWidth > 0) {
            hotseatContentWidth
        } else {
            val inset = dp.workspacePadding.left + dp.cellLayoutPaddingPx.left
            (dp.widthPx - 2 * inset).coerceAtLeast(0)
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
        val launcher = Launcher.getLauncher(context)
        launcher.stateManager.goToState(LauncherState.ALL_APPS)
        if (search) {
            val edit = launcher.appsView.searchUiManager.editText ?: return
            // With ALL_APPS_GONE_VISIBILITY enabled, EditText may still be GONE on the call frame.
            edit.postDelayed({
                if (!launcher.isInState(LauncherState.NORMAL) && edit.isShown) {
                    edit.requestFocus()
                    edit.showKeyboard()
                }
            }, 40L)
        }
    }
}
