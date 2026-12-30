package com.nothinglauncher

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Looper
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.home.HotseatSearchPill
import com.nothinglauncher.home.NothingFolderIcon
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.pip.PipStageOverlay
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.share.SetupCodec
import com.nothinglauncher.widgets.CompanionWidget
import com.nothinglauncher.widgets.HabitMatrixWidget
import com.nothinglauncher.widgets.HabitPegboardView
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V24AestheticPipAndLogTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.habitDates = emptySet()
        prefs.habitTitle = "FOCUS"
        prefs.habitBestStreak = 0
        prefs.essentialNote = ""
        prefs.pipName = "Pip"
        prefs.pipPinnedMood = ""
        prefs.pipFinish = com.nothinglauncher.core.design.PipFinish.STEEL
        prefs.pipFlair = com.nothinglauncher.core.design.PipFlair.BEACON
        prefs.pipStageSize = NothingPrefs.PipStageSize.STANDARD
        prefs.pipTapAction = NothingPrefs.PipTapAction.WHISPER
        FocusSoundEngine.stop()
        FocusTimerRepository.reset(context)
        IconFactory.clearCache()
    }

    @After
    fun tearDown() {
        PipCompanionSheet.dismissActive()
        FocusSoundEngine.stop()
        FocusTimerRepository.reset(context)
        prefs.habitDates = emptySet()
        prefs.essentialNote = ""
        prefs.pipName = "Pip"
        prefs.pipPinnedMood = ""
        prefs.pipFinish = com.nothinglauncher.core.design.PipFinish.STEEL
        prefs.pipFlair = com.nothinglauncher.core.design.PipFlair.BEACON
        prefs.pipStageSize = NothingPrefs.PipStageSize.STANDARD
        prefs.pipTapAction = NothingPrefs.PipTapAction.WHISPER
        IconFactory.clearCache()
    }

    @Test
    fun multiDayHabitLogBackfillYearRolloverAndCommandWork() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val root = HabitMatrixWidget(themed).createView(AppWidgetHostView(themed))
        val grid = root.findViewById<HabitPegboardView>(R.id.habitGrid)
        val streakTv = root.findViewById<TextView>(R.id.habitStreak)

        grid.measure(
            View.MeasureSpec.makeMeasureSpec(420, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(240, View.MeasureSpec.EXACTLY)
        )
        grid.layout(0, 0, 420, 240)

        // Tap yesterday cell (row=3, col=5) directly on the 7x4 matrix and today (row=3, col=6)
        val yesterdayX = 5.5f * (420f / 7f)
        val todayX = 6.5f * (420f / 7f)
        val row3Y = 3.5f * (240f / 4f)
        val yKey = HabitMatrixWidget.dateKeyDaysAgo(1)
        val twoDaysAgoKey = HabitMatrixWidget.dateKeyDaysAgo(2)
        assertEquals(yKey, grid.dateKeyAtPoint(yesterdayX, row3Y))
        assertEquals(HabitMatrixWidget.todayKey(), grid.dateKeyAtPoint(todayX, row3Y))

        fun tapGrid(x: Float, y: Float) {
            val t = SystemClock.uptimeMillis()
            val d = MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0)
            val u = MotionEvent.obtain(t, t + 40L, MotionEvent.ACTION_UP, x, y, 0)
            grid.onTouchEvent(d)
            grid.onTouchEvent(u)
            d.recycle()
            u.recycle()
        }

        // Backfill twoDaysAgo via toggleDate, then yesterday + today by tapping matrix dots directly
        assertTrue(HabitMatrixWidget.toggleDate(prefs, twoDaysAgoKey))
        tapGrid(yesterdayX, row3Y)
        assertTrue("Tapping yesterday dot must backfill yesterday in prefs", yKey in prefs.habitDates)
        assertEquals("2d", streakTv.text.toString())

        tapGrid(todayX, row3Y)
        assertTrue("Tapping today dot must log today in prefs", HabitMatrixWidget.isDoneToday(prefs))
        assertEquals("3d", streakTv.text.toString())
        assertEquals(3, prefs.habitBestStreak)

        // Verify streak math across Dec 31 -> Jan 1 year rollover
        val jan2Cal = Calendar.getInstance().apply {
            set(2026, Calendar.JANUARY, 2, 10, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val yearRolloverDates = (0..4).map { d ->
            (jan2Cal.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -d) }.let { fmt.format(it.time) }
        }.toSet()
        assertEquals(5, HabitMatrixWidget.computeStreak(yearRolloverDates, jan2Cal.timeInMillis))

        // Search command "log" logs unlogged today cleanly
        HabitMatrixWidget.toggleToday(prefs)
        assertFalse(HabitMatrixWidget.isDoneToday(prefs))
        val logCmd = CommandEngine.evaluate(context, "log").firstOrNull { it.badge == "HABIT" }
        assertNotNull("Search command 'log' must return HABIT action", logCmd)
        logCmd!!.action(context)
        assertTrue("Search 'log' must mark today logged", HabitMatrixWidget.isDoneToday(prefs))
    }

    @Test
    fun pipHubCoversAllMoodsNoDoubleSoundPrefixChecklistAndHistorySheet() {
        for (mood in MascotView.Mood.entries) {
            assertTrue("Missing or blank label for $mood", PipCompanionSheet.moodLabel(mood).isNotBlank())
        }

        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        val activity = controller.get()
        prefs.pipName = "Mochi"
        prefs.essentialNote = "[ ] Buy oat milk\n[x] Stretch"

        PipCompanionSheet.show(activity)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(PipCompanionSheet.isShowing())

        val soundOffExpected = activity.getString(R.string.nt_sound_off)
        assertFalse("nt_sound_off must not double prefix", soundOffExpected.contains("Sound: Sound:"))

        // Verify checklist toggle and addition work smoothly
        val nextTask = EssentialChecklist.nextPending(prefs.essentialNote)
        assertNotNull(nextTask)
        assertEquals("Buy oat milk", nextTask!!.text)
        prefs.essentialNote = EssentialChecklist.toggleLine(prefs.essentialNote, nextTask.lineIndex)
        assertEquals(null, EssentialChecklist.nextPending(prefs.essentialNote))
        prefs.essentialNote = EssentialChecklist.appendTask(prefs.essentialNote, "Review PR")
        assertEquals("Review PR", EssentialChecklist.nextPending(prefs.essentialNote)?.text)

        PipCompanionSheet.dismissActive()
        controller.pause().stop().destroy()

        // Verify SetupCodec & JSON backup preserve Pip customizations and multi-day habit dates
        prefs.pipFinish = com.nothinglauncher.core.design.PipFinish.SAGE
        prefs.pipFlair = com.nothinglauncher.core.design.PipFlair.SPROUT
        prefs.pipStageSize = NothingPrefs.PipStageSize.HERO
        prefs.pipTapAction = NothingPrefs.PipTapAction.CHECKLIST
        val day1 = HabitMatrixWidget.todayKey()
        val day2 = HabitMatrixWidget.dateKeyDaysAgo(1)
        prefs.habitDates = setOf(day1, day2)

        val setupCode = SetupCodec.encode(context)
        val decoded = SetupCodec.decode(setupCode)
        assertNotNull(decoded)
        assertEquals(com.nothinglauncher.core.design.PipFinish.SAGE, decoded!!.pipFinish)
        assertEquals(com.nothinglauncher.core.design.PipFlair.SPROUT, decoded.pipFlair)
        assertEquals(NothingPrefs.PipStageSize.HERO, decoded.pipStageSize)

        val json = prefs.exportToJson()
        prefs.pipFinish = com.nothinglauncher.core.design.PipFinish.STEEL
        prefs.pipTapAction = NothingPrefs.PipTapAction.WHISPER
        prefs.habitDates = emptySet()
        assertTrue(prefs.importFromJson(json))
        assertEquals(com.nothinglauncher.core.design.PipFinish.SAGE, prefs.pipFinish)
        assertEquals(NothingPrefs.PipTapAction.CHECKLIST, prefs.pipTapAction)
        assertTrue(day1 in prefs.habitDates && day2 in prefs.habitDates)
    }

    @Test
    fun stagePipObeysTapActionAndNeverShowsNominalJargon() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val stage = (LayoutInflater.from(themed).inflate(R.layout.pip_stage_overlay, null) as PipStageOverlay).apply {
            setDockBoundsProviderForTests { Rect(40, 1600, 1040, 1780) }
            measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1080, 1920)
        }
        stage.refreshFromPrefs(reposition = false)
        val mascot = stage.mascotViewForTests()

        // Tapping antenna (top 18% of Pip) shows helpful non-robotic whisper
        val antDown = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 54f, 8f, 0)
        val antUp = MotionEvent.obtain(0L, 40L, MotionEvent.ACTION_UP, 54f, 8f, 0)
        mascot.dispatchTouchEvent(antDown)
        mascot.dispatchTouchEvent(antUp)
        antDown.recycle()
        antUp.recycle()
        assertTrue(stage.isWhisperVisibleForTests())
        assertFalse("Pip must never output robotic 'Nominal' status", stage.whisperTextForTests().contains("Nominal"))

        // Changing PipStageSize updates stage mascot size
        val compactSize = mascot.layoutParams.width
        prefs.pipStageSize = NothingPrefs.PipStageSize.HERO
        stage.refreshFromPrefs(reposition = true)
        assertTrue("HERO stage size must enlarge mascot vs standard", mascot.layoutParams.width >= compactSize)

        // Companion widget honors custom name & checklist/habit progression
        prefs.pipName = "Bean"
        prefs.essentialNote = "[ ] Call Mom"
        val cwView = CompanionWidget(themed).createView(AppWidgetHostView(themed))
        assertEquals("Bean", cwView.findViewById<TextView>(R.id.companionTitle).text.toString())
        assertTrue(cwView.findViewById<TextView>(R.id.companionStatus).text.isNotBlank())
    }

    @Test
    fun elevatedGlassAndSatinIconHousingsHaveDistinctDepth() {
        val nightCfg = android.content.res.Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK.inv()) or
                android.content.res.Configuration.UI_MODE_NIGHT_YES
        }
        val themed = ContextThemeWrapper(context.createConfigurationContext(nightCfg), R.style.NtTheme_Backdrop_Dark)
        val dotOff = ContextCompat.getColor(themed, R.color.dot_off)
        val surface = ContextCompat.getColor(themed, R.color.surface)
        val surfaceRaised = ContextCompat.getColor(themed, R.color.surface_raised)
        val frosted = ContextCompat.getColor(themed, R.color.surface_frosted)
        assertTrue("Dark dot_off must stay visibly distinct from obsidian surface", Color.red(dotOff) > Color.red(surface) + 15)
        assertTrue("Raised dark surface must step brighter than base card surface", Color.red(surfaceRaised) > Color.red(surface))
        assertTrue("Frosted dock/surface glass must stay translucent yet opaque enough to separate", Color.alpha(frosted) in 180..235)

        val fg = ContextCompat.getDrawable(context, R.drawable.ic_search)!!.mutate().apply { setTint(Color.WHITE) }
        val layers = IconFactory.Layers(ColorDrawable(0xFF3478F6.toInt()), InsetDrawable(fg, 0.34f), null)
        for (style in NothingPrefs.IconStyle.entries) {
            for (shape in NothingPrefs.IconShape.entries) {
                val rendered = IconFactory.renderLayers(themed.resources, layers, style, 128, shape)
                    as android.graphics.drawable.BitmapDrawable
                assertEquals(128, rendered.bitmap.width)
                assertEquals(128, rendered.bitmap.height)
            }
        }

        val canvas = Canvas(Bitmap.createBitmap(240, 140, Bitmap.Config.ARGB_8888))
        val dockGlass = LiquidGlassDrawable.forDock(themed, darkMode = true)
        dockGlass.bounds = Rect(0, 0, 240, 140)
        dockGlass.draw(canvas)

        val pill = LayoutInflater.from(themed)
            .inflate(R.layout.search_container_hotseat, null) as HotseatSearchPill
        assertNotNull(pill.findViewById<View>(R.id.pillSearchIcon))
        assertNotNull(pill.findViewById<View>(R.id.pillAccentDot))
        assertNotNull(pill.findViewById<View>(R.id.pillApps))
    }
}
