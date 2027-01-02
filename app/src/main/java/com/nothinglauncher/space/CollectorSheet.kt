package com.nothinglauncher.space

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.widget.NestedScrollView
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.data.CollectorItemEntity
import com.nothinglauncher.feature.space.CollectorStore
import com.nothinglauncher.widgets.CollectorWidget
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/**
 * Inline Lucent Collector sheet opened directly from `-1 Space` (or legacy Collector widget).
 * Zero Pixel Lab redirect, zero storage permission — uses Android's Photo Picker (`ACTION_PICK_IMAGES`)
 * on API 33+ with `ACTION_OPEN_DOCUMENT` fallback on API 31–32.
 */
object CollectorSheet {

    const val REQ_PICK_IMAGE = 4091

    private var activeDialog: Dialog? = null
    private var activeRefresh: (() -> Unit)? = null
    private var activeOnChanged: (() -> Unit)? = null
    private var activeHostRef: WeakReference<Context>? = null

    fun dismissActive() {
        runCatching { if (activeDialog?.isShowing == true) activeDialog?.dismiss() }
        activeDialog = null
        activeRefresh = null
        activeOnChanged = null
        activeHostRef = null
    }

    fun show(context: Context, onChanged: (() -> Unit)? = null) {
        dismissActive()
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val snap = LucentSurfaces.snapshot(context)
        val isNight = snap.isDark
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(18))
            background = LucentSurfaces.forSheet(context, darkMode = isNight, radiusPx = snap.sheetRadiusPx)
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val titleTv = TextView(context).apply {
            setText(R.string.nt_element_collector)
            textSize = 18f
            setTextColor(snap.ink)
            FontHelper.applySelected(this, FontHelper.Weight.SEMIBOLD)
        }
        val subTv = TextView(context).apply {
            setText(R.string.nt_collector_empty_space)
            textSize = 12f
            setTextColor(snap.inkSecondary)
            FontHelper.applySelected(this)
        }
        titleCol.addView(titleTv)
        titleCol.addView(subTv)
        header.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val addBtn = TextView(context).apply {
            setText(R.string.nt_collector_add)
            textSize = 12.5f
            minHeight = dp(44)
            gravity = Gravity.CENTER
            setTextColor(snap.activePillText)
            setBackgroundResource(R.drawable.bg_pill_white)
            setPadding(dp(14), dp(8), dp(14), dp(8))
            isClickable = true
            isFocusable = true
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            Tactile.press(this, 0.94f)
            setOnClickListener { v ->
                Tactile.tick(v)
                launchPhotoPicker(context)
            }
        }
        header.addView(addBtn)
        root.addView(header)

        val scroll = NestedScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(14) }
        }
        val list = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll)

        val dialog = Sheets.create(context, root)
        activeDialog = dialog
        activeOnChanged = onChanged
        activeHostRef = WeakReference(context)

        fun buildActionChip(labelRes: Int, destructive: Boolean = false, onClick: (View) -> Unit): TextView =
            TextView(context).apply {
                setText(labelRes)
                textSize = 11.5f
                minHeight = dp(38)
                gravity = Gravity.CENTER
                setTextColor(if (destructive) snap.destructive else snap.inkSecondary)
                setBackgroundResource(R.drawable.bg_pill_outline)
                setPadding(dp(11), dp(6), dp(11), dp(6))
                isClickable = true
                isFocusable = true
                FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
                Tactile.press(this, 0.94f)
                setOnClickListener(onClick)
            }

        fun refreshList() {
            scope.launch {
                val items = CollectorStore.listItems(context)
                val bitmaps = withContext(Dispatchers.IO) {
                    items.associate { it.id to CollectorStore.loadBitmap(context, it) }
                }
                if (!dialog.isShowing) return@launch
                list.removeAllViews()
                if (items.isEmpty()) {
                    subTv.setText(R.string.nt_collector_empty_space)
                    val emptyTv = TextView(context).apply {
                        setText(R.string.nt_widget_collector_empty)
                        textSize = 13f
                        gravity = Gravity.CENTER
                        setTextColor(ContextCompat.getColor(context, R.color.text_tertiary))
                        setPadding(0, dp(24), 0, dp(16))
                        FontHelper.applySelected(this)
                    }
                    list.addView(emptyTv)
                    return@launch
                }
                subTv.text = context.getString(R.string.nt_widget_collector_count_fmt, items.size)
                items.forEachIndexed { idx, item ->
                    val card = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                        background = LucentSurfaces.forCard(context, darkMode = isNight, radiusPx = 18f * d)
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = dp(8) }
                    }
                    val thumb = ImageView(context).apply {
                        setImageBitmap(bitmaps[item.id])
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        contentDescription = item.label
                    }
                    card.addView(thumb, LinearLayout.LayoutParams(dp(52), dp(52)))

                    val meta = LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(12), 0, dp(8), 0)
                    }
                    val labelTv = TextView(context).apply {
                        text = item.label
                        textSize = 14f
                        maxLines = 1
                        setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                        FontHelper.applySelected(this)
                    }
                    val actions = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        layoutParams = LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = dp(6) }
                    }
                    actions.addView(
                        buildActionChip(R.string.nt_collector_rename) { v ->
                            Tactile.tick(v)
                            Sheets.showTextInput(
                                context,
                                context.getString(R.string.nt_collector_rename),
                                item.label,
                                item.label,
                                maxLength = 40
                            ) { updated ->
                                scope.launch {
                                    CollectorStore.renameItem(context, item.id, updated)
                                    CollectorWidget.invalidateCache()
                                    onChanged?.invoke()
                                    refreshList()
                                }
                            }
                        }
                    )
                    if (idx > 0) {
                        actions.addView(
                            buildActionChip(R.string.nt_collector_move_up) { v ->
                                Tactile.tick(v)
                                val reordered = items.map { it.id }.toMutableList().apply {
                                    val moved = removeAt(idx)
                                    add(idx - 1, moved)
                                }
                                scope.launch {
                                    CollectorStore.reorderItems(context, reordered)
                                    CollectorWidget.invalidateCache()
                                    onChanged?.invoke()
                                    refreshList()
                                }
                            },
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { marginStart = dp(6) }
                        )
                    }
                    if (idx < items.lastIndex) {
                        actions.addView(
                            buildActionChip(R.string.nt_collector_move_down) { v ->
                                Tactile.tick(v)
                                val reordered = items.map { it.id }.toMutableList().apply {
                                    val moved = removeAt(idx)
                                    add(idx + 1, moved)
                                }
                                scope.launch {
                                    CollectorStore.reorderItems(context, reordered)
                                    CollectorWidget.invalidateCache()
                                    onChanged?.invoke()
                                    refreshList()
                                }
                            },
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply { marginStart = dp(6) }
                        )
                    }
                    actions.addView(
                        buildActionChip(R.string.nt_collector_delete, destructive = true) { v ->
                            Tactile.softReject(v)
                            scope.launch {
                                CollectorStore.removeItem(context, item)
                                CollectorWidget.invalidateCache()
                                onChanged?.invoke()
                                refreshList()
                            }
                        },
                        LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        ).apply { marginStart = dp(6) }
                    )
                    meta.addView(labelTv)
                    meta.addView(actions)
                    card.addView(meta, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    list.addView(card)
                }
            }
        }

        activeRefresh = ::refreshList
        Sheets.addOnDismissListener(dialog) {
            scope.cancel()
            if (activeDialog === dialog) {
                activeDialog = null
                activeRefresh = null
                activeOnChanged = null
                activeHostRef = null
            }
        }
        Sheets.showSafely(context, dialog)
        refreshList()
    }

    private fun launchPhotoPicker(context: Context) {
        val act = context as? Activity
        if (act == null) {
            Toast.makeText(context, R.string.nt_pixel_lab_sticker_failed, Toast.LENGTH_SHORT).show()
            return
        }
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Intent(MediaStore.ACTION_PICK_IMAGES).apply { type = "image/*" }
        } else {
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
        }
        try {
            @Suppress("DEPRECATION")
            act.startActivityForResult(intent, REQ_PICK_IMAGE)
        } catch (_: Throwable) {
            runCatching {
                val fallback = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "image/*"
                }
                @Suppress("DEPRECATION")
                act.startActivityForResult(fallback, REQ_PICK_IMAGE)
            }.onFailure {
                Toast.makeText(context, R.string.nt_pixel_lab_sticker_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    /** Handles the image result returned from `NothingLauncher.onActivityResult`. */
    fun handleActivityResult(activity: Activity, requestCode: Int, resultCode: Int, data: Intent?): Boolean {
        if (requestCode != REQ_PICK_IMAGE) return false
        val uri: Uri? = if (resultCode == Activity.RESULT_OK) data?.data else null
        if (uri == null) return true
        val appCtx = activity.applicationContext ?: activity
        val host = activeHostRef?.get() ?: activity
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope.launch {
            try {
                val saved = CollectorStore.importFromUri(appCtx, uri, label = "Sticker")
                if (saved != null) {
                    CollectorWidget.invalidateCache()
                    Toast.makeText(appCtx, R.string.nt_pixel_lab_sticker_added, Toast.LENGTH_SHORT).show()
                    activeOnChanged?.invoke()
                    activeRefresh?.invoke()
                    // Offer an immediate optional rename right after import if sheet stays open and host is alive.
                    val hostAlive = (host as? Activity)?.let { !it.isFinishing && !it.isDestroyed }
                        ?: (!activity.isFinishing && !activity.isDestroyed)
                    if (activeDialog?.isShowing == true && hostAlive) {
                        Sheets.showTextInput(
                            host,
                            host.getString(R.string.nt_collector_rename),
                            saved.label,
                            saved.label,
                            maxLength = 40
                        ) { updated ->
                            if (updated.isNotBlank()) {
                                val renameScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
                                renameScope.launch {
                                    try {
                                        CollectorStore.renameItem(appCtx, saved.id, updated)
                                        CollectorWidget.invalidateCache()
                                        activeOnChanged?.invoke()
                                        activeRefresh?.invoke()
                                    } finally {
                                        renameScope.cancel()
                                    }
                                }
                            }
                        }
                    }
                } else {
                    Toast.makeText(appCtx, R.string.nt_pixel_lab_sticker_failed, Toast.LENGTH_SHORT).show()
                }
            } finally {
                scope.cancel()
            }
        }
        return true
    }
}
