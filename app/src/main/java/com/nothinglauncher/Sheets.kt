package com.nothinglauncher

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.core.content.ContextCompat
import com.nothinglauncher.databinding.DialogConfirmBinding
import com.nothinglauncher.databinding.DialogEditNoteBinding
import com.nothinglauncher.perf.VisualTier

/** Floating bottom sheets & dialogs in the v10 visual language. */
object Sheets {

    fun create(context: Context, content: View): Dialog {
        val dialog = Dialog(context, R.style.Theme_NothingLauncher_Sheet)
        dialog.setContentView(content)
        dialog.setCanceledOnTouchOutside(true)
        val blurHandle = dialog.window?.let { win ->
            win.apply {
                val width = BigScreenUi.sheetWindowWidthPx(context)
                setLayout(width, WindowManager.LayoutParams.WRAP_CONTENT)
                setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                attributes = attributes.apply { dimAmount = 0.50f }
            }
            com.nothinglauncher.core.design.WindowBlurHelper.attach(
                window = win,
                context = context,
                blurRadiusDp = BLUR_DP
            ) { blurActive ->
                content.background = LucentSurfaces.forSheet(context, blurActive = blurActive)
            }
        }
        // Release via window detach instead of setOnDismissListener so callers setting their own
        // OnDismissListener never overwrite and leak WindowManager's cross-window blur listener.
        if (blurHandle != null) {
            var released = false
            val releaseOnce = {
                if (!released) {
                    released = true
                    blurHandle.release()
                }
            }
            dialog.window?.decorView?.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                override fun onViewAttachedToWindow(v: View) = Unit
                override fun onViewDetachedFromWindow(v: View) {
                    releaseOnce()
                    v.removeOnAttachStateChangeListener(this)
                }
            })
            dialog.setOnDismissListener { releaseOnce() }
        }
        // Keep tall sheets scroll-safe on short landscape phones, foldables, and split-screen windows.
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
                    // Window bounds changed (rotation / split-screen); allow one natural re-measure.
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
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(content) { v, insets ->
            val bars = insets.getInsets(
                androidx.core.view.WindowInsetsCompat.Type.systemBars() or
                    androidx.core.view.WindowInsetsCompat.Type.ime()
            )
            v.setPadding(baseL + bars.left, baseT, baseR + bars.right, baseB + bars.bottom)
            insets
        }
        return dialog
    }

    fun applySheetSurface(context: Context, content: View, blurActive: Boolean = false) {
        content.background = LucentSurfaces.forSheet(context, blurActive = blurActive)
    }

    private const val BLUR_DP = 40f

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

    fun showConfirm(context: Context, title: Int, body: Int, ok: Int, onOk: () -> Unit): Dialog {
        val b = DialogConfirmBinding.inflate(LayoutInflater.from(context))
        val dialog = create(context, b.root)
        b.confirmTitle.setText(title)
        b.confirmBody.setText(body)
        b.confirmOk.setText(ok)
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

    /** Bottom-sheet single-choice picker styled natively in the v18 optical glass sheet language. */
    fun showChoice(
        context: Context,
        title: String,
        labels: List<String>,
        selected: Int,
        onPick: (Int) -> Unit
    ): Dialog {
        val d = context.resources.displayMetrics.density
        val pad = (20 * d).toInt()
        val container = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sheet)
            setPadding(pad, (14 * d).toInt(), pad, pad)
        }
        val handle = View(context).apply {
            setBackgroundResource(R.drawable.bg_drag_handle)
            layoutParams = android.widget.LinearLayout.LayoutParams((36 * d).toInt(), (4 * d).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * d).toInt()
            }
        }
        container.addView(handle)

        val titleView = android.widget.TextView(context).apply {
            text = title
            textSize = 18f
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            typeface = try {
                com.nothinglauncher.core.FontHelper.resolveTypeface(context, com.nothinglauncher.core.FontHelper.Weight.MEDIUM)
            } catch (_: Exception) {
                null
            }
        }
        container.addView(titleView)

        val scroll = androidx.core.widget.NestedScrollView(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (14 * d).toInt() }
        }
        val card = SettingsUi.card(scroll)
        container.addView(scroll)

        val dialog = create(context, container)
        val accent = AccentTheme.accentColor(context)
        val primaryText = ContextCompat.getColor(context, R.color.text_primary)
        val secondaryText = ContextCompat.getColor(context, R.color.text_secondary)

        labels.forEachIndexed { idx, label ->
            if (idx > 0) {
                card.addView(View(context).apply {
                    setBackgroundColor(ContextCompat.getColor(context, R.color.hairline))
                }, android.widget.LinearLayout.LayoutParams(
                    android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                    (1 * d).toInt().coerceAtLeast(1)
                ).apply { marginStart = (18 * d).toInt() })
            }
            val isSel = idx == selected
            val row = android.widget.LinearLayout(context).apply {
                orientation = android.widget.LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                minimumHeight = (48 * d).toInt()
                setBackgroundResource(R.drawable.fg_ripple_card)
                setPadding((16 * d).toInt(), (13 * d).toInt(), (16 * d).toInt(), (13 * d).toInt())
                isClickable = true
                isFocusable = true
                isSelected = isSel
                androidx.core.view.ViewCompat.setAccessibilityDelegate(this, object : androidx.core.view.AccessibilityDelegateCompat() {
                    override fun onInitializeAccessibilityNodeInfo(
                        host: View,
                        info: androidx.core.view.accessibility.AccessibilityNodeInfoCompat
                    ) {
                        super.onInitializeAccessibilityNodeInfo(host, info)
                        info.isCheckable = true
                        info.isChecked = isSel
                    }
                })
            }
            val tv = android.widget.TextView(context).apply {
                text = label
                textSize = 14.5f
                setTextColor(if (isSel) primaryText else secondaryText)
            }
            val dot = View(context).apply {
                val r = (8 * d).toInt()
                layoutParams = android.widget.LinearLayout.LayoutParams(r, r)
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    setColor(if (isSel) accent else ContextCompat.getColor(context, R.color.dot_off))
                }
            }
            row.addView(tv, android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(dot)
            row.setOnClickListener {
                Tactile.tick(it)
                dialog.dismiss()
                onPick(idx)
            }
            card.addView(row)
        }

        val cancelBtn = android.widget.TextView(context).apply {
            setText(android.R.string.cancel)
            textSize = 14f
            gravity = Gravity.CENTER
            minimumHeight = (48 * d).toInt()
            setTextColor(secondaryText)
            setBackgroundResource(R.drawable.bg_pill_outline)
            setPadding((14 * d).toInt(), (11 * d).toInt(), (14 * d).toInt(), (11 * d).toInt())
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
            Tactile.press(this)
            setOnClickListener { dialog.dismiss() }
        }
        container.addView(cancelBtn)
        showSafely(context, dialog)
        return dialog
    }

    /** Opens the keyboard with the sheet and lets the IME "Done" key confirm single-line fields. */
    private fun setupTextInput(dialog: Dialog, input: EditText, allowDone: Boolean, onDone: () -> Unit) {
        input.requestFocus()
        input.post {
            val window = dialog.window ?: return@post
            androidx.core.view.WindowCompat.getInsetsController(window, input)
                .show(androidx.core.view.WindowInsetsCompat.Type.ime())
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
