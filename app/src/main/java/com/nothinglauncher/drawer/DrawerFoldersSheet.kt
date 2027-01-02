package com.nothinglauncher.drawer

import android.app.Dialog
import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.android.launcher3.model.data.AppInfo
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.design.DesignTokens
import java.util.Locale

/**
 * **Manual In-Drawer Folders Manager** (v2.1): lets users create, rename, edit, open, and delete
 * custom folders stored in [DrawerFolderStore] and pinned ahead of automatic Smart Clusters inside
 * the App Drawer's Smart view.
 */
object DrawerFoldersSheet {

    private var currentDialog: Dialog? = null

    fun dismissActive() {
        try {
            if (currentDialog?.isShowing == true) currentDialog?.dismiss()
        } catch (_: Throwable) {
        }
        currentDialog = null
    }

    fun show(
        context: Context,
        installedApps: List<AppInfo>,
        onChanged: () -> Unit = {},
    ): Dialog {
        dismissActive()
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val snap = LucentSurfaces.snapshot(context)
        val prefs = NothingPrefs.get(context)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(20))
        }
        val handle = View(context).apply {
            setBackgroundResource(R.drawable.bg_drag_handle)
        }
        root.addView(
            handle,
            LinearLayout.LayoutParams(dp(36), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(16)
            }
        )

        val titleRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val titleTv = TextView(context).apply {
            text = context.getString(R.string.nt_drawer_folders)
            textSize = 18f
            setTextColor(snap.ink)
            FontHelper.applySelected(this, FontHelper.Weight.SEMIBOLD)
        }
        val newBtn = TextView(context).apply {
            text = "+ ${context.getString(R.string.nt_drawer_folders_new)}"
            textSize = 13f
            setTextColor(snap.accent)
            gravity = Gravity.CENTER
            minHeight = dp(48)
            setPadding(dp(12), dp(6), dp(12), dp(6))
            setBackgroundResource(R.drawable.fg_ripple_pill)
            isClickable = true
            isFocusable = true
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
        }
        titleRow.addView(titleTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        titleRow.addView(newBtn)
        root.addView(titleRow)

        val hintTv = TextView(context).apply {
            text = context.getString(R.string.nt_drawer_folders_hint)
            textSize = 12f
            setTextColor(snap.inkSecondary)
            FontHelper.applySelected(this, FontHelper.Weight.REGULAR)
            setPadding(0, dp(2), 0, dp(12))
        }
        root.addView(hintTv)

        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        val scroll = ScrollView(context).apply {
            addView(listContainer)
        }
        root.addView(
            scroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val dialog = Sheets.create(context, root, handle)
        currentDialog = dialog
        Sheets.addOnDismissListener(dialog) {
            if (currentDialog === dialog) currentDialog = null
        }

        val uniqueApps = uniqueSortedApps(installedApps, prefs)

        fun renderList() {
            listContainer.removeAllViews()
            val folders = DrawerFolderStore.list(context)
            if (folders.isEmpty()) {
                listContainer.addView(
                    TextView(context).apply {
                        text = context.getString(R.string.nt_drawer_folders_empty)
                        textSize = 13.5f
                        setTextColor(snap.inkSecondary)
                        FontHelper.applySelected(this, FontHelper.Weight.REGULAR)
                        setPadding(0, dp(12), 0, dp(16))
                    }
                )
                return
            }
            for (folder in folders) {
                val pkgSet = folder.packages.toSet()
                val matched = uniqueApps.filter { appPkg(it) in pkgSet }
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(52)
                    setPadding(dp(8), dp(6), dp(4), dp(6))
                    setBackgroundResource(R.drawable.fg_ripple_tile)
                    isClickable = true
                    isFocusable = true
                }
                val textCol = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                }
                textCol.addView(
                    TextView(context).apply {
                        text = folder.name
                        textSize = 15f
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setTextColor(snap.ink)
                        FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
                    }
                )
                val countLabel = if (matched.size == 1) {
                    context.getString(R.string.nt_drawer_app_count_one)
                } else {
                    context.getString(R.string.nt_drawer_app_count_fmt, matched.size)
                }
                textCol.addView(
                    TextView(context).apply {
                        text = countLabel
                        textSize = 12f
                        setTextColor(snap.inkSecondary)
                        FontHelper.applySelected(this, FontHelper.Weight.REGULAR)
                    }
                )
                row.addView(textCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                val editBtn = actionChip(context, context.getString(R.string.nt_drawer_folders_edit), snap.ink) {
                    showEditor(context, uniqueApps, prefs, folder) {
                        onChanged()
                        renderList()
                    }
                }
                val delBtn = actionChip(context, context.getString(R.string.nt_drawer_folders_delete), snap.destructive) {
                    if (DrawerFolderStore.deleteFolder(context, folder.id)) {
                        onChanged()
                        renderList()
                    }
                }
                row.addView(editBtn)
                row.addView(delBtn)
                Tactile.press(row, 0.98f)
                row.setOnClickListener {
                    Tactile.tick(it)
                    if (matched.isNotEmpty()) {
                        dialog.dismiss()
                        SmartClusterSheet.show(context, folder.name, matched)
                    } else {
                        showEditor(context, uniqueApps, prefs, folder) {
                            onChanged()
                            renderList()
                        }
                    }
                }
                listContainer.addView(row)
                listContainer.addView(
                    View(context).apply {
                        setBackgroundColor(snap.hairline)
                    },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1.coerceAtLeast((0.5f * d).toInt()))
                )
            }
        }

        Tactile.press(newBtn, 0.95f)
        newBtn.setOnClickListener {
            Tactile.tick(it)
            showEditor(context, uniqueApps, prefs, existing = null) {
                onChanged()
                renderList()
            }
        }

        renderList()
        Sheets.showSafely(context, dialog)
        return dialog
    }

    private fun actionChip(context: Context, label: String, color: Int, onClick: () -> Unit): TextView {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        return TextView(context).apply {
            text = label
            textSize = 12.5f
            setTextColor(color)
            gravity = Gravity.CENTER
            minHeight = dp(48)
            minWidth = dp(48)
            setPadding(dp(10), 0, dp(10), 0)
            setBackgroundResource(R.drawable.fg_ripple_pill)
            isClickable = true
            isFocusable = true
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            Tactile.press(this, 0.95f)
            setOnClickListener {
                Tactile.tick(it)
                onClick()
            }
        }
    }

    private fun showEditor(
        context: Context,
        installedApps: List<AppInfo>,
        prefs: NothingPrefs,
        existing: DrawerFolderStore.DrawerFolder?,
        onSaved: () -> Unit,
    ) {
        val d = context.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val snap = LucentSurfaces.snapshot(context)
        val selected = existing?.packages?.toMutableSet() ?: mutableSetOf()

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(20))
        }
        val handle = View(context).apply { setBackgroundResource(R.drawable.bg_drag_handle) }
        root.addView(
            handle,
            LinearLayout.LayoutParams(dp(36), dp(4)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(14)
            }
        )
        root.addView(
            TextView(context).apply {
                text = if (existing == null) context.getString(R.string.nt_drawer_folders_new) else existing.name
                textSize = 17f
                setTextColor(snap.ink)
                FontHelper.applySelected(this, FontHelper.Weight.SEMIBOLD)
                setPadding(0, 0, 0, dp(10))
            }
        )
        val nameInput = EditText(context).apply {
            hint = context.getString(R.string.nt_drawer_folders_name_hint)
            setText(existing?.name.orEmpty())
            setSelection(text.length)
            setSingleLine(true)
            textSize = 15f
            setTextColor(snap.ink)
            setHintTextColor(snap.inkTertiary)
            filters = arrayOf(android.text.InputFilter.LengthFilter(24))
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            background = LucentSurfaces.forCard(
                context,
                darkMode = snap.isDark,
                radiusPx = LucentSurfaces.scaledCornerPx(context, DesignTokens.CORNER_CONTROL_DP),
            )
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        root.addView(nameInput, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val listCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val maxListH = (context.resources.displayMetrics.heightPixels * 0.42f).toInt().coerceAtLeast(dp(180))
        val scroll = ScrollView(context).apply { addView(listCol) }
        root.addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, maxListH).apply {
                topMargin = dp(12)
                bottomMargin = dp(12)
            }
        )

        for (app in installedApps) {
            val pkg = appPkg(app) ?: continue
            val compFlat = app.componentName?.flattenToString().orEmpty()
            val label = prefs.customAppLabels[compFlat]?.takeIf { it.isNotBlank() }
                ?: app.title?.toString()?.takeIf { it.isNotBlank() }
                ?: pkg
            val cb = CheckBox(context).apply {
                text = label
                textSize = 14f
                setTextColor(snap.ink)
                isChecked = pkg in selected
                minimumHeight = dp(48)
                FontHelper.applySelected(this, FontHelper.Weight.REGULAR)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selected.add(pkg) else selected.remove(pkg)
                }
            }
            listCol.addView(cb)
        }

        val btnRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }
        val cancelBtn = actionChip(context, context.getString(android.R.string.cancel), snap.inkSecondary) {}
        val saveBtn = actionChip(context, context.getString(R.string.nt_drawer_folders_save), snap.accent) {}
        btnRow.addView(cancelBtn)
        btnRow.addView(saveBtn)
        root.addView(btnRow)

        val editor = Sheets.create(context, root, handle)
        cancelBtn.setOnClickListener {
            Tactile.tick(it)
            editor.dismiss()
        }
        saveBtn.setOnClickListener {
            val folderName = nameInput.text?.toString()?.trim().orEmpty()
            if (folderName.isEmpty()) {
                Tactile.softReject(nameInput)
                return@setOnClickListener
            }
            Tactile.confirm(it)
            DrawerFolderStore.saveFolder(context, folderName, selected, existing?.id)
            editor.dismiss()
            onSaved()
        }
        Sheets.showSafely(context, editor)
    }

    internal fun appPkg(info: AppInfo): String? =
        info.componentName?.packageName ?: info.targetPackage

    internal fun uniqueSortedApps(installedApps: List<AppInfo>, prefs: NothingPrefs): List<AppInfo> {
        val locale = Locale.getDefault()
        val seen = HashSet<String>(installedApps.size)
        val out = ArrayList<AppInfo>(installedApps.size)
        for (info in installedApps) {
            val pkg = appPkg(info) ?: continue
            if (seen.add(pkg)) out += info
        }
        out.sortWith { a, b ->
            val la = (a.componentName?.flattenToString()?.let { prefs.customAppLabels[it] } ?: a.title?.toString().orEmpty()).lowercase(locale)
            val lb = (b.componentName?.flattenToString()?.let { prefs.customAppLabels[it] } ?: b.title?.toString().orEmpty()).lowercase(locale)
            la.compareTo(lb)
        }
        return out
    }
}
