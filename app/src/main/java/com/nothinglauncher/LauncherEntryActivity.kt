package com.nothinglauncher

import android.Manifest
import android.app.AppOpsManager
import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.settings.NothingSettingsActivity

/**
 * Clean "Choose your look" onboarding hub & quick setup screen exposed as `CATEGORY_LAUNCHER`
 * and `nothing://setup` deep link target.
 */
class LauncherEntryActivity : AppCompatActivity() {

    private var appliedPresetIndex = -1
    private var skipNextResumeRefresh = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        setContentView(R.layout.activity_entry)
        val lightBars = NothingIconLogic.isNight(this) != 1
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
        appliedPresetIndex = detectActivePresetIndex()
        applyEntryBackdrop()
        skipNextResumeRefresh = true

        val column = findViewById<View>(R.id.entryColumn)
        BigScreenUi.applyMaxWidth(column, 780)
        val baseTop = column.paddingTop
        val baseBottom = column.paddingBottom
        val baseLeft = column.paddingLeft
        val baseRight = column.paddingRight
        val scrimColor = (getColor(R.color.nothing_bg) and 0x00FFFFFF) or 0xF0000000.toInt()
        val topScrim = findViewById<View?>(R.id.entryTopScrim)?.apply { setBackgroundColor(scrimColor) }
        val bottomScrim = findViewById<View?>(R.id.entryBottomScrim)?.apply { setBackgroundColor(scrimColor) }
        ViewCompat.setOnApplyWindowInsetsListener(column) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            column.updatePadding(
                left = baseLeft + bars.left,
                top = baseTop + bars.top,
                right = baseRight + bars.right,
                bottom = baseBottom + bars.bottom
            )
            topScrim?.layoutParams = topScrim?.layoutParams?.apply { height = bars.top }
            bottomScrim?.layoutParams = bottomScrim?.layoutParams?.apply { height = bars.bottom }
            insets
        }

        findViewById<View>(R.id.entrySetHomeBtn).apply {
            Tactile.press(this)
            setOnClickListener { promptDefaultHome() }
        }
        findViewById<View>(R.id.entryOpenSettingsBtn).apply {
            Tactile.press(this)
            setOnClickListener {
                startActivity(Intent(this@LauncherEntryActivity, NothingSettingsActivity::class.java))
            }
        }
        findViewById<View>(R.id.entryBackupBtn).apply {
            Tactile.press(this)
            setOnClickListener { SetupBackupManager.launchExport(this@LauncherEntryActivity) }
        }
        findViewById<View>(R.id.entryImportBtn)?.apply {
            Tactile.press(this)
            setOnClickListener { SetupBackupManager.launchImport(this@LauncherEntryActivity) }
        }
        findViewById<View>(R.id.entryDeskBtn)?.apply {
            Tactile.press(this)
            setOnClickListener { DeskHudActivity.launch(this@LauncherEntryActivity) }
        }
        findViewById<View>(R.id.entryGoHomeBtn).apply {
            Tactile.press(this)
            setOnClickListener {
                NothingPrefs.get(this@LauncherEntryActivity).onboardingDone = true
                startActivity(
                    Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_HOME)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                finish()
            }
        }

        findViewById<MascotView?>(R.id.entryMascot)?.let { m ->
            PipInteractions.register(m, PipInteractions.Scope.ENTRY)
            m.onMascotTap = { PipCompanionSheet.show(this) }
            m.onMascotLongPress = { PipCompanionSheet.show(this) }
        }
        findViewById<android.widget.ScrollView?>(R.id.entryScroll)
            ?.setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                val dy = scrollY - oldScrollY
                if (dy != 0) {
                    PipInteractions.notifyScroll(
                        PipInteractions.Scope.ENTRY,
                        dx = 0f,
                        dy = dy.toFloat(),
                        fast = kotlin.math.abs(dy) > 90
                    )
                }
            }

        buildPresets()
        bindAccentStrip()
        addV0CalmOnboardingStrip()
        refreshStatus()
        refreshMiniPreview()
        if (savedInstanceState == null && intent?.action == Intent.ACTION_VIEW) {
            if (SetupBackupManager.handleIncomingSetupUri(this, intent.data) {
                    appliedPresetIndex = detectActivePresetIndex()
                    applyEntryBackdrop()
                    buildPresets()
                    bindAccentStrip()
                    refreshStatus()
                    refreshMiniPreview()
                }
            ) {
                intent.data = null
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_VIEW) {
            if (SetupBackupManager.handleIncomingSetupUri(this, intent.data) {
                    appliedPresetIndex = detectActivePresetIndex()
                    applyEntryBackdrop()
                    buildPresets()
                    bindAccentStrip()
                    refreshStatus()
                    refreshMiniPreview()
                }
            ) {
                intent.data = null
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (skipNextResumeRefresh) {
            skipNextResumeRefresh = false
            return
        }
        appliedPresetIndex = detectActivePresetIndex()
        applyEntryBackdrop()
        buildPresets()
        bindAccentStrip()
        addV0CalmOnboardingStrip()
        refreshStatus()
        refreshMiniPreview()
    }

    override fun onDestroy() {
        PipCompanionSheet.dismissActive()
        findViewById<MascotView?>(R.id.entryMascot)?.let { PipInteractions.unregister(it) }
        super.onDestroy()
    }

    private fun bindAccentStrip() {
        val dots = findViewById<LinearLayout?>(R.id.entryAccentDots) ?: return
        val label = findViewById<TextView?>(R.id.entryAccentLabel)
        AccentTheme.populateSwatchStrip(this, dots, label, sizeDp = 24, gapDp = 18) {
            appliedPresetIndex = detectActivePresetIndex()
            applyEntryBackdrop()
            buildPresets()
            refreshStatus()
            refreshMiniPreview()
            findViewById<MascotView?>(R.id.entryMascot)?.reactBeaconFlare()
        }
    }

    private fun addV0CalmOnboardingStrip() {
        val column = findViewById<LinearLayout?>(R.id.entryColumn) ?: return
        column.findViewWithTag<View>("v0_onboarding_strip")?.let { column.removeView(it) }
        val d = resources.displayMetrics.density
        val isHome = com.nothinglauncher.core.LauncherBridge.isDefaultHome(this)
        val activeIdx = if (isHome) 2 else 0
        val row = LinearLayout(this).apply {
            tag = "v0_onboarding_strip"
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, (4 * d).toInt(), 0, (12 * d).toInt())
        }
        val steps = listOf(
            R.string.nt_onboarding_step_look to {
                findViewById<android.widget.ScrollView?>(R.id.entryScroll)?.smoothScrollTo(0, 0)
            },
            R.string.nt_onboarding_step_tune to {
                startActivity(Intent(this, com.nothinglauncher.settings.PixelLabActivity::class.java))
            },
            R.string.nt_onboarding_step_home to {
                promptDefaultHome()
            },
        )
        steps.forEachIndexed { idx, (labelRes, action) ->
            row.addView(TextView(this).apply {
                setText(labelRes)
                textSize = 11.5f
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding((10 * d).toInt(), (8 * d).toInt(), (10 * d).toInt(), (8 * d).toInt())
                setBackgroundResource(if (idx == activeIdx) R.drawable.bg_tile_active else R.drawable.bg_pill_outline)
                setTextColor(getColor(if (idx == activeIdx) R.color.pill_active_text else R.color.text_secondary))
                com.nothinglauncher.core.FontHelper.applySelected(this)
                Tactile.press(this)
                setOnClickListener {
                    Tactile.tick(it)
                    action()
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = (6 * d).toInt()
                }
            })
        }
        column.addView(row, 0)
    }

    private fun applyEntryBackdrop() {
        val scroll = findViewById<View>(R.id.entryScroll) ?: return
        val bg = NothingPrefs.get(this).background
        if (bg == NothingPrefs.Background.BLACK) {
            scroll.setBackgroundColor(android.graphics.Color.BLACK)
        } else {
            scroll.background = DotGridDrawable.forTier(this)
        }
        val lightBars = !LiquidGlassDrawable.isNight(this) && bg != NothingPrefs.Background.BLACK
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = lightBars
            isAppearanceLightNavigationBars = lightBars
        }
    }

    private fun refreshMiniPreview() {
        val card = findViewById<View?>(R.id.entryPreviewCard) ?: return
        val d = resources.displayMetrics.density
        val prefs = NothingPrefs.get(this)
        val sc = AccentTheme.surfaceColors(this, "clock", defaultLight = false)
        val accent = AccentTheme.accentColor(this)

        when (prefs.widgetSurface("clock")) {
            AccentTheme.WidgetSurface.PAPER -> card.setBackgroundResource(R.drawable.bg_tile_light)
            else -> card.background = LiquidGlassDrawable.forCard(this)
        }

        findViewById<DotMatrixClockView?>(R.id.entryPreviewClock)?.apply {
            previewTime = 10 to 9
            dotColor = sc.onDot
            offColor = sc.offDot
        }
        findViewById<View?>(R.id.entryBrandDot)?.let { AccentTheme.tintDot(it, this) }
        findViewById<View?>(R.id.entryPreviewAccentDot)?.let { AccentTheme.tintDot(it, this) }
        findViewById<TextView?>(R.id.entryPreviewSummary)?.setTextColor(sc.textPrimary)
        findViewById<View?>(R.id.entryPreviewPill)?.background = LiquidGlassDrawable.forPill(this)

        val iconsRow = findViewById<LinearLayout?>(R.id.entryPreviewIcons) ?: return
        iconsRow.removeAllViews()
        val style = NothingIconLogic.currentStyle(this)
        val shape = NothingIconLogic.currentShape(this)
        val sizePx = (40 * d).toInt()
        val sampleIcons = listOf(
            R.drawable.ic_wallpaper to 0xFF3E6CE8.toInt(),
            R.drawable.ic_globe to 0xFF2FA168.toInt(),
            R.drawable.ic_play to 0xFFD74238.toInt(),
            R.drawable.ic_tune to 0xFF363842.toInt()
        )
        sampleIcons.forEachIndexed { idx, (glyphRes, bgCol) ->
            val fgRaw = ContextCompat.getDrawable(this, glyphRes)?.mutate()?.apply {
                setTint(android.graphics.Color.WHITE)
            }
            val layers = IconFactory.Layers(
                android.graphics.drawable.ColorDrawable(bgCol),
                if (fgRaw != null) android.graphics.drawable.InsetDrawable(fgRaw, 0.34f) else null,
                null
            )
            val iv = android.widget.ImageView(this).apply {
                setImageDrawable(IconFactory.renderLayers(resources, layers, style, sizePx, shape = shape))
            }
            val lp = LinearLayout.LayoutParams(sizePx, sizePx).apply {
                if (idx > 0) marginStart = (16 * d).toInt()
            }
            iconsRow.addView(iv, lp)
        }
    }

    private fun detectActivePresetIndex(): Int {
        val p = NothingPrefs.get(this)
        return when {
            p.background == NothingPrefs.Background.DOTS &&
                p.accentPalette == AccentTheme.Palette.RED &&
                p.iconStyle == NothingPrefs.IconStyle.COLOR &&
                !p.focusMode &&
                !p.hideHomeLabels -> SetupBackupManager.Preset.TELEMETRY.ordinal
            p.background == NothingPrefs.Background.BLACK &&
                p.accentPalette == AccentTheme.Palette.MONO &&
                p.iconStyle == NothingPrefs.IconStyle.DOTS &&
                p.focusMode &&
                p.hideHomeLabels -> SetupBackupManager.Preset.MONOLITH.ordinal
            p.background == NothingPrefs.Background.DOTS &&
                p.accentPalette == AccentTheme.Palette.PHOSPHOR &&
                p.drawerLayoutMode == NothingPrefs.DrawerLayoutMode.LIST &&
                !p.focusMode -> SetupBackupManager.Preset.COMMAND.ordinal
            p.background == NothingPrefs.Background.WALLPAPER &&
                p.accentPalette == AccentTheme.Palette.DYNAMIC &&
                p.iconStyle == NothingPrefs.IconStyle.GLASS &&
                !p.focusMode -> SetupBackupManager.Preset.STUDIO.ordinal
            else -> -1
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (SetupBackupManager.handleActivityResult(this, requestCode, resultCode, data)) return
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }

    private fun refreshStatus() {
        findViewById<DotMatrixView?>(R.id.entryHero)?.dotColor = AccentTheme.accentColor(this)
        findViewById<MascotView?>(R.id.entryMascot)?.let { mascot ->
            val prefs = NothingPrefs.get(this)
            val show = prefs.showMascot
            mascot.isVisible = show
            if (show) {
                mascot.syncFromPrefs(this)
                mascot.mood = if (prefs.focusMode) MascotView.Mood.FOCUS else MascotView.Mood.HAPPY
                mascot.lookX = when (appliedPresetIndex) {
                    0 -> -0.5f
                    1 -> -0.15f
                    2 -> 0.15f
                    3 -> 0.5f
                    else -> 0f
                }
            }
        }

        val isDefault = isDefaultHome()
        findViewById<TextView>(R.id.entryHomeStatus).apply {
            setText(if (isDefault) R.string.nt_entry_home_active else R.string.nt_entry_home_inactive)
            setTextColor(
                if (isDefault) AccentTheme.accentColor(this@LauncherEntryActivity)
                else getColor(R.color.text_secondary)
            )
        }
        findViewById<View>(R.id.entrySetHomeBtn).visibility =
            if (isDefault) View.GONE else View.VISIBLE

        rebuildCapabilities()
    }

    private fun isDefaultHome(): Boolean =
        com.nothinglauncher.core.LauncherBridge.isDefaultHome(this)

    private fun promptDefaultHome() {
        com.nothinglauncher.core.LauncherBridge.promptDefaultHome(this, 1310)
    }

    private fun buildPresets() {
        val d = resources.displayMetrics.density
        val container = findViewById<LinearLayout>(R.id.entryPresetsContainer)
        container.removeAllViews()
        val presets = SetupBackupManager.Preset.entries

        fun makePresetCard(idx: Int, preset: SetupBackupManager.Preset): LinearLayout {
            val isApplied = idx == appliedPresetIndex
            val signatureColor = when (preset) {
                SetupBackupManager.Preset.TELEMETRY -> AccentTheme.Palette.RED.colorHex
                SetupBackupManager.Preset.MONOLITH -> getColor(R.color.dot_on)
                SetupBackupManager.Preset.COMMAND -> AccentTheme.Palette.PHOSPHOR.colorHex
                SetupBackupManager.Preset.STUDIO -> AccentTheme.Palette.AMBER.colorHex
            }
            return LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(if (isApplied) R.drawable.bg_tile_active else R.drawable.bg_tile_dark)
                val p = (14 * d).toInt()
                setPadding(p, p, p, p)
                val header = LinearLayout(this@LauncherEntryActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(View(this@LauncherEntryActivity).apply {
                        layoutParams = LinearLayout.LayoutParams((8 * d).toInt(), (8 * d).toInt()).apply {
                            marginEnd = (8 * d).toInt()
                        }
                        background = GradientDrawable().apply {
                            shape = GradientDrawable.OVAL
                            setColor(signatureColor)
                        }
                    })
                    addView(TextView(this@LauncherEntryActivity).apply {
                        setText(preset.titleRes)
                        textSize = 14f
                        setTextColor(getColor(if (isApplied) R.color.pill_active_text else R.color.text_primary))
                    })
                }
                addView(header)
                addView(TextView(this@LauncherEntryActivity).apply {
                    setText(preset.subtitleRes)
                    textSize = 11.5f
                    setTextColor(getColor(if (isApplied) R.color.pill_active_text else R.color.text_secondary))
                    if (isApplied) alpha = 0.78f
                })
                Tactile.press(this)
                setOnClickListener {
                    Tactile.confirm(this)
                    appliedPresetIndex = idx
                    SetupBackupManager.applyPreset(this@LauncherEntryActivity, preset)
                    applyEntryBackdrop()
                    Toast.makeText(
                        this@LauncherEntryActivity,
                        getString(preset.titleRes) + " applied",
                        Toast.LENGTH_SHORT
                    ).show()
                    buildPresets()
                    bindAccentStrip()
                    refreshStatus()
                    refreshMiniPreview()
                    findViewById<MascotView?>(R.id.entryMascot)?.reactCelebrate()
                }
            }
        }

        // Clean 2-column grid for mobile & large screens alike
        for (rowStart in presets.indices step 2) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = if (rowStart == 0) 0 else (8 * d).toInt() }
            }
            val first = makePresetCard(rowStart, presets[rowStart]).apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            row.addView(first)
            if (rowStart + 1 < presets.size) {
                row.addView(android.widget.Space(this).apply {
                    layoutParams = LinearLayout.LayoutParams((8 * d).toInt(), 1)
                })
                val second = makePresetCard(rowStart + 1, presets[rowStart + 1]).apply {
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                row.addView(second)
            }
            container.addView(row)
        }
    }

    private fun rebuildCapabilities() {
        val d = resources.displayMetrics.density
        val container = findViewById<LinearLayout>(R.id.entryCapsContainer)
        container.removeAllViews()

        data class Cap(val titleRes: Int, val subRes: Int, val granted: Boolean, val onGrant: () -> Unit)

        val caps = listOf(
            Cap(
                R.string.nt_cap_weather,
                R.string.nt_cap_weather_sub,
                hasPerm(Manifest.permission.ACCESS_COARSE_LOCATION)
            ) { requestPermissions(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION), 1320) },
            Cap(
                R.string.nt_cap_media,
                R.string.nt_cap_media_sub,
                MediaSessionRepository.hasNotificationAccess(this)
            ) { Intents.openNotificationAccess(this) },
            Cap(
                R.string.nt_cap_calendar,
                R.string.nt_cap_calendar_sub,
                hasPerm(Manifest.permission.READ_CALENDAR)
            ) { requestPermissions(arrayOf(Manifest.permission.READ_CALENDAR), 1321) },
            Cap(
                R.string.nt_cap_voice,
                R.string.nt_cap_voice_sub,
                hasPerm(Manifest.permission.RECORD_AUDIO)
            ) { requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1322) },
            Cap(
                R.string.nt_cap_contacts,
                R.string.nt_cap_contacts_sub,
                hasPerm(Manifest.permission.READ_CONTACTS)
            ) { requestPermissions(arrayOf(Manifest.permission.READ_CONTACTS), 1323) },
            Cap(
                R.string.nt_cap_usage,
                R.string.nt_cap_usage_sub,
                hasUsageStats()
            ) { Intents.openUsageAccess(this) },
            Cap(
                R.string.nt_cap_lock,
                R.string.nt_cap_lock_sub,
                NothingLockAccessibilityService.isEnabled(this)
            ) { Intents.openAccessibilitySettings(this) },
            Cap(
                R.string.nt_cap_steps,
                R.string.nt_cap_steps_sub,
                android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q ||
                    hasPerm(Manifest.permission.ACTIVITY_RECOGNITION)
            ) {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                    requestPermissions(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION), 1324)
                }
            }
        )

        val grantedCount = caps.count { it.granted }
        findViewById<TextView?>(R.id.entryReadinessLabel)?.apply {
            text = getString(R.string.nt_readiness_fmt, grantedCount, caps.size)
            setTextColor(
                if (grantedCount == caps.size) AccentTheme.accentColor(this@LauncherEntryActivity)
                else getColor(R.color.text_secondary)
            )
        }
        findViewById<DotBarView?>(R.id.entryReadinessBar)?.apply {
            dotCount = caps.size
            warningThreshold01 = 0.99f
            accentColor = AccentTheme.accentColor(this@LauncherEntryActivity)
            progress01 = grantedCount.toFloat() / caps.size.coerceAtLeast(1)
        }

        caps.forEachIndexed { idx, cap ->
            if (idx > 0) {
                container.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        (1 * d).toInt().coerceAtLeast(1)
                    )
                    setBackgroundColor(getColor(R.color.hairline))
                })
            }
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                val pv = (12 * d).toInt()
                setPadding(0, pv, 0, pv)
                addView(LinearLayout(this@LauncherEntryActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    addView(TextView(this@LauncherEntryActivity).apply {
                        setText(cap.titleRes)
                        textSize = 13.5f
                        setTextColor(getColor(R.color.text_primary))
                    })
                    addView(TextView(this@LauncherEntryActivity).apply {
                        setText(cap.subRes)
                        textSize = 11f
                        setTextColor(getColor(R.color.text_secondary))
                    })
                })
                addView(TextView(this@LauncherEntryActivity).apply {
                    setText(if (cap.granted) R.string.nt_status_active else R.string.nt_status_enable)
                    textSize = 11f
                    setPadding((10 * d).toInt(), (4 * d).toInt(), (10 * d).toInt(), (4 * d).toInt())
                    setBackgroundResource(if (cap.granted) R.drawable.bg_tile_active else R.drawable.bg_pill)
                    // Always crisp active contrast (dark ink over light active badge) regardless of accent color
                    setTextColor(
                        getColor(if (cap.granted) R.color.pill_active_text else R.color.text_primary)
                    )
                })
                setBackgroundResource(R.drawable.fg_ripple_card)
                if (!cap.granted) {
                    isClickable = true
                    isFocusable = true
                    Tactile.press(this, 0.985f)
                    setOnClickListener {
                        Tactile.tick(it)
                        cap.onGrant()
                    }
                } else {
                    setOnClickListener(null)
                    isClickable = false
                    isFocusable = false
                }
            }
            container.addView(row)
        }
    }

    private fun hasPerm(p: String): Boolean =
        ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private fun hasUsageStats(): Boolean =
        com.nothinglauncher.core.LauncherBridge.hasUsageAccess(this)
}
