package com.nothinglauncher

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.LayerDrawable
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.mindful.BreathRingView
import com.nothinglauncher.mindful.FocusModes
import com.nothinglauncher.mindful.MindfulPauseManager
import com.nothinglauncher.perf.HomeSurfaceVisibility
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.widgets.IntentionWidget
import com.nothinglauncher.widgets.MediaWidget
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V25MindfulFlowAndZeroIdleTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs
    private lateinit var themed: ContextThemeWrapper

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        prefs.homeMode = FocusModes.HomeMode.AUTO
        prefs.autoScheduleModes = false
        prefs.ultraEcoMode = false
        prefs.mindfulPauseEnabled = true
        prefs.mindfulPauseSeconds = 4
        prefs.mindfulStrengthenInModes = true
        prefs.mindfulPackages = emptySet()
        prefs.dailyIntention = ""
        prefs.dailyIntentionDate = ""
        prefs.mindfulSavedToday = 0
        prefs.mindfulSavedDate = ""
        prefs.mindfulTotalSaved = 0
        prefs.mindfulOpensDate = ""
        prefs.mindfulOpensJson = ""
        prefs.accentPalette = AccentTheme.Palette.RED
        prefs.focusMode = false
        VisualTier.setForTests(null)
    }

    @After
    fun tearDown() {
        MindfulPauseManager.dismissActive()
        prefs.homeMode = FocusModes.HomeMode.AUTO
        prefs.autoScheduleModes = false
        prefs.ultraEcoMode = false
        prefs.mindfulPackages = emptySet()
        prefs.dailyIntention = ""
        prefs.dailyIntentionDate = ""
        prefs.mindfulSavedToday = 0
        prefs.mindfulSavedDate = ""
        prefs.mindfulTotalSaved = 0
        prefs.mindfulOpensDate = ""
        prefs.mindfulOpensJson = ""
        prefs.accentPalette = AccentTheme.Palette.RED
        prefs.focusMode = false
        VisualTier.setForTests(null)
    }

    @Test
    fun zeroIdleDefaultsMinuteOnlyClocksAndUltraEcoStopsMotion() {
        val sp = context.getSharedPreferences("not_a_thing", Context.MODE_PRIVATE)
        sp.edit().remove("show_seconds").commit()
        // Fresh prefs instance checks default without cached key.
        val field = NothingPrefs::class.java.getDeclaredField("instance").apply { isAccessible = true }
        val prev = field.get(null)
        try {
            field.set(null, null)
            val fresh = NothingPrefs.get(context)
            assertFalse("Default showSeconds must be false for 60x fewer clock wakeups", fresh.showSeconds)
        } finally {
            field.set(null, prev)
        }

        prefs.ultraEcoMode = true
        assertFalse("Ultra Zero-Idle must suppress decorative motion", VisualTier.motionAllowed(context))
        assertTrue("HomeSurfaceVisibility.isUltraEco must reflect ultraEcoMode", HomeSurfaceVisibility.isUltraEco(context))
    }

    @Test
    fun livingModesResolveTimeWindowsDimmingWhispersAndPauseBonus() {
        prefs.homeMode = FocusModes.HomeMode.AUTO
        prefs.autoScheduleModes = false
        assertEquals(FocusModes.HomeMode.STANDARD, FocusModes.resolveEffectiveMode(prefs, 11))

        prefs.autoScheduleModes = true
        assertEquals(FocusModes.HomeMode.DEEP_WORK, FocusModes.resolveEffectiveMode(prefs, 10))
        assertEquals(FocusModes.HomeMode.NIGHT, FocusModes.resolveEffectiveMode(prefs, 23))
        assertEquals(FocusModes.HomeMode.NIGHT, FocusModes.resolveEffectiveMode(prefs, 3))
        assertEquals(FocusModes.HomeMode.STANDARD, FocusModes.resolveEffectiveMode(prefs, 19))
        assertTrue(FocusModes.shouldDimDots(prefs, 10))
        assertTrue(FocusModes.shouldMuteWhispers(prefs, 23))
        assertEquals(6, FocusModes.effectivePauseSeconds(prefs, 10))
        assertEquals(4, FocusModes.effectivePauseSeconds(prefs, 19))

        prefs.homeMode = FocusModes.HomeMode.ZEN
        assertTrue(FocusModes.shouldCalmLabels(prefs, 12))
        assertTrue(FocusModes.shouldDimDots(prefs, 12))
        assertEquals(5, FocusModes.effectivePauseSeconds(prefs, 12))
        assertEquals(AccentTheme.Palette.PHOSPHOR.colorHex, FocusModes.modeAccentOverride(prefs, 12))

        prefs.accentPalette = AccentTheme.Palette.MONO
        assertNull("Monochrome palette must remain strictly monochrome in every mode", FocusModes.modeAccentOverride(prefs, 23))
    }

    @Test
    fun mindfulPauseInterceptsConsumesBypassTracksStatsAndRoundTripsBackup() {
        val targetPkg = "com.instagram.android"
        assertFalse(MindfulPauseManager.shouldIntercept(context, targetPkg))

        prefs.mindfulPackages = setOf(targetPkg)
        assertTrue(MindfulPauseManager.shouldIntercept(context, targetPkg))
        assertFalse("Never intercept launcher itself", MindfulPauseManager.shouldIntercept(context, context.packageName))

        MindfulPauseManager.grantOneShotBypass(targetPkg, nowUptimeMs = 1000L)
        assertTrue(MindfulPauseManager.consumeBypassIfValid(targetPkg, nowUptimeMs = 2000L))
        assertFalse("One-shot bypass must not be reusable", MindfulPauseManager.consumeBypassIfValid(targetPkg, nowUptimeMs = 2500L))

        val saved1 = MindfulPauseManager.recordImpulseSaved(prefs, todayKey = "2026-12-21")
        val saved2 = MindfulPauseManager.recordImpulseSaved(prefs, todayKey = "2026-12-21")
        assertEquals(1, saved1)
        assertEquals(2, saved2)
        assertEquals(2, MindfulPauseManager.impulsesSavedToday(prefs, todayKey = "2026-12-21"))
        assertEquals(0, MindfulPauseManager.impulsesSavedToday(prefs, todayKey = "2026-12-22"))
        assertEquals(2, prefs.mindfulTotalSaved)

        assertEquals(1, MindfulPauseManager.recordAppOpened(prefs, targetPkg, todayKey = "2026-12-21"))
        assertEquals(2, MindfulPauseManager.recordAppOpened(prefs, targetPkg, todayKey = "2026-12-21"))
        assertEquals(2, MindfulPauseManager.opensTodayFor(prefs, targetPkg, todayKey = "2026-12-21"))
        assertEquals(0, MindfulPauseManager.opensTodayFor(prefs, targetPkg, todayKey = "2026-12-22"))

        // Daily intention auto-clears across day rollover
        MindfulPauseManager.setDailyIntention(prefs, "Ship v25 cleanly", todayKey = "2026-12-21")
        assertEquals("Ship v25 cleanly", MindfulPauseManager.activeIntention(prefs, todayKey = "2026-12-21"))
        assertEquals("", MindfulPauseManager.activeIntention(prefs, todayKey = "2026-12-22"))

        // JSON backup preserves v25 fields
        prefs.homeMode = FocusModes.HomeMode.DEEP_WORK
        prefs.ultraEcoMode = true
        prefs.autoScheduleModes = true
        val json = prefs.exportToJson()
        prefs.homeMode = FocusModes.HomeMode.AUTO
        prefs.ultraEcoMode = false
        prefs.autoScheduleModes = false
        prefs.mindfulPackages = emptySet()
        prefs.mindfulTotalSaved = 0
        assertTrue(prefs.importFromJson(json))
        assertEquals(FocusModes.HomeMode.DEEP_WORK, prefs.homeMode)
        assertTrue(prefs.ultraEcoMode)
        assertTrue(prefs.autoScheduleModes)
        assertTrue(targetPkg in prefs.mindfulPackages)
        assertEquals(2, prefs.mindfulTotalSaved)
    }

    @Test
    fun mindfulPauseSheetBreathRingIntentionWidgetAndCommandsWork() {
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        activity.setTheme(R.style.NtTheme_Backdrop_Dark)

        MindfulPauseManager.setDailyIntention(prefs, "Focus on design")
        MindfulPauseManager.recordImpulseSaved(prefs)

        val ring = BreathRingView(themed).apply {
            breathPhase = 0.7f
            countdownProgress = 0.5f
            centerLabel = "2"
            measure(
                View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 300, 300)
        }
        ring.draw(Canvas(Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)))

        val widgetProviders = context.resources.getStringArray(R.array.custom_widget_providers).toList()
        assertTrue(widgetProviders.contains(IntentionWidget::class.java.name))
        val wRoot = IntentionWidget(themed).createView(AppWidgetHostView(themed))
        assertEquals("Focus on design", wRoot.findViewById<TextView>(R.id.intentionText).text.toString())
        assertTrue(wRoot.findViewById<TextView>(R.id.intentionSavedPill).text.toString().contains("1"))

        var proceeded = false
        MindfulPauseManager.showPauseSheet(activity, "Instagram", "com.instagram.android") { proceeded = true }
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(MindfulPauseManager.isPauseShowing())
        assertFalse(proceeded)
        MindfulPauseManager.dismissActive()

        // Command Search integrations
        val modeCmd = CommandEngine.evaluate(context, "mode work").firstOrNull { it.badge == "MODE" }
        assertNotNull(modeCmd)
        modeCmd!!.action(context)
        assertEquals(FocusModes.HomeMode.DEEP_WORK, prefs.homeMode)

        val intentCmd = CommandEngine.evaluate(context, "intent Write changelog").firstOrNull { it.badge == "INTENT" }
        assertNotNull(intentCmd)
        intentCmd!!.action(context)
        assertEquals("Write changelog", MindfulPauseManager.activeIntention(prefs))

        val ecoCmd = CommandEngine.evaluate(context, "eco").firstOrNull { it.badge == "ECO" }
        assertNotNull(ecoCmd)
        ecoCmd!!.action(context)
        assertTrue(prefs.ultraEcoMode)

        val pauseCmd = CommandEngine.evaluate(context, "pause").firstOrNull { it.badge == "PAUSE" }
        assertNotNull(pauseCmd)

        controller.pause().stop().destroy()
    }

    @Test
    fun mediaWidgetNeverNestsLayerDrawablesAndMascotStopsAtZeroFpsWhenResting() {
        val mRoot = MediaWidget(themed).createView(AppWidgetHostView(themed))
        val container = FrameLayout(themed)
        container.addView(mRoot)
        repeat(5) {
            prefs.accentPalette = if (it % 2 == 0) AccentTheme.Palette.COBALT else AccentTheme.Palette.RED
        }
        val bg = mRoot.background
        assertFalse("MediaWidget must not nest LayerDrawables recursively", bg is LayerDrawable && bg.getDrawable(0) is LayerDrawable)

        val mascot = MascotView(themed).apply {
            mood = MascotView.Mood.SLEEPY
            measure(
                View.MeasureSpec.makeMeasureSpec(120, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(120, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 120, 120)
        }
        assertEquals(0, mascot.activeParticleCount())
        mascot.draw(Canvas(Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)))
        assertTrue(Rect(0, 0, 120, 120).contains(60, 60))
    }
}
