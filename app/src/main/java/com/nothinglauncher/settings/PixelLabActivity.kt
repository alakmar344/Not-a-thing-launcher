package com.nothinglauncher.settings

import android.app.Dialog
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.BigScreenUi
import com.nothinglauncher.DeskHudActivity
import com.nothinglauncher.Intents
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.SettingsUi
import com.nothinglauncher.Sheets
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.LauncherStateStore
import com.nothinglauncher.core.LucentSlider
import com.nothinglauncher.core.NothingControls
import com.nothinglauncher.core.NothingThemeHost
import com.nothinglauncher.core.TactileEngine
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.LauncherDataStore
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.HctColorEngine
import com.nothinglauncher.home.CustomizeSheet
import com.nothinglauncher.home.FolderArchitect
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.mindful.FocusModes
import com.nothinglauncher.mindful.MindfulPauseManager
import com.nothinglauncher.perf.VisualTier
import java.util.TimeZone

/**
 * Opt-in **Pixel Lab** (`Lab / Advanced`) using the same `NothingThemeHost` + `NothingControls` +
 * `SettingsUi` + `LucentSurfaces` + `FontHelper` v2 system as main Settings — zero visual clash.
 *
 * Hosts power-user tuning: typography, HCT hue/intensity, corner/density overrides, Frost,
 * Folder Architect, StandBy HUD / Dream, Mindful Pause / Focus, Render Tier / Ultra Eco, and
 * optional Tactile Sound.
 */
class PixelLabActivity : AppCompatActivity() {

    private val prefs by lazy { NothingPrefs.get(this) }
    private var rootScroll: ScrollView? = null
    private var rootCol: LinearLayout? = null
    private var dialog: Dialog? = null
    private var stateSub: LauncherStateStore.Subscription? = null
    private val refreshers = mutableListOf<() -> Unit>()
    private var lastDark: Boolean = false
    private var lastAmoled: Boolean = false

    private fun track(d: Dialog): Dialog {
        runCatching { if (dialog?.isShowing == true) dialog?.dismiss() }
        dialog = d
        return d
    }

    private fun accentColor(): Int = AccentTheme.accentColor(this)

    private fun refreshAll() {
        refreshers.forEach { it() }
    }

    private fun pickChoice(title: String, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        track(Sheets.showChoice(this, title, labels, selected) { which ->
            onPick(which)
            refreshAll()
        })
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        NothingThemeHost.syncLocalNightMode(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val snap = LucentSurfaces.snapshot(this)
        lastDark = snap.isDark
        lastAmoled = snap.isAmoled
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        NothingThemeHost.applySystemBars(this, snap)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(36))
        }
        rootCol = col
        ViewCompat.setOnApplyWindowInsetsListener(col) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(
                left = dp(18) + bars.left,
                top = dp(14) + bars.top,
                right = dp(18) + bars.right,
                bottom = dp(36) + bars.bottom
            )
            insets
        }
        col.addView(
            NothingControls.headerBar(
                context = this,
                title = getString(R.string.nt_pixel_lab_title),
                subtitle = getString(R.string.nt_pixel_lab_intro),
                onBack = { finish() }
            )
        )
        BigScreenUi.applyMaxWidth(col, 900)

        // 1. Typography
        SettingsUi.section(col, "Typography", accentColor())
        SettingsUi.card(col).also { card ->
            val families = listOf(
                BootPrefs.FontFamily.GEIST,
                BootPrefs.FontFamily.PLUS_JAKARTA,
                BootPrefs.FontFamily.SPACE_GROTESK
            )
            val labels = listOf("Geist", "Jakarta", "Space")
            val fontRow = SettingsUi.choiceRow(
                card,
                "Font family",
                "Applied across Home, Drawer, Widgets, and Sheets",
                labels,
                families.indexOf(BootPrefs.snapshot.fontFamily).coerceAtLeast(0)
            ) { idx ->
                val fam = families[idx]
                LauncherDataStore.setFontFamily(this, fam)
                rootCol?.let { FontHelper.applyRecursivePreservingWeight(it) }
                AccentTheme.notifyThemeChanged()
                Toast.makeText(this, getString(R.string.nt_pixel_lab_font_selected_fmt, labels[idx]), Toast.LENGTH_SHORT).show()
            }
            refreshers += {
                @Suppress("UNCHECKED_CAST")
                (fontRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(
                    families.indexOf(BootPrefs.snapshot.fontFamily).coerceAtLeast(0)
                )
            }
        }

        // 2. Custom Accent (HCT Hue & Intensity)
        SettingsUi.section(col, "Custom Accent (WCAG AA)", accentColor())
        SettingsUi.card(col).also { card ->
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(14), dp(20), dp(12))
            }
            val swatch = View(this).apply {
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(18)).apply {
                    bottomMargin = dp(8)
                }
            }
            val defaultHue = 355f
            val curHue = if (BootPrefs.snapshot.accentHueDeg >= 0f) BootPrefs.snapshot.accentHueDeg else defaultHue
            val readout = TextView(this).apply {
                textSize = 12.5f
                setTextColor(LucentSurfaces.snapshot(this@PixelLabActivity).inkSecondary)
                FontHelper.applySelected(this)
            }
            fun updatePreview(h: Float, intensity: Int, isCustom: Boolean) {
                val curSnap = LucentSurfaces.snapshot(this@PixelLabActivity)
                val scheme = HctColorEngine.derive(h, intensity)
                val color = if (isCustom) {
                    if (curSnap.isDark) scheme.accentDark else scheme.accentLight
                } else {
                    AccentTheme.accentColor(this@PixelLabActivity)
                }
                val surface = curSnap.surface
                val ratio = DesignTokens.contrastRatio(color, surface)
                swatch.background = GradientDrawable().apply {
                    cornerRadius = 9f * d
                    setColor(color)
                }
                readout.setTextColor(curSnap.inkSecondary)
                readout.text = if (isCustom) {
                    getString(R.string.nt_pixel_lab_hue_readout_fmt, HctColorEngine.describeHue(h), intensity, ratio)
                } else {
                    "Using preset palette (${String.format("%.1f", ratio)}:1 contrast)"
                }
            }
            updatePreview(curHue, BootPrefs.snapshot.accentIntensityPct, BootPrefs.snapshot.accentHueDeg >= 0f)

            val hueBar = LucentSlider(this).apply {
                minValue = 0
                maxValue = 359
                value = curHue.toInt().coerceIn(0, 359)
                contentDescription = "Custom accent hue"
                valueFormatter = { HctColorEngine.describeHue(it.toFloat()) }
                onValueChanged = { p, fromUser ->
                    if (fromUser) {
                        val intensity = BootPrefs.snapshot.accentIntensityPct
                        LauncherDataStore.setAccentHue(this@PixelLabActivity, p.toFloat(), intensity)
                        updatePreview(p.toFloat(), intensity, isCustom = true)
                        AccentTheme.notifyThemeChanged()
                    }
                }
            }
            val intLabel = TextView(this).apply {
                text = "Intensity · ${BootPrefs.snapshot.accentIntensityPct}%"
                textSize = 12f
                setTextColor(LucentSurfaces.snapshot(this@PixelLabActivity).inkTertiary)
                setPadding(0, dp(8), 0, 0)
                FontHelper.applySelected(this)
            }
            val intBar = LucentSlider(this).apply {
                minValue = 0
                maxValue = 100
                value = BootPrefs.snapshot.accentIntensityPct.coerceIn(0, 100)
                contentDescription = "Custom accent intensity"
                valueFormatter = { "$it%" }
                onValueChanged = { p, fromUser ->
                    intLabel.text = "Intensity · $p%"
                    if (fromUser) {
                        val h = if (BootPrefs.snapshot.accentHueDeg >= 0f) BootPrefs.snapshot.accentHueDeg else hueBar.value.toFloat()
                        LauncherDataStore.setAccentHue(this@PixelLabActivity, h, p)
                        updatePreview(h, p, isCustom = true)
                        AccentTheme.notifyThemeChanged()
                    }
                }
            }
            box.addView(swatch)
            box.addView(readout)
            box.addView(TextView(this).apply {
                text = "Hue"
                textSize = 12f
                setTextColor(LucentSurfaces.snapshot(this@PixelLabActivity).inkTertiary)
                setPadding(0, dp(8), 0, 0)
                FontHelper.applySelected(this)
            })
            box.addView(hueBar)
            box.addView(intLabel)
            box.addView(intBar)
            card.addView(box)
            SettingsUi.actionRow(card, getString(R.string.nt_pixel_lab_hue_reset), "Revert to Signal Red or selected preset swatch") {
                LauncherDataStore.clearAccentHue(this)
                LauncherDataStore.setAccentHue(this, -1f, BootPrefs.DEFAULT_INTENSITY_PCT)
                hueBar.value = defaultHue.toInt()
                intBar.value = BootPrefs.DEFAULT_INTENSITY_PCT
                intLabel.text = "Intensity · ${BootPrefs.DEFAULT_INTENSITY_PCT}%"
                updatePreview(defaultHue, BootPrefs.DEFAULT_INTENSITY_PCT, isCustom = false)
                AccentTheme.notifyThemeChanged()
            }
            refreshers += {
                val h = BootPrefs.snapshot.accentHueDeg
                val isCustom = h >= 0f
                val effHue = if (isCustom) h else defaultHue
                val effInt = BootPrefs.snapshot.accentIntensityPct
                hueBar.value = effHue.toInt().coerceIn(0, 359)
                intBar.value = effInt.coerceIn(0, 100)
                intLabel.text = "Intensity · $effInt%"
                hueBar.invalidate()
                intBar.invalidate()
                updatePreview(effHue, effInt, isCustom)
            }
        }

        // 3. Surfaces & Folders
        SettingsUi.section(col, "Surfaces & Folders", accentColor())
        SettingsUi.card(col).also { card ->
            val frostBox = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(20), dp(12), dp(20), dp(10))
            }
            val frostLbl = TextView(this).apply {
                text = getString(R.string.nt_customize_frost_fmt, BootPrefs.snapshot.frostLevelPct)
                textSize = 14f
                setTextColor(LucentSurfaces.snapshot(this@PixelLabActivity).ink)
                FontHelper.applySelected(this)
            }
            val frostBar = LucentSlider(this).apply {
                minValue = 0
                maxValue = 100
                value = BootPrefs.snapshot.frostLevelPct.coerceIn(0, 100)
                contentDescription = getString(R.string.nt_customize_frost_fmt, BootPrefs.snapshot.frostLevelPct)
                valueFormatter = { "$it%" }
                onValueChanged = { p, fromUser ->
                    frostLbl.text = getString(R.string.nt_customize_frost_fmt, p)
                    if (fromUser) {
                        LauncherDataStore.setFrostPct(this@PixelLabActivity, p)
                        AccentTheme.notifyThemeChanged()
                    }
                }
            }
            frostBox.addView(frostLbl)
            frostBox.addView(frostBar)
            card.addView(frostBox)

            val tintRow = SettingsUi.switchRow(
                card,
                getString(R.string.nt_pixel_lab_wallpaper_tint),
                "Subtle wallpaper hue harmonization for themed icons",
                BootPrefs.snapshot.wallpaperTintIcons
            ) { checked ->
                LauncherDataStore.setWallpaperTintIcons(this, checked)
                NothingIconLogic.refreshAll(this)
            }

            SettingsUi.actionRow(
                card,
                getString(R.string.nt_setting_widget_surfaces),
                "Override Paper, Obsidian, or Lucent per widget"
            ) {
                track(CustomizeSheet.showWidgetSurfacesSheet(this) { AccentTheme.notifyThemeChanged() })
            }

            val layouts = FolderArchitect.Layout.entries
            val folderRow = SettingsUi.actionRow(
                card,
                "Folder Architect",
                FolderArchitect.Layout.fromName(prefs.folderLayoutName).label
            ) {
                val cur = layouts.indexOf(FolderArchitect.Layout.fromName(prefs.folderLayoutName)).coerceAtLeast(0)
                pickChoice("Folder Architect layout", layouts.map { it.label }, cur) { idx ->
                    val picked = layouts[idx]
                    prefs.folderLayoutName = picked.name
                    AccentTheme.notifyThemeChanged()
                    Toast.makeText(this, getString(R.string.nt_pixel_lab_folder_fmt, picked.label), Toast.LENGTH_SHORT).show()
                }
            }
            refreshers += {
                frostBar.value = BootPrefs.snapshot.frostLevelPct.coerceIn(0, 100)
                frostLbl.text = getString(R.string.nt_customize_frost_fmt, BootPrefs.snapshot.frostLevelPct)
                frostLbl.setTextColor(LucentSurfaces.snapshot(this).ink)
                frostBar.invalidate()
                tintRow.setChecked(BootPrefs.snapshot.wallpaperTintIcons, animate = false, notify = false)
                folderRow.rowSubtitle.text = FolderArchitect.Layout.fromName(prefs.folderLayoutName).label
            }
        }

        // 4. Standby, Mindful & Focus
        SettingsUi.section(col, "Standby & Focus", accentColor())
        SettingsUi.card(col).also { card ->
            SettingsUi.actionRow(card, getString(R.string.nt_standby_hud_pill), "Full-screen ambient desk clock & media stage") {
                DeskHudActivity.launch(this)
            }
            SettingsUi.actionRow(card, getString(R.string.nt_setting_dream), "Configure Android screen saver / StandBy") {
                Intents.openDreamSettings(this)
            }
            val awakeRow = SettingsUi.switchRow(card, getString(R.string.nt_desk_keep_awake), null, prefs.deskKeepAwake) {
                prefs.deskKeepAwake = it
            }
            val secRow = SettingsUi.switchRow(card, getString(R.string.setting_seconds), null, prefs.showSeconds) {
                prefs.showSeconds = it
            }
            val focusRow = SettingsUi.switchRow(card, getString(R.string.nt_setting_focus_mode), "Calm monochrome home state", prefs.focusMode) {
                prefs.focusMode = it
                AccentTheme.notifyThemeChanged()
            }
            val autoSoundRow = SettingsUi.switchRow(card, getString(R.string.nt_setting_focus_auto_sound), null, prefs.focusAutoSound) {
                prefs.focusAutoSound = it
            }
            val pauseRow = SettingsUi.switchRow(card, getString(R.string.nt_setting_mindful_pause), "Pause prompt before distracting apps", prefs.mindfulPauseEnabled) {
                prefs.mindfulPauseEnabled = it
            }
            val durations = listOf(3, 5, 8)
            val durRow = SettingsUi.choiceRow(
                card,
                getString(R.string.nt_setting_mindful_seconds),
                null,
                durations.map { "${it}s" },
                durations.indexOf(prefs.mindfulPauseSeconds).coerceAtLeast(0)
            ) { prefs.mindfulPauseSeconds = durations[it] }
            SettingsUi.actionRow(card, getString(R.string.nt_setting_mindful_apps), "Choose apps that show a pause prompt") {
                track(MindfulPauseManager.showAppsPickerSheet(this) { refreshAll() })
            }
            val intentRow = SettingsUi.actionRow(
                card,
                getString(R.string.nt_setting_daily_intention),
                prefs.dailyIntention.ifBlank { getString(R.string.nt_intention_empty) }
            ) {
                track(Sheets.showTextInput(this, getString(R.string.nt_setting_daily_intention), "Today's focus line", prefs.dailyIntention) { v ->
                    prefs.dailyIntention = v.trim()
                    refreshAll()
                })
            }
            val modeRow = SettingsUi.actionRow(
                card,
                getString(R.string.nt_setting_home_mode),
                FocusModes.effectiveLabel(this, prefs)
            ) {
                track(MindfulPauseManager.showModeSheet(this) { refreshAll() })
            }
            val zoneIds = listOf(
                "America/New_York", "America/Los_Angeles", "Europe/London",
                "Europe/Paris", "Asia/Kolkata", "Asia/Tokyo", "Asia/Singapore",
                "Australia/Sydney", "UTC"
            )
            val zoneRow = SettingsUi.actionRow(
                card,
                getString(R.string.nt_setting_world_zone),
                prefs.worldClockZoneId.substringAfterLast('/').replace('_', ' ')
            ) {
                val cur = zoneIds.indexOf(prefs.worldClockZoneId).coerceAtLeast(0)
                pickChoice(getString(R.string.nt_setting_world_zone), zoneIds.map { id ->
                    val tz = TimeZone.getTimeZone(id)
                    id.substringAfterLast('/').replace('_', ' ') + " (" + tz.id + ")"
                }, cur) { prefs.worldClockZoneId = zoneIds[it] }
            }
            val habitRow = SettingsUi.actionRow(
                card,
                getString(R.string.nt_setting_habit_title),
                prefs.habitTitle.ifBlank { "Daily habit" }
            ) {
                track(Sheets.showTextInput(this, getString(R.string.nt_setting_habit_title), "Habit label", prefs.habitTitle) { v ->
                    prefs.habitTitle = v.trim()
                    refreshAll()
                })
            }
            refreshers += {
                awakeRow.setChecked(prefs.deskKeepAwake, animate = false, notify = false)
                secRow.setChecked(prefs.showSeconds, animate = false, notify = false)
                focusRow.setChecked(prefs.focusMode, animate = false, notify = false)
                autoSoundRow.setChecked(prefs.focusAutoSound, animate = false, notify = false)
                pauseRow.setChecked(prefs.mindfulPauseEnabled, animate = false, notify = false)
                @Suppress("UNCHECKED_CAST")
                (durRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(durations.indexOf(prefs.mindfulPauseSeconds).coerceAtLeast(0))
                intentRow.rowSubtitle.text = prefs.dailyIntention.ifBlank { getString(R.string.nt_intention_empty) }
                modeRow.rowSubtitle.text = FocusModes.effectiveLabel(this, prefs)
                zoneRow.rowSubtitle.text = prefs.worldClockZoneId.substringAfterLast('/').replace('_', ' ')
                habitRow.rowSubtitle.text = prefs.habitTitle.ifBlank { "Daily habit" }
            }
        }

        // 5. Performance & Tactile Audio
        SettingsUi.section(col, "Performance & Sound", accentColor())
        SettingsUi.card(col).also { card ->
            val tiers = listOf(
                NothingPrefs.VisualQuality.AUTO,
                NothingPrefs.VisualQuality.LITE,
                NothingPrefs.VisualQuality.FULL
            )
            val tierRow = SettingsUi.choiceRow(
                card,
                getString(R.string.setting_quality),
                "Active tier: ${VisualTier.current(this).name}",
                listOf("Auto", "Lite", "Full"),
                tiers.indexOf(prefs.visualQuality).coerceAtLeast(0)
            ) {
                prefs.visualQuality = tiers[it]
                VisualTier.invalidate()
                AccentTheme.notifyThemeChanged()
                refreshAll()
            }
            val ecoRow = SettingsUi.switchRow(card, getString(R.string.nt_setting_ultra_eco), "Pause ambient motion & audio cues", prefs.ultraEcoMode) {
                prefs.ultraEcoMode = it
                VisualTier.invalidate()
                AccentTheme.notifyThemeChanged()
                refreshAll()
            }
            val nightDimRow = SettingsUi.switchRow(card, getString(R.string.nt_setting_night_dim), "Subtly dim dots overnight", prefs.nightDimDots) {
                prefs.nightDimDots = it
            }
            val soundRow = SettingsUi.switchRow(
                card,
                getString(R.string.nt_setting_tactile_sound),
                "Optional subtle mechanical clicks (off by default)",
                prefs.tactileSound
            ) { prefs.tactileSound = it }
            val visualBlurRow = SettingsUi.switchRow(
                card,
                getString(R.string.nt_setting_visual_blur),
                getString(R.string.nt_setting_visual_blur_sub),
                com.nothinglauncher.core.data.BootPrefs.snapshot.visualBlurEnabled
            ) {
                com.nothinglauncher.core.data.LauncherDataStore.setVisualBlurEnabled(this, it)
                AccentTheme.notifyThemeChanged()
                refreshAll()
            }
            val animBlurRow = SettingsUi.switchRow(
                card,
                getString(R.string.nt_setting_animation_blur),
                getString(R.string.nt_setting_animation_blur_sub),
                com.nothinglauncher.core.data.BootPrefs.snapshot.animationBlurEnabled
            ) {
                com.nothinglauncher.core.data.LauncherDataStore.setAnimationBlurEnabled(this, it)
                AccentTheme.notifyThemeChanged()
                refreshAll()
            }
            SettingsUi.actionRow(card, getString(R.string.nt_setting_sound_preview), "Play soft acoustic preview") {
                TactileEngine.play(this, TactileEngine.Cue.FOCUS_BELL, previewForce = true)
            }
            refreshers += {
                @Suppress("UNCHECKED_CAST")
                (tierRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(tiers.indexOf(prefs.visualQuality).coerceAtLeast(0))
                tierRow.rowSubtitle.text = "Active tier: ${VisualTier.current(this).name}"
                ecoRow.setChecked(prefs.ultraEcoMode, animate = false, notify = false)
                nightDimRow.setChecked(prefs.nightDimDots, animate = false, notify = false)
                soundRow.setChecked(prefs.tactileSound, animate = false, notify = false)
                val bootSnap = com.nothinglauncher.core.data.BootPrefs.snapshot
                visualBlurRow.setChecked(bootSnap.visualBlurEnabled, animate = false, notify = false)
                animBlurRow.setChecked(bootSnap.animationBlurEnabled, animate = false, notify = false)
                animBlurRow.isEnabled = bootSnap.visualBlurEnabled
                animBlurRow.alpha = if (bootSnap.visualBlurEnabled) 1f else 0.5f
            }
        }

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(col)
        }
        rootScroll = scroll
        NothingThemeHost.applyBackdrop(scroll, useDotGrid = true)
        setContentView(scroll)
        FontHelper.applyRecursivePreservingWeight(col)

        stateSub = NothingThemeHost.bindLive {
            runOnUiThread {
                val next = LucentSurfaces.snapshot(this)
                if (next.isDark != lastDark || next.isAmoled != lastAmoled) {
                    recreate()
                } else {
                    NothingThemeHost.applySystemBars(this, next)
                    rootScroll?.let { NothingThemeHost.applyBackdrop(it, useDotGrid = true) }
                    rootCol?.let { FontHelper.applyRecursivePreservingWeight(it) }
                    refreshAll()
                }
            }
        }

        // Optional deep-link jump from Spotlight Search / Settings.
        intent?.getStringExtra("highlight_section")?.takeIf { it.isNotBlank() }?.let { query ->
            scroll.post {
                val target = findTextViewContaining(col, query)
                if (target != null) scroll.smoothScrollTo(0, (target.top - dp(24)).coerceAtLeast(0))
            }
        }
    }

    private fun findTextViewContaining(root: View, q: String): View? {
        if (root is TextView && root.text?.toString()?.contains(q, ignoreCase = true) == true) return root
        if (root is ViewGroup) {
            for (i in 0 until root.childCount) {
                findTextViewContaining(root.getChildAt(i), q)?.let { return it }
            }
        }
        return null
    }

    override fun onResume() {
        super.onResume()
        val snap = LucentSurfaces.snapshot(this)
        if (snap.isDark != lastDark || snap.isAmoled != lastAmoled) {
            recreate()
            return
        }
        NothingThemeHost.applySystemBars(this, snap)
        rootScroll?.let { NothingThemeHost.applyBackdrop(it, useDotGrid = true) }
        refreshAll()
    }

    override fun onDestroy() {
        stateSub?.unsubscribe()
        stateSub = null
        runCatching { if (dialog?.isShowing == true) dialog?.dismiss() }
        dialog = null
        super.onDestroy()
    }
}
