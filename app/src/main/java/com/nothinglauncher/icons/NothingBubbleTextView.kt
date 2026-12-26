package com.nothinglauncher.icons

import android.content.Context
import android.util.AttributeSet
import com.android.launcher3.BubbleTextView

/**
 * Drawer, prediction-row, and search-result [BubbleTextView] subclass that opts into
 * AOSP 16's `FLAG_THEMED` rendering path.
 *
 * Unmodified AOSP [BubbleTextView.shouldUseTheme] returns `true` only for workspace, folder,
 * and taskbar displays, which left App Drawer icons in unthemed full-color ROM shapes (often
 * circles) even when Home icons used Ink/Glass/Matrix or optical squircles.
 */
class NothingBubbleTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0,
) : BubbleTextView(context, attrs, defStyle) {

    override fun shouldUseTheme(): Boolean = true
}
