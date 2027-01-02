package com.nothinglauncher.drawer

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import com.nothinglauncher.Intents
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.SegmentedCapsuleView
import com.nothinglauncher.settings.NothingSettingsActivity

/**
 * Progressive-disclosure overflow sheet launched from the `⋮` icon inside the bottom
 * drawer Search capsule. Uses the shared v1.5 `SegmentedCapsuleView` (`Grid` · `Smart` · `List`),
 * non-clobbering dismiss hooks, and unified `Tactile` feedback.
 */
object DrawerMenuSheet {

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
        visibleAppCount: Int,
        onModeSelected: (NothingPrefs.DrawerLayoutMode) -> Unit,
        onOpenVault: () -> Unit,
        onOpenFolders: () -> Unit = {},
        onOpenSettings: () -> Unit = {
            Intents.start(context, Intent(context, NothingSettingsActivity::class.java))
        }
    ): Dialog {
        dismissActive()
        val root = LayoutInflater.from(context).inflate(R.layout.sheet_drawer_menu, null)
        val dialog = Sheets.create(context, root)
        currentDialog = dialog
        Sheets.addOnDismissListener(dialog) {
            if (currentDialog === dialog) currentDialog = null
        }
        bind(
            root = root,
            visibleAppCount = visibleAppCount,
            onModeSelected = onModeSelected,
            onOpenVault = {
                dialog.dismiss()
                onOpenVault()
            },
            onOpenFolders = {
                dialog.dismiss()
                onOpenFolders()
            },
            onOpenSettings = {
                dialog.dismiss()
                onOpenSettings()
            }
        )
        Sheets.showSafely(context, dialog)
        return dialog
    }

    internal fun bind(
        root: View,
        visibleAppCount: Int,
        onModeSelected: (NothingPrefs.DrawerLayoutMode) -> Unit = {},
        onOpenVault: () -> Unit = {},
        onOpenFolders: () -> Unit = {},
        onOpenSettings: () -> Unit = {}
    ) {
        val ctx = root.context
        val prefs = NothingPrefs.get(ctx)
        val modes = listOf(
            NothingPrefs.DrawerLayoutMode.GRID,
            NothingPrefs.DrawerLayoutMode.CATEGORIES,
            NothingPrefs.DrawerLayoutMode.LIST
        )
        val labels = listOf(
            ctx.getString(R.string.nt_drawer_mode_grid),
            ctx.getString(R.string.nt_drawer_mode_smart),
            ctx.getString(R.string.nt_drawer_mode_list)
        )
        val bar = root.findViewById<View?>(R.id.drawerMenuModeBar)
        val parent = bar?.parent as? ViewGroup
        if (bar != null && parent != null) {
            val idx = parent.indexOfChild(bar)
            val lp = bar.layoutParams
            val capsule = SegmentedCapsuleView.create(
                context = ctx,
                options = labels,
                selected = modes.indexOf(prefs.drawerLayoutMode).coerceAtLeast(0),
                contentDescriptionPrefix = ctx.getString(R.string.nt_drawer_layout_label),
                optionIds = listOf(R.id.menuModeGrid, R.id.menuModeSmart, R.id.menuModeList)
            ) { sel ->
                val mode = modes[sel]
                if (prefs.drawerLayoutMode != mode) {
                    prefs.drawerLayoutMode = mode
                    onModeSelected(mode)
                }
            }.apply {
                id = R.id.drawerMenuModeBar
            }
            parent.removeViewAt(idx)
            parent.addView(capsule, idx, lp)
        }

        val vaultRow = root.findViewById<View>(R.id.menuHiddenVault)
        Tactile.press(vaultRow, 0.98f)
        vaultRow.setOnClickListener {
            Tactile.tick(it)
            onOpenVault()
        }
        val foldersRow = root.findViewById<View?>(R.id.menuDrawerFolders)
        if (foldersRow != null) {
            Tactile.press(foldersRow, 0.98f)
            foldersRow.setOnClickListener {
                Tactile.tick(it)
                onOpenFolders()
            }
        }
        val settingsRow = root.findViewById<View>(R.id.menuLauncherSettings)
        Tactile.press(settingsRow, 0.98f)
        settingsRow.setOnClickListener {
            Tactile.tick(it)
            onOpenSettings()
        }

        root.findViewById<TextView>(R.id.menuAppCount).text = if (visibleAppCount == 1) {
            ctx.getString(R.string.nt_drawer_app_count_one)
        } else {
            ctx.getString(R.string.nt_drawer_app_count_fmt, visibleAppCount.coerceAtLeast(0))
        }
        FontHelper.applyRecursivePreservingWeight(root)
    }
}
