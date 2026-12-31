package com.nothinglauncher.settings

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.SetupBackupManager
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.LauncherDataStore
import com.nothinglauncher.core.data.NothingDatabase
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.HctColorEngine
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.feature.debloat.DeclutterActivity
import com.nothinglauncher.feature.space.CollectorStore
import com.nothinglauncher.icons.NothingIconLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Tier-3 **Pixel Lab** ("every single pixel at the last" — progressive disclosure).
 *
 * Writes reactively through [LauncherDataStore] (which mirrors frame-1 flags to [BootPrefs]),
 * manages offline **Collector** stickers via `PickVisualMedia`, updates typography across the
 * full view tree live, and notifies Home/Widgets/Folders immediately.
 */
class PixelLabActivity : AppCompatActivity() {

    private val prefs by lazy { NothingPrefs.get(this) }
    private var rootCol: LinearLayout? = null
    private var collectorStatusView: TextView? = null

    private val pickCollectorMedia = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch {
            val saved = CollectorStore.importFromUri(this@PixelLabActivity, uri, label = "Sticker")
            if (isFinishing || isDestroyed) return@launch
            if (saved != null) {
                com.nothinglauncher.widgets.CollectorWidget.invalidateCache()
                Toast.makeText(this@PixelLabActivity, R.string.nt_pixel_lab_sticker_added, Toast.LENGTH_SHORT).show()
                AccentTheme.notifyThemeChanged()
                refreshCollectorStatus()
            } else {
                Toast.makeText(this@PixelLabActivity, R.string.nt_pixel_lab_sticker_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    private val isDark: Boolean
        get() = when (BootPrefs.snapshot.themeMode) {
            BootPrefs.ThemeMode.DARK, BootPrefs.ThemeMode.BLACK -> true
            BootPrefs.ThemeMode.LIGHT -> false
            BootPrefs.ThemeMode.SYSTEM ->
                (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        delegate.localNightMode = when (BootPrefs.snapshot.themeMode) {
            BootPrefs.ThemeMode.DARK, BootPrefs.ThemeMode.BLACK -> AppCompatDelegate.MODE_NIGHT_YES
            BootPrefs.ThemeMode.LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            BootPrefs.ThemeMode.SYSTEM -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val dark = isDark
        val bg = if (dark) DesignTokens.OBSIDIAN_SURFACE else DesignTokens.PAPER_SURFACE
        val ink = if (dark) DesignTokens.OBSIDIAN_INK else DesignTokens.PAPER_INK
        val secondary = if (dark) 0xFF9EA4B2.toInt() else 0xFF545A68.toInt()
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !dark
            isAppearanceLightNavigationBars = !dark
        }

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(14), dp(20), dp(32))
        }
        rootCol = col
        ViewCompat.setOnApplyWindowInsetsListener(col) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(top = dp(14) + bars.top, bottom = dp(32) + bars.bottom)
            insets
        }

        fun makeCard(): LinearLayout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = LucentSurfaceDrawable(
                cornerRadiusPx = 20f * d,
                darkMode = dark,
                density = d,
                frostPct = BootPrefs.snapshot.frostLevelPct,
                look = LucentSurfaceDrawable.Look.LUCENT,
            )
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }

        fun sectionHeader(text: String): TextView = TextView(this).apply {
            this.text = text.uppercase()
            textSize = 11f
            letterSpacing = 0.08f
            setTextColor(secondary)
            FontHelper.applySelected(this)
            setPadding(dp(4), dp(10), dp(4), dp(6))
        }

        fun rowLabel(title: String, sub: String? = null): TextView = TextView(this).apply {
            text = if (sub != null) "$title\n$sub" else title
            textSize = 14f
            setTextColor(ink)
            FontHelper.applySelected(this)
        }

        // Top nav
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        nav.addView(MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            setText(R.string.nt_pixel_lab_back)
            setTextColor(ink)
            FontHelper.applySelected(this)
            setOnClickListener { finish() }
        })
        col.addView(nav)

        col.addView(TextView(this).apply {
            setText(R.string.nt_pixel_lab_title)
            textSize = 28f
            setTextColor(ink)
            FontHelper.applySelected(this)
            setPadding(dp(4), dp(4), dp(4), dp(2))
        })
        col.addView(TextView(this).apply {
            setText(R.string.nt_pixel_lab_intro)
            textSize = 13f
            setTextColor(secondary)
            FontHelper.applySelected(this)
            setPadding(dp(4), 0, dp(4), dp(12))
        })

        // 1. Surface & Lucent Frost
        col.addView(sectionHeader("Lucent Surface & Frost"))
        val frostCard = makeCard()
        val lookGroup = ChipGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val currentLook = BootPrefs.snapshot.lookPreset
        BootPrefs.LookPreset.entries.forEach { preset ->
            lookGroup.addView(Chip(this).apply {
                text = preset.id.replaceFirstChar { it.uppercase() }
                isCheckable = true
                isChecked = preset == currentLook
                FontHelper.applySelected(this)
                setOnClickListener {
                    LauncherDataStore.setLookPreset(this@PixelLabActivity, preset)
                    SpringMotion.pulseScale(it, 0.94f)
                    AccentTheme.notifyThemeChanged()
                }
            })
        }
        frostCard.addView(rowLabel("Look Preset", "Translucent satin over wallpaper — zero fake icon blur"))
        frostCard.addView(lookGroup)

        val frostLabel = rowLabel(getString(R.string.nt_customize_frost_fmt, BootPrefs.snapshot.frostLevelPct))
        frostLabel.setPadding(0, dp(10), 0, 0)
        frostCard.addView(frostLabel)
        frostCard.addView(Slider(this).apply {
            valueFrom = 0f
            valueTo = 100f
            stepSize = 5f
            value = BootPrefs.snapshot.frostLevelPct.toFloat()
            addOnChangeListener { _, value, fromUser ->
                val pct = value.toInt()
                frostLabel.text = getString(R.string.nt_customize_frost_fmt, pct)
                if (fromUser) {
                    LauncherDataStore.setFrostPct(this@PixelLabActivity, pct)
                    AccentTheme.notifyThemeChanged()
                }
            }
        })
        col.addView(frostCard)

        // 2. Typography
        col.addView(sectionHeader("Typography"))
        val fontCard = makeCard()
        val fontGroup = ChipGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        val curFont = BootPrefs.snapshot.fontFamily
        listOf(
            BootPrefs.FontFamily.GEIST to "Geist (Default)",
            BootPrefs.FontFamily.PLUS_JAKARTA to "Plus Jakarta",
            BootPrefs.FontFamily.SPACE_GROTESK to "Space Grotesk",
        ).forEach { (fam, label) ->
            fontGroup.addView(Chip(this).apply {
                text = label
                isCheckable = true
                isChecked = fam == curFont
                FontHelper.applySelected(this)
                setOnClickListener {
                    LauncherDataStore.setFontFamily(this@PixelLabActivity, fam)
                    rootCol?.let { applyFontRecursive(it) }
                    AccentTheme.notifyThemeChanged()
                    Toast.makeText(this@PixelLabActivity, getString(R.string.nt_pixel_lab_font_selected_fmt, label), Toast.LENGTH_SHORT).show()
                }
            })
        }
        fontCard.addView(fontGroup)
        col.addView(fontCard)

        // 3. Hue & Intensity (WCAG AA)
        col.addView(sectionHeader("Color Hue & Intensity (WCAG AA)"))
        val hueCard = makeCard()
        val swatchPreview = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(24)).apply {
                bottomMargin = dp(8)
            }
        }
        val curHue = if (BootPrefs.snapshot.accentHueDeg >= 0f) BootPrefs.snapshot.accentHueDeg else 218f
        val curInt = BootPrefs.snapshot.accentIntensityPct
        val hueReadout = rowLabel(
            if (BootPrefs.snapshot.accentHueDeg >= 0f) {
                "Custom Hue: ${HctColorEngine.describeHue(curHue)} · Intensity $curInt%"
            } else {
                "Using preset palette (move slider to customize)"
            }
        )
        fun updateSwatch(h: Float, intensity: Int) {
            val scheme = HctColorEngine.derive(h, intensity)
            val color = if (dark) scheme.accentDark else scheme.accentLight
            val surface = if (dark) DesignTokens.OBSIDIAN_SURFACE else DesignTokens.PAPER_SURFACE
            val ratio = DesignTokens.contrastRatio(color, surface)
            swatchPreview.background = GradientDrawable().apply {
                cornerRadius = 12f * d
                setColor(color)
            }
            hueReadout.text = getString(R.string.nt_pixel_lab_hue_readout_fmt, HctColorEngine.describeHue(h), intensity, ratio)
        }
        updateSwatch(curHue, curInt)
        hueCard.addView(swatchPreview)
        hueCard.addView(hueReadout)
        hueCard.addView(Slider(this).apply {
            valueFrom = 0f
            valueTo = 359f
            stepSize = 1f
            value = curHue.coerceIn(0f, 359f)
            addOnChangeListener { _, v, fromUser ->
                if (fromUser) {
                    val i = BootPrefs.snapshot.accentIntensityPct
                    LauncherDataStore.setAccentHue(this@PixelLabActivity, v, i)
                    updateSwatch(v, i)
                    AccentTheme.notifyThemeChanged()
                }
            }
        })
        hueCard.addView(Slider(this).apply {
            valueFrom = 0f
            valueTo = 100f
            stepSize = 5f
            value = curInt.toFloat()
            addOnChangeListener { _, v, fromUser ->
                val pct = v.toInt()
                if (fromUser) {
                    val h = if (BootPrefs.snapshot.accentHueDeg >= 0f) BootPrefs.snapshot.accentHueDeg else curHue
                    LauncherDataStore.setAccentHue(this@PixelLabActivity, h, pct)
                    updateSwatch(h, pct)
                    AccentTheme.notifyThemeChanged()
                }
            }
        })
        hueCard.addView(MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            setText(R.string.nt_pixel_lab_hue_reset)
            setTextColor(secondary)
            FontHelper.applySelected(this)
            setOnClickListener {
                LauncherDataStore.setAccentHue(this@PixelLabActivity, -1f, BootPrefs.DEFAULT_INTENSITY_PCT)
                hueReadout.setText(R.string.nt_pixel_lab_hue_preset)
                AccentTheme.notifyThemeChanged()
            }
        })
        col.addView(hueCard)

        // 4. Icons, Folders & Optional Pip
        col.addView(sectionHeader("Icons, Folders & Companion"))
        val extraCard = makeCard()
        extraCard.addView(MaterialSwitch(this).apply {
            setText(R.string.nt_pixel_lab_wallpaper_tint)
            textOn = ""
            textOff = ""
            showText = false
            textSize = 14f
            setTextColor(ink)
            FontHelper.applySelected(this)
            isChecked = BootPrefs.snapshot.wallpaperTintIcons
            setOnCheckedChangeListener { _, checked ->
                LauncherDataStore.setWallpaperTintIcons(this@PixelLabActivity, checked)
                NothingIconLogic.refreshAll(this@PixelLabActivity)
            }
        })
        extraCard.addView(MaterialSwitch(this).apply {
            setText(R.string.nt_pixel_lab_show_pip)
            textOn = ""
            textOff = ""
            showText = false
            textSize = 14f
            setTextColor(ink)
            FontHelper.applySelected(this)
            isChecked = prefs.showMascot
            setOnCheckedChangeListener { _, checked ->
                prefs.showMascot = checked
                AccentTheme.notifyThemeChanged()
            }
        })
        val folderLabel = rowLabel("Folder Architect Layout (One UI 9.5)")
        folderLabel.setPadding(0, dp(10), 0, dp(4))
        extraCard.addView(folderLabel)
        val folderLayouts = listOf("GRID" to "Grid", "MAX_XL" to "Max XL", "ARC" to "Arc", "RADIAL" to "Radial", "HERO" to "Hero", "STACK" to "Stack")
        val curLayout = prefs.folderLayoutName
        val folderGroup = ChipGroup(this).apply {
            isSingleSelection = true
            isSelectionRequired = true
        }
        folderLayouts.forEach { (id, title) ->
            folderGroup.addView(Chip(this).apply {
                text = title
                isCheckable = true
                isChecked = id.equals(curLayout, ignoreCase = true)
                FontHelper.applySelected(this)
                setOnClickListener {
                    prefs.folderLayoutName = id
                    LauncherDataStore.editAsync(this@PixelLabActivity) { it[LauncherDataStore.Keys.FOLDER_LAYOUT] = id }
                    AccentTheme.notifyThemeChanged()
                    Toast.makeText(this@PixelLabActivity, getString(R.string.nt_pixel_lab_folder_fmt, title), Toast.LENGTH_SHORT).show()
                }
            })
        }
        extraCard.addView(folderGroup)
        col.addView(extraCard)

        // 5. Collector Sticker Shelf (offline PickVisualMedia, zero storage permission)
        col.addView(sectionHeader("Collector Shelf (Offline)"))
        val collectorCard = makeCard()
        collectorStatusView = rowLabel("Loading Collector shelf…").also { collectorCard.addView(it) }
        collectorCard.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(R.string.nt_collector_add)
            FontHelper.applySelected(this)
            setOnClickListener {
                pickCollectorMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        })
        collectorCard.addView(MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            setText(R.string.nt_collector_clear)
            setTextColor(secondary)
            FontHelper.applySelected(this)
            setOnClickListener {
                lifecycleScope.launch {
                    withContext(Dispatchers.IO) {
                        val dao = NothingDatabase.get(this@PixelLabActivity).collectorDao()
                        dao.getAll().forEach { CollectorStore.removeItem(this@PixelLabActivity, it) }
                    }
                    com.nothinglauncher.widgets.CollectorWidget.invalidateCache()
                    AccentTheme.notifyThemeChanged()
                    refreshCollectorStatus()
                }
            }
        })
        col.addView(collectorCard)

        // 6. Tools & Diagnostics
        col.addView(sectionHeader("Tools & Diagnostics"))
        val toolsCard = makeCard()
        toolsCard.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(R.string.nt_pixel_lab_declutter)
            FontHelper.applySelected(this)
            setOnClickListener { startActivity(Intent(this@PixelLabActivity, DeclutterActivity::class.java)) }
        })
        toolsCard.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(R.string.nt_pixel_lab_export_backup)
            FontHelper.applySelected(this)
            setOnClickListener { SetupBackupManager.launchExport(this@PixelLabActivity) }
        })
        toolsCard.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            setText(R.string.nt_pixel_lab_import_backup)
            FontHelper.applySelected(this)
            setOnClickListener { SetupBackupManager.launchImport(this@PixelLabActivity) }
        })
        toolsCard.addView(MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            setText(R.string.nt_pixel_lab_stock_settings)
            setTextColor(secondary)
            FontHelper.applySelected(this)
            setOnClickListener {
                runCatching {
                    startActivity(Intent(this@PixelLabActivity, com.android.launcher3.settings.SettingsActivity::class.java))
                }
            }
        })
        col.addView(toolsCard)

        setContentView(ScrollView(this).apply {
            setBackgroundColor(bg)
            addView(col)
        })
        refreshCollectorStatus()
    }

    private fun refreshCollectorStatus() {
        lifecycleScope.launch {
            val count = withContext(Dispatchers.IO) {
                runCatching { NothingDatabase.get(this@PixelLabActivity).collectorDao().getAll().size }.getOrDefault(0)
            }
            collectorStatusView?.text = if (count == 0) {
                getString(R.string.nt_widget_collector_empty)
            } else {
                getString(R.string.nt_widget_collector_count_fmt, count)
            }
        }
    }

    private fun applyFontRecursive(view: View) {
        if (view is TextView) FontHelper.applySelected(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) applyFontRecursive(view.getChildAt(i))
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (SetupBackupManager.handleActivityResult(this, requestCode, resultCode, data) { recreate() }) return
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
    }
}
