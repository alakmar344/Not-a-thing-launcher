package com.nothinglauncher.settings

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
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
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.HctColorEngine
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.feature.debloat.DeclutterActivity
import com.nothinglauncher.icons.NothingIconLogic

/**
 * Tier-3 **Pixel Lab** ("every single pixel at the last" — progressive disclosure).
 *
 * Clean defaults come first in Onboarding & Settings; power-user controls live here in one
 * structured place instead of scattered across menus:
 * - Look preset (`Classic` / `Lucent` / `Adaptive`) + Frost/Readability slider (`0%–100%`)
 * - Font selector (`Geist Sans` default / `Plus Jakarta Sans` / `Space Grotesk`)
 * - Android 17 QPR2 HCT Hue (`0°–360°`) & Intensity (`0%–100%`) sliders with live AA readout
 * - Wallpaper-tinted icons (`v3-` theme refresh)
 * - One UI 9.5 Folder Architect layout selector (`Grid` / `Max XL` / `Arc` / `Radial` / `Hero` / `Stack`)
 * - Optional Pip Companion toggle (OFF by default in clean presets)
 * - Shortcuts to Clean & Declutter, Backup/QR Studio, and stock Launcher3 advanced settings
 */
class PixelLabActivity : AppCompatActivity() {

    private val prefs by lazy { NothingPrefs.get(this) }

    private val isDark: Boolean
        get() = when (BootPrefs.snapshot.themeMode) {
            BootPrefs.ThemeMode.DARK, BootPrefs.ThemeMode.BLACK -> true
            BootPrefs.ThemeMode.LIGHT -> false
            BootPrefs.ThemeMode.SYSTEM ->
                (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                    android.content.res.Configuration.UI_MODE_NIGHT_YES
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val dark = isDark
        val bg = if (dark) DesignTokens.OBSIDIAN_SURFACE else DesignTokens.PAPER_SURFACE
        val cardBg = if (dark) 0xFF1A1D24.toInt() else Color.WHITE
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
            text = "← Settings"
            setTextColor(ink)
            setOnClickListener { finish() }
        })
        col.addView(nav)

        col.addView(TextView(this).apply {
            text = "Pixel Lab"
            textSize = 28f
            setTextColor(ink)
            FontHelper.applySelected(this)
            setPadding(dp(4), dp(4), dp(4), dp(2))
        })
        col.addView(TextView(this).apply {
            text = "Tune every visual detail — surfaces, typography, HCT hue, folders & tools."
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
                setOnClickListener {
                    BootPrefs.update(this@PixelLabActivity) { s -> s.copy(lookPreset = preset) }
                    SpringMotion.pulseScale(it, 0.94f)
                    AccentTheme.notifyThemeChanged()
                }
            })
        }
        frostCard.addView(rowLabel("Look Preset", "Translucent satin over wallpaper — zero fake icon blur"))
        frostCard.addView(lookGroup)

        val frostLabel = rowLabel("Frost / Readability: ${BootPrefs.snapshot.frostLevelPct}%")
        frostLabel.setPadding(0, dp(10), 0, 0)
        frostCard.addView(frostLabel)
        frostCard.addView(Slider(this).apply {
            valueFrom = 0f
            valueTo = 100f
            stepSize = 5f
            value = BootPrefs.snapshot.frostLevelPct.toFloat()
            addOnChangeListener { _, value, fromUser ->
                val pct = value.toInt()
                frostLabel.text = "Frost / Readability: $pct%"
                if (fromUser) {
                    BootPrefs.update(this@PixelLabActivity) { s -> s.copy(frostLevelPct = pct) }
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
                setOnClickListener {
                    BootPrefs.update(this@PixelLabActivity) { s -> s.copy(fontFamily = fam) }
                    FontHelper.resolveTypeface(this@PixelLabActivity, fam)?.let { tf ->
                        Toast.makeText(this@PixelLabActivity, "$label selected", Toast.LENGTH_SHORT).show()
                        (it as TextView).typeface = tf
                    }
                }
            })
        }
        fontCard.addView(fontGroup)
        col.addView(fontCard)

        // 3. HCT Hue & Intensity (Android 17 QPR2 style)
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
            hueReadout.text = "${HctColorEngine.describeHue(h)} · $intensity% · AA ${"%.1f".format(ratio)}:1"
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
                    BootPrefs.update(this@PixelLabActivity) { s -> s.copy(accentHueDeg = v) }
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
                    BootPrefs.update(this@PixelLabActivity) { s -> s.copy(accentHueDeg = h, accentIntensityPct = pct) }
                    updateSwatch(h, pct)
                    AccentTheme.notifyThemeChanged()
                }
            }
        })
        hueCard.addView(MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            text = "Reset to preset palette"
            setTextColor(secondary)
            setOnClickListener {
                BootPrefs.update(this@PixelLabActivity) { s -> s.copy(accentHueDeg = -1f) }
                hueReadout.text = "Using preset palette"
                AccentTheme.notifyThemeChanged()
            }
        })
        col.addView(hueCard)

        // 4. Icons, Folders & Optional Pip
        col.addView(sectionHeader("Icons, Folders & Companion"))
        val extraCard = makeCard()
        extraCard.addView(MaterialSwitch(this).apply {
            text = "Wallpaper-tinted icons (v3 theme)"
            textOn = ""
            textOff = ""
            showText = false
            textSize = 14f
            setTextColor(ink)
            isChecked = BootPrefs.snapshot.wallpaperTintIcons
            setOnCheckedChangeListener { _, checked ->
                BootPrefs.update(this@PixelLabActivity) { s -> s.copy(wallpaperTintIcons = checked) }
                NothingIconLogic.refreshAll(this@PixelLabActivity)
            }
        })
        extraCard.addView(MaterialSwitch(this).apply {
            text = "Show Pip Companion (optional)"
            textOn = ""
            textOff = ""
            showText = false
            textSize = 14f
            setTextColor(ink)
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
                setOnClickListener {
                    prefs.folderLayoutName = id
                    Toast.makeText(this@PixelLabActivity, "Folder layout: $title", Toast.LENGTH_SHORT).show()
                }
            })
        }
        extraCard.addView(folderGroup)
        col.addView(extraCard)

        // 5. Tools & Diagnostics
        col.addView(sectionHeader("Tools & Diagnostics"))
        val toolsCard = makeCard()
        toolsCard.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Clean & Declutter Apps"
            setOnClickListener { startActivity(Intent(this@PixelLabActivity, DeclutterActivity::class.java)) }
        })
        toolsCard.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Export Encrypted Backup"
            setOnClickListener { SetupBackupManager.launchExport(this@PixelLabActivity) }
        })
        toolsCard.addView(MaterialButton(this, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
            text = "Import Backup / Preset"
            setOnClickListener { SetupBackupManager.launchImport(this@PixelLabActivity) }
        })
        toolsCard.addView(MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            text = "Stock Launcher3 Home Settings ›"
            setTextColor(secondary)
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
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (SetupBackupManager.handleActivityResult(this, requestCode, resultCode, data) { recreate() }) return
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
    }
}
