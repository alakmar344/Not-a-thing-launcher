package com.nothinglauncher.settings

import android.app.Dialog
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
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
import com.nothinglauncher.DeskHudActivity
import com.nothinglauncher.DotGridDrawable
import com.nothinglauncher.DotMatrixClockView
import com.nothinglauncher.DotMatrixView
import com.nothinglauncher.Intents
import com.nothinglauncher.LauncherEntryActivity
import com.nothinglauncher.MascotView
import com.nothinglauncher.MediaSessionRepository
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.PipCompanionSheet
import com.nothinglauncher.PipInteractions
import com.nothinglauncher.R
import com.nothinglauncher.SecondsTickerView
import com.nothinglauncher.SettingsUi
import com.nothinglauncher.SetupBackupManager
import com.nothinglauncher.Sheets
import com.nothinglauncher.Tactile
import com.nothinglauncher.WeatherRepository
import com.nothinglauncher.databinding.ActivitySettingsBinding
import com.nothinglauncher.databinding.ItemSettingRowBinding
import com.nothinglauncher.drawer.HiddenVaultSheet
import com.nothinglauncher.home.CustomizeSheet
import com.nothinglauncher.icons.IconPackManager
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.perf.VisualTier

/**
 * Unified Not a Thing settings screen:
 * - Phone: single clean vertical column with NothingSwitch & SettingsUi cards.
 * - Tablets / unfolded foldables (w680dp+): centered 2-column Bento studio with a live
 *   telemetry & Desk HUD preview card.
 */
class NothingSettingsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySettingsBinding
    private val prefs by lazy { NothingPrefs.get(this) }
    private var dialog: Dialog? = null
    private var studioMascotRef: MascotView? = null
    private var topScrimView: View? = null
    private var bottomScrimView: View? = null
    private val statusRefreshers = mutableListOf<() -> Unit>()

    private val launcherPrefs by lazy {
        getSharedPreferences(LauncherFiles.SHARED_PREFERENCES_KEY, MODE_PRIVATE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        Tactile.press(binding.backButton, 0.92f)
        binding.backButton.setOnClickListener {
            Tactile.tick(it)
            finish()
        }

        val density = resources.displayMetrics.density
        val column = binding.settingsColumn
        BigScreenUi.applyMaxWidth(column, 1040)
        val baseLeft = column.paddingLeft
        val baseRight = column.paddingRight
        val topScrim = android.view.View(this).also { topScrimView = it }
        val bottomScrim = android.view.View(this).also { bottomScrimView = it }
        binding.settingsRoot.addView(
            topScrim,
            android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                0,
                android.view.Gravity.TOP
            )
        )
        binding.settingsRoot.addView(
            bottomScrim,
            android.widget.FrameLayout.LayoutParams(
                android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                0,
                android.view.Gravity.BOTTOM
            )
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
        binding.root.findViewById<MascotView?>(R.id.settingsMascot)?.let { m ->
            PipInteractions.register(m, PipInteractions.Scope.SETTINGS)
            m.onMascotTap = { PipCompanionSheet.show(this) }
            m.onMascotLongPress = { PipCompanionSheet.show(this) }
        }
        binding.settingsScroll.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
            val dy = scrollY - oldScrollY
            if (dy != 0) {
                PipInteractions.notifyScroll(
                    PipInteractions.Scope.SETTINGS,
                    dx = 0f,
                    dy = dy.toFloat(),
                    fast = kotlin.math.abs(dy) > 90
                )
            }
        }
        syncHeaderMascot()
        statusRefreshers += { syncHeaderMascot() }
        if (savedInstanceState == null && VisualTier.effects(this).entranceMotion &&
            VisualTier.motionAllowed(this)
        ) {
            SettingsUi.playEntrance(binding.settingsList)
            if (binding.settingsListRight.isVisible) SettingsUi.playEntrance(binding.settingsListRight)
        }
    }

    override fun onResume() {
        super.onResume()
        applySettingsBackdrop()
        refreshAll()
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (SetupBackupManager.handleActivityResult(this, requestCode, resultCode, data) { recreate() }) return
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onDestroy() {
        try { if (dialog?.isShowing == true) dialog?.dismiss() } catch (_: Throwable) {}
        dialog = null
        CustomizeSheet.dismissActive()
        PipCompanionSheet.dismissActive()
        com.nothinglauncher.drawer.HiddenVaultSheet.dismissActive()
        com.nothinglauncher.share.ShareSetupSheet.dismissActive()
        com.nothinglauncher.mindful.MindfulPauseManager.dismissActive()
        com.nothinglauncher.widgets.HabitMatrixWidget.dismissActive()
        binding.root.findViewById<MascotView?>(R.id.settingsMascot)?.let { PipInteractions.unregister(it) }
        studioMascotRef?.let { PipInteractions.unregister(it) }
        studioMascotRef = null
        super.onDestroy()
    }

    private fun trackDialog(next: Dialog): Dialog {
        try { if (dialog?.isShowing == true) dialog?.dismiss() } catch (_: Throwable) {}
        dialog = next
        return next
    }

    private fun syncHeaderMascot() {
        val mascot = binding.root.findViewById<MascotView?>(R.id.settingsMascot) ?: return
        val show = prefs.showMascot
        mascot.isVisible = show
        if (show) {
            mascot.syncFromPrefs(this)
            mascot.mood = if (prefs.focusMode) MascotView.Mood.FOCUS else MascotView.Mood.CALM
        }
    }

    private fun refreshAll() {
        statusRefreshers.forEach { it() }
    }

    private fun accentColor(): Int = AccentTheme.accentColor(this)

    private fun pickChoice(titleRes: Int, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        trackDialog(Sheets.showChoice(this, getString(titleRes), labels, selected) { which ->
            onPick(which)
            refreshAll()
        })
    }

    private fun gestureLabel(a: NothingPrefs.GestureAction): String = getString(
        when (a) {
            NothingPrefs.GestureAction.NONE -> R.string.nt_gesture_none
            NothingPrefs.GestureAction.NOTIFICATIONS -> R.string.nt_gesture_notifications
            NothingPrefs.GestureAction.SEARCH -> R.string.nt_gesture_search
            NothingPrefs.GestureAction.ESSENTIAL_SPACE -> R.string.nt_gesture_essential
            NothingPrefs.GestureAction.DESK_HUD -> R.string.nt_gesture_desk
            NothingPrefs.GestureAction.LOCK_SCREEN -> R.string.nt_gesture_lock
            NothingPrefs.GestureAction.CUSTOMIZE -> R.string.nt_gesture_customize
            NothingPrefs.GestureAction.VAULT -> R.string.nt_gesture_vault
        }
    )

    private fun pickGesture(
        titleRes: Int,
        current: () -> NothingPrefs.GestureAction,
        assign: (NothingPrefs.GestureAction) -> Unit
    ) {
        val all = NothingPrefs.GestureAction.entries
        pickChoice(titleRes, all.map(::gestureLabel), all.indexOf(current()).coerceAtLeast(0)) { assign(all[it]) }
    }

    private fun dynamicRow(
        card: LinearLayout,
        title: String,
        trailingIcon: Int = R.drawable.ic_chevron_right,
        subProvider: () -> String,
        onClick: () -> Unit
    ): ItemSettingRowBinding {
        val b = SettingsUi.actionRow(card, title, subProvider(), trailingIcon = trailingIcon) {
            Tactile.tick(card)
            onClick()
        }
        statusRefreshers += {
            b.rowSubtitle.text = subProvider()
            b.rowSubtitle.isVisible = true
        }
        return b
    }

    private fun buildUnifiedSettings() {
        val leftList = binding.settingsList
        val rightList = binding.settingsListRight
        leftList.removeAllViews()
        rightList.removeAllViews()
        statusRefreshers.clear()

        val twoColumns = BigScreenUi.isLargeScreen(this)
        binding.settingsColGap.isVisible = twoColumns
        rightList.isVisible = twoColumns
        val secondaryCol = if (twoColumns) rightList else leftList

        if (twoColumns) {
            addStudioHeroCard(rightList)
        }
        val emptyView = addSettingsSearchBar(leftList, rightList)

        // Calm 5-group progressive-disclosure layout (zero lost controls; Pixel Lab tucked at the end).
        buildHomeSection(leftList)
        buildMindfulSection(leftList)
        buildEssentialSection(leftList)
        buildCleanAndDebloatSection(secondaryCol)
        buildCustomizeSection(secondaryCol)
        buildGesturesSection(secondaryCol)
        buildBatterySection(secondaryCol)
        buildCapabilitiesSection(secondaryCol)
        buildBackupSection(secondaryCol)
        buildSystemSection(secondaryCol)
        addPixelLabFooter(secondaryCol)

        emptyView.tag = "settings_empty_state"
        leftList.addView(emptyView)
        refreshAll()
    }

    private fun addSettingsSearchBar(leftList: LinearLayout, rightList: LinearLayout): TextView {
        val d = resources.displayMetrics.density
        val row = LinearLayout(this).apply {
            tag = "settings_search_bar"
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            background = com.nothinglauncher.core.design.LucentSurfaceDrawable(
                cornerRadiusPx = 16f * d,
                darkMode = com.nothinglauncher.LiquidGlassDrawable.isNight(this@NothingSettingsActivity),
                density = d,
            )
            setPadding((14 * d).toInt(), (2 * d).toInt(), (8 * d).toInt(), (2 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = (10 * d).toInt() }
        }
        val searchBox = android.widget.EditText(this).apply {
            setHint(R.string.nt_settings_search_hint)
            isSingleLine = true
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
            background = null
            textSize = 14f
            setTextColor(getColor(R.color.text_primary))
            setHintTextColor(getColor(R.color.text_tertiary))
            setPadding(0, (10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt())
            com.nothinglauncher.core.FontHelper.applySelected(this)
        }
        val clearBtn = TextView(this).apply {
            text = "×"
            textSize = 18f
            gravity = android.view.Gravity.CENTER
            contentDescription = getString(R.string.nt_drawer_clear_search_cd)
            setTextColor(getColor(R.color.text_secondary))
            setPadding((10 * d).toInt(), (6 * d).toInt(), (10 * d).toInt(), (6 * d).toInt())
            isVisible = false
            setOnClickListener { searchBox.setText("") }
        }
        val emptyView = TextView(this).apply {
            setText(R.string.nt_settings_no_matches)
            textSize = 14f
            gravity = android.view.Gravity.CENTER
            setTextColor(getColor(R.color.text_tertiary))
            setPadding(0, (28 * d).toInt(), 0, (28 * d).toInt())
            com.nothinglauncher.core.FontHelper.applySelected(this)
            isVisible = false
        }
        row.addView(searchBox, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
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
            if (v is android.view.ViewGroup) {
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
                val next = if (i + 1 < col.childCount) col.getChildAt(i + 1) else null
                // Keep (section header, card) pairs synchronized so headers never orphan or disappear.
                if (child is TextView && next != null && next !== emptyView && next !== searchBar && next is LinearLayout) {
                    val headerHit = viewContainsText(child)
                    val cardHit = viewContainsText(next)
                    val showPair = headerHit || cardHit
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

    private fun buildCleanAndDebloatSection(col: LinearLayout) {
        SettingsUi.section(col, getString(R.string.nt_section_clean_debloat), accentColor())
        SettingsUi.card(col).also { card ->
            SettingsUi.actionRow(
                card,
                getString(R.string.nt_setting_instant_declutter),
                getString(R.string.nt_setting_instant_declutter_sub),
                trailingIcon = R.drawable.ic_chevron_right
            ) {
                Intents.start(this, Intent(this, com.nothinglauncher.feature.debloat.DeclutterActivity::class.java))
            }
            SettingsUi.actionRow(
                card,
                getString(R.string.nt_setting_deep_debloat),
                getString(R.string.nt_setting_deep_debloat_sub),
                trailingIcon = R.drawable.ic_chevron_right
            ) {
                com.nothinglauncher.feature.debloat.DeclutterBridge.openDeepDebloat(this)
            }
        }
    }

    private fun addPixelLabFooter(col: LinearLayout) {
        SettingsUi.section(col, getString(R.string.nt_section_advanced), accentColor())
        SettingsUi.card(col).also { card ->
            SettingsUi.actionRow(
                card,
                getString(R.string.nt_pixel_lab_title),
                getString(R.string.nt_pixel_lab_sub),
                trailingIcon = R.drawable.ic_chevron_right
            ) {
                Intents.start(this, Intent(this, PixelLabActivity::class.java))
            }
        }
    }

    private fun buildHomeSection(leftList: LinearLayout) {
        // 1. HOME
        SettingsUi.section(leftList, getString(R.string.section_home), accentColor())
        SettingsUi.card(leftList).also { card ->
            val currentGridName = LauncherPrefs.get(this).get(LauncherPrefs.GRID_NAME).orEmpty()
            val dynamicOptions = try {
                InvariantDeviceProfile.INSTANCE.get(this).parseAllGridOptions(this)
                    .distinctBy { it.name }
            } catch (_: Throwable) {
                emptyList()
            }
            val grids = if (dynamicOptions.isNotEmpty()) {
                dynamicOptions.map { it.name }
            } else {
                listOf("3_by_3", "4_by_4", "5_by_5")
            }
            val gridLabels = if (dynamicOptions.isNotEmpty()) {
                dynamicOptions.map { "${it.numColumns} × ${it.numRows}" }
            } else {
                listOf("3 × 3", "4 × 4", "5 × 5")
            }
            val current = grids.indexOf(currentGridName)
            if (grids.size > 1) {
                SettingsUi.choiceRow(
                    card, getString(R.string.nt_setting_grid), null,
                    gridLabels, current.coerceAtLeast(0)
                ) { InvariantDeviceProfile.INSTANCE.get(this).setCurrentGrid(grids[it]) }
            } else {
                val displayGrid = currentGridName.takeIf { it.isNotBlank() }?.replace("_by_", " × ") ?: "Auto"
                SettingsUi.infoRow(
                    card,
                    getString(R.string.nt_setting_big_bento),
                    displayGrid
                )
            }
            SettingsUi.switchRow(
                card, getString(R.string.setting_seconds), null,
                prefs.showSeconds
            ) {
                prefs.showSeconds = it
                refreshAll()
            }
            SettingsUi.switchRow(
                card, getString(R.string.nt_setting_add_new), null,
                launcherPrefs.getBoolean(KEY_ADD_ICON, true)
            ) { launcherPrefs.edit().putBoolean(KEY_ADD_ICON, it).apply() }
            SettingsUi.switchRow(
                card, getString(R.string.nt_setting_rotation), null,
                LauncherPrefs.get(this).get(LauncherPrefs.ALLOW_ROTATION)
            ) { LauncherPrefs.get(this).put(LauncherPrefs.ALLOW_ROTATION.to(it)) }
            SettingsUi.switchRow(
                card, getString(R.string.nt_setting_lock_home), null,
                prefs.lockHomeLayout
            ) { prefs.lockHomeLayout = it }
        }

    }

    private fun buildMindfulSection(leftList: LinearLayout) {
        // 2. MODES & MINDFUL FLOW (calm operational defaults come before customization)
        SettingsUi.section(leftList, getString(R.string.nt_section_mindful), accentColor())
        SettingsUi.card(leftList).also { card ->
            val modeEntries = com.nothinglauncher.mindful.FocusModes.HomeMode.entries
            val modeRow = SettingsUi.choiceRow(
                card,
                getString(R.string.nt_setting_home_mode),
                null,
                modeEntries.map { getString(it.shortLabelRes) },
                modeEntries.indexOf(prefs.homeMode).coerceAtLeast(0)
            ) { idx ->
                com.nothinglauncher.mindful.FocusModes.applyMode(this, modeEntries[idx])
                applySettingsBackdrop()
                refreshAll()
            }
            val autoSchedSw = SettingsUi.switchRow(
                card,
                getString(R.string.nt_setting_auto_schedule),
                getString(R.string.nt_setting_auto_schedule_sub),
                prefs.autoScheduleModes
            ) {
                prefs.autoScheduleModes = it
                AccentTheme.notifyThemeChanged()
                applySettingsBackdrop()
                refreshAll()
            }
            dynamicRow(card, getString(R.string.nt_setting_daily_intention), subProvider = {
                com.nothinglauncher.mindful.MindfulPauseManager.activeIntention(prefs)
                    .ifBlank { getString(R.string.nt_intention_empty) }
            }) {
                com.nothinglauncher.mindful.MindfulPauseManager.showIntentionEditor(this) { refreshAll() }
            }
            val mindfulSw = SettingsUi.switchRow(
                card,
                getString(R.string.nt_setting_mindful_pause),
                getString(R.string.nt_setting_mindful_pause_sub),
                prefs.mindfulPauseEnabled
            ) { prefs.mindfulPauseEnabled = it }
            val pauseSecChoices = listOf(3, 5, 8)
            SettingsUi.choiceRow(
                card,
                getString(R.string.nt_setting_mindful_seconds),
                null,
                pauseSecChoices.map { "${it}s" },
                pauseSecChoices.indexOf(prefs.mindfulPauseSeconds).takeIf { it >= 0 } ?: 0
            ) { idx ->
                prefs.mindfulPauseSeconds = pauseSecChoices[idx]
            }
            SettingsUi.switchRow(
                card,
                getString(R.string.nt_setting_mindful_strengthen),
                null,
                prefs.mindfulStrengthenInModes
            ) { prefs.mindfulStrengthenInModes = it }
            dynamicRow(card, getString(R.string.nt_setting_mindful_apps), subProvider = {
                getString(
                    R.string.nt_setting_mindful_apps_sub,
                    prefs.mindfulPackages.size,
                    com.nothinglauncher.mindful.MindfulPauseManager.impulsesSavedToday(prefs)
                )
            }) {
                trackDialog(
                    com.nothinglauncher.mindful.MindfulPauseManager.showAppsPickerSheet(this) { refreshAll() }
                )
            }
            val savedStatRow = SettingsUi.infoRow(
                card,
                getString(R.string.nt_mindful_saved_stat),
                getString(
                    R.string.nt_mindful_saved_fmt,
                    com.nothinglauncher.mindful.MindfulPauseManager.impulsesSavedToday(prefs),
                    prefs.mindfulTotalSaved
                )
            )
            statusRefreshers += {
                @Suppress("UNCHECKED_CAST")
                (modeRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(
                    modeEntries.indexOf(prefs.homeMode).coerceAtLeast(0)
                )
                autoSchedSw.setChecked(prefs.autoScheduleModes, animate = false, notify = false)
                mindfulSw.setChecked(prefs.mindfulPauseEnabled, animate = false, notify = false)
                savedStatRow.rowSubtitle.text = getString(
                    R.string.nt_mindful_saved_fmt,
                    com.nothinglauncher.mindful.MindfulPauseManager.impulsesSavedToday(prefs),
                    prefs.mindfulTotalSaved
                )
            }
        }

    }

    private fun buildEssentialSection(leftList: LinearLayout) {
        // 3. STANDBY, FOCUS & PRIVACY
        SettingsUi.section(leftList, getString(R.string.nt_section_essential), accentColor())
        SettingsUi.card(leftList).also { card ->
            SettingsUi.actionRow(card, getString(R.string.nt_setting_desk_hud), null) {
                DeskHudActivity.launch(this)
            }
            SettingsUi.actionRow(card, getString(R.string.nt_setting_dream), null) {
                Intents.openDreamSettings(this)
            }
            SettingsUi.switchRow(card, getString(R.string.nt_setting_focus_mode), null, prefs.focusMode) {
                prefs.focusMode = it
                applySettingsBackdrop()
                refreshAll()
            }
            SettingsUi.switchRow(card, getString(R.string.nt_desk_keep_awake), null, prefs.deskKeepAwake) {
                prefs.deskKeepAwake = it
            }
            SettingsUi.switchRow(
                card,
                getString(R.string.nt_setting_focus_auto_sound),
                null,
                prefs.focusAutoSound
            ) {
                prefs.focusAutoSound = it
            }
            dynamicRow(card, getString(R.string.nt_setting_world_zone), subProvider = { prefs.worldClockZoneId }) {
                val zones = listOf(
                    "UTC", "America/New_York", "America/Los_Angeles", "Europe/London",
                    "Europe/Berlin", "Asia/Dubai", "Asia/Kolkata", "Asia/Tokyo", "Australia/Sydney"
                )
                pickChoice(R.string.nt_setting_world_zone, zones, zones.indexOf(prefs.worldClockZoneId)) {
                    prefs.worldClockZoneId = zones[it]
                }
            }
            dynamicRow(card, getString(R.string.nt_setting_habit_title), subProvider = { prefs.habitTitle }) {
                trackDialog(
                    Sheets.showTextInput(
                        this,
                        getString(R.string.habit_rename_title),
                        getString(R.string.habit_rename_hint),
                        prefs.habitTitle,
                        maxLength = 20
                    ) { updated ->
                        if (updated.isNotBlank()) prefs.habitTitle = updated.uppercase()
                        refreshAll()
                    }
                )
            }
            SettingsUi.actionRow(card, getString(R.string.nt_setting_open_vault), null) {
                HiddenVaultSheet.openWithAuth(this) { refreshAll() }
            }
        }

    }

    private fun buildBatterySection(secondaryCol: LinearLayout) {
        // 4. BATTERY & ZERO-IDLE
        SettingsUi.section(secondaryCol, getString(R.string.nt_section_battery), accentColor())
        SettingsUi.card(secondaryCol).also { card ->
            val ecoSw = SettingsUi.switchRow(
                card,
                getString(R.string.nt_setting_ultra_eco),
                getString(R.string.nt_setting_ultra_eco_sub),
                prefs.ultraEcoMode
            ) {
                prefs.ultraEcoMode = it
                applySettingsBackdrop()
                refreshAll()
            }
            val qualityEntries = listOf(
                NothingPrefs.VisualQuality.AUTO,
                NothingPrefs.VisualQuality.LITE,
                NothingPrefs.VisualQuality.FULL
            )
            val qualityRow = SettingsUi.choiceRow(
                card,
                getString(R.string.nt_setting_render_tier),
                qualitySubtitle(),
                listOf(
                    getString(R.string.quality_auto),
                    getString(R.string.quality_lite),
                    getString(R.string.quality_full)
                ),
                qualityEntries.indexOf(prefs.visualQuality).coerceAtLeast(0)
            ) {
                val picked = qualityEntries[it]
                if (picked == NothingPrefs.VisualQuality.AUTO) prefs.memoryPressureSeen = false
                prefs.visualQuality = picked
                VisualTier.invalidate()
                applySettingsBackdrop()
                refreshAll()
            }
            val statusRow = SettingsUi.infoRow(
                card,
                getString(R.string.nt_battery_status_title),
                getString(
                    if (prefs.ultraEcoMode) R.string.nt_battery_status_eco
                    else R.string.nt_battery_status_zero
                )
            )
            statusRefreshers += {
                ecoSw.setChecked(prefs.ultraEcoMode, animate = false, notify = false)
                qualityRow.rowSubtitle.text = qualitySubtitle()
                qualityRow.rowSubtitle.isVisible = true
                statusRow.rowSubtitle.text = getString(
                    if (prefs.ultraEcoMode) R.string.nt_battery_status_eco
                    else R.string.nt_battery_status_zero
                )
            }
        }

    }

    private fun buildCapabilitiesSection(secondaryCol: LinearLayout) {
        // 5. PERMISSIONS & CAPABILITIES
        SettingsUi.section(secondaryCol, getString(R.string.setting_capabilities), accentColor())
        SettingsUi.card(secondaryCol).also { card ->
            dynamicRow(card, getString(R.string.setting_notification_access), trailingIcon = R.drawable.ic_chevron_right, subProvider = {
                getString(
                    if (MediaSessionRepository.hasNotificationAccess(this)) R.string.setting_notification_on
                    else R.string.setting_notification_off
                )
            }) { Intents.openNotificationAccess(this) }

            dynamicRow(card, getString(R.string.nt_cap_lock), trailingIcon = R.drawable.ic_chevron_right, subProvider = {
                val status = getString(
                    if (com.nothinglauncher.NothingLockAccessibilityService.isEnabled(this)) R.string.nt_status_active
                    else R.string.nt_status_enable
                )
                "$status · ${getString(R.string.nt_cap_lock_sub)}"
            }) { Intents.start(this, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

            dynamicRow(card, getString(R.string.setting_weather_city), trailingIcon = R.drawable.ic_globe, subProvider = {
                val city = prefs.weatherCity.trim()
                if (city.isEmpty()) getString(R.string.setting_weather_auto)
                else getString(R.string.setting_weather_manual, city)
            }) { showWeatherCityEditor() }
        }

    }

    private fun buildCustomizeSection(secondaryCol: LinearLayout) {
        // 6. CUSTOMIZATION (placed cleanly at the end so defaults feel effortless and serene)
        SettingsUi.section(secondaryCol, getString(R.string.nt_section_customize), accentColor())
        SettingsUi.card(secondaryCol).also { card ->
            SettingsUi.accentSwatchRow(card, getString(R.string.nt_setting_accent), {
                getString(prefs.accentPalette.labelRes)
            }) {
                applySettingsBackdrop()
                tintAllSectionDots(binding.settingsRoot)
                refreshAll()
            }

            val bgEntries = listOf(
                NothingPrefs.Background.SILK,
                NothingPrefs.Background.DOTS,
                NothingPrefs.Background.BLACK,
                NothingPrefs.Background.WALLPAPER
            )
            SettingsUi.choiceRow(
                card, getString(R.string.setting_background), null,
                listOf(
                    getString(R.string.nt_chip_silk),
                    getString(R.string.nt_chip_grid),
                    getString(R.string.bg_black),
                    getString(R.string.bg_wallpaper)
                ),
                bgEntries.indexOf(prefs.background).coerceAtLeast(0)
            ) {
                prefs.background = bgEntries[it]
                applySettingsBackdrop()
            }

            val iconStyles = listOf(
                NothingPrefs.IconStyle.COLOR,
                NothingPrefs.IconStyle.MONO,
                NothingPrefs.IconStyle.GLASS,
                NothingPrefs.IconStyle.DOTS
            )
            SettingsUi.choiceRow(
                card,
                getString(R.string.nt_setting_icon_style),
                null,
                listOf(
                    getString(R.string.nt_chip_pure),
                    getString(R.string.nt_chip_ink),
                    getString(R.string.nt_chip_glass),
                    getString(R.string.nt_chip_matrix)
                ),
                iconStyles.indexOf(NothingIconLogic.currentStyle(this)).coerceAtLeast(0)
            ) { idx ->
                NothingIconLogic.applyStyle(this, iconStyles[idx])
            }

            val iconShapes = NothingPrefs.IconShape.entries
            SettingsUi.choiceRow(
                card,
                getString(R.string.nt_setting_icon_shape),
                null,
                listOf(getString(R.string.nt_shape_squircle), getString(R.string.nt_shape_circle)),
                iconShapes.indexOf(NothingIconLogic.currentShape(this)).coerceAtLeast(0)
            ) { idx ->
                NothingIconLogic.applyShape(this, iconShapes[idx])
            }

            var cachedPacks: List<IconPackManager.IconPack> = emptyList()
            val iconPackRow = dynamicRow(card, getString(R.string.nt_setting_icon_pack), subProvider = {
                val pkg = prefs.iconPackPackage
                if (pkg.isBlank()) getString(R.string.nt_icon_pack_system)
                else cachedPacks.firstOrNull { it.packageName == pkg }?.label ?: pkg
            }) {
                val weakAct = java.lang.ref.WeakReference(this)
                com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                    val act = weakAct.get() ?: return@execute
                    val packs = IconPackManager.listInstalledPacks(act.applicationContext ?: act)
                    act.runOnUiThread {
                        val live = weakAct.get() ?: return@runOnUiThread
                        if (live.isFinishing || live.isDestroyed) return@runOnUiThread
                        cachedPacks = packs
                        val labels = listOf(live.getString(R.string.nt_icon_pack_system)) + packs.map { it.label }
                        val idx = if (prefs.iconPackPackage.isBlank()) 0
                        else (packs.indexOfFirst { it.packageName == prefs.iconPackPackage } + 1).coerceAtLeast(0)
                        pickChoice(R.string.nt_setting_icon_pack, labels, idx) { picked ->
                            prefs.iconPackPackage = if (picked == 0) "" else packs[picked - 1].packageName
                            NothingIconLogic.refreshAll(live)
                        }
                    }
                }
            }
            val weakActForPacks = java.lang.ref.WeakReference(this)
            com.android.launcher3.util.Executors.MODEL_EXECUTOR.execute {
                val act = weakActForPacks.get() ?: return@execute
                val packs = IconPackManager.listInstalledPacks(act.applicationContext ?: act)
                act.runOnUiThread {
                    val live = weakActForPacks.get() ?: return@runOnUiThread
                    if (live.isFinishing || live.isDestroyed) return@runOnUiThread
                    cachedPacks = packs
                    val pkg = prefs.iconPackPackage
                    iconPackRow.rowSubtitle.text = if (pkg.isBlank()) live.getString(R.string.nt_icon_pack_system)
                    else packs.firstOrNull { it.packageName == pkg }?.label ?: pkg
                }
            }

            SettingsUi.actionRow(
                card,
                getString(R.string.nt_setting_widget_surfaces),
                null
            ) {
                CustomizeSheet.showWidgetSurfacesSheet(this)
            }

            SettingsUi.switchRow(
                card, getString(R.string.nt_setting_night_dim), null,
                prefs.nightDimDots
            ) {
                prefs.nightDimDots = it
                applySettingsBackdrop()
            }

            SettingsUi.switchRow(
                card,
                getString(R.string.nt_setting_tactile_sound),
                getString(R.string.nt_setting_tactile_sound_sub),
                prefs.tactileSound
            ) { prefs.tactileSound = it }

            SettingsUi.actionRow(
                card,
                getString(R.string.nt_setting_sound_preview),
                getString(R.string.nt_setting_sound_preview_sub),
                trailingIcon = R.drawable.ic_volume,
                playTick = false
            ) {
                val am = getSystemService(android.media.AudioManager::class.java)
                if (am != null && am.ringerMode != android.media.AudioManager.RINGER_MODE_NORMAL) {
                    android.widget.Toast.makeText(
                        this,
                        R.string.nt_setting_sound_preview_silent,
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    com.nothinglauncher.core.TactileEngine.play(
                        this,
                        com.nothinglauncher.core.TactileEngine.Cue.FOCUS_BELL,
                        previewForce = true
                    )
                }
            }

            val showMascotSw = SettingsUi.switchRow(
                card, getString(R.string.nt_setting_show_mascot),
                getString(R.string.nt_setting_show_mascot_sub),
                prefs.showMascot
            ) { enabled ->
                prefs.showMascot = enabled
                refreshAll()
                binding.root.findViewById<MascotView?>(R.id.settingsMascot)?.let { m ->
                    if (enabled) m.reactTap()
                }
            }

            val presenceModes = listOf(
                NothingPrefs.PipPresenceMode.PILL,
                NothingPrefs.PipPresenceMode.STAGE,
                NothingPrefs.PipPresenceMode.WIDGET_ONLY
            )
            val presenceRow = SettingsUi.choiceRow(
                card, getString(R.string.nt_setting_pip_presence), null,
                listOf(
                    getString(R.string.nt_pip_presence_pill),
                    getString(R.string.nt_pip_presence_stage),
                    getString(R.string.nt_pip_presence_widget)
                ),
                presenceModes.indexOf(prefs.pipPresenceMode).coerceAtLeast(0)
            ) { prefs.pipPresenceMode = presenceModes[it] }

            val whispersSw = SettingsUi.switchRow(
                card, getString(R.string.nt_setting_pip_whispers),
                getString(R.string.nt_setting_pip_whispers_sub),
                prefs.pipWhispersEnabled
            ) { prefs.pipWhispersEnabled = it }

            val ambientSw = SettingsUi.switchRow(
                card, getString(R.string.nt_setting_pip_ambient),
                getString(R.string.nt_setting_pip_ambient_sub),
                prefs.pipAmbientEnabled
            ) { prefs.pipAmbientEnabled = it }

            val chirpsSw = SettingsUi.switchRow(
                card, getString(R.string.nt_setting_pip_chirps),
                getString(R.string.nt_setting_pip_chirps_sub),
                prefs.pipSoundChirps
            ) { prefs.pipSoundChirps = it }

            statusRefreshers += {
                showMascotSw.setChecked(prefs.showMascot, animate = false, notify = false)
                @Suppress("UNCHECKED_CAST")
                (presenceRow.rowBelow.tag as? ((Int) -> Unit))?.invoke(
                    presenceModes.indexOf(prefs.pipPresenceMode).coerceAtLeast(0)
                )
                whispersSw.setChecked(prefs.pipWhispersEnabled, animate = false, notify = false)
                ambientSw.setChecked(prefs.pipAmbientEnabled, animate = false, notify = false)
                chirpsSw.setChecked(prefs.pipSoundChirps, animate = false, notify = false)
            }

            SettingsUi.actionRow(
                card, getString(R.string.nt_setting_pip_reset),
                getString(R.string.nt_setting_pip_reset_sub)
            ) {
                prefs.resetPipPerch()
                binding.root.findViewById<MascotView?>(R.id.settingsMascot)?.reactTap()
                android.widget.Toast.makeText(this, R.string.nt_pip_reset_done, android.widget.Toast.LENGTH_SHORT).show()
            }

            SettingsUi.actionRow(card, getString(R.string.nt_choose_wallpaper), null, trailingIcon = R.drawable.ic_wallpaper) {
                Intents.openWallpaperPicker(this)
            }
        }

    }

    private fun buildGesturesSection(secondaryCol: LinearLayout) {
        // 7. GESTURES & LAYOUT DETAILS
        SettingsUi.section(secondaryCol, getString(R.string.nt_section_gestures), accentColor())
        SettingsUi.card(secondaryCol).also { card ->
            SettingsUi.switchRow(
                card,
                getString(R.string.nt_setting_clock_frameless),
                getString(R.string.nt_setting_clock_frameless_sub),
                prefs.clockFrameless
            ) { prefs.clockFrameless = it }
            SettingsUi.switchRow(card, getString(R.string.nt_setting_hide_labels), null, prefs.hideHomeLabels) {
                prefs.hideHomeLabels = it
            }
            SettingsUi.switchRow(card, getString(R.string.nt_setting_search_pill), null, prefs.showSearchPill) {
                prefs.showSearchPill = it
            }
            val modes = listOf(
                NothingPrefs.DrawerLayoutMode.GRID,
                NothingPrefs.DrawerLayoutMode.CATEGORIES,
                NothingPrefs.DrawerLayoutMode.LIST
            )
            SettingsUi.choiceRow(
                card, getString(R.string.nt_setting_drawer_mode), null,
                listOf(
                    getString(R.string.drawer_mode_grid),
                    getString(R.string.drawer_mode_cats),
                    getString(R.string.drawer_mode_list)
                ),
                modes.indexOf(prefs.drawerLayoutMode).coerceAtLeast(0)
            ) { prefs.drawerLayoutMode = modes[it] }

            SettingsUi.switchRow(card, getString(R.string.nt_setting_drawer_recents), null, prefs.showDrawerRecents) {
                prefs.showDrawerRecents = it
            }
            dynamicRow(card, getString(R.string.nt_setting_gesture_down), subProvider = { gestureLabel(prefs.swipeDownAction) }) {
                pickGesture(R.string.nt_setting_gesture_down, { prefs.swipeDownAction }) { prefs.swipeDownAction = it }
            }
            dynamicRow(card, getString(R.string.nt_setting_gesture_dtap), subProvider = { gestureLabel(prefs.doubleTapAction) }) {
                pickGesture(R.string.nt_setting_gesture_dtap, { prefs.doubleTapAction }) { prefs.doubleTapAction = it }
            }
            dynamicRow(card, getString(R.string.nt_setting_gesture_pinch), subProvider = { gestureLabel(prefs.pinchAction) }) {
                pickGesture(R.string.nt_setting_gesture_pinch, { prefs.pinchAction }) { prefs.pinchAction = it }
            }
        }

    }

    private fun buildBackupSection(secondaryCol: LinearLayout) {
        // 8. PRESETS, BACKUP & HUB
        SettingsUi.section(secondaryCol, getString(R.string.nt_section_setup_backup), accentColor())
        SettingsUi.card(secondaryCol).also { card ->
            SettingsUi.actionRow(card, getString(R.string.nt_setting_open_hub), null) {
                startActivity(Intent(this, LauncherEntryActivity::class.java))
            }
            SettingsUi.actionRow(card, getString(R.string.nt_presets_title), null) {
                trackDialog(SetupBackupManager.showPresetsSheet(this) { recreate() })
            }
            SettingsUi.actionRow(card, getString(R.string.nt_backup_export), null, trailingIcon = R.drawable.ic_backup) {
                SetupBackupManager.launchExport(this)
            }
            SettingsUi.actionRow(card, getString(R.string.nt_backup_import), null, trailingIcon = R.drawable.ic_backup) {
                SetupBackupManager.launchImport(this)
            }
        }

    }

    private fun buildSystemSection(secondaryCol: LinearLayout) {
        // 9. SYSTEM
        SettingsUi.section(secondaryCol, getString(R.string.section_system), accentColor())
        SettingsUi.card(secondaryCol).also { card ->
            dynamicRow(card, getString(R.string.setting_default), trailingIcon = R.drawable.ic_home, subProvider = {
                getString(if (isDefaultHome()) R.string.setting_default_on else R.string.setting_default_off)
            }) { requestDefaultHome() }

            SettingsUi.actionRow(card, getString(R.string.nt_setting_advanced), null) {
                Intents.start(this, Intent(this, com.android.launcher3.settings.SettingsActivity::class.java))
            }
            fun postureText(): String {
                val postureSnap = com.nothinglauncher.core.DevicePostureManager.snapshot(this)
                val postureLabel = getString(
                    when (postureSnap.foldPosture) {
                        com.nothinglauncher.core.DevicePostureManager.FoldPosture.TABLETOP -> R.string.nt_posture_tabletop
                        com.nothinglauncher.core.DevicePostureManager.FoldPosture.BOOK -> R.string.nt_posture_book
                        com.nothinglauncher.core.DevicePostureManager.FoldPosture.FLAT -> R.string.nt_posture_flat
                    }
                )
                return getString(R.string.nt_posture_summary_fmt, postureLabel, postureSnap.windowWidthDp, postureSnap.windowHeightDp)
            }
            val postureRow = SettingsUi.infoRow(
                card,
                getString(R.string.nt_setting_device_posture),
                postureText()
            )
            statusRefreshers += { postureRow.rowSubtitle.text = postureText() }
            SettingsUi.infoRow(card, getString(R.string.setting_about), getString(R.string.about_body, versionName().ifEmpty { com.nothinglauncher.BuildConfig.VERSION_NAME }))
        }
    }

    private fun applySettingsBackdrop() {
        val isBlack = prefs.background == NothingPrefs.Background.BLACK
        val lightBars = NothingIconLogic.isNight(this) != 1 && !isBlack
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
        val baseBg = if (isBlack) android.graphics.Color.BLACK else getColor(R.color.nothing_bg)
        val scrimColor = (baseBg and 0x00FFFFFF) or 0xF0000000.toInt()
        topScrimView?.setBackgroundColor(scrimColor)
        bottomScrimView?.setBackgroundColor(scrimColor)
        if (isBlack) {
            binding.settingsRoot.setBackgroundColor(android.graphics.Color.BLACK)
        } else {
            binding.settingsRoot.background = DotGridDrawable.forTier(this)
        }
    }

    private fun tintAllSectionDots(root: View) {
        when (root) {
            is com.nothinglauncher.NothingSwitch -> root.refreshAccent()
            else -> if (root.id == R.id.sectionDot) AccentTheme.tintDot(root, this)
        }
        if (root is android.view.ViewGroup) {
            for (i in 0 until root.childCount) {
                tintAllSectionDots(root.getChildAt(i))
            }
        }
    }

    private fun addStudioHeroCard(parent: LinearLayout) {
        val d = resources.displayMetrics.density
        val pad = (18 * d).toInt()
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (20 * d).toInt() }
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val studioMascot = MascotView(this).apply {
            mood = if (prefs.focusMode) MascotView.Mood.FOCUS else MascotView.Mood.HAPPY
            layoutParams = LinearLayout.LayoutParams((30 * d).toInt(), (30 * d).toInt()).apply {
                marginEnd = (10 * d).toInt()
            }
            PipInteractions.register(this, PipInteractions.Scope.SETTINGS)
            onMascotTap = { PipCompanionSheet.show(this@NothingSettingsActivity) }
            onMascotLongPress = { PipCompanionSheet.show(this@NothingSettingsActivity) }
        }
        studioMascotRef = studioMascot
        val headerTitle = TextView(this).apply {
            setText(R.string.nt_desk_title)
            textSize = 18f
            typeface = androidx.core.content.res.ResourcesCompat.getFont(this@NothingSettingsActivity, R.font.plus_jakarta_medium)
            setTextColor(getColor(R.color.text_primary))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val palettePill = TextView(this).apply {
            textSize = 10.5f
            setTextColor(getColor(R.color.text_primary))
            setBackgroundResource(R.drawable.bg_pill_outline)
            gravity = android.view.Gravity.CENTER
            setPadding((10 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
        }
        headerRow.addView(studioMascot)
        headerRow.addView(headerTitle)
        headerRow.addView(palettePill)
        card.addView(headerRow)

        val previewTile = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_tile_dark)
            setPadding((14 * d).toInt(), (12 * d).toInt(), (14 * d).toInt(), (12 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = (12 * d).toInt() }
        }
        val liveClock = DotMatrixClockView(this).apply {
            previewTime = 10 to 9
            dotScale = 0.41f
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (68 * d).toInt())
        }
        val liveSeconds = SecondsTickerView(this).apply {
            previewSecond = 37
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (7 * d).toInt()
            ).apply { topMargin = (6 * d).toInt() }
        }
        previewTile.addView(liveClock)
        previewTile.addView(liveSeconds)
        card.addView(previewTile)

        val descTv = TextView(this).apply {
            setText(R.string.nt_desk_subtitle)
            textSize = 12.5f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, (10 * d).toInt(), 0, (12 * d).toInt())
        }
        card.addView(descTv)

        val actionsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
        }
        val enterDesk = TextView(this).apply {
            setText(R.string.nt_standby_hud_pill)
            textSize = 11.5f
            setTextColor(getColor(R.color.pill_active_text))
            setBackgroundResource(R.drawable.bg_pill_white)
            foreground = androidx.core.content.ContextCompat.getDrawable(this@NothingSettingsActivity, R.drawable.fg_ripple_pill)
            minHeight = (44 * d).toInt()
            gravity = android.view.Gravity.CENTER
            setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            Tactile.press(this, tickOnUp = false)
            setOnClickListener {
                Tactile.confirm(it)
                DeskHudActivity.launch(this@NothingSettingsActivity)
            }
        }
        val surfacesBtn = TextView(this).apply {
            setText(R.string.nt_setting_widget_surfaces)
            textSize = 11.5f
            setTextColor(getColor(R.color.text_primary))
            setBackgroundResource(R.drawable.bg_pill_outline)
            foreground = androidx.core.content.ContextCompat.getDrawable(this@NothingSettingsActivity, R.drawable.fg_ripple_pill)
            minHeight = (44 * d).toInt()
            gravity = android.view.Gravity.CENTER
            setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { marginStart = (8 * d).toInt() }
            Tactile.press(this)
            setOnClickListener {
                Tactile.tick(it)
                CustomizeSheet.showWidgetSurfacesSheet(this@NothingSettingsActivity)
            }
        }
        actionsRow.addView(enterDesk)
        actionsRow.addView(surfacesBtn)
        card.addView(actionsRow)

        fun syncPreview() {
            val ac = AccentTheme.accentColor(this@NothingSettingsActivity)
            liveClock.accentColor = ac
            liveClock.glow = VisualTier.effects(this@NothingSettingsActivity).dotGlow
            liveSeconds.accentColor = ac
            liveSeconds.isVisible = prefs.showSeconds
            palettePill.text = getString(prefs.accentPalette.labelRes)
            studioMascot.isVisible = prefs.showMascot
            if (prefs.showMascot) {
                studioMascot.syncFromPrefs(this@NothingSettingsActivity)
                studioMascot.mood = if (prefs.focusMode) MascotView.Mood.FOCUS else MascotView.Mood.HAPPY
            }
        }
        syncPreview()
        statusRefreshers += ::syncPreview
        parent.addView(card)
    }

    private fun qualitySubtitle(): String = when (prefs.visualQuality) {
        NothingPrefs.VisualQuality.LITE -> getString(R.string.setting_quality_sub_lite)
        NothingPrefs.VisualQuality.FULL -> getString(R.string.setting_quality_sub_full)
        NothingPrefs.VisualQuality.AUTO -> if (prefs.memoryPressureSeen) {
            getString(R.string.setting_quality_sub_pressure)
        } else {
            getString(
                R.string.nt_setting_render_tier_auto,
                getString(
                    when (VisualTier.autoTier(this)) {
                        VisualTier.Tier.LITE -> R.string.quality_tier_lite
                        VisualTier.Tier.BALANCED -> R.string.quality_tier_balanced
                        VisualTier.Tier.RICH -> R.string.quality_tier_rich
                    }
                )
            )
        }
    }

    private fun showWeatherCityEditor() {
        dialog?.dismiss()
        dialog = Sheets.showTextInput(
            this,
            getString(R.string.weather_city_title),
            getString(R.string.weather_city_hint),
            prefs.weatherCity,
            maxLength = 64
        ) { city ->
            WeatherRepository.setCity(this, prefs, city) { }
            refreshAll()
        }
    }

    private fun isDefaultHome(): Boolean =
        com.nothinglauncher.core.LauncherBridge.isDefaultHome(this)

    private fun requestDefaultHome() {
        com.nothinglauncher.core.LauncherBridge.promptDefaultHome(this, REQUEST_HOME)
    }

    private fun versionName(): String = try {
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0)
        }
        info.versionName.orEmpty()
    } catch (_: PackageManager.NameNotFoundException) {
        ""
    }

    private companion object {
        const val REQUEST_HOME = 41
        const val KEY_ADD_ICON = "pref_add_icon_to_home"
    }
}
