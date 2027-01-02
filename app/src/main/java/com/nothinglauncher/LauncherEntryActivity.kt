package com.nothinglauncher

import android.app.role.RoleManager
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.NothingControls
import com.nothinglauncher.core.NothingThemeHost
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.LauncherDataStore
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.home.NothingLauncher

/**
 * Calm 1-screen first-run & setup hub experience for Not a Thing v1.5:
 * Choose **Obsidian** / **Paper** / **AMOLED** / **Adaptive**, set default home, and enter Home.
 * Permissions live calmly inside Settings -> System -> Permissions & Capabilities.
 */
class LauncherEntryActivity : AppCompatActivity() {

    private lateinit var rootFrame: FrameLayout
    private lateinit var previewCard: LinearLayout
    private lateinit var previewTime: TextView
    private lateinit var previewDot: View
    private lateinit var setHomeBtn: TextView
    private lateinit var enterHomeBtn: TextView
    private val lookCards = mutableListOf<Pair<String, LinearLayout>>()
    private var selectedChoice = "obsidian"
    private var isHubMode = false

    override fun onCreate(savedInstanceState: Bundle?) {
        NothingThemeHost.syncLocalNightMode(this)
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        isHubMode = intent?.getBooleanExtra("hub", false) == true
        selectedChoice = detectCurrentChoice()

        rootFrame = FrameLayout(this)
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(24), dp(24), dp(28))
        }
        BigScreenUi.applyMaxWidth(col, 540)

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(col, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        ViewCompat.setOnApplyWindowInsetsListener(col) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(
                left = dp(24) + bars.left,
                top = dp(24) + bars.top,
                right = dp(24) + bars.right,
                bottom = dp(28) + bars.bottom
            )
            insets
        }

        if (isHubMode) {
            val topBar = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.END
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(4)
                }
                addView(NothingControls.circularIconButton(this@LauncherEntryActivity, R.drawable.ic_close, "Close") {
                    finish()
                })
            }
            col.addView(topBar)
        }

        val eyebrow = TextView(this).apply {
            text = "NOT A THING · V1.5"
            textSize = 11f
            letterSpacing = 0.14f
            gravity = Gravity.CENTER
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
        }
        val title = TextView(this).apply {
            text = "Feels like home."
            textSize = 32f
            gravity = Gravity.CENTER
            FontHelper.applySelected(this, FontHelper.Weight.SEMIBOLD)
            setPadding(0, dp(8), 0, dp(6))
        }
        val subtitle = TextView(this).apply {
            text = "Calm, cohesive, zero telemetry. Pick a surface to start."
            textSize = 14f
            gravity = Gravity.CENTER
            FontHelper.applySelected(this)
            setPadding(0, 0, 0, dp(24))
        }

        // Live minimalist hero clock preview
        previewCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(30), dp(24), dp(30))
        }
        previewDot = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(dp(8), dp(8)).apply { bottomMargin = dp(10) }
        }
        previewTime = TextView(this).apply {
            text = "10:09"
            textSize = 54f
            letterSpacing = -0.04f
            FontHelper.applySelected(this, FontHelper.Weight.SEMIBOLD)
        }
        val previewMeta = TextView(this).apply {
            text = "LUCENT · GEIST · SIGNAL RED"
            textSize = 10.5f
            letterSpacing = 0.12f
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            setPadding(0, dp(8), 0, 0)
        }
        previewCard.addView(previewDot)
        previewCard.addView(previewTime)
        previewCard.addView(previewMeta)

        // 2x2 crisp surface choices (Obsidian / Paper / AMOLED / Adaptive)
        val choicesGrid = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(20)
                bottomMargin = dp(20)
            }
        }
        val choices = listOf(
            Triple("obsidian", "Obsidian", "Matte dark"),
            Triple("paper", "Paper", "Warm light"),
            Triple("amoled", "AMOLED", "True black"),
            Triple("adaptive", "Adaptive", "Wallpaper tint")
        )
        lookCards.clear()
        choices.chunked(2).forEachIndexed { rowIdx, pair ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (rowIdx > 0) topMargin = dp(10)
                }
            }
            pair.forEachIndexed { idx, (id, label, sub) ->
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    minimumHeight = dp(64)
                    setPadding(dp(12), dp(14), dp(12), dp(14))
                    isClickable = true
                    isFocusable = true
                    addView(TextView(this@LauncherEntryActivity).apply {
                        text = label
                        textSize = 13.5f
                        gravity = Gravity.CENTER
                        FontHelper.applySelected(this, FontHelper.Weight.SEMIBOLD)
                    })
                    addView(TextView(this@LauncherEntryActivity).apply {
                        text = sub
                        textSize = 11f
                        gravity = Gravity.CENTER
                        FontHelper.applySelected(this)
                        setPadding(0, dp(2), 0, 0)
                    })
                    Tactile.press(this, 0.96f)
                    setOnClickListener {
                        selectedChoice = id
                        applyChoice(id)
                        SpringMotion.pulseScale(this, 0.95f)
                        renderLookState(eyebrow, title, subtitle, previewMeta)
                    }
                }
                lookCards += id to card
                row.addView(
                    card,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx > 0) marginStart = dp(10)
                    }
                )
            }
            choicesGrid.addView(row)
        }

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(16), 1f)
        }

        setHomeBtn = TextView(this).apply {
            textSize = 14.5f
            gravity = Gravity.CENTER
            minHeight = dp(52)
            FontHelper.applySelected(this, FontHelper.Weight.SEMIBOLD)
            isClickable = true
            isFocusable = true
            Tactile.press(this, 0.97f, tickOnUp = false)
            setOnClickListener {
                Tactile.confirm(it)
                promptDefaultHome()
            }
        }
        enterHomeBtn = TextView(this).apply {
            text = if (isHubMode) getString(R.string.nt_batch_done_btn) else "Enter Home"
            textSize = 14f
            gravity = Gravity.CENTER
            minHeight = dp(48)
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            isClickable = true
            isFocusable = true
            Tactile.press(this, 0.97f)
            setOnClickListener {
                NothingPrefs.get(this@LauncherEntryActivity).onboardingDone = true
                if (!isHubMode) {
                    startActivity(
                        Intent(this@LauncherEntryActivity, NothingLauncher::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    )
                }
                finish()
            }
        }

        col.addView(eyebrow)
        col.addView(title)
        col.addView(subtitle)
        col.addView(previewCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(choicesGrid)
        col.addView(spacer)
        col.addView(setHomeBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })
        col.addView(enterHomeBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        rootFrame.addView(scroll, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL))
        setContentView(rootFrame)
        renderLookState(eyebrow, title, subtitle, previewMeta)

        if (savedInstanceState == null && intent?.action == Intent.ACTION_VIEW) {
            if (SetupBackupManager.handleIncomingSetupUri(this, intent.data) {
                    selectedChoice = detectCurrentChoice()
                    renderLookState(eyebrow, title, subtitle, previewMeta)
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
            SetupBackupManager.handleIncomingSetupUri(this, intent.data) {
                recreate()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        updateHomeButton()
    }

    private fun detectCurrentChoice(): String = when {
        BootPrefs.snapshot.lookPreset == BootPrefs.LookPreset.ADAPTIVE -> "adaptive"
        BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.BLACK -> "amoled"
        BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.LIGHT -> "paper"
        else -> "obsidian"
    }

    private fun applyChoice(id: String) {
        val prefs = NothingPrefs.get(this)
        when (id) {
            "paper" -> {
                LauncherDataStore.applySnapshot(this) {
                    it.copy(
                        themeMode = BootPrefs.ThemeMode.LIGHT,
                        lookPreset = BootPrefs.LookPreset.LUCENT,
                    )
                }
                if (!isHubMode) {
                    prefs.background = NothingPrefs.Background.DOTS
                    AccentTheme.applySurfacePreset(this, AccentTheme.SurfacePreset.PAPER)
                }
            }
            "amoled" -> {
                LauncherDataStore.applySnapshot(this) {
                    it.copy(
                        themeMode = BootPrefs.ThemeMode.BLACK,
                        lookPreset = BootPrefs.LookPreset.CLASSIC,
                    )
                }
                if (!isHubMode) {
                    prefs.background = NothingPrefs.Background.BLACK
                    AccentTheme.applySurfacePreset(this, AccentTheme.SurfacePreset.DARK)
                }
            }
            "adaptive" -> {
                LauncherDataStore.applySnapshot(this) {
                    it.copy(
                        themeMode = BootPrefs.ThemeMode.SYSTEM,
                        lookPreset = BootPrefs.LookPreset.ADAPTIVE,
                    )
                }
                if (!isHubMode) {
                    prefs.background = NothingPrefs.Background.WALLPAPER
                    AccentTheme.applySurfacePreset(this, AccentTheme.SurfacePreset.DEFAULT)
                }
            }
            else -> {
                LauncherDataStore.applySnapshot(this) {
                    it.copy(
                        themeMode = BootPrefs.ThemeMode.DARK,
                        lookPreset = BootPrefs.LookPreset.LUCENT,
                    )
                }
                if (!isHubMode) {
                    prefs.background = NothingPrefs.Background.DOTS
                    AccentTheme.applySurfacePreset(this, AccentTheme.SurfacePreset.DARK)
                }
            }
        }
        if (!isHubMode) {
            prefs.setWidgetSurface("clock", AccentTheme.WidgetSurface.DEFAULT)
            prefs.accentPalette = AccentTheme.Palette.RED
            LauncherDataStore.clearAccentHue(this)
        }
        AccentTheme.notifyThemeChanged()
    }

    private fun renderLookState(eyebrow: TextView, title: TextView, subtitle: TextView, previewMeta: TextView) {
        val snap = LucentSurfaces.snapshot(this)
        val isPaper = selectedChoice == "paper"
        val isAmoled = selectedChoice == "amoled"
        val isDark = !isPaper
        val d = resources.displayMetrics.density
        val bg = when {
            isAmoled -> DesignTokens.AMOLED_BLACK
            isPaper -> DesignTokens.PAPER_SURFACE
            else -> DesignTokens.OBSIDIAN_SURFACE
        }
        val ink = if (isPaper) DesignTokens.PAPER_INK else DesignTokens.OBSIDIAN_INK
        val sec = if (isPaper) DesignTokens.PAPER_INK_SECONDARY else DesignTokens.OBSIDIAN_INK_SECONDARY
        val accent = if (isDark) DesignTokens.SIGNAL_RED_DARK else DesignTokens.SIGNAL_RED_LIGHT

        NothingThemeHost.applySystemBars(this, snap)
        rootFrame.setBackgroundColor(bg)
        eyebrow.setTextColor(accent)
        title.setTextColor(ink)
        subtitle.setTextColor(sec)
        previewTime.setTextColor(ink)
        previewMeta.setTextColor(sec)
        previewMeta.text = when (selectedChoice) {
            "amoled" -> "AMOLED · CLASSIC · TRUE BLACK"
            "adaptive" -> "ADAPTIVE · WALLPAPER · LIVE TINT"
            "paper" -> "PAPER · LUCENT · WARM LIGHT"
            else -> "OBSIDIAN · LUCENT · SIGNAL RED"
        }
        previewDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent)
        }
        previewCard.background = LucentSurfaceDrawable(
            cornerRadiusPx = snap.tileRadiusPx,
            darkMode = isDark,
            density = d,
            amoled = isAmoled,
            tintColor = if (selectedChoice == "adaptive") AccentTheme.resolveDynamicAccent(this) else Color.TRANSPARENT,
            look = when (selectedChoice) {
                "adaptive" -> LucentSurfaceDrawable.Look.ADAPTIVE
                "amoled" -> LucentSurfaceDrawable.Look.CLASSIC
                else -> LucentSurfaceDrawable.Look.LUCENT
            }
        )
        lookCards.forEach { (id, card) ->
            val selected = id == selectedChoice
            card.background = LucentSurfaceDrawable(
                cornerRadiusPx = snap.cardRadiusPx,
                darkMode = isDark,
                density = d,
                amoled = isAmoled,
                accentStrokeColor = if (selected) accent else 0,
                look = if (isAmoled) LucentSurfaceDrawable.Look.CLASSIC else LucentSurfaceDrawable.Look.LUCENT
            )
            for (i in 0 until card.childCount) {
                (card.getChildAt(i) as? TextView)?.setTextColor(if (i == 0) ink else sec)
            }
        }
        setHomeBtn.background = GradientDrawable().apply {
            cornerRadius = 999f * d
            setColor(ink)
        }
        setHomeBtn.setTextColor(bg)
        enterHomeBtn.setTextColor(sec)
        updateHomeButton()
    }

    private fun updateHomeButton() {
        val isDef = isDefaultHome()
        setHomeBtn.text = if (isDef) "Default Home Active" else "Set as Default Home"
    }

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

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (requestCode == REQUEST_HOME) {
            updateHomeButton()
            return
        }
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
    }

    companion object {
        private const val REQUEST_HOME = 402
    }
}
