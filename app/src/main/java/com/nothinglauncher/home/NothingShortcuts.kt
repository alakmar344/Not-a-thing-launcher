package com.nothinglauncher.home

import android.content.ComponentName
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.android.launcher3.LauncherSettings
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.popup.SystemShortcut
import com.nothinglauncher.IconFactory
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.icons.IconPackManager
import com.nothinglauncher.icons.NothingIconLogic

/**
 * Custom long-press icon menu actions:
 * - Hide app in the biometric Hidden Vault
 * - Custom-rename any app icon label
 * - Pick a custom minimal symbol or icon-pack glyph per app
 */
object NothingShortcuts {

    val TOGGLE_MINDFUL: SystemShortcut.Factory<NothingLauncher> =
        SystemShortcut.Factory { launcher, itemInfo, originalView ->
            val component = itemInfo.targetComponent ?: return@Factory null
            val pkg = component.packageName
            if (pkg == launcher.packageName || pkg.isBlank()) return@Factory null
            if (itemInfo.itemType != LauncherSettings.Favorites.ITEM_TYPE_APPLICATION) return@Factory null
            val isPaused = pkg in NothingPrefs.get(launcher).mindfulPackages
            ToggleMindfulShortcut(launcher, itemInfo, originalView, pkg, isPaused)
        }

    val HIDE_IN_VAULT: SystemShortcut.Factory<NothingLauncher> =
        SystemShortcut.Factory { launcher, itemInfo, originalView ->
            val component = itemInfo.targetComponent ?: return@Factory null
            val pkg = component.packageName
            if (pkg == launcher.packageName || pkg.isBlank()) return@Factory null
            if (itemInfo.itemType != LauncherSettings.Favorites.ITEM_TYPE_APPLICATION) return@Factory null
            HideInVaultShortcut(launcher, itemInfo, originalView, pkg)
        }

    val RENAME_APP: SystemShortcut.Factory<NothingLauncher> =
        SystemShortcut.Factory { launcher, itemInfo, originalView ->
            val component = itemInfo.targetComponent ?: return@Factory null
            if (itemInfo.itemType != LauncherSettings.Favorites.ITEM_TYPE_APPLICATION) return@Factory null
            RenameAppShortcut(launcher, itemInfo, originalView, component)
        }

    val CHANGE_ICON: SystemShortcut.Factory<NothingLauncher> =
        SystemShortcut.Factory { launcher, itemInfo, originalView ->
            val component = itemInfo.targetComponent ?: return@Factory null
            if (itemInfo.itemType != LauncherSettings.Favorites.ITEM_TYPE_APPLICATION) return@Factory null
            ChangeIconShortcut(launcher, itemInfo, originalView, component)
        }

    val QUICK_DECLUTTER: SystemShortcut.Factory<NothingLauncher> =
        SystemShortcut.Factory { launcher, itemInfo, originalView ->
            val component = itemInfo.targetComponent ?: return@Factory null
            if (component.packageName == launcher.packageName || component.packageName.isBlank()) return@Factory null
            if (itemInfo.itemType != LauncherSettings.Favorites.ITEM_TYPE_APPLICATION) return@Factory null
            QuickDeclutterShortcut(launcher, itemInfo, originalView)
        }

    val BATCH_SELECT: SystemShortcut.Factory<NothingLauncher> =
        SystemShortcut.Factory { launcher, itemInfo, originalView ->
            if (itemInfo.container != LauncherSettings.Favorites.CONTAINER_DESKTOP) return@Factory null
            if (itemInfo.id == ItemInfo.NO_ID) return@Factory null
            val alreadySelected = launcher.batchEdit.isSelected(itemInfo.id.toLong())
            BatchSelectShortcut(launcher, itemInfo, originalView, alreadySelected)
        }

    private class BatchSelectShortcut(
        launcher: NothingLauncher,
        itemInfo: ItemInfo,
        originalView: View,
        alreadySelected: Boolean,
    ) : SystemShortcut<NothingLauncher>(
        R.drawable.ic_check,
        if (alreadySelected) R.string.nt_shortcut_batch_unselect else R.string.nt_shortcut_batch_select,
        launcher,
        itemInfo,
        originalView
    ) {
        override fun onClick(view: View) {
            dismissTaskMenuView()
            mTarget.toggleBatchSelect(mItemInfo)
        }
    }

    /** v2.0: Toggles Folder Cover Mode (tap opens first app, swipe up opens folder). */
    val FOLDER_COVER: SystemShortcut.Factory<NothingLauncher> =
        SystemShortcut.Factory { launcher, itemInfo, originalView ->
            if (itemInfo.itemType != LauncherSettings.Favorites.ITEM_TYPE_FOLDER) return@Factory null
            if (itemInfo.id == ItemInfo.NO_ID) return@Factory null
            FolderCoverShortcut(launcher, itemInfo, originalView)
        }

    private class FolderCoverShortcut(
        launcher: NothingLauncher,
        itemInfo: ItemInfo,
        originalView: View,
    ) : SystemShortcut<NothingLauncher>(
        R.drawable.ic_tune,
        R.string.nt_folder_cover_toggle,
        launcher,
        itemInfo,
        originalView
    ) {
        override fun onClick(view: View) {
            dismissTaskMenuView()
            val on = FolderCoverStore.toggle(mTarget, mItemInfo.id.toLong())
            android.widget.Toast.makeText(
                mTarget,
                if (on) R.string.nt_folder_cover_on else R.string.nt_folder_cover_off,
                android.widget.Toast.LENGTH_SHORT
            ).show()
            mTarget.invalidateFolderIcons()
        }
    }

    private class QuickDeclutterShortcut(
        launcher: NothingLauncher,
        itemInfo: ItemInfo,
        originalView: View,
    ) : SystemShortcut<NothingLauncher>(
        R.drawable.ic_tune,
        R.string.nt_shortcut_declutter,
        launcher,
        itemInfo,
        originalView
    ) {
        override fun onClick(view: View) {
            dismissTaskMenuView()
            val pkg = mItemInfo.targetComponent?.packageName ?: mItemInfo.targetPackage
            val intent = android.content.Intent(mTarget, com.nothinglauncher.feature.debloat.DeclutterActivity::class.java)
            if (!pkg.isNullOrBlank()) intent.putExtra("target_package", pkg)
            mTarget.startActivity(intent)
        }
    }

    private class ToggleMindfulShortcut(
        launcher: NothingLauncher,
        itemInfo: ItemInfo,
        originalView: View,
        private val pkg: String,
        private val currentlyPaused: Boolean
    ) : SystemShortcut<NothingLauncher>(
        R.drawable.ic_focus,
        if (currentlyPaused) R.string.nt_mindful_shortcut_remove else R.string.nt_mindful_shortcut_add,
        launcher,
        itemInfo,
        originalView
    ) {
        override fun onClick(view: View) {
            dismissTaskMenuView()
            val prefs = NothingPrefs.get(mTarget)
            prefs.mindfulPackages = if (currentlyPaused) {
                prefs.mindfulPackages - pkg
            } else {
                prefs.mindfulPackages + pkg
            }
            Toast.makeText(
                mTarget,
                if (currentlyPaused) R.string.nt_mindful_shortcut_removed else R.string.nt_mindful_shortcut_added,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private class HideInVaultShortcut(
        launcher: NothingLauncher,
        itemInfo: ItemInfo,
        originalView: View,
        private val pkg: String
    ) : SystemShortcut<NothingLauncher>(
        R.drawable.ic_eye_off,
        R.string.nt_shortcut_hide_vault,
        launcher,
        itemInfo,
        originalView
    ) {
        override fun onClick(view: View) {
            dismissTaskMenuView()
            val prefs = NothingPrefs.get(mTarget)
            prefs.hiddenPackages = prefs.hiddenPackages + pkg
            mTarget.refreshHiddenApps()
            Toast.makeText(mTarget, R.string.nt_shortcut_hidden_toast, Toast.LENGTH_SHORT).show()
        }
    }

    private class RenameAppShortcut(
        launcher: NothingLauncher,
        itemInfo: ItemInfo,
        originalView: View,
        private val component: ComponentName
    ) : SystemShortcut<NothingLauncher>(
        R.drawable.ic_note,
        R.string.nt_shortcut_rename,
        launcher,
        itemInfo,
        originalView
    ) {
        override fun onClick(view: View) {
            dismissTaskMenuView()
            val prefs = NothingPrefs.get(mTarget)
            val key = component.flattenToString()
            val current = prefs.customAppLabels[key] ?: mItemInfo.title?.toString().orEmpty()
            val ctx = mTarget
            Sheets.showTextInput(
                context = ctx,
                title = ctx.getString(R.string.nt_shortcut_rename),
                hint = ctx.getString(R.string.nt_rename_app_hint),
                initial = current,
                maxLength = 32,
                resetLabel = ctx.getString(R.string.nt_reset),
                onReset = {
                    val map = prefs.customAppLabels.toMutableMap()
                    map.remove(key)
                    prefs.customAppLabels = map
                    NothingIconLogic.refreshAll(ctx)
                }
            ) { label ->
                val map = prefs.customAppLabels.toMutableMap()
                if (label.isEmpty()) map.remove(key) else map[key] = label
                prefs.customAppLabels = map
                NothingIconLogic.refreshAll(ctx)
            }
        }
    }

    private class ChangeIconShortcut(
        launcher: NothingLauncher,
        itemInfo: ItemInfo,
        originalView: View,
        private val component: ComponentName
    ) : SystemShortcut<NothingLauncher>(
        R.drawable.ic_tune,
        R.string.nt_change_icon,
        launcher,
        itemInfo,
        originalView
    ) {
        override fun onClick(view: View) {
            dismissTaskMenuView()
            showIconPickerSheet(mTarget, component)
        }
    }

    private var activeDialog: android.app.Dialog? = null

    fun dismissActive() {
        try {
            if (activeDialog?.isShowing == true) activeDialog?.dismiss()
        } catch (_: Throwable) {
        }
        activeDialog = null
    }

    fun showIconPickerSheet(launcher: NothingLauncher, component: ComponentName) {
        dismissActive()
        val prefs = NothingPrefs.get(launcher)
        val key = component.flattenToString()
        val d = launcher.resources.displayMetrics.density
        val pad = (20 * d).toInt()

        val root = LinearLayout(launcher).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_sheet)
            setPadding(pad, (10 * d).toInt(), pad, pad)
        }
        root.addView(View(launcher).apply {
            setBackgroundResource(R.drawable.bg_drag_handle)
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (4 * d).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (12 * d).toInt()
            }
        })

        val header = LinearLayout(launcher).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(launcher).apply {
                setText(R.string.nt_icon_picker_title)
                textSize = 17f
                setTextColor(launcher.getColor(R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
        }

        val dialog = Sheets.create(launcher, root)
        activeDialog = dialog
        Sheets.addOnDismissListener(dialog) {
            if (activeDialog === dialog) activeDialog = null
        }

        if (prefs.customAppIcons.containsKey(key)) {
            header.addView(TextView(launcher).apply {
                setText(R.string.nt_icon_picker_reset)
                textSize = 12f
                setTextColor(launcher.getColor(R.color.text_primary))
                setBackgroundResource(R.drawable.bg_pill_outline)
                setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
                minHeight = (36 * d).toInt()
                gravity = Gravity.CENTER
                Tactile.press(this)
                setOnClickListener {
                    Tactile.tick(it)
                    val map = prefs.customAppIcons.toMutableMap()
                    map.remove(key)
                    prefs.customAppIcons = map
                    NothingIconLogic.refreshAll(launcher)
                    dialog.dismiss()
                }
            })
        }
        root.addView(header)

        val scroll = androidx.core.widget.NestedScrollView(launcher).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (300 * d).toInt()
            ).apply { topMargin = (14 * d).toInt() }
        }
        val grid = LinearLayout(launcher).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(grid)
        root.addView(scroll)

        val style = NothingIconLogic.currentStyle(launcher)
        val shape = NothingIconLogic.currentShape(launcher)
        val previewPx = (48 * d).toInt()
        val currentSpec = prefs.customAppIcons[key]
        val cols = 4

        fun bindCandidates(candidates: List<Pair<String, android.graphics.drawable.Drawable>>) {
            grid.removeAllViews()
            var row: LinearLayout? = null
            candidates.forEachIndexed { idx, (spec, rawDrawable) ->
                if (idx % cols == 0) {
                    row = LinearLayout(launcher).apply {
                        orientation = LinearLayout.HORIZONTAL
                        weightSum = cols.toFloat()
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { if (idx > 0) topMargin = (10 * d).toInt() }
                    }
                    grid.addView(row)
                }
                val selected = spec == currentSpec
                val labelName = spec.substringAfter('|').replace('_', ' ')
                val cell = FrameLayout(launcher).apply {
                    layoutParams = LinearLayout.LayoutParams(0, (60 * d).toInt(), 1f).apply {
                        if (idx % cols != 0) marginStart = (8 * d).toInt()
                    }
                    setBackgroundResource(if (selected) R.drawable.bg_tile_active else R.drawable.bg_tile_dark)
                    contentDescription = labelName
                    isFocusable = true
                    Tactile.press(this, 0.94f)
                    setOnClickListener {
                        Tactile.confirm(it)
                        val map = prefs.customAppIcons.toMutableMap()
                        map[key] = spec
                        prefs.customAppIcons = map
                        NothingIconLogic.refreshAll(launcher)
                        dialog.dismiss()
                    }
                }
                val iv = ImageView(launcher).apply {
                    layoutParams = FrameLayout.LayoutParams(previewPx, previewPx, Gravity.CENTER)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    val rendered = IconFactory.render(launcher.resources, rawDrawable, style, previewPx, shape = shape)
                    setImageDrawable(rendered)
                }
                cell.addView(iv)
                row?.addView(cell)
            }
            val rem = candidates.size % cols
            if (rem != 0 && row != null) {
                for (i in rem until cols) {
                    row?.addView(View(launcher).apply {
                        layoutParams = LinearLayout.LayoutParams(0, (60 * d).toInt(), 1f).apply {
                            marginStart = (8 * d).toInt()
                        }
                    })
                }
            }
        }

        val builtins = ArrayList<Pair<String, android.graphics.drawable.Drawable>>()
        IconPackManager.BUILTIN_SYMBOLS.forEach { (name, _) ->
            IconPackManager.loadOverrideDrawable(launcher, "nt|$name")?.let {
                builtins += ("nt|$name" to it)
            }
        }
        bindCandidates(builtins)

        val activePack = prefs.iconPackPackage
        if (activePack.isNotBlank()) {
            val launcherRef = java.lang.ref.WeakReference(launcher)
            val dialogRef = java.lang.ref.WeakReference(dialog)
            val appCtx = launcher.applicationContext ?: launcher
            com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                val packItems = ArrayList<Pair<String, android.graphics.drawable.Drawable>>()
                IconPackManager.listPackDrawables(appCtx, activePack, limit = 64).forEach { name ->
                    IconPackManager.loadPackDrawable(appCtx, activePack, name)?.let {
                        packItems += ("$activePack|$name" to it)
                    }
                }
                if (packItems.isEmpty()) return@execute
                com.android.launcher3.util.Executors.MAIN_EXECUTOR.execute {
                    val host = launcherRef.get() ?: return@execute
                    val dlg = dialogRef.get() ?: return@execute
                    if (!host.isFinishing && !host.isDestroyed && dlg.isShowing) {
                        bindCandidates(builtins + packItems)
                    }
                }
            }
        }

        Sheets.showSafely(launcher, dialog)
    }
}
