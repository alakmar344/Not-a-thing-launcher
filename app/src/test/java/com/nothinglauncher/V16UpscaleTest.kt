package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.widgets.QuickTogglesWidget
import com.nothinglauncher.widgets.VitalsWidget
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V16UpscaleTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.clearAllWidgetSurfaces()
        prefs.accentPalette = AccentTheme.Palette.RED
        prefs.focusMode = false
        prefs.focusAutoSound = false
        prefs.focusSessionsDate = ""
        prefs.focusSessionsCount = 0
        prefs.focusMinutesToday = 0
        FocusSoundEngine.stop()
    }

    @After
    fun tearDown() {
        FocusSoundEngine.stop()
        prefs.clearAllWidgetSurfaces()
        prefs.focusAutoSound = false
        prefs.focusMode = false
        prefs.accentPalette = AccentTheme.Palette.RED
    }

    @Test
    fun dotBarViewAndUpscaledCustomViewsMeasureAndDrawCleanly() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val bmp = Bitmap.createBitmap(320, 220, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        fun render(v: View, w: Int, h: Int) {
            v.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
            )
            v.layout(0, 0, w, h)
            v.draw(canvas)
        }

        val bar = DotBarView(themed).apply {
            dotCount = 16
            progress01 = 0.45f
            accentColor = AccentTheme.Palette.PHOSPHOR.colorHex
        }
        render(bar, 240, 20)
        bar.progress01 = 0.92f
        bar.applySurfaceColors(AccentTheme.surfaceColors(themed, "vitals", defaultLight = false))
        render(bar, 240, 20)

        val analog = AnalogDotClockView(themed).apply {
            accentColor = AccentTheme.Palette.COBALT.colorHex
        }
        render(analog, 200, 200)

        val ring = DotRingGaugeView(themed).apply {
            progress01 = 0.75f
            highlightActive = true
            centerText = "12:00"
            subtitle = "FOCUS"
            accentColor = AccentTheme.Palette.AMBER.colorHex
        }
        render(ring, 200, 200)

        val sw = NothingSwitch(themed)
        sw.setChecked(true, animate = false, notify = false)
        sw.refreshAccent()
        render(sw, 96, 52)
        assertTrue(sw.isChecked)

        val glyph = GlyphMatrixCanvasView(themed).apply {
            isAudioActive = true
            timerRunning = true
            timerProgress01 = 0.6f
        }
        render(glyph, 280, 220)
    }

    @Test
    fun surfacePresetsCoverAllSixteenWidgetsAndQuickTogglesAdapts() {
        assertTrue(AccentTheme.WIDGET_SURFACE_KEYS.any { it.first == "toggles" })
        assertTrue(AccentTheme.WIDGET_SURFACE_KEYS.any { it.first == "bento_stack" })
        assertTrue(AccentTheme.WIDGET_SURFACE_KEYS.any { it.first == "year_dots" })
        assertTrue(AccentTheme.WIDGET_SURFACE_KEYS.any { it.first == "companion" })
        assertTrue(AccentTheme.WIDGET_SURFACE_KEYS.any { it.first == "intention" })
        assertEquals(18, AccentTheme.WIDGET_SURFACE_KEYS.size)

        AccentTheme.applySurfacePreset(context, AccentTheme.SurfacePreset.PAPER)
        for ((key, _) in AccentTheme.WIDGET_SURFACE_KEYS) {
            assertEquals(AccentTheme.WidgetSurface.PAPER, prefs.widgetSurface(key))
        }

        val scPaper = AccentTheme.surfaceColors(context, "toggles", defaultLight = false)
        assertEquals(context.getColor(R.color.ink), scPaper.textPrimary)

        val host = AppWidgetHostView(context)
        val togglesView = QuickTogglesWidget(context).createView(host)
        assertNotNull(togglesView.findViewById<View>(R.id.wtTorch))

        val vitalsView = VitalsWidget(context).createView(host)
        val label = vitalsView.findViewById<TextView>(R.id.vitalsLabel)
        assertEquals(context.getString(R.string.vitals_storage), label.text.toString())
        vitalsView.performClick()
        assertEquals(context.getString(R.string.vitals_ram), label.text.toString())
        vitalsView.performClick()
        assertEquals(context.getString(R.string.battery), label.text.toString())
        vitalsView.performClick()
        assertEquals(context.getString(R.string.vitals_screen), label.text.toString())

        AccentTheme.applySurfacePreset(context, AccentTheme.SurfacePreset.DEFAULT)
        assertTrue(prefs.allWidgetSurfaces().isEmpty())
    }

    @Test
    fun focusTimerRecordsCompletedDailySessionsAndStopsOwnedSoundscape() {
        prefs.timerStopwatchMode = false
        prefs.timerDurationMs = 25 * 60_000L
        prefs.timerRemainingMs = 25 * 60_000L
        prefs.timerRunning = false
        prefs.focusAutoSound = true
        prefs.soundscapePreset = 2 // RAIN

        val t0 = 1_735_000_000_000L
        FocusTimerRepository.toggleStartPause(context, nowMs = t0)
        assertEquals(FocusSoundEngine.Profile.RAIN, FocusSoundEngine.current)

        // Complete countdown beyond 25m
        val finished = FocusTimerRepository.snapshot(context, nowMs = t0 + 25 * 60_000L + 500L)
        assertTrue(finished.finished)
        assertFalse(finished.running)
        assertEquals(1, finished.completedToday)
        assertEquals(25, finished.focusMinutesToday)
        assertEquals(FocusSoundEngine.Profile.OFF, FocusSoundEngine.current)

        // Repeated polling after finish must not double-count.
        val polledAgain = FocusTimerRepository.snapshot(context, nowMs = t0 + 26 * 60_000L)
        assertEquals(1, polledAgain.completedToday)
        assertEquals(25, polledAgain.focusMinutesToday)

        // Day rollover reports 0 until a new session finishes today.
        val nextDayStats = FocusTimerRepository.todayStats(context, nowMs = t0 + 48 * 3600_000L)
        assertEquals(0 to 0, nextDayStats)
    }

    @Test
    fun hardwareBatteryTelemetryAndNotificationAgeFormattingWorkCleanly() {
        val bat = HardwareControlRepository.readBattery(context, force = true)
        assertTrue(bat.levelPct == -1 || bat.levelPct in 0..100)

        val now = 1_735_000_000_000L
        assertEquals("NOW", NotificationDigestRepository.formatRelativeAge(0L, now))
        assertEquals("NOW", NotificationDigestRepository.formatRelativeAge(now - 30_000L, now))
        assertEquals("12M", NotificationDigestRepository.formatRelativeAge(now - 12 * 60_000L, now))
        assertEquals("3H", NotificationDigestRepository.formatRelativeAge(now - 3 * 3600_000L, now))
        assertEquals("2D", NotificationDigestRepository.formatRelativeAge(now - 49 * 3600_000L, now))
    }

    @Test
    fun commandEngineV16SupportsRadixSplitTipDatesAndStudioActions() {
        val toHex = CommandEngine.evaluate(context, "255 to hex").firstOrNull { it.badge == "DEV" }
        assertNotNull(toHex)
        assertEquals("0xFF", toHex!!.title)

        val toBin = CommandEngine.evaluate(context, "10 to bin").firstOrNull { it.badge == "DEV" }
        assertNotNull(toBin)
        assertEquals("0b1010", toBin!!.title)

        val toDec = CommandEngine.evaluate(context, "0xff to dec").firstOrNull { it.badge == "DEV" }
        assertNotNull(toDec)
        assertEquals("255", toDec!!.title)

        val split = CommandEngine.evaluate(context, "split 120 by 4").firstOrNull { it.badge == "MATH" }
        assertNotNull(split)
        assertEquals("30 / person", split!!.title)

        val tip = CommandEngine.evaluate(context, "tip 20% on 50").firstOrNull { it.badge == "MATH" }
        assertNotNull(tip)
        assertTrue(tip!!.title.startsWith("60 total"))

        val week = CommandEngine.evaluate(context, "week").firstOrNull { it.badge == "DATE" }
        assertNotNull(week)
        assertTrue(week!!.title.startsWith("W"))

        val future = CommandEngine.evaluate(context, "days until 2099-01-01").firstOrNull { it.badge == "DATE" }
        assertNotNull(future)
        assertTrue(future!!.title.endsWith("days left"))

        val accentCmd = CommandEngine.evaluate(context, "accent cobalt").firstOrNull { it.badge == "LOOK" }
        assertNotNull(accentCmd)
        accentCmd!!.action(context)
        assertEquals(AccentTheme.Palette.COBALT, prefs.accentPalette)

        val rainCmd = CommandEngine.evaluate(context, "rain").firstOrNull { it.badge == "SOUND" }
        assertNotNull(rainCmd)
        rainCmd!!.action(context)
        assertEquals(FocusSoundEngine.Profile.RAIN, FocusSoundEngine.current)
        FocusSoundEngine.stop()
    }

    @Test
    fun iconFactoryDotsAndLegacyReuseRenderCleanly() {
        IconFactory.clearCache()
        val legacy = ColorDrawable(Color.BLUE)
        val dotBitmap = IconFactory.render(
            context.resources,
            legacy,
            NothingPrefs.IconStyle.DOTS,
            96,
            cacheKey = "v16_legacy_dots"
        )
        assertNotNull(dotBitmap)

        val layers = IconFactory.Layers(
            ColorDrawable(Color.BLACK),
            InsetDrawable(ColorDrawable(Color.WHITE), 0.28f),
            InsetDrawable(ColorDrawable(Color.WHITE), 0.25f)
        )
        val monochromeDots = IconFactory.renderLayers(
            context.resources,
            layers,
            NothingPrefs.IconStyle.DOTS,
            96
        )
        assertNotNull(monochromeDots)
        IconFactory.clearCache()
    }

    @Test
    fun sheetsShowChoiceDisplaysItemsAndNothingPrefsRoundTripsV16Fields() {
        var pickedIdx = -1
        val dlg = Sheets.showChoice(context, "Pick Face", listOf("Digital", "Analog", "Word"), 1) {
            pickedIdx = it
        }
        assertTrue(dlg.isShowing)
        dlg.dismiss()
        assertEquals(-1, pickedIdx)

        prefs.focusAutoSound = true
        prefs.focusSessionsDate = "2026-11-29"
        prefs.focusSessionsCount = 3
        prefs.focusMinutesToday = 75
        AccentTheme.applySurfacePreset(context, AccentTheme.SurfacePreset.GLASS)

        val exported = prefs.exportToJson()
        val json = JSONObject(exported)
        assertEquals(18, json.getInt("version"))
        assertTrue(json.getBoolean("focusAutoSound"))
        assertEquals(3, json.getInt("focusSessionsCount"))
        assertEquals(75, json.getInt("focusMinutesToday"))

        prefs.focusAutoSound = false
        prefs.focusSessionsCount = 0
        prefs.clearAllWidgetSurfaces()
        assertTrue(prefs.importFromJson(exported))
        assertTrue(prefs.focusAutoSound)
        assertEquals(3, prefs.focusSessionsCount)
        assertEquals(75, prefs.focusMinutesToday)
        assertEquals(AccentTheme.WidgetSurface.GLASS, prefs.widgetSurface("toggles"))

        // Verify clean timeless title constant with no version filler
        assertEquals("Not a Thing", context.getString(R.string.nt_entry_title_v14))
        assertFalse(context.getString(R.string.nt_setting_open_vault_sub).contains("3"))
    }
}
