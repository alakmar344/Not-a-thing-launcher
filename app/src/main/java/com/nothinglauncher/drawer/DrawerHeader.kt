package com.nothinglauncher.drawer

import android.content.Context
import android.graphics.Rect
import android.util.AttributeSet
import android.view.ViewGroup
import android.widget.LinearLayout
import com.android.launcher3.Insettable

/**
 * v28.0 whisper-minimal App Drawer header:
 * renders only a subtle centered drag handle above the first app row, eliminating all stacked
 * masthead/mode/badge chrome so ~35% more apps stay visible immediately on open.
 */
class DrawerHeader @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : LinearLayout(context, attrs), Insettable {

    override fun setInsets(insets: Rect) {
        (layoutParams as? ViewGroup.MarginLayoutParams)?.let {
            it.topMargin = insets.top
            it.leftMargin = insets.left
            it.rightMargin = insets.right
            layoutParams = it
        }
    }

    /** Kept as a safe hook for callers; v28.0 surfaces counts and layout modes inside [DrawerMenuSheet]. */
    fun refresh() = Unit

    /** Kept as a safe hook for callers; v28.0 shows the scrub loupe strictly inside [DotWaveIndexView] while dragging. */
    fun showScrubLetter(@Suppress("UNUSED_PARAMETER") letter: String?) = Unit

    /** Kept as a safe hook for callers; v28.0 moved mode selection into [DrawerMenuSheet]. */
    fun bindModeTabs() = Unit
}
