package com.nothinglauncher.share

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.nothinglauncher.R
import com.nothinglauncher.SetupBackupManager
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile

/**
 * Calm Liquid Glass share sheet displaying live Museum Setup Poster + 1-tap Save / Share / Copy Link / Apply Code.
 */
object ShareSetupSheet {

    private var currentDialog: android.app.Dialog? = null

    fun dismissActive() {
        try {
            if (currentDialog?.isShowing == true) currentDialog?.dismiss()
        } catch (_: Throwable) {
        }
        currentDialog = null
    }

    fun show(context: Context, onApplied: () -> Unit = {}) {
        dismissActive()
        val d = context.resources.displayMetrics.density
        val pad = (20 * d).toInt()
        val code = SetupCodec.encode(context)
        val uriString = SetupCodec.toUri(code)
        var renderedPoster: android.graphics.Bitmap? = null
        val appCtx = context.applicationContext ?: context

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (14 * d).toInt(), pad, pad)
        }
        val dialog = Sheets.create(context, root)
        currentDialog = dialog
        Sheets.addOnDismissListener(dialog) {
            if (currentDialog === dialog) currentDialog = null
        }

        val handle = android.view.View(context).apply {
            setBackgroundResource(R.drawable.bg_drag_handle)
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (4 * d).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (14 * d).toInt()
            }
        }
        root.addView(handle)

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = androidx.core.widget.NestedScrollView(context).apply {
            overScrollMode = android.view.View.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            addView(body)
        }
        root.addView(scroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ))

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(context).apply {
                    setText(R.string.nt_share_title)
                    textSize = 18f
                    setTextColor(context.getColor(R.color.text_primary))
                })
                addView(TextView(context).apply {
                    setText(R.string.nt_share_subtitle)
                    textSize = 12f
                    setTextColor(context.getColor(R.color.text_secondary))
                })
            })
            addView(TextView(context).apply {
                setText(R.string.nt_share_paste_btn)
                textSize = 12f
                setTextColor(context.getColor(R.color.text_primary))
                setBackgroundResource(R.drawable.bg_pill_outline)
                foreground = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.fg_ripple_pill)
                minHeight = (48 * d).toInt()
                gravity = Gravity.CENTER
                setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
                Tactile.press(this)
                setOnClickListener {
                    dialog.dismiss()
                    Sheets.showTextInput(
                        context,
                        context.getString(R.string.nt_share_scan_label),
                        "NT3:... or nothing://setup?c=...",
                        "",
                        maxLength = 4200
                    ) { pasted ->
                        SetupBackupManager.showSetupPreviewDialog(context, pasted, onApplied)
                    }
                }
            })
        }
        body.addView(header)

        val previewFrame = android.widget.FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (300 * d).toInt()
            ).apply {
                topMargin = (14 * d).toInt()
                bottomMargin = (16 * d).toInt()
            }
        }
        val spinner = android.widget.ProgressBar(context).apply {
            isIndeterminate = true
            layoutParams = android.widget.FrameLayout.LayoutParams(
                (32 * d).toInt(),
                (32 * d).toInt(),
                Gravity.CENTER
            )
        }
        val preview = ImageView(context).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = context.getString(R.string.nt_share_title)
            layoutParams = android.widget.FrameLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        }
        previewFrame.addView(preview)
        previewFrame.addView(spinner)
        body.addView(previewFrame)

        val actions = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        fun pill(labelRes: Int, primary: Boolean, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                setText(labelRes)
                textSize = 13f
                gravity = Gravity.CENTER
                minHeight = (44 * d).toInt()
                setBackgroundResource(if (primary) R.drawable.bg_pill_white else R.drawable.bg_pill_outline)
                foreground = androidx.core.content.ContextCompat.getDrawable(context, R.drawable.fg_ripple_pill)
                setTextColor(context.getColor(if (primary) R.color.pill_active_text else R.color.text_primary))
                val pv = (11 * d).toInt()
                setPadding((8 * d).toInt(), pv, (8 * d).toInt(), pv)
                Tactile.press(this, tickOnUp = false)
                setOnClickListener {
                    Tactile.confirm(it)
                    onClick()
                }
            }
        }

        val hostRef = java.lang.ref.WeakReference(context)
        val dialogRef = java.lang.ref.WeakReference(dialog)
        fun isHostAlive(): Boolean {
            val host = hostRef.get() ?: return false
            return host !is android.app.Activity || (!host.isFinishing && !host.isDestroyed)
        }

        val btnShare = pill(R.string.nt_share_send_poster, true) {
            val bmp = renderedPoster ?: return@pill
            com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                val uri = SetupPosterRenderer.exportToShareCacheUri(appCtx, bmp)
                com.android.launcher3.util.Executors.MAIN_EXECUTOR.execute {
                    val host = hostRef.get() ?: return@execute
                    if (!isHostAlive()) return@execute
                    if (uri != null) {
                        dialogRef.get()?.dismiss()
                        SetupPosterRenderer.launchShareIntent(host, uri, code)
                    } else {
                        Toast.makeText(host, R.string.nt_backup_failed, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        }.apply {
            isEnabled = false
            alpha = 0.55f
        }
        val btnSave = pill(R.string.nt_share_save_poster, false) {
            val bmp = renderedPoster ?: return@pill
            com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                val saved = SetupPosterRenderer.savePosterToPictures(appCtx, bmp)
                com.android.launcher3.util.Executors.MAIN_EXECUTOR.execute {
                    val host = hostRef.get() ?: return@execute
                    if (!isHostAlive()) return@execute
                    Toast.makeText(
                        host,
                        if (saved != null) R.string.nt_share_saved else R.string.nt_backup_failed,
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }.apply {
            isEnabled = false
            alpha = 0.55f
        }
        val btnCopy = pill(R.string.nt_share_copy_link, false) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Not a Thing setup", uriString))
            Toast.makeText(context, R.string.nt_share_copied, Toast.LENGTH_SHORT).show()
        }

        com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
            val poster = SetupPosterRenderer.renderPoster(appCtx, code)
            com.android.launcher3.util.Executors.MAIN_EXECUTOR.execute {
                val dlg = dialogRef.get()
                if (!isHostAlive() || dlg == null || !dlg.isShowing) {
                    return@execute
                }
                renderedPoster = poster
                spinner.visibility = android.view.View.GONE
                preview.setImageBitmap(poster)
                btnShare.isEnabled = true
                btnShare.alpha = 1f
                btnSave.isEnabled = true
                btnSave.alpha = 1f
            }
        }

        actions.addView(btnShare, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f))
        actions.addView(android.widget.Space(context).apply {
            layoutParams = LinearLayout.LayoutParams((8 * d).toInt(), 1)
        })
        actions.addView(btnSave, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        actions.addView(android.widget.Space(context).apply {
            layoutParams = LinearLayout.LayoutParams((8 * d).toInt(), 1)
        })
        actions.addView(btnCopy, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f))
        body.addView(actions)

        Sheets.showSafely(context, dialog)
    }
}
