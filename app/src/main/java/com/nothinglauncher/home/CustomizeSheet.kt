package com.nothinglauncher.home

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import com.android.launcher3.Launcher
import com.android.launcher3.widget.picker.WidgetsFullSheet
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.DotMatrixView
import com.nothinglauncher.Intents
import com.nothinglauncher.LiquidGlassDrawable
import com.nothinglauncher.MascotView
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipCompanionSheet
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.SettingsUi
import com.nothinglauncher.SetupBackupManager
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.databinding.ItemSheetTileBinding
import com.nothinglauncher.databinding.SheetCustomizeBinding
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.settings.NothingSettingsActivity

/**
 * Decluttered 4-section Customize sheet:
 * 1) Visual theme look cards (Obsidian, Paper, Monolith, Liquid)
 * 2) Clean Icons & Canvas selector strips
 * 3) Accent swatch strip
 * 4) Wallpaper, Widgets, Share, and Settings tiles
 */
object CustomizeSheet {

    private var currentDialog: Dialog? = null

    fun isShowing(): Boolean = currentDialog?.isShowing == true

    fun dismissActive() {
        try {
            if (currentDialog?.isShowing == true) currentDialog?.dismiss()
        } catch (_: Throwable) {
        }
        currentDialog = null
    }

    private fun track(dialog: Dialog, launcher: Launcher? = null, onDismiss: (() -> Unit)? = null) {
        dismissActive()
        currentDialog = dialog
        (launcher as? NothingLauncher)?.setCustomizeSheetOpen(true)
        dialog.setOnDismissListener {
            onDismiss?.invoke()
            if (currentDialog === dialog) {
                (launcher as? NothingLauncher)?.setCustomizeSheetOpen(false)
                currentDialog = null
            }
        }
    }

    fun show(launcher: Launcher) {
        val b = SheetCustomizeBinding.inflate(LayoutInflater.from(launcher))
        val dialog = Sheets.create(launcher, b.root)
        track(dialog, launcher) { PipInteractions.unregister(b.customizeMascot) }
        val prefs = NothingPrefs.get(launcher)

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
        tile(b.tileShare, R.drawable.ic_share, R.string.nt_tile_share) {
            com.nothinglauncher.share.ShareSetupSheet.show(launcher)
        }
        tile(b.tileSettings, R.drawable.ic_tune, R.string.nt_tile_preferences) {
            Intents.start(launcher, Intent(launcher, NothingSettingsActivity::class.java))
        }

        fun styleChip(view: TextView, active: Boolean) {
            view.setBackgroundResource(if (active) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
            view.setTextColor(launcher.getColor(if (active) R.color.pill_active_text else R.color.text_secondary))
            view.isSelected = active
            androidx.core.view.ViewCompat.setStateDescription(
                view,
                launcher.getString(if (active) R.string.nt_state_selected else R.string.nt_state_not_selected)
            )
        }

        fun applyThemeCardAppearance() {
            val d = launcher.resources.displayMetrics.density
            val radius = 18f * d
            val activePreset = AccentTheme.activeSurfacePreset(launcher)
            val accent = AccentTheme.accentColor(launcher)

            fun styleCard(
                card: View,
                preset: AccentTheme.SurfacePreset,
                fill: Int,
                useGlass: Boolean = false
            ) {
                val selected = activePreset == preset
                val strokeWidth = if (selected) (2.2f * d).toInt().coerceAtLeast(3) else (0.75f * d).toInt().coerceAtLeast(1)
                if (useGlass) {
                    card.background = LiquidGlassDrawable.forCard(
                        launcher,
                        radiusPx = radius,
                        accentStrokeColor = if (selected) accent else 0
                    )
                } else {
                    card.background = GradientDrawable().apply {
                        cornerRadius = radius
                        setColor(fill)
                        val stroke = if (selected) ((accent and 0x00FFFFFF) or 0xFF000000.toInt())
                        else ContextCompat.getColor(launcher, R.color.hairline_strong)
                        setStroke(strokeWidth, stroke)
                    }
                }
                card.isSelected = selected
                androidx.core.view.ViewCompat.setStateDescription(
                    card,
                    launcher.getString(if (selected) R.string.nt_state_selected else R.string.nt_state_not_selected)
                )
                card.scaleX = if (selected) 1.02f else 1f
                card.scaleY = if (selected) 1.02f else 1f
            }

            styleCard(b.themeCardObsidian, AccentTheme.SurfacePreset.DARK, 0xFF1A1E26.toInt())
            styleCard(b.themeCardPaper, AccentTheme.SurfacePreset.PAPER, 0xFFFFFFFF.toInt())
            styleCard(b.themeCardMonolith, AccentTheme.SurfacePreset.CONTRAST, 0xFF000000.toInt())
            styleCard(
                b.themeCardLiquid,
                AccentTheme.SurfacePreset.LIQUID,
                0xDA1E222B.toInt(),
                useGlass = true
            )
            b.themePreviewGlassChip.background = LiquidGlassDrawable.forPill(launcher, radiusPx = 9f * d)
        }

        fun syncStudioChips() {
            val iconStyle = NothingIconLogic.currentStyle(launcher)
            styleChip(b.chipIconMono, iconStyle == NothingPrefs.IconStyle.MONO)
            styleChip(b.chipIconDots, iconStyle == NothingPrefs.IconStyle.DOTS)
            styleChip(b.chipIconGlass, iconStyle == NothingPrefs.IconStyle.GLASS)
            styleChip(b.chipIconColor, iconStyle == NothingPrefs.IconStyle.COLOR)

            val shape = NothingIconLogic.currentShape(launcher)
            styleChip(b.chipShapeSquircle, shape == NothingPrefs.IconShape.SQUIRCLE)
            styleChip(b.chipShapeCircle, shape == NothingPrefs.IconShape.CIRCLE)

            val bg = prefs.background
            styleChip(b.chipBgSilk, bg == NothingPrefs.Background.SILK)
            styleChip(b.chipBgDots, bg == NothingPrefs.Background.DOTS)
            styleChip(b.chipBgBlack, bg == NothingPrefs.Background.BLACK)
            styleChip(b.chipBgWall, bg == NothingPrefs.Background.WALLPAPER)

            applyThemeCardAppearance()
            b.chipMode.text = com.nothinglauncher.mindful.FocusModes.effectiveLabel(launcher, prefs)

            val showMascot = prefs.showMascot
            b.customizeMascot.isVisible = showMascot
            if (showMascot) {
                b.customizeMascot.syncFromPrefs(launcher)
                b.customizeMascot.mood = if (prefs.focusMode) MascotView.Mood.FOCUS else MascotView.Mood.HAPPY
            }
        }

        fun wireThemeCard(card: View, preset: AccentTheme.SurfacePreset) {
            Tactile.press(card, 0.96f, tickOnUp = false)
            card.setOnClickListener {
                Tactile.confirm(it)
                val keepHeroClock = prefs.clockFrameless
                AccentTheme.applySurfacePreset(launcher, preset)
                if (keepHeroClock) {
                    prefs.setWidgetSurface("clock", AccentTheme.WidgetSurface.DEFAULT)
                }
                AccentTheme.notifyThemeChanged()
                (launcher as? NothingLauncher)?.refreshBackdropPublic()
                syncStudioChips()
                if (prefs.showMascot) b.customizeMascot.reactTap()
            }
        }
        wireThemeCard(b.themeCardObsidian, AccentTheme.SurfacePreset.DARK)
        wireThemeCard(b.themeCardPaper, AccentTheme.SurfacePreset.PAPER)
        wireThemeCard(b.themeCardMonolith, AccentTheme.SurfacePreset.CONTRAST)
        wireThemeCard(b.themeCardLiquid, AccentTheme.SurfacePreset.LIQUID)

        // V0 Progressive Disclosure: quick Frost/Readability control + Pixel Lab link tucked at bottom.
        (b.customizeThemeRow.parent as? LinearLayout)?.let { hostCol ->
            val d = launcher.resources.displayMetrics.density
            val frostRow = LinearLayout(launcher).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, (12 * d).toInt(), 0, (4 * d).toInt())
            }
            val frostText = TextView(launcher).apply {
                textSize = 12f
                setTextColor(launcher.getColor(R.color.text_secondary))
                text = "Frost / Readability · ${com.nothinglauncher.core.data.BootPrefs.snapshot.frostLevelPct}%"
            }
            frostRow.addView(frostText)
            val themedSliderCtx = android.view.ContextThemeWrapper(launcher, R.style.Theme_NothingLauncher_Sheet)
            frostRow.addView(com.google.android.material.slider.Slider(themedSliderCtx).apply {
                valueFrom = 0f
                valueTo = 100f
                stepSize = 5f
                value = com.nothinglauncher.core.data.BootPrefs.snapshot.frostLevelPct.toFloat()
                addOnChangeListener { _, v, fromUser ->
                    val pct = v.toInt()
                    frostText.text = "Frost / Readability · $pct%"
                    if (fromUser) {
                        com.nothinglauncher.core.data.BootPrefs.update(launcher) { s -> s.copy(frostLevelPct = pct) }
                        (launcher as? NothingLauncher)?.refreshDockAndSearchPublic()
                        AccentTheme.notifyThemeChanged()
                    }
                }
            })
            val pixelLabBtn = TextView(launcher).apply {
                text = "Pixel Lab ›"
                textSize = 13f
                setPadding((14 * d).toInt(), (10 * d).toInt(), (14 * d).toInt(), (10 * d).toInt())
                gravity = android.view.Gravity.CENTER
                setBackgroundResource(R.drawable.bg_pill_outline)
                setTextColor(launcher.getColor(R.color.text_primary))
                setOnClickListener {
                    dialog.dismiss()
                    Intents.start(launcher, Intent(launcher, com.nothinglauncher.settings.PixelLabActivity::class.java))
                }
            }
            frostRow.addView(pixelLabBtn)
            hostCol.addView(frostRow)
        }

        fun wireIconChip(v: TextView, style: NothingPrefs.IconStyle) {
            Tactile.press(v)
            v.setOnClickListener {
                Tactile.tick(it)
                NothingIconLogic.applyStyle(launcher, style)
                syncStudioChips()
                if (prefs.showMascot) {
                    b.customizeMascot.lookX = when (style) {
                        NothingPrefs.IconStyle.COLOR -> -0.6f
                        NothingPrefs.IconStyle.MONO -> -0.2f
                        NothingPrefs.IconStyle.GLASS -> 0.2f
                        NothingPrefs.IconStyle.DOTS -> 0.6f
                    }
                    b.customizeMascot.reactTap()
                }
            }
        }
        wireIconChip(b.chipIconMono, NothingPrefs.IconStyle.MONO)
        wireIconChip(b.chipIconDots, NothingPrefs.IconStyle.DOTS)
        wireIconChip(b.chipIconGlass, NothingPrefs.IconStyle.GLASS)
        wireIconChip(b.chipIconColor, NothingPrefs.IconStyle.COLOR)

        fun wireShapeChip(v: TextView, shape: NothingPrefs.IconShape) {
            Tactile.press(v)
            v.setOnClickListener {
                Tactile.tick(it)
                NothingIconLogic.applyShape(launcher, shape)
                syncStudioChips()
                if (prefs.showMascot) {
                    b.customizeMascot.lookX = if (shape == NothingPrefs.IconShape.CIRCLE) 0.5f else -0.5f
                    b.customizeMascot.reactFlip()
                }
            }
        }
        wireShapeChip(b.chipShapeSquircle, NothingPrefs.IconShape.SQUIRCLE)
        wireShapeChip(b.chipShapeCircle, NothingPrefs.IconShape.CIRCLE)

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
        wireBgChip(b.chipBgSilk, NothingPrefs.Background.SILK)
        wireBgChip(b.chipBgDots, NothingPrefs.Background.DOTS)
        wireBgChip(b.chipBgBlack, NothingPrefs.Background.BLACK)
        wireBgChip(b.chipBgWall, NothingPrefs.Background.WALLPAPER)

        Tactile.press(b.chipMode)
        b.chipMode.setOnClickListener {
            Tactile.tick(it)
            dialog.dismiss()
            com.nothinglauncher.mindful.MindfulPauseManager.showModeSheet(launcher) {
                (launcher as? NothingLauncher)?.refreshBackdropPublic()
                AccentTheme.notifyThemeChanged()
            }
        }
        Tactile.press(b.chipSurfaces)
        b.chipSurfaces.setOnClickListener {
            Tactile.tick(it)
            dialog.dismiss()
            showWidgetSurfacesSheet(launcher) { AccentTheme.notifyThemeChanged() }
        }
        syncStudioChips()
        PipInteractions.register(b.customizeMascot, PipInteractions.Scope.SHEET)
        b.customizeMascot.onMascotTap = {
            dialog.dismiss()
            PipCompanionSheet.show(launcher)
        }
        b.customizeMascot.onMascotLongPress = {
            dialog.dismiss()
            PipCompanionSheet.show(launcher)
        }

        AccentTheme.populateSwatchStrip(
            launcher,
            b.customizeAccentDots,
            b.customizeAccentLabel,
            sizeDp = 22,
            gapDp = 16
        ) {
            AccentTheme.notifyThemeChanged()
            (launcher as? NothingLauncher)?.refreshDrawerHeaderPublic()
            applyThemeCardAppearance()
            syncStudioChips()
            if (prefs.showMascot) b.customizeMascot.reactCelebrate()
        }

        Sheets.showSafely(launcher, dialog)
    }

    /** Background style, widget surfaces studio, and the system wallpaper picker. */
    private fun showStyle(launcher: Launcher) {
        val prefs = NothingPrefs.get(launcher)
        val root = LayoutInflater.from(launcher).inflate(R.layout.sheet_style, null)
        val dialog = Sheets.create(launcher, root)
        track(dialog, launcher)
        val list = root.findViewById<LinearLayout>(R.id.styleList)
        SettingsUi.card(list).also { card ->
            val entries = listOf(
                NothingPrefs.Background.SILK,
                NothingPrefs.Background.DOTS,
                NothingPrefs.Background.BLACK,
                NothingPrefs.Background.WALLPAPER
            )
            val currentIdx = entries.indexOf(prefs.background).coerceAtLeast(0)
            SettingsUi.choiceRow(
                card,
                launcher.getString(R.string.setting_background),
                launcher.getString(R.string.setting_background_sub),
                listOf(
                    launcher.getString(R.string.nt_chip_silk),
                    launcher.getString(R.string.bg_dots),
                    launcher.getString(R.string.bg_black),
                    launcher.getString(R.string.bg_wallpaper)
                ),
                currentIdx
            ) {
                val target = entries[it]
                if (target == prefs.background) return@choiceRow
                val needsRecreate = prefs.background == NothingPrefs.Background.WALLPAPER ||
                    target == NothingPrefs.Background.WALLPAPER
                prefs.background = target
                dialog.dismiss()
                if (needsRecreate) {
                    launcher.recreate()
                } else {
                    (launcher as? NothingLauncher)?.refreshBackdropPublic()
                    AccentTheme.notifyThemeChanged()
                }
            }
            SettingsUi.actionRow(
                card,
                launcher.getString(R.string.nt_setting_widget_surfaces),
                launcher.getString(R.string.nt_setting_widget_surfaces_sub)
            ) {
                dialog.dismiss()
                showWidgetSurfacesSheet(launcher) { AccentTheme.notifyThemeChanged() }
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
        container.addView(View(context).apply {
            setBackgroundResource(R.drawable.bg_drag_handle)
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (4 * d).toInt()).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = (12 * d).toInt()
            }
        })
        val title = TextView(context).apply {
            text = context.getString(R.string.nt_setting_widget_surfaces)
            textSize = 18f
            typeface = androidx.core.content.res.ResourcesCompat.getFont(context, R.font.plus_jakarta_medium)
            setTextColor(context.getColor(R.color.text_primary))
        }
        container.addView(title)

        val presetHeader = TextView(context).apply {
            setText(R.string.nt_surface_preset_title)
            textSize = 11f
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

        val maxListH = minOf(
            (350 * d).toInt(),
            (com.nothinglauncher.BigScreenUi.sheetWindowMaxHeightPx(context) * 0.62f).toInt().coerceAtLeast((180 * d).toInt())
        )
        val scroll = androidx.core.widget.NestedScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                maxListH
            ).apply { topMargin = (10 * d).toInt() }
        }
        val inner = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(inner)
        container.addView(scroll)

        val surfaces = AccentTheme.WidgetSurface.entries
        val surfaceLabels = surfaces.map { context.getString(it.labelRes) }
        val card = SettingsUi.card(inner)
        val presetChips = ArrayList<Pair<AccentTheme.SurfacePreset, TextView>>()

        fun syncPresetChips() {
            val activePreset = AccentTheme.activeSurfacePreset(context)
            presetChips.forEach { (preset, chip) ->
                val sel = preset == activePreset
                chip.setBackgroundResource(if (sel) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
                chip.setTextColor(context.getColor(if (sel) R.color.pill_active_text else R.color.text_primary))
                chip.isSelected = sel
                androidx.core.view.ViewCompat.setStateDescription(
                    chip,
                    context.getString(if (sel) R.string.nt_state_selected else R.string.nt_state_not_selected)
                )
            }
        }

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
                    syncPresetChips()
                    AccentTheme.notifyThemeChanged()
                    onChanged()
                }
            }
            syncPresetChips()
        }
        AccentTheme.SurfacePreset.entries.forEachIndexed { idx, preset ->
            val chip = TextView(context).apply {
                setText(preset.labelRes)
                textSize = 11.5f
                setPadding((14 * d).toInt(), (8 * d).toInt(), (14 * d).toInt(), (8 * d).toInt())
                minHeight = (38 * d).toInt()
                foreground = ContextCompat.getDrawable(context, R.drawable.fg_ripple_pill)
                gravity = android.view.Gravity.CENTER
                Tactile.press(this)
                setOnClickListener {
                    Tactile.tick(it)
                    AccentTheme.applySurfacePreset(context, preset)
                    rebuildSurfaceRows()
                    AccentTheme.notifyThemeChanged()
                    onChanged()
                }
            }
            presetChips += preset to chip
            presetRow.addView(chip, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { if (idx > 0) marginStart = (6 * d).toInt() })
        }
        rebuildSurfaceRows()
        val dialog = Sheets.create(context, container)
        track(dialog, context as? Launcher)
        Sheets.showSafely(context, dialog)
    }
}
