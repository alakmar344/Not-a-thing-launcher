package com.nothinglauncher.home

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import com.android.launcher3.Launcher
import com.android.launcher3.widget.picker.WidgetsFullSheet
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DeskHudActivity
import com.nothinglauncher.DotMatrixView
import com.nothinglauncher.Intents
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.SettingsUi
import com.nothinglauncher.SetupBackupManager
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.databinding.ItemSheetTileBinding
import com.nothinglauncher.databinding.SheetCustomizeBinding
import com.nothinglauncher.drawer.HiddenVaultSheet
import com.nothinglauncher.settings.NothingSettingsActivity

/** The Customize sheet: Wallpaper & style, Widgets, Settings, plus quick studio chips. */
object CustomizeSheet {

    private var currentDialog: Dialog? = null

    fun isShowing(): Boolean = currentDialog?.isShowing == true

    fun dismissActive() {
        currentDialog?.dismiss()
        currentDialog = null
    }

    private fun track(dialog: Dialog) {
        currentDialog = dialog
        dialog.setOnDismissListener { if (currentDialog === dialog) currentDialog = null }
    }

    fun show(launcher: Launcher) {
        val b = SheetCustomizeBinding.inflate(LayoutInflater.from(launcher))
        val dialog = Sheets.create(launcher, b.root)
        track(dialog)
        fun tile(t: ItemSheetTileBinding, icon: Int, label: Int, action: () -> Unit) {
            t.tileIcon.setImageResource(icon)
            t.tileLabel.setText(label)
            t.root.contentDescription = launcher.getString(label)
            Tactile.press(t.root)
            t.root.setOnClickListener {
                dialog.dismiss()
                action()
            }
        }
        tile(b.tileWallpaper, R.drawable.ic_wallpaper, R.string.nt_tile_wallpaper) { showStyle(launcher) }
        tile(b.tileWidgets, R.drawable.nt_ic_apps, R.string.nt_tile_widgets) {
            WidgetsFullSheet.show(launcher, true)
        }
        tile(b.tileSettings, R.drawable.ic_tune, R.string.nt_tile_settings) {
            Intents.start(launcher, Intent(launcher, NothingSettingsActivity::class.java))
        }

        val prefs = NothingPrefs.get(launcher)

        fun styleChip(view: TextView, active: Boolean) {
            view.setBackgroundResource(if (active) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
            view.setTextColor(launcher.getColor(if (active) R.color.pill_active_text else R.color.text_secondary))
        }

        fun styleToggleChip(view: TextView, active: Boolean) {
            view.setBackgroundResource(if (active) R.drawable.bg_tile_active else R.drawable.bg_tile_dark)
            view.setTextColor(launcher.getColor(if (active) R.color.pill_active_text else R.color.text_secondary))
        }

        fun syncStudioChips() {
            val iconStyle = com.nothinglauncher.icons.NothingIconLogic.currentStyle(launcher)
            styleChip(b.chipIconMono, iconStyle == NothingPrefs.IconStyle.MONO)
            styleChip(b.chipIconDots, iconStyle == NothingPrefs.IconStyle.DOTS)
            styleChip(b.chipIconColor, iconStyle == NothingPrefs.IconStyle.COLOR)

            val bg = prefs.background
            styleChip(b.chipBgDots, bg == NothingPrefs.Background.DOTS)
            styleChip(b.chipBgBlack, bg == NothingPrefs.Background.BLACK)
            styleChip(b.chipBgWall, bg == NothingPrefs.Background.WALLPAPER)

            styleToggleChip(b.chipToggleSeconds, prefs.showSeconds)
            styleToggleChip(b.chipToggleLabels, !prefs.hideHomeLabels)
            styleToggleChip(b.chipToggleFocus, prefs.focusMode)
        }

        fun wireIconChip(v: TextView, style: NothingPrefs.IconStyle) {
            Tactile.press(v)
            v.setOnClickListener {
                Tactile.tick(it)
                com.nothinglauncher.icons.NothingIconLogic.applyStyle(launcher, style)
                syncStudioChips()
            }
        }
        wireIconChip(b.chipIconMono, NothingPrefs.IconStyle.MONO)
        wireIconChip(b.chipIconDots, NothingPrefs.IconStyle.DOTS)
        wireIconChip(b.chipIconColor, NothingPrefs.IconStyle.COLOR)

        fun wireBgChip(v: TextView, targetBg: NothingPrefs.Background) {
            Tactile.press(v)
            v.setOnClickListener {
                Tactile.tick(it)
                if (prefs.background == targetBg) return@setOnClickListener
                val needsRecreate = prefs.background == NothingPrefs.Background.WALLPAPER ||
                    targetBg == NothingPrefs.Background.WALLPAPER
                prefs.background = targetBg
                syncStudioChips()
                if (needsRecreate) {
                    dialog.dismiss()
                    launcher.recreate()
                } else {
                    (launcher as? NothingLauncher)?.refreshBackdropPublic()
                }
            }
        }
        wireBgChip(b.chipBgDots, NothingPrefs.Background.DOTS)
        wireBgChip(b.chipBgBlack, NothingPrefs.Background.BLACK)
        wireBgChip(b.chipBgWall, NothingPrefs.Background.WALLPAPER)

        Tactile.press(b.chipToggleSeconds)
        b.chipToggleSeconds.setOnClickListener {
            Tactile.tick(it)
            prefs.showSeconds = !prefs.showSeconds
            syncStudioChips()
        }
        Tactile.press(b.chipToggleLabels)
        b.chipToggleLabels.setOnClickListener {
            Tactile.tick(it)
            prefs.hideHomeLabels = !prefs.hideHomeLabels
            syncStudioChips()
        }
        Tactile.press(b.chipToggleFocus)
        b.chipToggleFocus.setOnClickListener {
            Tactile.tick(it)
            prefs.focusMode = !prefs.focusMode
            syncStudioChips()
        }
        Tactile.press(b.chipSurfaces)
        b.chipSurfaces.setOnClickListener {
            Tactile.tick(it)
            dialog.dismiss()
            showWidgetSurfacesSheet(launcher) { launcher.recreate() }
        }
        syncStudioChips()

        AccentTheme.populateSwatchStrip(
            launcher,
            b.customizeAccentDots,
            b.customizeAccentLabel,
            sizeDp = 20,
            gapDp = 9
        ) {
            (launcher as? NothingLauncher)?.refreshDrawerHeaderPublic()
        }

        fun chip(v: TextView, action: () -> Unit) {
            Tactile.press(v)
            v.setOnClickListener {
                Tactile.tick(v)
                dialog.dismiss()
                action()
            }
        }
        chip(b.chipEssential) { (launcher as? NothingLauncher)?.openEssentialSpace() }
        chip(b.chipDeskHud) { DeskHudActivity.launch(launcher) }
        chip(b.chipPresets) { SetupBackupManager.showPresetsSheet(launcher) { launcher.recreate() } }
        chip(b.chipVault) {
            HiddenVaultSheet.openWithAuth(launcher) {
                (launcher as? NothingLauncher)?.refreshHiddenApps()
            }
        }
        Sheets.showSafely(launcher, dialog)
    }

    /** Background style, widget surfaces studio, and the system wallpaper picker. */
    private fun showStyle(launcher: Launcher) {
        val prefs = NothingPrefs.get(launcher)
        val root = LayoutInflater.from(launcher).inflate(R.layout.sheet_style, null)
        val dialog = Sheets.create(launcher, root)
        track(dialog)
        val list = root.findViewById<LinearLayout>(R.id.styleList)
        SettingsUi.card(list).also { card ->
            SettingsUi.choiceRow(
                card,
                launcher.getString(R.string.setting_background),
                launcher.getString(R.string.setting_background_sub),
                listOf(
                    launcher.getString(R.string.bg_dots),
                    launcher.getString(R.string.bg_black),
                    launcher.getString(R.string.bg_wallpaper)
                ),
                prefs.background.ordinal
            ) {
                prefs.background = NothingPrefs.Background.entries[it]
                dialog.dismiss()
                launcher.recreate()
            }
            SettingsUi.actionRow(
                card,
                launcher.getString(R.string.nt_setting_widget_surfaces),
                launcher.getString(R.string.nt_setting_widget_surfaces_sub)
            ) {
                dialog.dismiss()
                showWidgetSurfacesSheet(launcher) { launcher.recreate() }
            }
            SettingsUi.actionRow(card, launcher.getString(R.string.nt_choose_wallpaper), null, trailingIcon = R.drawable.ic_wallpaper) {
                dialog.dismiss()
                Intents.openWallpaperPicker(launcher)
            }
        }
        Sheets.showSafely(launcher, dialog)
    }

    /** Per-widget surface studio: switch any element between Default, Obsidian Dark, Bone Paper, and Frosted Glass. */
    fun showWidgetSurfacesSheet(context: Context, onChanged: () -> Unit = {}) {
        val prefs = NothingPrefs.get(context)
        val d = context.resources.displayMetrics.density
        val pad = (16 * d).toInt()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * d).toInt(), pad, pad)
        }
        val title = DotMatrixView(context).apply {
            text = context.getString(R.string.nt_setting_widget_surfaces).uppercase()
            dotColor = context.getColor(R.color.text_primary)
            dotScale = 0.40f
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                (18 * d).toInt()
            )
        }
        container.addView(title)

        // v16 Batch Surface Studio Preset strip
        val presetHeader = TextView(context).apply {
            setText(R.string.nt_surface_preset_title)
            textSize = 9.5f
            letterSpacing = 0.08f
            setTextColor(context.getColor(R.color.text_secondary))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
        }
        container.addView(presetHeader)

        val presetScroll = android.widget.HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (6 * d).toInt() }
        }
        val presetRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        presetScroll.addView(presetRow)
        container.addView(presetScroll)

        val scroll = androidx.core.widget.NestedScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (350 * d).toInt()
            ).apply { topMargin = (10 * d).toInt() }
        }
        val inner = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(inner)
        container.addView(scroll)

        val surfaces = AccentTheme.WidgetSurface.entries
        val surfaceLabels = surfaces.map { context.getString(it.labelRes) }
        val card = SettingsUi.card(inner)
        fun rebuildSurfaceRows() {
            card.removeAllViews()
            AccentTheme.WIDGET_SURFACE_KEYS.forEach { (key, labelRes) ->
                SettingsUi.choiceRow(
                    card,
                    context.getString(labelRes),
                    null,
                    surfaceLabels,
                    surfaces.indexOf(prefs.widgetSurface(key)).coerceAtLeast(0)
                ) { idx ->
                    prefs.setWidgetSurface(key, surfaces[idx])
                    onChanged()
                }
            }
        }
        AccentTheme.SurfacePreset.entries.forEachIndexed { idx, preset ->
            val chip = TextView(context).apply {
                setText(preset.labelRes)
                textSize = 10f
                isAllCaps = true
                letterSpacing = 0.06f
                setTextColor(context.getColor(R.color.text_primary))
                setBackgroundResource(R.drawable.bg_pill_outline)
                setPadding((12 * d).toInt(), (6 * d).toInt(), (12 * d).toInt(), (6 * d).toInt())
                Tactile.press(this)
                setOnClickListener {
                    Tactile.tick(it)
                    AccentTheme.applySurfacePreset(context, preset)
                    rebuildSurfaceRows()
                    onChanged()
                }
            }
            presetRow.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { if (idx > 0) marginStart = (6 * d).toInt() })
        }
        rebuildSurfaceRows()
        val dialog = Sheets.create(context, container)
        track(dialog)
        Sheets.showSafely(context, dialog)
    }
}
