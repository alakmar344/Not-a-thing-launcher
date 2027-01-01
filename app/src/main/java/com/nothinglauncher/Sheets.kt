package com.nothinglauncher

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.core.widget.NestedScrollView
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.NothingControls
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.WindowBlurHelper
import com.nothinglauncher.databinding.DialogConfirmBinding
import com.nothinglauncher.databinding.DialogEditNoteBinding

/**
 * Unified v1.5 floating bottom sheets & dialogs.
 *
 * Features:
 * - Polarity-aware backdrop dim (`0.44` light / `0.56` dark)
 * - Honest Android 12+ cross-window blur via `WindowBlurHelper` (`DesignTokens.BLUR_SHEET_DP`)
 * - Non-clobberable dismiss fan-out (`addOnDismissListener`) so callers never leak blur listeners
 * - Automatic spring drag-to-dismiss on the sheet handle
 * - Consistent `bars.top`/`bottom`/`ime` safe insets & `BigScreenUi` tablet height clamping
 * - Live `ThemeSnapshot` + `FontHelper` v2 styling across all programmatic choice/confirm sheets
 */
object Sheets {

    private val dismissHooks = java.util.WeakHashMap<Dialog, MutableList<() -> Unit>>()

    /** Registers a dismiss callback without overwriting WindowBlurHelper cleanup or other hooks. */
    fun addOnDismissListener(dialog: Dialog, onDismiss: () -> Unit) {
        val list = dismissHooks.getOrPut(dialog) { mutableListOf() }
        list.add(onDismiss)
    }

    fun create(context: Context, content: View, dragHandle: View? = null): Dialog {
        val dialog = Dialog(context, R.style.Theme_NothingLauncher_Sheet)
        dialog.setContentView(content)
        dialog.setCanceledOnTouchOutside(true)
        val snap = LucentSurfaces.snapshot(context)
        val blurHandle = dialog.window?.let { win ->
            win.apply {
                val width = BigScreenUi.sheetWindowWidthPx(context)
                setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
                setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                attributes = attributes.apply { dimAmount = snap.backdropDim }
            }
            WindowBlurHelper.attach(
                window = win,
                context = context,
                blurRadiusDp = DesignTokens.BLUR_SHEET_DP
            ) { blurActive ->
                content.background = LucentSurfaces.forSheet(
                    context = context,
                    darkMode = snap.isDark,
                    radiusPx = snap.sheetRadiusPx,
                    blurActive = blurActive
                )
            }
        }
        var released = false
        val releaseAll = {
            if (!released) {
                released = true
                blurHandle?.release()
                val hooks = dismissHooks.remove(dialog)
                hooks?.forEach {
                    try { it() } catch (_: Throwable) {}
                }
            }
        }
        dialog.window?.decorView?.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                releaseAll()
                v.removeOnAttachStateChangeListener(this)
            }
        })
        dialog.setOnDismissListener { releaseAll() }
        FontHelper.applyRecursivePreservingWeight(content)

        // Attach spring drag-to-dismiss to explicit handle when supplied.
        if (dragHandle != null) {
            NothingControls.attachSheetDragToDismiss(dialog, content, dragHandle)
        }

        // Clamp tall sheets safely on short landscape phones, foldables, and split-screen windows.
        var clampedForMaxH = -1
        content.addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
            if (v.height <= 0) return@addOnLayoutChangeListener
            val maxH = BigScreenUi.sheetWindowMaxHeightPx(v.context)
            val targetW = BigScreenUi.sheetWindowWidthPx(v.context)
            val w = dialog.window ?: return@addOnLayoutChangeListener
            val attrs = w.attributes
            val targetH = when {
                v.height > maxH -> {
                    clampedForMaxH = maxH
                    maxH
                }
                clampedForMaxH != -1 && maxH != clampedForMaxH -> {
                    clampedForMaxH = -1
                    WindowManager.LayoutParams.WRAP_CONTENT
                }
                clampedForMaxH != -1 -> maxH
                else -> WindowManager.LayoutParams.WRAP_CONTENT
            }
            if (attrs.height != targetH || attrs.width != targetW) {
                w.setLayout(targetW, targetH)
            }
        }
        val baseL = content.paddingLeft
        val baseT = content.paddingTop
        val baseR = content.paddingRight
        val baseB = content.paddingBottom
        ViewCompat.setOnApplyWindowInsetsListener(content) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()
            )
            v.setPadding(baseL + bars.left, baseT, baseR + bars.right, baseB + bars.bottom)
            insets
        }
        return dialog
    }

    fun applySheetSurface(context: Context, content: View, blurActive: Boolean = false) {
        val snap = LucentSurfaces.snapshot(context)
        content.background = LucentSurfaces.forSheet(
            context = context,
            darkMode = snap.isDark,
            radiusPx = snap.sheetRadiusPx,
            blurActive = blurActive
        )
    }

    /** Shows [dialog] unless its activity is going away (avoids BadTokenException). */
    fun showSafely(context: Context, dialog: Dialog) {
        var c: Context? = context
        while (c is ContextWrapper && c !is Activity) c = c.baseContext
        val activity = c as? Activity
        if (activity != null && (activity.isFinishing || activity.isDestroyed)) return
        try {
            dialog.show()
        } catch (_: WindowManager.BadTokenException) {
        }
    }

    fun showTextInput(
        context: Context,
        title: String,
        hint: String,
        initial: String,
        maxLength: Int = 48,
        resetLabel: String? = null,
        onReset: (() -> Unit)? = null,
        onSave: (String) -> Unit
    ): Dialog {
        val b = DialogEditNoteBinding.inflate(LayoutInflater.from(context))
        val dialog = create(context, b.root)
        b.noteTitle.text = title
        b.noteInput.hint = hint
        if (onReset != null) {
            b.noteReset.visibility = View.VISIBLE
            if (!resetLabel.isNullOrBlank()) b.noteReset.text = resetLabel
            Tactile.press(b.noteReset)
            b.noteReset.setOnClickListener {
                dialog.dismiss()
                onReset()
            }
        }
        val multiLine = maxLength > 60
        b.noteInput.inputType = if (multiLine) {
            android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
                android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
        } else {
            android.text.InputType.TYPE_CLASS_TEXT or
                android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS
        }
        b.noteInput.isSingleLine = !multiLine
        if (multiLine) {
            b.noteInput.minLines = 2
            b.noteInput.maxLines = 4
            b.noteInput.imeOptions = EditorInfo.IME_FLAG_NO_ENTER_ACTION
        } else {
            b.noteInput.imeOptions = EditorInfo.IME_ACTION_DONE
        }
        b.noteInput.filters = arrayOf(android.text.InputFilter.LengthFilter(maxLength))
        b.noteInput.setText(initial)
        b.noteInput.setSelection(b.noteInput.text.length)
        Tactile.press(b.noteCancel)
        Tactile.press(b.noteSave, tickOnUp = false)
        b.noteCancel.setOnClickListener {
            Tactile.tick(it)
            dialog.dismiss()
        }
        b.noteSave.setOnClickListener {
            Tactile.confirm(it)
            dialog.dismiss()
            onSave(b.noteInput.text.toString().trim())
        }
        setupTextInput(dialog, b.noteInput, allowDone = !multiLine) { b.noteSave.performClick() }
        showSafely(context, dialog)
        return dialog
    }

    fun showConfirm(
        context: Context,
        title: Int,
        body: Int,
        ok: Int,
        destructive: Boolean = false,
        onOk: () -> Unit
    ): Dialog = showConfirmText(
        context = context,
        title = context.getString(title),
        body = context.getString(body),
        ok = context.getString(ok),
        destructive = destructive,
        onOk = onOk,
    )

    fun showConfirmText(
        context: Context,
        title: String,
        body: String,
        ok: String,
        destructive: Boolean = false,
        onOk: () -> Unit
    ): Dialog {
        val b = DialogConfirmBinding.inflate(LayoutInflater.from(context))
        val dialog = create(context, b.root)
        val snap = LucentSurfaces.snapshot(context)
        b.confirmTitle.text = title
        b.confirmBody.text = body
        b.confirmOk.text = ok
        if (destructive) {
            b.confirmOk.background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 999f * context.resources.displayMetrics.density
                setColor(snap.destructive)
            }
            b.confirmOk.setTextColor(snap.onDestructive)
        }
        Tactile.press(b.confirmCancel)
        Tactile.press(b.confirmOk, tickOnUp = false)
        b.confirmCancel.setOnClickListener {
            Tactile.tick(it)
            dialog.dismiss()
        }
        b.confirmOk.setOnClickListener {
            Tactile.confirm(it)
            dialog.dismiss()
            onOk()
        }
        showSafely(context, dialog)
        return dialog
    }

    /** Bottom-sheet single-choice picker styled natively in the unified v1.5 Lucent language. */
    fun showChoice(
        context: Context,
        title: String,
        labels: List<String>,
        selected: Int,
        onPick: (Int) -> Unit
    ): Dialog {
        val d = context.resources.displayMetrics.density
        val snap = LucentSurfaces.snapshot(context)
        val pad = snap.pageMarginPx
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (14 * d).toInt(), pad, pad)
        }
        val handle = NothingControls.dragHandle(context)
        container.addView(handle)

        val titleView = TextView(context).apply {
            text = title
            textSize = 18f
            setTextColor(snap.ink)
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
        }
        container.addView(titleView)

        val scroll = NestedScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        val card = SettingsUi.card(scroll)
        container.addView(scroll)

        val dialog = create(context, container, dragHandle = handle)
        labels.forEachIndexed { idx, label ->
            if (idx > 0) {
                card.addView(View(context).apply {
                    setBackgroundColor(snap.hairline)
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    (DesignTokens.STROKE_HAIRLINE_DP * d).toInt().coerceAtLeast(1)
                ).apply { marginStart = (18 * d).toInt() })
            }
            val isSel = idx == selected
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = (DesignTokens.MIN_TOUCH_TARGET_DP * d).toInt()
                setBackgroundResource(R.drawable.fg_ripple_card)
                setPadding((16 * d).toInt(), (13 * d).toInt(), (16 * d).toInt(), (13 * d).toInt())
                isClickable = true
                isFocusable = true
                isSelected = isSel
                ViewCompat.setAccessibilityDelegate(this, object : AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(
                        host: View,
                        info: AccessibilityNodeInfoCompat
                    ) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.isCheckable = true
                        info.isChecked = isSel
                    }
                })
            }
            val tv = TextView(context).apply {
                text = label
                textSize = 14.5f
                setTextColor(if (isSel) snap.ink else snap.inkSecondary)
                FontHelper.applySelected(this, if (isSel) FontHelper.Weight.MEDIUM else FontHelper.Weight.REGULAR)
            }
            val dot = View(context).apply {
                val r = (8 * d).toInt()
                layoutParams = LinearLayout.LayoutParams(r, r)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(if (isSel) snap.accent else snap.dotOff)
                }
            }
            row.addView(tv, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(dot)
            row.setOnClickListener {
                Tactile.tick(it)
                dialog.dismiss()
                onPick(idx)
            }
            card.addView(row)
        }

        val cancelBtn = TextView(context).apply {
            setText(android.R.string.cancel)
            textSize = 14f
            gravity = Gravity.CENTER
            minimumHeight = (DesignTokens.MIN_TOUCH_TARGET_DP * d).toInt()
            setTextColor(snap.inkSecondary)
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            background = android.graphics.drawable.GradientDrawable().apply {
                cornerRadius = 999f * d
                setColor(android.graphics.Color.TRANSPARENT)
                setStroke((DesignTokens.STROKE_CONTROL_DP * d).toInt().coerceAtLeast(1), snap.hairlineStrong)
            }
            setPadding((14 * d).toInt(), (11 * d).toInt(), (14 * d).toInt(), (11 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
            Tactile.press(this)
            setOnClickListener { dialog.dismiss() }
        }
        container.addView(cancelBtn)
        showSafely(context, dialog)
        return dialog
    }

    private fun setupTextInput(dialog: Dialog, input: EditText, allowDone: Boolean, onDone: () -> Unit) {
        input.requestFocus()
        input.post {
            val window = dialog.window ?: return@post
            WindowCompat.getInsetsController(window, input)
                .show(WindowInsetsCompat.Type.ime())
        }
        if (allowDone) {
            input.setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    onDone()
                    true
                } else {
                    false
                }
            }
        }
    }
}
