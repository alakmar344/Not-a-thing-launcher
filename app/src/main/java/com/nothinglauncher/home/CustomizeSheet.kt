package com.nothinglauncher.home

import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.android.launcher3.Launcher
import com.android.launcher3.widget.picker.WidgetsFullSheet
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.BigScreenUi
import com.nothinglauncher.Intents
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.SettingsUi
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.SegmentedCapsuleView
import com.nothinglauncher.core.ThemePresets
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.LauncherDataStore
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.databinding.ItemSheetTileBinding
import com.nothinglauncher.databinding.SheetCustomizeBinding
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.settings.NothingSettingsActivity
import com.nothinglauncher.settings.PixelLabActivity

/**
 * Cohesive v1.5 Customize Studio sheet:
 * 1) Visual theme look cards (Obsidian, Paper, AMOLED, Lucent)
 * 2) Primary actions (Wallpaper, Widgets, Share, Settings)
 * 3) Icons, Shape, Canvas, Accent swatch strip, live `LucentSlider` Frost control
 * 4) One-tap **Theme Presets Studio** + **Corners** (`Crisp`/`Balanced`/`Soft`) + **Density** (`Compact`/`Standard`/`Airy`)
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
        Sheets.addOnDismissListener(dialog) {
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
        track(dialog, launcher)
        val prefs = NothingPrefs.get(launcher)
        val d = launcher.resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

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
        // Inline wallpaper picker directly (eliminates redundant showStyle() sub-sheet hop).
        tile(b.tileWallpaper, R.drawable.ic_wallpaper, R.string.nt_tile_wallpaper) {
            Intents.openWallpaperPicker(launcher)
        }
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
            val snap = LucentSurfaces.snapshot(launcher)
            view.setBackgroundResource(if (active) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
            view.setTextColor(if (active) snap.activePillText else snap.inkSecondary)
            view.isSelected = active
            androidx.core.view.ViewCompat.setStateDescription(
                view,
                launcher.getString(if (active) R.string.nt_state_selected else R.string.nt_state_not_selected)
            )
        }

        fun applyThemeCardAppearance() {
            val snap = LucentSurfaces.snapshot(launcher)
            val radius = snap.cardRadiusPx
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
                    card.background = LucentSurfaces.forCard(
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

            styleCard(b.themeCardObsidian, AccentTheme.SurfacePreset.DARK, DesignTokens.OBSIDIAN_RAISED)
            styleCard(b.themeCardPaper, AccentTheme.SurfacePreset.PAPER, DesignTokens.PAPER_RAISED)
            styleCard(b.themeCardMonolith, AccentTheme.SurfacePreset.CONTRAST, DesignTokens.AMOLED_BLACK)
            styleCard(
                b.themeCardLiquid,
                AccentTheme.SurfacePreset.LIQUID,
                DesignTokens.OBSIDIAN_RAISED,
                useGlass = true
            )
            b.themePreviewGlassChip.background = LucentSurfaces.forPill(launcher, radiusPx = 9f * d)
        }

        // Build One-Tap Theme Presets Studio + Corner Language + Density inside customizeStudioExtras.
        val extras = b.customizeStudioExtras
        extras.removeAllViews()

        val presetsLabel = TextView(launcher).apply {
            text = launcher.getString(R.string.nt_theme_studio_title)
            textSize = 11.5f
            setTextColor(LucentSurfaces.snapshot(launcher).inkSecondary)
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            setPadding(0, dp(10), 0, dp(6))
        }
        extras.addView(presetsLabel)

        val presetsScroll = HorizontalScrollView(launcher).apply {
            isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
        }
        val presetsRow = LinearLayout(launcher).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        presetsScroll.addView(presetsRow)
        extras.addView(presetsScroll)

        val cornersLabel = TextView(launcher).apply {
            text = launcher.getString(R.string.nt_setting_corner_language)
            textSize = 11.5f
            setTextColor(LucentSurfaces.snapshot(launcher).inkSecondary)
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            setPadding(0, dp(12), 0, dp(6))
        }
        extras.addView(cornersLabel)
        val cornerModes = listOf(
            BootPrefs.CornerLanguage.CRISP,
            BootPrefs.CornerLanguage.BALANCED,
            BootPrefs.CornerLanguage.SOFT
        )
        val cornerCapsule = SegmentedCapsuleView.create(
            context = launcher,
            options = listOf(
                launcher.getString(R.string.nt_corner_crisp),
                launcher.getString(R.string.nt_corner_balanced),
                launcher.getString(R.string.nt_corner_soft)
            ),
            selected = cornerModes.indexOf(BootPrefs.snapshot.cornerLanguage).coerceAtLeast(0),
            contentDescriptionPrefix = launcher.getString(R.string.nt_setting_corner_language)
        ) { idx ->
            LauncherDataStore.setCornerLanguage(launcher, cornerModes[idx])
            AccentTheme.notifyThemeChanged()
            Sheets.applySheetSurface(launcher, b.root)
            applyThemeCardAppearance()
            (launcher as? NothingLauncher)?.refreshDockAndSearchPublic()
        }
        extras.addView(cornerCapsule)

        val densityLabel = TextView(launcher).apply {
            text = launcher.getString(R.string.nt_setting_density)
            textSize = 11.5f
            setTextColor(LucentSurfaces.snapshot(launcher).inkSecondary)
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            setPadding(0, dp(12), 0, dp(6))
        }
        extras.addView(densityLabel)
        val densityModes = listOf(
            BootPrefs.DensityMode.COMPACT,
            BootPrefs.DensityMode.STANDARD,
            BootPrefs.DensityMode.AIRY
        )
        val densityCapsule = SegmentedCapsuleView.create(
            context = launcher,
            options = listOf(
                launcher.getString(R.string.nt_density_compact),
                launcher.getString(R.string.nt_density_standard),
                launcher.getString(R.string.nt_density_airy)
            ),
            selected = densityModes.indexOf(BootPrefs.snapshot.densityMode).coerceAtLeast(0),
            contentDescriptionPrefix = launcher.getString(R.string.nt_setting_density)
        ) { idx ->
            LauncherDataStore.setDensityMode(launcher, densityModes[idx])
            AccentTheme.notifyThemeChanged()
        }
        extras.addView(densityCapsule)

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
            cornerCapsule.setSelectedIndex(cornerModes.indexOf(BootPrefs.snapshot.cornerLanguage).coerceAtLeast(0), animate = true)
            densityCapsule.setSelectedIndex(densityModes.indexOf(BootPrefs.snapshot.densityMode).coerceAtLeast(0), animate = true)
            b.chipMode.text = com.nothinglauncher.mindful.FocusModes.effectiveLabel(launcher, prefs)
            b.customizeFrostSlider.value = BootPrefs.snapshot.frostLevelPct
            b.customizeFrostLabel.text = launcher.getString(R.string.nt_customize_frost_fmt, BootPrefs.snapshot.frostLevelPct)
            b.customizeFrostSlider.invalidate()
        }

        ThemePresets.ALL.forEachIndexed { idx, preset ->
            val chip = TextView(launcher).apply {
                setText(preset.labelRes)
                textSize = 12f
                minHeight = dp(40)
                gravity = Gravity.CENTER
                setPadding(dp(14), dp(8), dp(14), dp(8))
                setBackgroundResource(R.drawable.bg_pill_outline)
                setTextColor(LucentSurfaces.snapshot(launcher).ink)
                foreground = ContextCompat.getDrawable(launcher, R.drawable.fg_ripple_pill)
                FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
                isClickable = true
                isFocusable = true
                Tactile.press(this, 0.95f)
                setOnClickListener {
                    Tactile.confirm(it)
                    SpringMotion.pulseScale(it, 0.94f)
                    ThemePresets.apply(launcher, preset)
                    (launcher as? NothingLauncher)?.refreshBackdropPublic()
                    (launcher as? NothingLauncher)?.refreshDockAndSearchPublic()
                    Sheets.applySheetSurface(launcher, b.root)
                    FontHelper.applyRecursivePreservingWeight(b.root)
                    syncStudioChips()
                }
            }
            presetsRow.addView(chip, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                if (idx > 0) marginStart = dp(8)
            })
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
                Sheets.applySheetSurface(launcher, b.root)
                syncStudioChips()
            }
        }
        wireThemeCard(b.themeCardObsidian, AccentTheme.SurfacePreset.DARK)
        wireThemeCard(b.themeCardPaper, AccentTheme.SurfacePreset.PAPER)
        wireThemeCard(b.themeCardMonolith, AccentTheme.SurfacePreset.CONTRAST)
        wireThemeCard(b.themeCardLiquid, AccentTheme.SurfacePreset.LIQUID)

        // Bind Frost / Readability live LucentSlider + Pixel Lab CTA.
        val initialFrost = BootPrefs.snapshot.frostLevelPct
        b.customizeFrostLabel.text = launcher.getString(R.string.nt_customize_frost_fmt, initialFrost)
        FontHelper.applySelected(b.customizeFrostLabel)
        b.customizeFrostSlider.minValue = 0
        b.customizeFrostSlider.maxValue = 100
        b.customizeFrostSlider.stepSize = 5
        b.customizeFrostSlider.value = initialFrost
        b.customizeFrostSlider.valueFormatter = { "$it%" }
        b.customizeFrostSlider.contentDescription = launcher.getString(R.string.nt_customize_frost_fmt, initialFrost)
        b.customizeFrostSlider.onValueChanged = { pct, fromUser ->
            val lbl = launcher.getString(R.string.nt_customize_frost_fmt, pct)
            b.customizeFrostLabel.text = lbl
            b.customizeFrostSlider.contentDescription = lbl
            if (fromUser) {
                LauncherDataStore.setFrostPct(launcher, pct)
                Sheets.applySheetSurface(launcher, b.root)
                (launcher as? NothingLauncher)?.refreshDockAndSearchPublic()
                AccentTheme.notifyThemeChanged()
            }
        }
        FontHelper.applySelected(b.customizePixelLabBtn)
        b.customizePixelLabBtn.setOnClickListener {
            dialog.dismiss()
            Intents.start(launcher, Intent(launcher, PixelLabActivity::class.java))
        }

        fun wireIconChip(v: TextView, style: NothingPrefs.IconStyle) {
            Tactile.press(v)
            v.setOnClickListener {
                Tactile.tick(it)
                NothingIconLogic.applyStyle(launcher, style)
                syncStudioChips()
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

        AccentTheme.populateSwatchStrip(
            launcher,
            b.customizeAccentDots,
            b.customizeAccentLabel,
            sizeDp = 22,
            gapDp = 16
        ) {
            AccentTheme.notifyThemeChanged()
            (launcher as? NothingLauncher)?.refreshDrawerHeaderPublic()
            b.customizeFrostSlider.invalidate()
            applyThemeCardAppearance()
            syncStudioChips()
        }

        Sheets.showSafely(launcher, dialog)
    }

    /** Per-widget style studio: switch any element between Default, Obsidian, Paper, and Lucent. */
    fun showWidgetSurfacesSheet(context: Context, onChanged: () -> Unit = {}): Dialog {
        val prefs = NothingPrefs.get(context)
        val d = context.resources.displayMetrics.density
        val pad = (16 * d).toInt()
        val snap = LucentSurfaces.snapshot(context)
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, (12 * d).toInt(), pad, pad)
        }
        container.addView(View(context).apply {
            setBackgroundResource(R.drawable.bg_drag_handle)
            layoutParams = LinearLayout.LayoutParams((36 * d).toInt(), (4 * d).toInt()).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = (12 * d).toInt()
            }
        })
        val title = TextView(context).apply {
            text = context.getString(R.string.nt_widget_style_title)
            textSize = 18f
            typeface = FontHelper.resolveTypeface(context, FontHelper.Weight.MEDIUM)
            setTextColor(snap.ink)
        }
        container.addView(title)

        val presetHeader = TextView(context).apply {
            setText(R.string.nt_surface_preset_title)
            textSize = 11.5f
            setTextColor(snap.inkSecondary)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (10 * d).toInt() }
        }
        container.addView(presetHeader)

        val presetScroll = HorizontalScrollView(context).apply {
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
            (BigScreenUi.sheetWindowMaxHeightPx(context) * 0.62f).toInt().coerceAtLeast((180 * d).toInt())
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
            val curSnap = LucentSurfaces.snapshot(context)
            presetChips.forEach { (preset, chip) ->
                val sel = preset == activePreset
                chip.setBackgroundResource(if (sel) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
                chip.setTextColor(if (sel) curSnap.activePillText else curSnap.ink)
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
                minHeight = (44 * d).toInt()
                foreground = ContextCompat.getDrawable(context, R.drawable.fg_ripple_pill)
                gravity = Gravity.CENTER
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
        return dialog
    }
}
