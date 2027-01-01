package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import android.view.ContextThemeWrapper
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.widgets.HabitMatrixWidget
import com.nothinglauncher.widgets.WeatherWidget
import org.json.JSONArray
import org.json.JSONObject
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
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V16DeepStudioTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs
    private val activeControllers = mutableListOf<ActivityController<*>>()

    private fun <T : android.app.Activity> launchActivity(cls: Class<T>, intent: Intent? = null): T =
        Robolectric.buildActivity(cls, intent).also { activeControllers += it }.setup().get()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.deskMode = 0
        prefs.deskGlyphPattern = 0
        prefs.soundscapeGain = 0.70f
        prefs.habitDates = emptySet()
        prefs.habitBestStreak = 0
        prefs.weatherCache = null
        prefs.focusMode = false
        prefs.accentPalette = AccentTheme.Palette.RED
        FocusSoundEngine.stop()
        FocusSoundEngine.setMasterGain(0.70f)
        IconFactory.clearCache()
    }

    @After
    fun tearDown() {
        FocusSoundEngine.stop()
        FocusSoundEngine.setMasterGain(0.70f)
        activeControllers.forEach { controller ->
            runCatching { controller.pause().stop().destroy() }
        }
        activeControllers.clear()
        prefs.deskMode = 0
        prefs.deskGlyphPattern = 0
        prefs.soundscapeGain = 0.70f
        prefs.habitDates = emptySet()
        prefs.habitBestStreak = 0
        prefs.weatherCache = null
        prefs.focusMode = false
        prefs.accentPalette = AccentTheme.Palette.RED
    }

    @Test
    fun nothingPrefsClampsAndRoundTripsV16StudioFields() {
        prefs.deskGlyphPattern = 99
        assertEquals(3, prefs.deskGlyphPattern)
        prefs.deskGlyphPattern = -4
        assertEquals(0, prefs.deskGlyphPattern)
        prefs.deskGlyphPattern = 2

        prefs.soundscapeGain = 2.0f
        assertEquals(1.0f, prefs.soundscapeGain, 0.001f)
        prefs.soundscapeGain = 0.05f
        assertEquals(0.25f, prefs.soundscapeGain, 0.001f)
        prefs.soundscapeGain = 0.55f

        prefs.habitBestStreak = 9999
        assertEquals(3650, prefs.habitBestStreak)
        prefs.habitBestStreak = 18

        val json = prefs.exportToJson()
        prefs.deskGlyphPattern = 0
        prefs.soundscapeGain = 0.70f
        prefs.habitBestStreak = 0

        prefs.importFromJson(json)
        assertEquals(2, prefs.deskGlyphPattern)
        assertEquals(0.55f, prefs.soundscapeGain, 0.001f)
        assertEquals(18, prefs.habitBestStreak)
    }

    @Test
    fun iconFactorySupersampledDotGlyphRendersMultiTierLedDotsAndCaches() {
        val src = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
        val c = Canvas(src)
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.STROKE
            strokeWidth = 6f
        }
        c.drawCircle(24f, 24f, 15f, strokePaint)
        c.drawLine(10f, 10f, 38f, 38f, strokePaint)
        val srcDrawable = BitmapDrawable(context.resources, src)

        val d1 = IconFactory.render(
            context.resources,
            srcDrawable,
            NothingPrefs.IconStyle.DOTS,
            sizePx = 96,
            cacheKey = "studio_test_dot_glyph"
        ) as BitmapDrawable
        val d2 = IconFactory.getCached(
            context.resources,
            NothingPrefs.IconStyle.DOTS,
            sizePx = 96,
            cacheKey = "studio_test_dot_glyph"
        )
        assertNotNull(d2)

        val out = d1.bitmap
        assertEquals(96, out.width)
        assertEquals(96, out.height)
        assertEquals(out, d2!!.bitmap)

        // Verify 3x supersampled (39x39 -> 13x13) 4-tier LED box-filter + sparse alpha silhouette fallback
        val hi = 39
        val pixels = IntArray(hi * hi)
        // Cell (6,6): fully opaque white stroke -> tier 3
        for (sy in 0 until 3) {
            for (sx in 0 until 3) {
                pixels[(6 * 3 + sy) * hi + (6 * 3 + sx)] = Color.WHITE
            }
        }
        // Cell (4,6): 4/9 opaque white sub-pixels -> avgA ~ 113 -> tier 2
        for (sy in 0 until 2) {
            for (sx in 0 until 2) {
                pixels[(4 * 3 + sy) * hi + (6 * 3 + sx)] = Color.WHITE
            }
        }
        // Cell (2,6): 1/9 opaque white sub-pixel -> avgA ~ 28 -> tier 1 (caught by supersampling!)
        pixels[(2 * 3) * hi + (6 * 3)] = Color.WHITE

        val tiers = IntArray(13 * 13)
        IconFactory.computeDotTiersFromPixels(pixels, forceAlphaMask = false, outTiers = tiers)
        assertEquals(3, tiers[6 * 13 + 6])
        assertEquals(2, tiers[4 * 13 + 6])
        assertEquals(1, tiers[2 * 13 + 6])
        assertEquals(0, tiers[0])
    }

    @Test
    fun weatherRepositoryParsesRichTelemetryAndBackwardCompatibleCache() {
        val fullJson = JSONObject().apply {
            put("city", "Tokyo")
            put("temp", 22)
            put("condition", "Clear")
            put("high", 25)
            put("low", 16)
            put("day", true)
            put("at", System.currentTimeMillis())
            put("wind", 14)
            put("feelsLike", 24)
            put("humidity", 58)
            put("uv", 6.2)
            put("hTemps", JSONArray(listOf(21, 22, 24, 25, 23, 20)))
            put("hRain", JSONArray(listOf(0, 5, 10, 45, 70, 20)))
        }.toString()

        prefs.weatherCache = fullJson
        val rich = WeatherRepository.cached(prefs)
        assertNotNull(rich)
        assertEquals(24, rich!!.feelsLike)
        assertEquals(58, rich.humidity)
        assertEquals(6.2f, rich.uvIndex, 0.01f)

        val legacyJson = JSONObject().apply {
            put("city", "Oslo")
            put("temp", 4)
            put("condition", "Snow")
            put("high", 6)
            put("low", -1)
            put("day", false)
            put("at", System.currentTimeMillis())
        }.toString()
        prefs.weatherCache = legacyJson
        val legacy = WeatherRepository.cached(prefs)
        assertNotNull(legacy)
        assertEquals(Int.MIN_VALUE, legacy!!.feelsLike)
        assertEquals(-1, legacy.humidity)
        assertEquals(-1f, legacy.uvIndex, 0.01f)
    }

    @Test
    fun weatherDotsViewAndWidgetCycleDetailModesAndDrawSparklineBounds() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val weather = WeatherRepository.Weather(
            city = "London",
            temperature = 19,
            condition = "Thunderstorm",
            high = 23,
            low = 12,
            isDay = true,
            updatedAt = System.currentTimeMillis(),
            hourlyTemps = listOf(16, 17, 19, 22, 23, 21),
            hourlyRainProbs = listOf(10, 25, 45, 80, 65, 20),
            windKmh = 18,
            feelsLike = 18,
            humidity = 74,
            uvIndex = 4.4f
        )
        val view = WeatherDotsView(themed).apply { bind(weather) }
        assertTrue(view.highLow.contains("H:23"))
        assertTrue(view.highLow.contains("18KM/H"))

        assertEquals(1, view.cycleDetailMode())
        assertTrue(view.highLow.contains("Feels 18"))
        assertTrue(view.highLow.contains("Humidity 74%"))
        assertTrue(view.highLow.contains("UV 4"))

        assertEquals(2, view.cycleDetailMode())
        assertTrue(view.highLow.contains("12h 16..23"))
        assertTrue(view.highLow.contains("Rain 80%"))

        assertEquals(0, view.cycleDetailMode())
        assertTrue(view.highLow.contains("H:23"))

        view.measure(
            View.MeasureSpec.makeMeasureSpec(520, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(220, View.MeasureSpec.EXACTLY)
        )
        view.layout(0, 0, 520, 220)
        view.draw(Canvas(Bitmap.createBitmap(520, 220, Bitmap.Config.ARGB_8888)))

        val host = AppWidgetHostView(themed)
        val widgetView = WeatherWidget(themed).createView(host)
        val embedded = widgetView.findViewById<WeatherDotsView>(R.id.weatherView)
        embedded.bind(weather)
        assertEquals(0, embedded.detailMode)
        widgetView.performClick()
        assertEquals(1, embedded.detailMode)
    }

    @Test
    fun focusSoundEngineGainTelemetryAndAccentListenersWork() {
        FocusSoundEngine.setMasterGain(2.0f)
        assertEquals(1.0f, FocusSoundEngine.gain, 0.001f)
        assertEquals(0.35f, FocusSoundEngine.cycleGain(), 0.001f)
        assertEquals(0.70f, FocusSoundEngine.cycleGain(), 0.001f)
        assertEquals(1.00f, FocusSoundEngine.cycleGain(), 0.001f)

        FocusSoundEngine.setProfile(FocusSoundEngine.Profile.RAIN)
        Thread.sleep(160L)
        assertTrue(FocusSoundEngine.isPlaying())
        assertTrue(FocusSoundEngine.level01() > 0f)
        assertTrue(FocusSoundEngine.bandHigh > 0f)
        FocusSoundEngine.stop()
        assertFalse(FocusSoundEngine.isPlaying())

        var calls = 0
        val listener: () -> Unit = { calls++ }
        AccentTheme.addThemeListener(listener)
        AccentTheme.notifyThemeChanged()
        assertEquals(1, calls)
        AccentTheme.removeThemeListener(listener)
        AccentTheme.notifyThemeChanged()
        assertEquals(1, calls)
    }

    @Test
    fun commandEngineSupportsScientificMathRelativePercentUnitsColorSwatchAndActions() {
        val sqrtRes = CommandEngine.evaluate(context, "=sqrt(144) + 8")
        assertTrue(sqrtRes.any { it.title == "20" })

        val trigRes = CommandEngine.evaluate(context, "=cos(pi) + sin(0)")
        assertTrue(trigRes.any { it.title == "-1" })

        val pctAdd = CommandEngine.evaluate(context, "=250 + 20%")
        assertTrue(pctAdd.any { it.title == "300" })

        val pctSub = CommandEngine.evaluate(context, "=200 - 15%")
        assertTrue(pctSub.any { it.title == "170" })

        val speedRes = CommandEngine.evaluate(context, "100 kmh to mph")
        assertTrue(speedRes.any { it.title.contains("mph") && it.title.startsWith("62.1") })

        val angleRes = CommandEngine.evaluate(context, "180 deg to rad")
        assertTrue(angleRes.any { it.title.contains("rad") && it.title.startsWith("3.14") })

        val volRes = CommandEngine.evaluate(context, "2500 ml to l")
        assertTrue(volRes.any { it.title == "2.5 l" })

        val hexRes = CommandEngine.evaluate(context, "#FF2B2B")
        assertTrue(hexRes.any { it.previewColor == Color.parseColor("#FF2B2B") && it.subtitle.contains("255, 43, 43") })

        val rgbRes = CommandEngine.evaluate(context, "rgb(0, 214, 114)")
        assertTrue(rgbRes.any { it.previewColor == Color.rgb(0, 214, 114) && it.title == "#00D672" })

        val plainRes = CommandEngine.evaluate(context, "hello world")
        assertTrue(plainRes.none { it.previewColor != null })
        assertNull(CommandEngine.evalColorInt("not a color"))

        val habitCmd = CommandEngine.evaluate(context, "habit")
        assertTrue(habitCmd.any { it.badge == "HABIT" })
        habitCmd.first { it.badge == "HABIT" }.action(context)
        assertTrue(HabitMatrixWidget.isDoneToday(prefs))
    }

    @Test
    fun glyphCanvasDrawsAllFourPatternsAndBreathCadenceAndTimerPresetsWork() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val glyph = GlyphMatrixCanvasView(themed)
        val bmp = Bitmap.createBitmap(360, 360, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        assertEquals(R.string.nt_breathe_inhale, glyph.currentBreathePromptRes(1500L))
        assertEquals(R.string.nt_breathe_hold, glyph.currentBreathePromptRes(5500L))
        assertEquals(R.string.nt_breathe_exhale, glyph.currentBreathePromptRes(11000L))

        FocusSoundEngine.setProfile(FocusSoundEngine.Profile.GAMMA_40HZ)
        glyph.isAudioActive = true
        for (pat in GlyphMatrixCanvasView.Pattern.entries) {
            glyph.pattern = pat
            glyph.measure(
                View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY)
            )
            glyph.layout(0, 0, 360, 360)
            glyph.draw(canvas)
        }
        assertEquals(GlyphMatrixCanvasView.Pattern.REACTOR, glyph.cyclePattern()) // wraps back from RADAR
        FocusSoundEngine.stop()

        val battery = BatteryDotsView(themed).apply {
            level = 65
            charging = true
        }
        battery.measure(
            View.MeasureSpec.makeMeasureSpec(220, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(220, View.MeasureSpec.EXACTLY)
        )
        battery.layout(0, 0, 220, 220)
        battery.draw(canvas)

        val dm = DotMatrixView(themed).apply {
            panel = true
            glow = true
            animateText("10:09", revealDurationMs = 0L)
        }
        dm.measure(
            View.MeasureSpec.makeMeasureSpec(360, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(120, View.MeasureSpec.EXACTLY)
        )
        dm.layout(0, 0, 360, 120)
        dm.draw(canvas)

        FocusTimerRepository.setPresetMinutes(context, 45)
        assertEquals(45, FocusTimerRepository.snapshot(context).durationMinutes)
    }

    @Test
    fun habitMatrixTracksBestStreakAcrossReset() {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val dates = (0 until 5).map { d ->
            Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -d) }.let { fmt.format(it.time) }
        }.toSet()
        prefs.habitDates = dates

        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val view = HabitMatrixWidget(themed).createView(AppWidgetHostView(themed))
        assertEquals(5, prefs.habitBestStreak)
        assertEquals("5d", view.findViewById<TextView>(R.id.habitStreak).text.toString())

        // Break today's completion: 4d streak
        HabitMatrixWidget.toggleToday(prefs)
        val updatedView = HabitMatrixWidget(themed).createView(AppWidgetHostView(themed))
        assertEquals(5, prefs.habitBestStreak)
        assertEquals("4d", updatedView.findViewById<TextView>(R.id.habitStreak).text.toString())
    }

    @Test
    fun deskHudActivitySupportsGlyphPatternsGainAndFocusPresets() {
        val activity = launchActivity(DeskHudActivity::class.java)
        val focusBtn = activity.findViewById<View>(R.id.deskModeFocus)
        val glyphBtn = activity.findViewById<View>(R.id.deskModeGlyph)
        val presetRow = activity.findViewById<View>(R.id.deskFocusPresetRow)

        assertFalse(presetRow.isVisible)
        focusBtn.performClick()
        assertTrue(presetRow.isVisible)

        activity.findViewById<View>(R.id.deskPreset15).performClick()
        assertEquals(15, FocusTimerRepository.snapshot(context).durationMinutes)

        glyphBtn.performClick()
        assertFalse(presetRow.isVisible)
        val patternPill = activity.findViewById<TextView>(R.id.deskGlyphPatternPill)
        val gainPill = activity.findViewById<TextView>(R.id.deskGlyphGainPill)

        assertEquals(activity.getString(R.string.nt_desk_pattern_reactor), patternPill.text.toString())
        patternPill.performClick()
        assertEquals(1, prefs.deskGlyphPattern)
        assertEquals(activity.getString(R.string.nt_desk_pattern_breathe), patternPill.text.toString())

        patternPill.performClick()
        assertEquals(2, prefs.deskGlyphPattern)
        assertEquals(activity.getString(R.string.nt_desk_pattern_spectrum), patternPill.text.toString())

        gainPill.performClick()
        assertEquals(1.0f, prefs.soundscapeGain, 0.001f)
        assertEquals("100%", gainPill.text.toString())
    }

    @Test
    fun entryHubDisplaysCalmLookOptionsWithoutPermissionChecklist() {
        val activity = launchActivity(LauncherEntryActivity::class.java)
        val texts = mutableListOf<String>()
        fun collect(v: View) {
            if (v is TextView) texts += v.text.toString()
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) collect(v.getChildAt(i))
            }
        }
        collect(activity.findViewById(android.R.id.content))
        assertTrue(texts.any { it.contains("Obsidian", ignoreCase = true) })
        assertTrue(texts.any { it.contains("Paper", ignoreCase = true) })
        assertTrue(texts.any { it.contains("Adaptive", ignoreCase = true) })
        assertTrue(texts.any { it.contains("AMOLED", ignoreCase = true) })
    }
}
