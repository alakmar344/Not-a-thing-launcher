package com.nothinglauncher

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.isVisible
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.SegmentedCapsuleView
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.databinding.ItemSettingRowBinding
import com.nothinglauncher.databinding.ItemSettingSectionBinding
import com.nothinglauncher.perf.VisualTier

/**
 * Shared settings UI toolkit: sections → cards → rows.
 * Driven strictly by [LucentSurfaces.snapshot] so every row, divider, segmented capsule,
 * accent swatch strip, and chevron responds live to Surface, AMOLED, Corner Language, Density,
 * Accent, and Font Family changes without restarts.
 */
object SettingsUi {

    fun section(parent: ViewGroup, title: String, accent: Int): View {
        val b = ItemSettingSectionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        val snap = LucentSurfaces.snapshot(parent.context)
        b.sectionTitle.text = title
        b.sectionTitle.setTextColor(snap.inkSecondary)
        FontHelper.applySelected(b.sectionTitle, FontHelper.Weight.MEDIUM)
        b.sectionDot.background.mutate().setTint(accent)
        b.root.setTag(R.id.nt_view_holder_tag, b.sectionDot)
        parent.addView(b.root)
        return b.root
    }

    fun card(parent: ViewGroup): LinearLayout {
        val snap = LucentSurfaces.snapshot(parent.context)
        val card = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            background = LucentSurfaces.forCard(
                context = parent.context,
                darkMode = snap.isDark,
                radiusPx = snap.cardRadiusPx,
                amoled = snap.isAmoled,
            )
            clipToOutline = true
        }
        parent.addView(
            card,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        return card
    }

    private fun row(card: LinearLayout, title: String, subtitle: String?): ItemSettingRowBinding {
        val snap = LucentSurfaces.snapshot(card.context)
        val d = card.resources.displayMetrics.density
        if (card.childCount > 0) {
            val divider = View(card.context).apply {
                setBackgroundColor(snap.hairline)
            }
            card.addView(
                divider,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    (DesignTokens.STROKE_HAIRLINE_DP * d).toInt().coerceAtLeast(1)
                ).apply { marginStart = (18 * d).toInt() }
            )
        }
        val b = ItemSettingRowBinding.inflate(LayoutInflater.from(card.context), card, false)
        b.rowTitle.text = title
        b.rowTitle.setTextColor(snap.ink)
        FontHelper.applySelected(b.rowTitle, FontHelper.Weight.MEDIUM)
        b.rowSubtitle.text = subtitle.orEmpty()
        b.rowSubtitle.setTextColor(snap.inkSecondary)
        FontHelper.applySelected(b.rowSubtitle, FontHelper.Weight.REGULAR)
        b.rowSubtitle.isVisible = !subtitle.isNullOrEmpty()
        b.root.minimumHeight = snap.rowMinHeightPx
        card.addView(b.root)
        return b
    }

    fun switchRow(
        card: LinearLayout,
        title: String,
        subtitle: String?,
        checked: Boolean,
        onChange: (Boolean) -> Unit
    ): NothingSwitch {
        val b = row(card, title, subtitle)
        val sw = NothingSwitch(card.context)
        sw.setChecked(checked)
        sw.onCheckedChange = onChange
        sw.contentDescription = title
        b.rowTrailing.addView(sw)
        b.root.setOnClickListener {
            Tactile.tick(it)
            sw.setChecked(!sw.isChecked, animate = true, notify = true)
        }
        sw.isClickable = false
        sw.isFocusable = false
        sw.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        ViewCompat.setAccessibilityDelegate(b.root, object : AccessibilityDelegateCompat() {
            override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                super.onInitializeAccessibilityNodeInfo(host, info)
                info.className = android.widget.Switch::class.java.name
                info.isCheckable = true
                info.isChecked = sw.isChecked
            }

            override fun onInitializeAccessibilityEvent(host: View, event: AccessibilityEvent) {
                super.onInitializeAccessibilityEvent(host, event)
                event.className = android.widget.Switch::class.java.name
                event.isChecked = sw.isChecked
            }
        })
        return sw
    }

    /** iOS-style frosted segmented capsule using shared [SegmentedCapsuleView] with `SpringMotion`. */
    fun choiceRow(
        card: LinearLayout,
        title: String,
        subtitle: String?,
        options: List<String>,
        selected: Int,
        onSelect: (Int) -> Unit
    ): ItemSettingRowBinding {
        val b = row(card, title, subtitle)
        b.root.background = null
        b.rowBelow.isVisible = true
        val ctx = card.context
        val d = ctx.resources.displayMetrics.density
        val container = SegmentedCapsuleView(ctx, options.size)
        val labelRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val views = mutableListOf<TextView>()
        val initialSel = selected.coerceIn(0, (options.size - 1).coerceAtLeast(0))

        fun paint(sel: Int, animateThumb: Boolean) {
            val snap = LucentSurfaces.snapshot(ctx)
            container.refreshTheme()
            views.forEachIndexed { i, tv ->
                val on = i == sel
                tv.setTextColor(if (on) snap.ink else snap.inkSecondary)
                FontHelper.applySelected(tv, if (on) FontHelper.Weight.MEDIUM else FontHelper.Weight.REGULAR)
                tv.isSelected = on
            }
            container.setSelectedIndex(sel, animateThumb)
        }

        options.forEachIndexed { index, label ->
            val tv = TextView(ctx).apply {
                text = label
                textSize = 12.5f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                minimumHeight = (DesignTokens.MIN_TOUCH_TARGET_DP * d).toInt()
                setPadding((4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt())
                foreground = ContextCompat.getDrawable(ctx, R.drawable.fg_ripple_pill)
                isClickable = true
                isFocusable = true
                contentDescription = "$title: $label"
                ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.isCheckable = true
                        info.isChecked = host.isSelected
                    }
                })
                setOnClickListener {
                    if (!isSelected) Tactile.tick(this)
                    paint(index, animateThumb = true)
                    onSelect(index)
                }
            }
            views += tv
            labelRow.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        container.addView(labelRow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        paint(initialSel, animateThumb = false)
        val syncFn: (Int) -> Unit = { idx ->
            paint(idx.coerceIn(0, (options.size - 1).coerceAtLeast(0)), animateThumb = false)
        }
        b.rowBelow.tag = syncFn
        b.rowBelow.addView(container, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return b
    }

    /** Interactive 6-dot hardware accent palette picker under the row title. */
    fun accentSwatchRow(
        card: LinearLayout,
        title: String,
        subtitleProvider: () -> String,
        onSelect: (AccentTheme.Palette) -> Unit
    ): ItemSettingRowBinding {
        val b = row(card, title, subtitleProvider())
        b.root.background = null
        b.rowBelow.isVisible = true
        val ctx = card.context
        val d = ctx.resources.displayMetrics.density
        val snap = LucentSurfaces.snapshot(ctx)
        val strip = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                cornerRadius = 999f * d
                setColor(snap.surfaceChip)
                setStroke((DesignTokens.STROKE_HAIRLINE_DP * d).toInt().coerceAtLeast(1), snap.hairlineStrong)
            }
            val ph = (14 * d).toInt()
            val pv = (8 * d).toInt()
            setPadding(ph, pv, ph, pv)
        }
        val labelPill = TextView(ctx).apply {
            textSize = 12f
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            setTextColor(snap.inkSecondary)
        }
        val dotsHolder = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        AccentTheme.populateSwatchStrip(ctx, dotsHolder, labelPill, sizeDp = 24, gapDp = 12) { palette ->
            b.rowSubtitle.text = subtitleProvider()
            onSelect(palette)
        }
        strip.addView(dotsHolder, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        strip.addView(
            labelPill,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_VERTICAL
            }
        )
        b.rowBelow.addView(strip, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return b
    }

    fun playEntrance(list: ViewGroup) {
        val d = list.resources.displayMetrics.density
        if (!VisualTier.motionAllowed(list.context)) {
            for (i in 0 until list.childCount) {
                val v = list.getChildAt(i)
                v.alpha = 1f
                v.translationY = 0f
            }
            return
        }
        for (i in 0 until list.childCount) {
            val v = list.getChildAt(i)
            val delay = 28L + i * 24L
            if (i == 0) {
                SpringMotion.slideInY(v, 16f * d)
            } else {
                v.alpha = 0f
                v.translationY = 16f * d
                v.postDelayed({
                    if (v.isAttachedToWindow) {
                        SpringMotion.slideInY(v, 16f * d)
                    } else {
                        v.alpha = 1f
                        v.translationY = 0f
                    }
                }, delay)
            }
        }
    }

    fun actionRow(
        card: LinearLayout,
        title: String,
        subtitle: String?,
        destructive: Boolean = false,
        trailingIcon: Int = R.drawable.ic_chevron_right,
        playTick: Boolean = true,
        onClick: () -> Unit
    ): ItemSettingRowBinding {
        val b = row(card, title, subtitle)
        val ctx = card.context
        val d = ctx.resources.displayMetrics.density
        val snap = LucentSurfaces.snapshot(ctx)
        val icon = ImageView(ctx).apply {
            setImageResource(trailingIcon)
            imageTintList = ColorStateList.valueOf(if (destructive) snap.destructive else snap.inkTertiary)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        b.rowTrailing.addView(icon, FrameLayout.LayoutParams((18 * d).toInt(), (18 * d).toInt()))
        if (destructive) b.rowTitle.setTextColor(snap.destructive)
        b.root.setOnClickListener {
            if (playTick) Tactile.tick(it)
            onClick()
        }
        return b
    }

    fun infoRow(card: LinearLayout, title: String, subtitle: String?): ItemSettingRowBinding {
        val b = row(card, title, subtitle)
        b.root.background = null
        return b
    }
}
