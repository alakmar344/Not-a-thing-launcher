package com.nothinglauncher.settings

import android.Manifest
import android.app.AppOpsManager
import android.app.Dialog
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.android.launcher3.InvariantDeviceProfile
import com.android.launcher3.LauncherFiles
import com.android.launcher3.LauncherPrefs
import com.nothinglauncher.AccentTheme
import com.nothinglauncher.BigScreenUi
import com.nothinglauncher.DotGridDrawable
import com.nothinglauncher.Intents
import com.nothinglauncher.LucentSurfaces
import com.nothinglauncher.MediaSessionRepository
import com.nothinglauncher.NothingLockAccessibilityService
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.SettingsUi
import com.nothinglauncher.SetupBackupManager
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.WeatherRepository
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.LauncherDataStore
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.databinding.ActivitySettingsBinding
import com.nothinglauncher.drawer.HiddenVaultSheet
import com.nothinglauncher.feature.debloat.DeclutterActivity
import com.nothinglauncher.feature.debloat.DeclutterBridge
import com.nothinglauncher.icons.IconPackManager
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.share.ShareSetupSheet

/**
 * Not a Thing v1.0 Preferences: strict **5-group** layout with zero duplication against
 * [PixelLabActivity].
 *
 * 1. Appearance (Surface, Look, Backdrop, Accent, Icons, Wallpaper)
 * 2. Home & Layout (Grid, Hide labels, Search pill, Lock layout, Rotation)
 * 3. Gestures & Drawer (Drawer mode, Swipe-down, Double-tap, Pinch)
 * 4. Tools & Privacy (Hidden Vault, Declutter, Deep Debloat, Share Poster, Backup)
 * 5. System (Default home, Permissions Hub, Stock Launcher3 Settings, About)
 * + Advanced footer -> Pixel Lab
 */
class NothingSettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val prefs by lazy { NothingPrefs.get(this) }
    private var dialog: Dialog? = null
    private var topScrimView: View? = null
    private var bottomScrimView: View? = null
    private val statusRefreshers = mutableListOf<() -> Unit>()

    override fun onCreate(savedInstanceState: Bundle?) {
        com.nothinglauncher.core.NothingThemeHost.syncLocalNightMode(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        Tactile.press(binding.backButton, 0.92f)
        binding.backButton.minimumWidth = (48 * resources.displayMetrics.density).toInt()
        binding.backButton.minimumHeight = (48 * resources.displayMetrics.density).toInt()
        binding.backButton.setOnClickListener {
            Tactile.tick(it)
            finish()
        }

        val density = resources.displayMetrics.density
        val column = binding.settingsColumn
        BigScreenUi.applyMaxWidth(column, 1040)
        val baseLeft = column.paddingLeft
        val baseRight = column.paddingRight
        val topScrim = View(this).also { topScrimView = it }
        val bottomScrim = View(this).also { bottomScrimView = it }
        binding.settingsRoot.addView(
            topScrim,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, Gravity.TOP)
        )
        binding.settingsRoot.addView(
            bottomScrim,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, Gravity.BOTTOM)
        )
        applySettingsBackdrop()
        ViewCompat.setOnApplyWindowInsetsListener(binding.settingsRoot) { _, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            column.updatePadding(
                left = baseLeft + bars.left,
                top = bars.top,
                right = baseRight + bars.right,
                bottom = bars.bottom + (32 * density).toInt()
            )
            topScrim.layoutParams = topScrim.layoutParams.apply { height = bars.top }
            bottomScrim.layoutParams = bottomScrim.layoutParams.apply { height = bars.bottom }
            insets
        }

        buildUnifiedSettings()
        if (savedInstanceState == null && VisualTier.effects(this).entranceMotion &&
            VisualTier.motionAllowed(this)
        ) {
            SettingsUi.playEntrance(binding.settingsList)
            if (binding.settingsListRight.isVisible) SettingsUi.playEntrance(binding.settingsListRight)
        }
    }

    override fun onResume() {
        super.onResume()
        com.nothinglauncher.core.NothingThemeHost.syncLocalNightMode(this)
        applySettingsBackdrop()
        refreshAll()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshAll()
    }

    override fun onDestroy() {
        runCatching { if (dialog?.isShowing == true) dialog?.dismiss() }
        dialog = null
        super.onDestroy()
    }

    private fun trackDialog(next: Dialog): Dialog {
        runCatching { if (dialog?.isShowing == true) dialog?.dismiss() }
        dialog = next
        return next
    }

    private fun refreshAll() {
        statusRefreshers.forEach { it() }
    }

    private fun accentColor(): Int = AccentTheme.accentColor(this)

    private fun pickChoice(title: String, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        trackDialog(Sheets.showChoice(this, title, labels, selected) { which ->
            onPick(which)
            refreshAll()
        })
    }

    private fun applySettingsBackdrop() {
        val snap = LucentSurfaces.snapshot(this)
        com.nothinglauncher.core.NothingThemeHost.applySystemBars(this, snap)
        val scrimColor = (snap.surface and 0x00FFFFFF) or 0xEC000000.toInt()
        topScrimView?.setBackgroundColor(scrimColor)
        bottomScrimView?.setBackgroundColor(scrimColor)
        binding.settingsRoot.background = if (prefs.background == NothingPrefs.Background.BLACK || snap.isAmoled) {
            android.graphics.drawable.ColorDrawable(com.nothinglauncher.core.design.DesignTokens.AMOLED_BLACK)
        } else {
            DotGridDrawable.forTier(this)
        }
        binding.settingsTitle.setTextColor(snap.ink)
        FontHelper.applySelected(binding.settingsTitle, FontHelper.Weight.SEMIBOLD)
    }

    private fun buildUnifiedSettings() {
        binding.settingsTitle.text = getString(R.string.nt_drawer_launcher_settings)
        FontHelper.applySelected(binding.settingsTitle, FontHelper.Weight.SEMIBOLD)
        binding.settingsSubtitle.isVisible = false
        statusRefreshers.clear()

        val left = binding.settingsList
        val right = binding.settingsListRight
        left.removeAllViews()
        right.removeAllViews()

        val isWide = BigScreenUi.isLargeScreen(this)
        binding.settingsColGap.isVisible = isWide
        right.isVisible = isWide
        val rightTarget = if (isWide) right else left

        val emptySearch = addSearchBar(left, right)

        // 1. Appearance (Unified Surface + Look + Frost + Backdrop + Corners + Density + Accent + Icons + One-Tap Studio)
        buildAppearanceGroup(left)
        // 2. Home & Layout
        buildHomeLayoutGroup(left)
        // 3. Gestures & Drawer
        buildGesturesDrawerGroup(rightTarget)
        // 4. Tools & Privacy
        buildToolsPrivacyGroup(rightTarget)
        // 5. System (+ Permissions Hub)
        buildSystemGroup(rightTarget)
        // Opt-in Advanced footer -> Pixel Lab (zero duplicates)
        addPixelLabFooter(rightTarget)

        emptySearch.isVisible = false
        refreshAll()
    }

    private fun addSearchBar(leftList: LinearLayout, rightList: LinearLayout): TextView {
        val d = resources.displayMetrics.density
        val snap = LucentSurfaces.snapshot(this)
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = LucentSurfaces.forPill(this@NothingSettingsActivity, snap.isDark, snap.pillRadiusPx)
            setPadding((14 * d).toInt(), (2 * d).toInt(), (4 * d).toInt(), (2 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * d).toInt() }
        }
        val searchBox = EditText(this).apply {
            setHint(R.string.nt_settings_search_hint)
            isSingleLine = true
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            background = null
            textSize = 14f
            setTextColor(snap.ink)
            setHintTextColor(snap.inkTertiary)
            setPadding(0, (10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt())
            FontHelper.applySelected(this)
        }
        val clearBtn = TextView(this).apply {
            text = "×"
            textSize = 18f
            gravity = Gravity.CENTER
            minWidth = (48 * d).toInt()
            minHeight = (48 * d).toInt()
            contentDescription = getString(R.string.nt_drawer_clear_search_cd)
            setTextColor(snap.inkSecondary)
            isVisible = false
            setOnClickListener { searchBox.setText("") }
        }
        val emptyView = TextView(this).apply {
            setText(R.string.nt_settings_no_matches)
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(snap.inkTertiary)
            setPadding(0, (28 * d).toInt(), 0, (28 * d).toInt())
            FontHelper.applySelected(this)
            isVisible = false
        }
        row.addView(searchBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(clearBtn)
        searchBox.addTextChangedListener(object : android.text.TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: android.text.Editable?) {
                val q = s?.toString().orEmpty().trim().lowercase()
                clearBtn.isVisible = q.isNotEmpty()
                filterSettingsColumns(q, leftList, rightList, row, emptyView)
            }
        })
        leftList.addView(row, 0)
        leftList.addView(emptyView)
        return emptyView
    }

    private fun filterSettingsColumns(
        query: String,
        left: LinearLayout,
        right: LinearLayout,
        searchBar: View,
        emptyView: TextView,
    ) {
        fun viewContainsText(v: View): Boolean {
            if (v is TextView && v.text?.toString()?.lowercase()?.contains(query) == true) return true
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) if (viewContainsText(v.getChildAt(i))) return true
            }
            return false
        }
        var anyMatch = false
        for (col in listOf(left, right)) {
            var i = 0
            while (i < col.childCount) {
                val child = col.getChildAt(i)
                if (child === searchBar || child === emptyView) {
                    i++
                    continue
                }
                if (query.isEmpty()) {
                    child.isVisible = true
                    i++
                    continue
                }
                // item_setting_section root is a LinearLayout tagged with its sectionDot view.
                val isSectionHeader = child.getTag(R.id.nt_view_holder_tag) != null
                val next = if (i + 1 < col.childCount) col.getChildAt(i + 1) else null
                if (isSectionHeader && next != null && next !== emptyView && next !== searchBar) {
                    val showPair = viewContainsText(child) || viewContainsText(next)
                    child.isVisible = showPair
                    next.isVisible = showPair
                    if (showPair) anyMatch = true
                    i += 2
                } else {
                    val hit = viewContainsText(child)
                    child.isVisible = hit
                    if (hit) anyMatch = true
                    i++
                }
            }
        }
        emptyView.isVisible = query.isNotEmpty() && !anyMatch
    }

    private fun buildAppearanceGroup(col: LinearLayout) {
        val header = SettingsUi.section(col, getString(R.string.nt_section_customize), accentColor())
        statusRefreshers += {
            (header.getTag(R.id.nt_view_holder_tag) as? View)?.background?.mutate()?.setTint(accentColor())
        }
        SettingsUi.card(col).also { card ->
            val surfaces = listOf(
                BootPrefs.ThemeMode.SYSTEM,
                BootPrefs.ThemeMode.LIGHT,
                BootPrefs.ThemeMode.DARK,
                BootPrefs.ThemeMode.BLACK
            )
            val surfaceRow = SettingsUi.choiceRow(
                card,
                getString(R.string.nt_customize_aesthetic),
                null,
                listOf("System", "Paper", "Obsidian", getString(R.string.nt_setting_surface_amoled)),
                surfaces.indexOf(BootPrefs.snapshot.themeMode).coerceAtLeast(0)
            ) { idx ->
                LauncherDataStore.setThemeMode(this, surfaces[idx])
                com.nothinglauncher.core.NothingThemeHost.syncLocalNightMode(this)
                applySettingsBackdrop()
                AccentTheme.notifyThemeChanged()
                recreate()
            }

            val looks = listOf(
                BootPrefs.LookPreset.CLASSIC,
                BootPrefs.LookPreset.LUCENT,
                BootPrefs.LookPreset.ADAPTIVE
            )
            val lookRow = SettingsUi.choiceRow(
                card,
                getString(R.string.nt_customize_look),
                null,
                listOf("Classic", "Lucent", "Adaptive"),
                looks.indexOf(BootPrefs.snapshot.lookPreset).coerceAtLeast(0)
            ) { idx ->
                LauncherDataStore.setLookPreset(this, looks[idx])
                AccentTheme.notifyThemeChanged()
            }

            val bgs = listOf(
                NothingPrefs.Background.WALLPAPER,
                NothingPrefs.Background.SILK,
                NothingPrefs.Background.DOTS,
                NothingPrefs.Background.BLACK
            )
            val bgRow = SettingsUi.choiceRow(
                card,
                getString(R.string.nt_customize_canvas),
                null,
                listOf("Wallpaper", "Silk", "Dots", "Solid"),
                bgs.indexOf(prefs.background).coerceAtLeast(0)
            ) { idx ->
                prefs.background = bgs[idx]
                applySettingsBackdrop()
                AccentTheme.notifyThemeChanged()
            }

            val corners = BootPrefs.CornerLanguage.entries
            val cornerRow = SettingsUi.choiceRow(
                card,
                getString(R.string.nt_setting_corner_language),
                getString(R.string.nt_setting_corner_language_sub),
                listOf(
                    getString(R.string.nt_corner_crisp),
                    getString(R.string.nt_corner_balanced),
                    getString(R.string.nt_corner_soft)
                ),
                corners.indexOf(BootPrefs.snapshot.cornerLanguage).coerceAtLeast(1)
            ) { idx ->
                LauncherDataStore.setCornerLanguage(this, corners[idx])
                AccentTheme.notifyThemeChanged()
            }

            val densities = BootPrefs.DensityMode.entries
            val densityRow = SettingsUi.choiceRow(
                card,
                getString(R.string.nt_setting_density),
                getString(R.string.nt_setting_density_sub),
                listOf(
                    getString(R.string.nt_density_compact),
                    getString(R.string.nt_density_standard),
                    getString(R.string.nt_density_airy)
                ),
                densities.indexOf(BootPrefs.snapshot.densityMode).coerceAtLeast(1)
            ) { idx ->
                LauncherDataStore.setDensityMode(this, densities[idx])
                AccentTheme.notifyThemeChanged()
            }

            val accentRow = SettingsUi.accentSwatchRow(
                card,
                getString(R.string.nt_setting_accent),
                {
                    if (BootPrefs.snapshot.accentHueDeg >= 0f) {
                        com.nothinglauncher.core.design.HctColorEngine.describeHue(BootPrefs.snapshot.accentHueDeg)
                    } else {
                        getString(prefs.accentPalette.labelRes)
                    }
                }
            ) {
                AccentTheme.notifyThemeChanged()
                refreshAll()
            }

            val iconStyles = listOf(
                NothingPrefs.IconStyle.COLOR,
                NothingPrefs.IconStyle.MONO,
                NothingPrefs.IconStyle.GLASS,
                NothingPrefs.IconStyle.DOTS
            )
            val iconRow = SettingsUi.choiceRow(
                card,
                getString(R.string.nt_setting_icon_style),
                null,
                listOf(
                    getString(R.string.nt_chip_pure),
                    getString(R.string.nt_chip_ink),
                    getString(R.string.nt_chip_glass),
                    getString(R.string.nt_chip_matrix)
                ),
                iconStyles.indexOf(prefs.iconStyle).coerceAtLeast(0)
            ) { idx ->
                NothingIconLogic.applyStyle(this, iconStyles[idx])
                AccentTheme.notifyThemeChanged()
            }
            val shapes = listOf(NothingPrefs.IconShape.SQUIRCLE, NothingPrefs.IconShape.CIRCLE)
            val shapeRow = SettingsUi.choiceRow(
                card,
                getString(R.string.nt_setting_icon_shape),
                null,
                listOf(getString(R.string.nt_shape_squircle), getString(R.string.nt_shape_circle)),
                shapes.indexOf(prefs.iconShape).coerceAtLeast(0)
            ) { idx ->
                NothingIconLogic.applyShape(this, shapes[idx])
                AccentTheme.notifyThemeChanged()
            }

            val presetsRow = SettingsUi.actionRow(
                card,
                getString(R.string.nt_theme_studio_title),
                "Obsidian Signal · Paper Studio · AMOLED Stealth · Adaptive Glass"
            ) {
                val presets = com.nothinglauncher.core.ThemePresets.ALL
                pickChoice(
                    getString(R.string.nt_theme_studio_title),
                    presets.map { getString(it.labelRes) },
                    -1
                ) { which ->
                    com.nothinglauncher.core.ThemePresets.apply(this, presets[which])
                    recreate()
                }
            }
            statusRefreshers += {
                @Suppress("UNCHECKED_CAST")
                (surfaceRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(surfaces.indexOf(BootPrefs.snapshot.themeMode).coerceAtLeast(0))
                @Suppress("UNCHECKED_CAST")
                (lookRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(looks.indexOf(BootPrefs.snapshot.lookPreset).coerceAtLeast(0))
                @Suppress("UNCHECKED_CAST")
                (bgRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(bgs.indexOf(prefs.background).coerceAtLeast(0))
                @Suppress("UNCHECKED_CAST")
                (cornerRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(corners.indexOf(BootPrefs.snapshot.cornerLanguage).coerceAtLeast(1))
                @Suppress("UNCHECKED_CAST")
                (densityRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(densities.indexOf(BootPrefs.snapshot.densityMode).coerceAtLeast(1))
                presetsRow.rowSubtitle.isVisible = true
            }

            val packRow = SettingsUi.actionRow(card, getString(R.string.nt_setting_icon_pack), currentPackLabel()) {
                val packs = IconPackManager.listInstalledPacks(this)
                val labels = listOf(getString(R.string.nt_icon_pack_system)) + packs.map { it.label }
                val cur = if (prefs.iconPackPackage.isEmpty()) 0
                else (packs.indexOfFirst { it.packageName == prefs.iconPackPackage } + 1).coerceAtLeast(0)
                pickChoice(getString(R.string.nt_setting_icon_pack), labels, cur) { which ->
                    prefs.iconPackPackage = if (which == 0) "" else packs[which - 1].packageName
                    NothingIconLogic.refreshAll(this)
                }
            }

            SettingsUi.actionRow(card, getString(R.string.nt_choose_wallpaper), null, trailingIcon = R.drawable.ic_wallpaper) {
                Intents.openWallpaperPicker(this)
            }

            statusRefreshers += {
                val hue = BootPrefs.snapshot.accentHueDeg
                accentRow.rowSubtitle.text = if (hue >= 0f) {
                    "Custom HCT (${hue.toInt()}°)"
                } else {
                    getString(prefs.accentPalette.labelRes)
                }
                @Suppress("UNCHECKED_CAST")
                (iconRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(iconStyles.indexOf(prefs.iconStyle).coerceAtLeast(0))
                @Suppress("UNCHECKED_CAST")
                (shapeRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(shapes.indexOf(prefs.iconShape).coerceAtLeast(0))
                packRow.rowSubtitle.text = currentPackLabel()
            }
        }
    }

    private fun buildHomeLayoutGroup(col: LinearLayout) {
        SettingsUi.section(col, getString(R.string.section_home), accentColor())
        SettingsUi.card(col).also { card ->
            val gridRow = SettingsUi.actionRow(card, getString(R.string.nt_setting_grid), currentGridLabel()) {
                val idp = InvariantDeviceProfile.INSTANCE.get(this)
                val opts = try {
                    idp.parseAllGridOptions(this).distinctBy { it.name }
                } catch (_: Throwable) {
                    emptyList()
                }
                if (opts.isEmpty()) return@actionRow
                val labels = opts.map { it.name.replace("_by_", " × ") }
                val cur = opts.indexOfFirst { it.name == "${idp.numColumns}_by_${idp.numRows}" }.coerceAtLeast(0)
                pickChoice(getString(R.string.nt_setting_grid), labels, cur) { which ->
                    idp.setCurrentGrid(opts[which].name)
                }
            }
            SettingsUi.switchRow(card, getString(R.string.nt_setting_hide_labels), null, prefs.hideHomeLabels) {
                prefs.hideHomeLabels = it
                AccentTheme.notifyThemeChanged()
            }
            SettingsUi.switchRow(card, getString(R.string.nt_setting_search_pill), null, prefs.showSearchPill) {
                prefs.showSearchPill = it
                AccentTheme.notifyThemeChanged()
            }
            SettingsUi.switchRow(card, getString(R.string.nt_setting_lock_home), null, prefs.lockHomeLayout) {
                prefs.lockHomeLayout = it
            }
            SettingsUi.switchRow(
                card,
                getString(R.string.nt_setting_rotation),
                null,
                LauncherPrefs.get(this).get(LauncherPrefs.ALLOW_ROTATION)
            ) {
                LauncherPrefs.get(this).put(LauncherPrefs.ALLOW_ROTATION, it)
            }
            statusRefreshers += {
                gridRow.rowSubtitle.text = currentGridLabel()
            }
        }
    }

    private fun buildGesturesDrawerGroup(col: LinearLayout) {
        SettingsUi.section(col, getString(R.string.nt_section_gestures), accentColor())
        SettingsUi.card(col).also { card ->
            val drawerModes = listOf(
                NothingPrefs.DrawerLayoutMode.GRID,
                NothingPrefs.DrawerLayoutMode.CATEGORIES,
                NothingPrefs.DrawerLayoutMode.LIST
            )
            val drawerRow = SettingsUi.choiceRow(
                card,
                getString(R.string.nt_setting_drawer_mode),
                null,
                listOf(
                    getString(R.string.drawer_mode_grid),
                    getString(R.string.drawer_mode_cats),
                    getString(R.string.drawer_mode_list)
                ),
                drawerModes.indexOf(prefs.drawerLayoutMode).coerceAtLeast(0)
            ) { prefs.drawerLayoutMode = drawerModes[it] }

            val actions = NothingPrefs.GestureAction.entries
            val actionLabels = actions.map { actionLabel(it) }
            val downRow = SettingsUi.actionRow(card, getString(R.string.nt_setting_gesture_down), actionLabel(prefs.swipeDownAction)) {
                pickChoice(getString(R.string.nt_setting_gesture_down), actionLabels, actions.indexOf(prefs.swipeDownAction).coerceAtLeast(0)) {
                    prefs.swipeDownAction = actions[it]
                }
            }
            val tapRow = SettingsUi.actionRow(card, getString(R.string.nt_setting_gesture_dtap), actionLabel(prefs.doubleTapAction)) {
                pickChoice(getString(R.string.nt_setting_gesture_dtap), actionLabels, actions.indexOf(prefs.doubleTapAction).coerceAtLeast(0)) {
                    prefs.doubleTapAction = actions[it]
                }
            }
            val pinchRow = SettingsUi.actionRow(card, getString(R.string.nt_setting_gesture_pinch), actionLabel(prefs.pinchAction)) {
                pickChoice(getString(R.string.nt_setting_gesture_pinch), actionLabels, actions.indexOf(prefs.pinchAction).coerceAtLeast(0)) {
                    prefs.pinchAction = actions[it]
                }
            }
            statusRefreshers += {
                @Suppress("UNCHECKED_CAST")
                (drawerRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(drawerModes.indexOf(prefs.drawerLayoutMode).coerceAtLeast(0))
                downRow.rowSubtitle.text = actionLabel(prefs.swipeDownAction)
                tapRow.rowSubtitle.text = actionLabel(prefs.doubleTapAction)
                pinchRow.rowSubtitle.text = actionLabel(prefs.pinchAction)
            }
        }
    }

    private fun buildToolsPrivacyGroup(col: LinearLayout) {
        SettingsUi.section(col, "Tools & Privacy", accentColor())
        SettingsUi.card(col).also { card ->
            SettingsUi.actionRow(card, getString(R.string.nt_setting_open_vault), null) {
                HiddenVaultSheet.openWithAuth(this) { refreshAll() }
            }
            SettingsUi.actionRow(card, getString(R.string.nt_setting_instant_declutter), getString(R.string.nt_setting_instant_declutter_sub)) {
                Intents.start(this, Intent(this, DeclutterActivity::class.java))
            }
            SettingsUi.actionRow(card, getString(R.string.nt_setting_deep_debloat), getString(R.string.nt_setting_deep_debloat_sub)) {
                DeclutterBridge.openDeepDebloat(this)
            }
            SettingsUi.actionRow(card, getString(R.string.nt_share_title), "Share poster & NT3 setup code") {
                ShareSetupSheet.show(this)
            }
            SettingsUi.actionRow(card, getString(R.string.nt_backup_export), null) {
                SetupBackupManager.launchExport(this)
            }
            SettingsUi.actionRow(card, getString(R.string.nt_backup_import), null) {
                SetupBackupManager.launchImport(this)
            }
        }
    }

    private fun buildSystemGroup(col: LinearLayout) {
        SettingsUi.section(col, getString(R.string.section_system), accentColor())
        SettingsUi.card(col).also { card ->
            val homeRow = SettingsUi.actionRow(
                card,
                getString(R.string.setting_default),
                getString(if (isDefaultHome()) R.string.setting_default_on else R.string.setting_default_off)
            ) {
                promptDefaultHome()
            }
            SettingsUi.actionRow(
                card,
                getString(R.string.setting_capabilities),
                "Notifications, lock screen, contacts, usage & weather city"
            ) {
                showPermissionsHubDialog()
            }
            SettingsUi.actionRow(card, getString(R.string.nt_setting_advanced), "Stock Launcher3 preferences") {
                runCatching { startActivity(Intent(this, com.android.launcher3.settings.SettingsActivity::class.java)) }
            }
            SettingsUi.infoRow(card, getString(R.string.setting_about), "Not a Thing Launcher v${appVersionName()}")
            statusRefreshers += {
                homeRow.rowSubtitle.text = getString(if (isDefaultHome()) R.string.setting_default_on else R.string.setting_default_off)
            }
        }
    }

    private fun addPixelLabFooter(col: LinearLayout) {
        SettingsUi.section(col, getString(R.string.nt_section_advanced), accentColor())
        SettingsUi.card(col).also { card ->
            SettingsUi.actionRow(
                card,
                getString(R.string.nt_pixel_lab_title),
                "Fonts, HCT accent, Frost, Folder Architect, Desk HUD, Focus & Sound"
            ) {
                Intents.start(this, Intent(this, PixelLabActivity::class.java))
            }
        }
    }

    private fun showPermissionsHubDialog() {
        val d = resources.displayMetrics.density
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((18 * d).toInt(), (18 * d).toInt(), (18 * d).toInt(), (24 * d).toInt())
        }
        container.addView(TextView(this).apply {
            setText(R.string.setting_capabilities)
            textSize = 18f
            setTextColor(getColor(R.color.text_primary))
            FontHelper.applySelected(this, FontHelper.Weight.SEMIBOLD)
            setPadding((4 * d).toInt(), 0, (4 * d).toInt(), (12 * d).toInt())
        })
        val scroll = ScrollView(this)
        val inner = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val card = SettingsUi.card(inner)
        val notifOk = MediaSessionRepository.hasNotificationAccess(this)
        SettingsUi.actionRow(
            card,
            getString(R.string.setting_notification_access),
            getString(if (notifOk) R.string.setting_notification_on else R.string.setting_notification_off)
        ) {
            Intents.openNotificationAccess(this)
        }
        val lockOk = NothingLockAccessibilityService.isEnabled(this)
        SettingsUi.actionRow(
            card,
            getString(R.string.nt_cap_lock),
            getString(if (lockOk) R.string.nt_status_active else R.string.nt_status_enable)
        ) {
            Intents.openAccessibilitySettings(this)
        }
        val contactsOk = checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
        SettingsUi.actionRow(card, "Search Contacts", if (contactsOk) "Granted" else "Tap to allow") {
            requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 401)
        }
        val usageOk = hasUsageAccess()
        SettingsUi.actionRow(card, "Usage Access", if (usageOk) "Granted" else "Tap to enable") {
            Intents.openUsageAccess(this)
        }
        SettingsUi.actionRow(
            card,
            getString(R.string.setting_weather_city),
            prefs.weatherCity.ifBlank { getString(R.string.setting_weather_auto) }
        ) {
            trackDialog(
                Sheets.showTextInput(
                    this,
                    getString(R.string.weather_city_title),
                    getString(R.string.weather_city_hint),
                    prefs.weatherCity
                ) { v ->
                    WeatherRepository.setCity(this, prefs, v.trim()) {}
                }
            )
        }
        scroll.addView(inner)
        container.addView(scroll)
        val dlg = Sheets.create(this, container)
        trackDialog(dlg)
        Sheets.showSafely(this, dlg)
    }

    private fun hasUsageAccess(): Boolean = try {
        val ops = getSystemService(AppOpsManager::class.java)
        val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), packageName)
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Throwable) {
        false
    }

    private fun currentPackLabel(): String {
        val pkg = prefs.iconPackPackage
        if (pkg.isEmpty()) return getString(R.string.nt_icon_pack_system)
        return IconPackManager.listInstalledPacks(this).firstOrNull { it.packageName == pkg }?.label ?: pkg
    }

    private fun currentGridLabel(): String {
        val idp = InvariantDeviceProfile.INSTANCE.get(this)
        return "${idp.numColumns} × ${idp.numRows}"
    }

    private fun actionLabel(a: NothingPrefs.GestureAction): String = getString(
        when (a) {
            NothingPrefs.GestureAction.NONE -> R.string.nt_gesture_none
            NothingPrefs.GestureAction.NOTIFICATIONS -> R.string.nt_gesture_notifications
            NothingPrefs.GestureAction.SEARCH -> R.string.nt_gesture_search
            NothingPrefs.GestureAction.ESSENTIAL_SPACE -> R.string.nt_gesture_essential
            NothingPrefs.GestureAction.DESK_HUD -> R.string.nt_gesture_desk
            NothingPrefs.GestureAction.CUSTOMIZE -> R.string.nt_gesture_customize
            NothingPrefs.GestureAction.VAULT -> R.string.nt_gesture_vault
            NothingPrefs.GestureAction.LOCK_SCREEN -> R.string.nt_gesture_lock
        }
    )

    private fun isDefaultHome(): Boolean {
        val rm = getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
            return rm.isRoleHeld(RoleManager.ROLE_HOME)
        }
        val resolve = packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
            PackageManager.MATCH_DEFAULT_ONLY
        )
        return resolve?.activityInfo?.packageName == packageName
    }

    private fun promptDefaultHome() {
        val rm = getSystemService(RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            val launched = try {
                @Suppress("DEPRECATION")
                startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQUEST_HOME)
                true
            } catch (_: android.content.ActivityNotFoundException) {
                false
            }
            if (!launched) {
                runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
            }
        } else {
            runCatching { startActivity(Intent(Settings.ACTION_HOME_SETTINGS)) }
        }
    }

    private fun appVersionName(): String = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        info.versionName ?: com.nothinglauncher.BuildConfig.VERSION_NAME
    } catch (_: Throwable) {
        com.nothinglauncher.BuildConfig.VERSION_NAME
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (SetupBackupManager.handleActivityResult(this, requestCode, resultCode, data) { buildUnifiedSettings() }) return
        if (requestCode == REQUEST_HOME) {
            refreshAll()
            return
        }
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
    }

    companion object {
        private const val REQUEST_HOME = 400
    }
}
