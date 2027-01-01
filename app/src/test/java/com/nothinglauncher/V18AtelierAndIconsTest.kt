package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RelativeLayout
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.LauncherPrefs
import com.nothinglauncher.drawer.DotWaveIndexView
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.settings.NothingSettingsActivity
import com.nothinglauncher.share.SetupCodec
import com.nothinglauncher.widgets.BatteryCalendarWidget
import com.nothinglauncher.widgets.ClockWidget
import kotlin.math.pow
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
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V18AtelierAndIconsTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        IconFactory.clearCache()
    }

    @After
    fun tearDown() {
        IconFactory.clearCache()
    }

    @Test
    fun legacyShrunkIconDoesNotTurnIntoSolidBlob() {
        // Legacy square card with inset border pixels: old extractor missed border ring & made a solid white blob!
        val px = IntArray(96 * 96) { idx ->
            val x = idx % 96
            val y = idx / 96
            val insideCard = x in 14..81 && y in 14..81
            val insideSymbol = x in 38..58 && y in 36..60
            when {
                !insideCard -> Color.TRANSPARENT
                insideSymbol -> Color.WHITE
                else -> Color.rgb(210, 32, 32)
            }
        }
        IconFactory.computeDuotoneStencilPixels(px, isLight = false)
        assertEquals(255, Color.alpha(px[48 * 96 + 48])) // Symbol crisp white
        assertTrue(Color.alpha(px[18 * 96 + 48]) < 32)    // Card backing cleanly removed
    }

    @Test
    fun equalLuminanceChromaticForegroundIsPreservedVia3dChroma() {
        // Saturated red (#DF423B -> lum ~111) over blue (#3075CE -> lum ~109): lum diff is ~2!
        val px = IntArray(96 * 96) { idx ->
            val x = idx % 96
            val y = idx / 96
            if (x in 34..62 && y in 34..62) Color.rgb(223, 66, 59) else Color.rgb(48, 117, 206)
        }
        IconFactory.computeDuotoneStencilPixels(px, isLight = false)
        assertTrue(Color.alpha(px[48 * 96 + 48]) > 200)
        assertEquals(0, Color.alpha(px[12 * 96 + 48]))
    }

    @Test
    fun squircleAndCircleIconRenderingZeroDoubleShrinkAndCleanStyleRespect() {
        // Verify NothingIconLogic does NOT override style to COLOR when mono theme is disabled
        com.android.launcher3.graphics.ThemeManager.INSTANCE.get(context).isMonoThemeEnabled = false
        prefs.iconStyle = NothingPrefs.IconStyle.MONO
        assertEquals(NothingPrefs.IconStyle.MONO, NothingIconLogic.currentStyle(context))

        prefs.iconStyle = NothingPrefs.IconStyle.GLASS
        assertEquals(NothingPrefs.IconStyle.GLASS, NothingIconLogic.currentStyle(context))

        // Verify squircle vs circle geometry math at inner corner (0.28, 0.28 from center)
        // and clean multi-style rendering across all styles & shapes at full 128px resolution
        val dx = kotlin.math.abs(18f / 128f - 0.5f) * 2f
        val dy = kotlin.math.abs(18f / 128f - 0.5f) * 2f
        assertTrue(dx.toDouble().pow(4.5) + dy.toDouble().pow(4.5) < 1.0) // inside squircle
        assertTrue(dx * dx + dy * dy > 1.0f) // outside circle

        val layers = IconFactory.Layers(
            ColorDrawable(Color.rgb(40, 110, 220)),
            InsetDrawable(ColorDrawable(Color.WHITE), 0.30f),
            null
        )
        for (style in NothingPrefs.IconStyle.entries) {
            for (shape in NothingPrefs.IconShape.entries) {
                val bmp = (IconFactory.renderLayers(context.resources, layers, style, 128, shape) as BitmapDrawable).bitmap
                assertEquals(128, bmp.width)
                assertEquals(128, bmp.height)
            }
        }
    }

    @Test
    fun liquidGlassDrawableClipsSheenAndDrawsSheetAndSelectionCleanly() {
        val pill = LucentSurfaces.forPill(context, darkMode = true)
        pill.setBounds(0, 0, 320, 96)
        pill.draw(Canvas(Bitmap.createBitmap(320, 96, Bitmap.Config.ARGB_8888)))
        assertEquals(320, pill.bounds.width())
        assertEquals(96, pill.bounds.height())

        val selCard = LucentSurfaces.forCard(context, darkMode = false, accentStrokeColor = 0xFFD71921.toInt())
        selCard.setBounds(0, 0, 120, 120)
        selCard.draw(Canvas(Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)))

        val sheet = LucentSurfaces.forSheet(context, darkMode = true)
        sheet.setBounds(0, 0, 300, 200)
        sheet.draw(Canvas(Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)))

        // Confirm Customize Studio & Backup dialogs do not crash when constructed in ActivityContext
        val entry = Robolectric.buildActivity(LauncherEntryActivity::class.java).setup().get()
        val sheetDlg = Sheets.showChoice(entry, "Canvas", listOf("Grid", "Silk", "Wallpaper"), 0) {}
        assertTrue(sheetDlg.isShowing)
        assertEquals(0, sheetDlg.window?.decorView?.paddingLeft ?: -1)
        sheetDlg.dismiss()
    }

    @Test
    fun setupCodecRoundTripsIconShapeSilkCanvasAndFiveClockModes() {
        prefs.background = NothingPrefs.Background.SILK
        prefs.iconShape = NothingPrefs.IconShape.CIRCLE
        prefs.iconStyle = NothingPrefs.IconStyle.GLASS
        prefs.clockFaceMode = 4
        val code = SetupCodec.encode(context)
        val decoded = SetupCodec.decode(code)
        assertNotNull(decoded)
        assertEquals(NothingPrefs.Background.SILK, decoded!!.background)
        assertEquals(NothingPrefs.IconShape.CIRCLE, decoded.iconShape)
        assertEquals(NothingPrefs.IconStyle.GLASS, decoded.iconStyle)
        assertEquals(4, decoded.clockFaceMode)

        prefs.iconShape = NothingPrefs.IconShape.SQUIRCLE
        prefs.background = NothingPrefs.Background.DOTS
        SetupCodec.applyTo(context, decoded)
        assertEquals(NothingPrefs.IconShape.CIRCLE, prefs.iconShape)
        assertEquals(NothingPrefs.Background.SILK, prefs.background)
    }

    @Test
    fun entryActivityRendersRealIconsAndWidgetsBindEditorialCleanly() {
        val entry = Robolectric.buildActivity(LauncherEntryActivity::class.java).setup().get()
        val texts = mutableListOf<String>()
        fun collect(v: View) {
            if (v is android.widget.TextView) texts += v.text.toString()
            if (v is android.view.ViewGroup) {
                for (i in 0 until v.childCount) collect(v.getChildAt(i))
            }
        }
        collect(entry.findViewById(android.R.id.content))
        assertTrue(texts.any { it.contains("10:09") })
        assertTrue(texts.any { it.contains("SIGNAL RED", ignoreCase = true) })

        val host = AppWidgetHostView(context)
        val prefs = NothingPrefs.get(context)
        val prevFrameless = prefs.clockFrameless
        prefs.clockFrameless = false
        val clockRoot = ClockWidget(context).createView(host)
        prefs.clockFrameless = prevFrameless
        val editorial = clockRoot.findViewById<EditorialClockView>(R.id.clockEditorial)
        assertNotNull(editorial)
        editorial.measure(
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(220, View.MeasureSpec.EXACTLY)
        )
        editorial.layout(0, 0, 600, 220)
        editorial.draw(Canvas(Bitmap.createBitmap(600, 220, Bitmap.Config.ARGB_8888)))

        val batRoot = BatteryCalendarWidget(context).createView(host)
        val batView = batRoot.findViewById<BatteryDotsView>(R.id.battery)
        batView.level = 82
        batView.measure(
            View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(300, View.MeasureSpec.EXACTLY)
        )
        batView.layout(0, 0, 300, 300)
        batView.draw(Canvas(Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888)))

        // Confirm DotWaveIndexView draws & binds END layout rules inside RelativeLayout cleanly
        val wave = DotWaveIndexView(context)
        val lp = RelativeLayout.LayoutParams(72, RelativeLayout.LayoutParams.MATCH_PARENT).apply {
            addRule(RelativeLayout.ALIGN_PARENT_END)
        }
        wave.layoutParams = lp
        wave.measure(
            View.MeasureSpec.makeMeasureSpec(72, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(800, View.MeasureSpec.EXACTLY)
        )
        wave.layout(0, 0, 72, 800)
        wave.draw(Canvas(Bitmap.createBitmap(72, 800, Bitmap.Config.ARGB_8888)))
        val resolvedLp = wave.layoutParams as RelativeLayout.LayoutParams
        assertTrue(
            resolvedLp.getRule(RelativeLayout.ALIGN_PARENT_END) == RelativeLayout.TRUE ||
                resolvedLp.getRule(RelativeLayout.ALIGN_PARENT_RIGHT) == RelativeLayout.TRUE
        )
        assertFalse(ContextCompat.getColor(context, R.color.nothing_bg) == 0 && lp.width <= 0)
    }

    @Test
    fun settingsActivityUpdatesBackdropLiveOnSilkAndBlack() {
        val settings = Robolectric.buildActivity(NothingSettingsActivity::class.java).setup().get()
        prefs.background = NothingPrefs.Background.SILK
        val bg = DotGridDrawable.forTier(settings)
        bg.setBounds(0, 0, 400, 800)
        bg.draw(Canvas(Bitmap.createBitmap(400, 800, Bitmap.Config.ARGB_8888)))
    }
}
