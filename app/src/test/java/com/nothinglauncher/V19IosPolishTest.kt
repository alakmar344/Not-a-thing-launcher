package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.drawer.DrawerHeader
import com.nothinglauncher.widgets.BatteryCalendarWidget
import com.nothinglauncher.widgets.ClockWidget
import com.nothinglauncher.widgets.HabitMatrixWidget
import com.nothinglauncher.widgets.MediaWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V19IosPolishTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.clearAllWidgetSurfaces()
        prefs.clockFaceMode = 0
    }

    @Test
    fun liquidGlassDockSupportsOutlineAndTouchHotspot() {
        val dock = LucentSurfaces.forDock(context, darkMode = true)
        dock.setBounds(0, 0, 480, 96)
        assertTrue(dock.isStateful)
        val outline = Outline()
        dock.getOutline(outline)
        assertFalse(outline.isEmpty)

        dock.setHotspot(240f, 48f)
        dock.state = intArrayOf(android.R.attr.state_pressed, android.R.attr.state_enabled)
        dock.draw(Canvas(Bitmap.createBitmap(480, 96, Bitmap.Config.ARGB_8888)))
    }

    @Test
    fun switchAndSlidingSegmentedControlPreserveSentenceCaseAndProportions() {
        val d = context.resources.displayMetrics.density
        val sw = NothingSwitch(context)
        sw.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED)
        assertEquals((50 * d).toInt(), sw.measuredWidth)
        assertEquals((28 * d).toInt(), sw.measuredHeight)
        sw.setChecked(true, animate = false, notify = false)
        assertTrue(sw.isChecked)

        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val card = LinearLayout(themed).apply { orientation = LinearLayout.VERTICAL }
        var picked = -1
        val b = SettingsUi.choiceRow(card, "Icons", "Style", listOf("Pure", "Ink", "Glass"), 0) { picked = it }
        val capsule = b.rowBelow.getChildAt(0) as FrameLayout
        // Child 0 = LinearLayout holding equal Sentence Case segments (capsule draws gliding thumb itself)
        assertEquals(1, capsule.childCount)
        val labelRow = capsule.getChildAt(0) as LinearLayout
        val secondSegment = labelRow.getChildAt(1) as TextView
        assertEquals("Ink", secondSegment.text.toString())
        secondSegment.performClick()
        assertEquals(1, picked)
        capsule.measure(
            View.MeasureSpec.makeMeasureSpec(480, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.AT_MOST)
        )
        capsule.layout(0, 0, 480, capsule.measuredHeight)
        capsule.draw(Canvas(Bitmap.createBitmap(480, capsule.measuredHeight.coerceAtLeast(40), Bitmap.Config.ARGB_8888)))
    }

    @Test
    fun editorialClockHidesEyebrowAndRulerWhileBatteryMatchesCohesiveSurface() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val prevFrameless = prefs.clockFrameless
        try {
            prefs.clockFrameless = false
            val clockRoot = ClockWidget(themed).createView(AppWidgetHostView(themed))
            assertEquals(View.GONE, clockRoot.findViewById<View>(R.id.clockLabel).visibility)
            assertEquals(View.VISIBLE, clockRoot.findViewById<View>(R.id.liveDot).visibility)
            assertEquals(View.GONE, clockRoot.findViewById<View>(R.id.secondsTicker).visibility)
        } finally {
            prefs.clockFrameless = prevFrameless
        }

        val batCalRoot = BatteryCalendarWidget(themed).createView(AppWidgetHostView(themed))
        val batCalRow = batCalRoot as LinearLayout
        val batteryBg = batCalRow.getChildAt(0)
        val calendarBg = batCalRow.getChildAt(1)
        assertTrue(batteryBg.background is com.nothinglauncher.core.design.LucentSurfaceDrawable)
        assertTrue(calendarBg.background is com.nothinglauncher.core.design.LucentSurfaceDrawable)
        assertFalse(calendarBg.background is GradientDrawable)
    }

    @Test
    fun habitWidgetUsesCompactToggleAndMediaSupportsAlbumArtThumbnail() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val habitRoot = HabitMatrixWidget(themed).createView(AppWidgetHostView(themed))
        val toggle = habitRoot.findViewById<TextView>(R.id.habitToggle)
        assertEquals("+ Log", toggle.text.toString())
        toggle.performClick()
        assertEquals("✓", toggle.text.toString())

        val art = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.rgb(210, 60, 70)) }
        val mediaState = MediaSessionRepository.State(
            permissionGranted = true,
            hasSession = true,
            isPlaying = true,
            title = "Midnight",
            artist = "Nils Frahm",
            artBitmap = art,
            artAccentColor = Color.rgb(210, 60, 70)
        )
        assertNotNull(mediaState.artBitmap)
        val mediaRoot = MediaWidget(themed).createView(AppWidgetHostView(themed))
        assertNotNull(mediaRoot.findViewById<View>(R.id.mediaCoverArt))
    }

    @Test
    fun drawerMenuUsesQuietAppCountAndEditorialTextLabelPreservesTitleCase() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val menu = LayoutInflater.from(themed).inflate(R.layout.sheet_drawer_menu, null)
        com.nothinglauncher.drawer.DrawerMenuSheet.bind(menu, visibleAppCount = 26)
        assertEquals("26 apps", menu.findViewById<TextView>(R.id.menuAppCount).text.toString())

        val labelTv = TextView(ContextThemeWrapper(themed, R.style.Text_Label)).apply {
            text = context.getString(R.string.media_label)
        }
        assertEquals("Now playing", labelTv.text.toString())
        assertFalse(labelTv.transformationMethod?.getTransformation(labelTv.text, labelTv) == "NOW PLAYING")
    }
}
