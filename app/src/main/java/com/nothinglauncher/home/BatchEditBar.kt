package com.nothinglauncher.home

import android.content.Context
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.R
import com.nothinglauncher.Tactile
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.design.SpringMotion

/**
 * Persistent frosted glass **Batch-Edit Action Bar** (v2.0) promoting [BatchEditController]
 * from a hidden shortcut into an accessible on-screen workspace pill during multi-select.
 */
class BatchEditBar(
    context: Context,
    private val onGroup: () -> Unit,
    private val onMove: () -> Unit,
    private val onRemove: () -> Unit,
    private val onClear: () -> Unit,
) : LinearLayout(context) {

    private val countLabel: TextView

    init {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(6), dp(8), dp(6))
        elevation = 10f * d
        minimumHeight = dp(52)

        val snap = LucentSurfaces.snapshot(context)
        background = LucentSurfaces.forPill(
            context,
            darkMode = snap.isDark,
            radiusPx = snap.pillRadiusPx,
        )

        countLabel = TextView(context).apply {
            textSize = 13f
            setTextColor(snap.ink)
            FontHelper.applySelected(this, FontHelper.Weight.SEMIBOLD)
            setPadding(dp(4), 0, dp(10), 0)
        }
        addView(countLabel)
        addView(actionButton(context.getString(R.string.nt_batch_group), snap.ink, onGroup))
        addView(actionButton(context.getString(R.string.nt_batch_move), snap.ink, onMove))
        addView(actionButton(context.getString(R.string.nt_batch_remove_short), snap.destructive, onRemove))
        addView(actionButton("✕", snap.inkSecondary, onClear))
        visibility = View.GONE
    }

    private fun actionButton(label: String, textColor: Int, action: () -> Unit): TextView {
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        return TextView(context).apply {
            text = label
            textSize = 12.5f
            setTextColor(textColor)
            gravity = Gravity.CENTER
            minHeight = dp(48)
            minWidth = dp(48)
            setPadding(dp(10), 0, dp(10), 0)
            setBackgroundResource(R.drawable.fg_ripple_oval)
            isClickable = true
            isFocusable = true
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            setOnClickListener { v ->
                Tactile.tick(v)
                action()
            }
        }
    }

    fun syncCount(count: Int) {
        if (count <= 0) {
            if (visibility == View.VISIBLE) {
                visibility = View.GONE
            }
            return
        }
        countLabel.text = "$count"
        if (visibility != View.VISIBLE) {
            visibility = View.VISIBLE
            SpringMotion.slideInY(this, 36f * resources.displayMetrics.density)
        }
    }

    fun refreshTheme() {
        val snap = LucentSurfaces.snapshot(context)
        background = LucentSurfaces.forPill(
            context,
            darkMode = snap.isDark,
            radiusPx = snap.pillRadiusPx,
        )
        countLabel.setTextColor(snap.ink)
    }

    fun attachTo(container: ViewGroup, bottomMarginPx: Int) {
        if (parent === container) return
        (parent as? ViewGroup)?.removeView(this)
        val lp = android.widget.FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply {
            bottomMargin = bottomMarginPx
        }
        container.addView(this, lp)
    }
}
