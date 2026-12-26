package com.nothinglauncher.drawer

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.nothinglauncher.Intents
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.settings.NothingSettingsActivity

/**
 * v28.0 progressive-disclosure overflow sheet launched from the `⋮` icon inside the bottom
 * drawer Search capsule. Houses layout mode switching (`Grid` · `Smart` · `List`), labeled
 * Hidden Vault and Launcher Settings links, and a quiet app count footer.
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
        onOpenSettings: () -> Unit = {
            Intents.start(context, Intent(context, NothingSettingsActivity::class.java))
        }
    ): Dialog {
        dismissActive()
        val root = LayoutInflater.from(context).inflate(R.layout.sheet_drawer_menu, null)
        bind(root, visibleAppCount, onModeSelected, onOpenVault, onOpenSettings)
        val dialog = Sheets.create(context, root)
        currentDialog = dialog
        dialog.setOnDismissListener {
            if (currentDialog === dialog) currentDialog = null
        }
        root.findViewById<View>(R.id.menuHiddenVault).setOnClickListener {
            Tactile.tick(it)
            dialog.dismiss()
            onOpenVault()
        }
        root.findViewById<View>(R.id.menuLauncherSettings).setOnClickListener {
            Tactile.tick(it)
            dialog.dismiss()
            onOpenSettings()
        }
        Sheets.showSafely(context, dialog)
        return dialog
    }

    internal fun bind(
        root: View,
        visibleAppCount: Int,
        onModeSelected: (NothingPrefs.DrawerLayoutMode) -> Unit = {},
        onOpenVault: () -> Unit = {},
        onOpenSettings: () -> Unit = {}
    ) {
        val ctx = root.context
        val prefs = NothingPrefs.get(ctx)
        val activeColor = ContextCompat.getColor(ctx, R.color.segmented_active_text)
        val inactiveColor = ContextCompat.getColor(ctx, R.color.text_secondary)

        fun updateTabs(active: NothingPrefs.DrawerLayoutMode) {
            fun style(id: Int, selected: Boolean) {
                val tv = root.findViewById<TextView>(id)
                tv.isSelected = selected
                if (selected) {
                    tv.setBackgroundResource(R.drawable.bg_segmented_thumb)
                    tv.setTextColor(activeColor)
                } else {
                    tv.background = null
                    tv.setTextColor(inactiveColor)
                }
            }
            style(R.id.menuModeGrid, active == NothingPrefs.DrawerLayoutMode.GRID)
            style(R.id.menuModeSmart, active == NothingPrefs.DrawerLayoutMode.CATEGORIES)
            style(R.id.menuModeList, active == NothingPrefs.DrawerLayoutMode.LIST)
        }

        fun pick(mode: NothingPrefs.DrawerLayoutMode, anchor: View) {
            if (prefs.drawerLayoutMode != mode) {
                Tactile.tick(anchor)
                prefs.drawerLayoutMode = mode
                updateTabs(mode)
                onModeSelected(mode)
            }
        }

        updateTabs(prefs.drawerLayoutMode)
        root.findViewById<View>(R.id.menuModeGrid).setOnClickListener {
            pick(NothingPrefs.DrawerLayoutMode.GRID, it)
        }
        root.findViewById<View>(R.id.menuModeSmart).setOnClickListener {
            pick(NothingPrefs.DrawerLayoutMode.CATEGORIES, it)
        }
        root.findViewById<View>(R.id.menuModeList).setOnClickListener {
            pick(NothingPrefs.DrawerLayoutMode.LIST, it)
        }
        root.findViewById<View>(R.id.menuHiddenVault).setOnClickListener { onOpenVault() }
        root.findViewById<View>(R.id.menuLauncherSettings).setOnClickListener { onOpenSettings() }

        root.findViewById<TextView>(R.id.menuAppCount).text = if (visibleAppCount == 1) {
            ctx.getString(R.string.nt_drawer_app_count_one)
        } else {
            ctx.getString(R.string.nt_drawer_app_count_fmt, visibleAppCount.coerceAtLeast(0))
        }
    }
}
