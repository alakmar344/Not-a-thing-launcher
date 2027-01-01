package com.nothinglauncher

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.view.isVisible
import com.nothinglauncher.databinding.ItemSettingRowBinding
import com.nothinglauncher.databinding.ItemSettingSectionBinding

/**
 * Small toolkit for building the settings screen: sections → cards → rows.
 * Kept free of preference logic so the same pieces render in previews/tests.
 */
object SettingsUi {

    fun section(parent: ViewGroup, title: String, accent: Int) {
        val b = ItemSettingSectionBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        b.sectionTitle.text = title
        b.sectionDot.background.mutate().setTint(accent)
        parent.addView(b.root)
    }

    fun card(parent: ViewGroup): LinearLayout {
        val card = LinearLayout(parent.context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            clipToOutline = true
        }
        parent.addView(card, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return card
    }

    private fun row(card: LinearLayout, title: String, subtitle: String?): ItemSettingRowBinding {
        if (card.childCount > 0) {
            val d = card.resources.displayMetrics.density
            val divider = View(card.context).apply {
                setBackgroundColor(ContextCompat.getColor(context, R.color.hairline))
                alpha = 0.42f
            }
            card.addView(divider, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (0.5f * d).toInt().coerceAtLeast(1)).apply {
                marginStart = (20 * d).toInt()
            })
        }
        val b = ItemSettingRowBinding.inflate(LayoutInflater.from(card.context), card, false)
        b.rowTitle.text = title
        b.rowSubtitle.text = subtitle.orEmpty()
        b.rowSubtitle.isVisible = !subtitle.isNullOrEmpty()
        card.addView(b.root)
        return b
    }

    fun switchRow(card: LinearLayout, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit): NothingSwitch {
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
        // The whole row is the control: announce it as a switch with its on/off state (title
        // and subtitle are read from the row's text, so no contentDescription override).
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

    private class SegmentedCapsuleView(
        context: Context,
        private val count: Int,
        private val padPx: Int
    ) : FrameLayout(context) {

        private val d = resources.displayMetrics.density
        private val pillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ContextCompat.getColor(context, R.color.segmented_thumb_bg)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                setShadowLayer(2f * d, 0f, 1f * d, 0x12141820)
            }
        }
        private val pillRect = RectF()
        private var thumbPos = 0f
        private var selectedIdx = 0
        private var springAnim: androidx.dynamicanimation.animation.SpringAnimation? = null

        private object ThumbPosProp : androidx.dynamicanimation.animation.FloatPropertyCompat<SegmentedCapsuleView>("thumbPos") {
            override fun getValue(v: SegmentedCapsuleView): Float = v.thumbPos
            override fun setValue(v: SegmentedCapsuleView, value: Float) {
                v.thumbPos = value
                v.invalidate()
            }
        }

        init {
            setWillNotDraw(false)
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(ContextCompat.getColor(context, R.color.segmented_track_bg))
                cornerRadius = 100f * d
            }
            setPadding(padPx, padPx, padPx, padPx)
        }

        fun setSelectedIndex(idx: Int, animate: Boolean) {
            selectedIdx = idx.coerceIn(0, (count - 1).coerceAtLeast(0))
            val target = selectedIdx.toFloat()
            if (animate && isAttachedToWindow && android.os.Looper.myLooper() != null &&
                com.nothinglauncher.perf.VisualTier.motionAllowed(context)
            ) {
                val anim = springAnim ?: androidx.dynamicanimation.animation.SpringAnimation(
                    this, ThumbPosProp, target
                ).apply {
                    minimumVisibleChange = 0.01f
                    spring = androidx.dynamicanimation.animation.SpringForce(target).apply {
                        stiffness = com.nothinglauncher.core.design.SpringMotion.SHEET_STIFFNESS
                        dampingRatio = com.nothinglauncher.core.design.SpringMotion.SHEET_DAMPING
                    }
                    springAnim = this
                }
                anim.animateToFinalPosition(target)
            } else {
                springAnim?.cancel()
                thumbPos = target
                invalidate()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val innerW = (width - padPx * 2).toFloat()
            val innerH = (height - padPx * 2).toFloat()
            if (innerW <= 0f || innerH <= 0f || count <= 0) return
            val segW = innerW / count
            val visualPos = if (layoutDirection == LAYOUT_DIRECTION_RTL) (count - 1 - thumbPos) else thumbPos
            val left = padPx + visualPos * segW
            pillRect.set(left, padPx.toFloat(), left + segW, padPx + innerH)
            val radius = innerH * 0.5f
            canvas.drawRoundRect(pillRect, radius, radius, pillPaint)
        }

        override fun onDetachedFromWindow() {
            springAnim?.cancel()
            springAnim = null
            thumbPos = selectedIdx.toFloat()
            super.onDetachedFromWindow()
        }
    }

    /** iOS-style frosted segmented capsule with an animated SpringAnimation gliding thumb. */
    fun choiceRow(card: LinearLayout, title: String, subtitle: String?, options: List<String>, selected: Int, onSelect: (Int) -> Unit): ItemSettingRowBinding {
        val b = row(card, title, subtitle)
        b.root.background = null
        b.rowBelow.isVisible = true
        val ctx = card.context
        val d = ctx.resources.displayMetrics.density
        val padPx = (3 * d).toInt()
        val grotesk = try { com.nothinglauncher.core.FontHelper.resolveTypeface(ctx, com.nothinglauncher.core.FontHelper.Weight.REGULAR) } catch (e: Exception) { null }

        val container = SegmentedCapsuleView(ctx, options.size, padPx)
        val labelRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        val views = mutableListOf<TextView>()
        val initialSel = selected.coerceIn(0, (options.size - 1).coerceAtLeast(0))

        fun paint(sel: Int, animateThumb: Boolean) {
            views.forEachIndexed { i, tv ->
                val on = i == sel
                tv.setTextColor(ContextCompat.getColor(ctx, if (on) R.color.segmented_active_text else R.color.text_secondary))
                tv.isSelected = on
            }
            container.setSelectedIndex(sel, animateThumb)
        }

        options.forEachIndexed { index, label ->
            val tv = TextView(ctx).apply {
                text = label
                typeface = grotesk
                textSize = 12.5f
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                minimumHeight = (44 * d).toInt()
                setPadding((4 * d).toInt(), (8 * d).toInt(), (4 * d).toInt(), (8 * d).toInt())
                foreground = ContextCompat.getDrawable(ctx, R.drawable.fg_ripple_pill)
                isClickable = true
                isFocusable = true
                contentDescription = "$title: $label"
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

    /** Interactive 5-dot hardware accent palette picker under the row title. */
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
        val strip = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundResource(R.drawable.bg_pill_outline)
            val ph = (14 * d).toInt()
            val pv = (10 * d).toInt()
            setPadding(ph, pv, ph, pv)
        }
        val labelPill = TextView(ctx).apply {
            textSize = 12f
            typeface = try { com.nothinglauncher.core.FontHelper.resolveTypeface(ctx, com.nothinglauncher.core.FontHelper.Weight.MEDIUM) } catch (e: Exception) { null }
            setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
        }
        val dotsHolder = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        AccentTheme.populateSwatchStrip(ctx, dotsHolder, labelPill, sizeDp = 24, gapDp = 12) { palette ->
            b.rowSubtitle.text = subtitleProvider()
            onSelect(palette)
        }
        strip.addView(
            dotsHolder,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        )
        strip.addView(
            labelPill,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                gravity = Gravity.CENTER_VERTICAL
            }
        )
        b.rowBelow.addView(
            strip,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        return b
    }

    /**
     * Cards slide up and fade in one after another (balanced/full tiers). Runs once per screen
     * on the RenderThread-friendly alpha/translation properties only.
     */
    fun playEntrance(list: ViewGroup) {
        val d = list.resources.displayMetrics.density
        if (!com.nothinglauncher.perf.VisualTier.motionAllowed(list.context)) {
            for (i in 0 until list.childCount) {
                val v = list.getChildAt(i)
                v.alpha = 1f
                v.translationY = 0f
            }
            return
        }
        for (i in 0 until list.childCount) {
            val v = list.getChildAt(i)
            val delay = 28L + i * 26L
            if (i == 0) {
                com.nothinglauncher.core.design.SpringMotion.slideInY(v, 16f * d)
            } else {
                v.alpha = 0f
                v.translationY = 16f * d
                v.postDelayed({
                    if (v.isAttachedToWindow) {
                        com.nothinglauncher.core.design.SpringMotion.slideInY(v, 16f * d)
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
        val icon = ImageView(ctx).apply {
            setImageResource(trailingIcon)
            imageTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, if (destructive) R.color.nothing_red else R.color.text_tertiary))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        b.rowTrailing.addView(icon, FrameLayout.LayoutParams((18 * d).toInt(), (18 * d).toInt()))
        if (destructive) b.rowTitle.setTextColor(ContextCompat.getColor(ctx, R.color.nothing_red))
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
