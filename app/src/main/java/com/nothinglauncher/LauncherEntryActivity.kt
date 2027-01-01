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
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.LauncherDataStore
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.core.design.SpringMotion

/**
 * Calm 1-screen first-run experience for Not a Thing v1.0:
 * Choose **Obsidian** / **Paper** / **Adaptive**, set default home, and enter Home.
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        selectedChoice = detectCurrentChoice()

        rootFrame = FrameLayout(this)
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(36), dp(24), dp(28))
        }
        BigScreenUi.applyMaxWidth(col, 520)
        ViewCompat.setOnApplyWindowInsetsListener(col) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(
                left = dp(24) + bars.left,
                top = dp(32) + bars.top,
                right = dp(24) + bars.right,
                bottom = dp(28) + bars.bottom
            )
            insets
        }

        val eyebrow = TextView(this).apply {
            text = "NOT A THING · V1.0"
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
            text = "Calm, instant, zero telemetry. Pick a look to start."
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
            textSize = 10f
            letterSpacing = 0.12f
            alpha = 0.65f
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            setPadding(0, dp(8), 0, 0)
        }
        previewCard.addView(previewDot)
        previewCard.addView(previewTime)
        previewCard.addView(previewMeta)

        // 3 crisp Look choices (Obsidian / Paper / Adaptive)
        val lookRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(20)
                bottomMargin = dp(24)
            }
        }
        val choices = listOf(
            Triple("obsidian", "Obsidian", "Matte dark"),
            Triple("paper", "Paper", "Warm light"),
            Triple("adaptive", "Adaptive", "Wallpaper tint")
        )
        lookCards.clear()
        choices.forEachIndexed { idx, (id, label, sub) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(10), dp(14), dp(10), dp(14))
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
                    alpha = 0.65f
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
            lookRow.addView(
                card,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = dp(10)
                }
            )
        }

        val spacer = View(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, 0, 1f)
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
            text = "Enter Home"
            textSize = 14f
            gravity = Gravity.CENTER
            minHeight = dp(48)
            FontHelper.applySelected(this, FontHelper.Weight.MEDIUM)
            isClickable = true
            isFocusable = true
            Tactile.press(this, 0.97f)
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

        col.addView(eyebrow)
        col.addView(title)
        col.addView(subtitle)
        col.addView(previewCard, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(lookRow)
        col.addView(spacer)
        col.addView(setHomeBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        })
        col.addView(enterHomeBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        rootFrame.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER_HORIZONTAL))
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
        BootPrefs.snapshot.themeMode == BootPrefs.ThemeMode.LIGHT -> "paper"
        else -> "obsidian"
    }

    private fun applyChoice(id: String) {
        val prefs = NothingPrefs.get(this)
        when (id) {
            "paper" -> {
                LauncherDataStore.setThemeMode(this, BootPrefs.ThemeMode.LIGHT)
                LauncherDataStore.setLookPreset(this, BootPrefs.LookPreset.LUCENT)
                prefs.background = NothingPrefs.Background.DOTS
                AccentTheme.applySurfacePreset(this, AccentTheme.SurfacePreset.PAPER)
            }
            "adaptive" -> {
                LauncherDataStore.setThemeMode(this, BootPrefs.ThemeMode.SYSTEM)
                LauncherDataStore.setLookPreset(this, BootPrefs.LookPreset.ADAPTIVE)
                prefs.background = NothingPrefs.Background.WALLPAPER
                AccentTheme.applySurfacePreset(this, AccentTheme.SurfacePreset.DEFAULT)
            }
            else -> {
                LauncherDataStore.setThemeMode(this, BootPrefs.ThemeMode.DARK)
                LauncherDataStore.setLookPreset(this, BootPrefs.LookPreset.LUCENT)
                prefs.background = NothingPrefs.Background.DOTS
                AccentTheme.applySurfacePreset(this, AccentTheme.SurfacePreset.DARK)
            }
        }
        prefs.setWidgetSurface("clock", AccentTheme.WidgetSurface.DEFAULT)
        prefs.accentPalette = AccentTheme.Palette.RED
        AccentTheme.notifyThemeChanged()
    }

    private fun renderLookState(eyebrow: TextView, title: TextView, subtitle: TextView, previewMeta: TextView) {
        val isPaper = selectedChoice == "paper"
        val isDark = !isPaper
        val d = resources.displayMetrics.density
        val bg = if (isPaper) DesignTokens.PAPER_SURFACE else DesignTokens.OBSIDIAN_SURFACE
        val ink = if (isPaper) DesignTokens.PAPER_INK else DesignTokens.OBSIDIAN_INK
        val sec = if (isPaper) 0xFF545A68.toInt() else 0xFF9EA4B2.toInt()
        val accent = if (isDark) DesignTokens.SIGNAL_RED_DARK else DesignTokens.SIGNAL_RED_LIGHT

        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = isPaper
            isAppearanceLightNavigationBars = isPaper
        }
        rootFrame.setBackgroundColor(bg)
        eyebrow.setTextColor(accent)
        title.setTextColor(ink)
        subtitle.setTextColor(sec)
        previewTime.setTextColor(ink)
        previewMeta.setTextColor(sec)
        previewDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(accent)
        }
        previewCard.background = LucentSurfaceDrawable(
            cornerRadiusPx = 26f * d,
            darkMode = isDark,
            density = d,
            tintColor = if (selectedChoice == "adaptive") AccentTheme.resolveDynamicAccent(this) else Color.TRANSPARENT,
            look = if (selectedChoice == "adaptive") LucentSurfaceDrawable.Look.ADAPTIVE else LucentSurfaceDrawable.Look.LUCENT
        )
        lookCards.forEach { (id, card) ->
            val selected = id == selectedChoice
            card.background = LucentSurfaceDrawable(
                cornerRadiusPx = 18f * d,
                darkMode = isDark,
                density = d,
                accentStrokeColor = if (selected) accent else 0,
                look = LucentSurfaceDrawable.Look.LUCENT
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
            @Suppress("DEPRECATION")
            startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), REQUEST_HOME)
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
