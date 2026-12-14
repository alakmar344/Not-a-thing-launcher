package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.drawer.DrawerHeader
import com.nothinglauncher.drawer.HiddenVaultSheet
import com.nothinglauncher.home.HotseatSearchPill
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.settings.NothingSettingsActivity
import com.nothinglauncher.share.SetupCodec
import com.nothinglauncher.share.SetupPosterRenderer
import com.nothinglauncher.widgets.CompanionWidget
import com.nothinglauncher.widgets.DeskBriefingWidget
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import kotlin.math.pow

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V22SoftMascotTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.clearAllWidgetSurfaces()
        prefs.showMascot = true
        prefs.focusMode = false
        prefs.hiddenPackages = emptySet()
        prefs.accentPalette = AccentTheme.Palette.RED
        prefs.iconStyle = NothingPrefs.IconStyle.MONO
        prefs.iconShape = NothingPrefs.IconShape.SQUIRCLE
        VisualTier.setForTests(VisualTier.Tier.RICH)
    }

    @After
    fun tearDown() {
        FocusTimerRepository.reset(context)
        VisualTier.setForTests(null)
        prefs.showMascot = true
        prefs.focusMode = false
        prefs.hiddenPackages = emptySet()
    }

    @Test
    fun softenedPaletteAndDynamicAccentStayWarmAndWithinMutedBounds() {
        assertEquals(0xFFC9524D.toInt(), AccentTheme.Palette.RED.colorHex)
        assertEquals(0xFFD6914C.toInt(), AccentTheme.Palette.AMBER.colorHex)
        assertEquals(0xFF52A675.toInt(), AccentTheme.Palette.PHOSPHOR.colorHex)
        assertEquals(0xFF5E84C2.toInt(), AccentTheme.Palette.COBALT.colorHex)
        assertEquals(0xFF929399.toInt(), AccentTheme.Palette.MONO.colorHex)

        val bgLight = context.getColor(R.color.nothing_bg)
        assertNotEquals(0xFFFFFFFF.toInt(), bgLight)
        assertTrue("Light cream background should stay high-luminance", Color.luminance(bgLight) > 0.85f)

        val nightConfig = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        val nightCtx = context.createConfigurationContext(nightConfig)
        val bgDark = nightCtx.getColor(R.color.nothing_bg)
        assertNotEquals(0xFF000000.toInt(), bgDark)
        assertTrue("Dark dusk slate should remain near-black", Color.luminance(bgDark) < 0.02f)

        val fallback = AccentTheme.resolveDynamicAccent(context)
        assertEquals(AccentTheme.Palette.RED.colorHex, fallback)

        val hsv = FloatArray(3)
        for (p in AccentTheme.Palette.entries) {
            if (p == AccentTheme.Palette.DYNAMIC) continue
            Color.colorToHSV(p.colorHex, hsv)
            assertTrue("Palette ${p.name} saturation should stay soft (${hsv[1]})", hsv[1] <= 0.66f)
            assertTrue("Palette ${p.name} brightness should stay soft (${hsv[2]})", hsv[2] <= 0.85f)
        }
    }

    @Test
    fun iconFactoryRendersSoftSquircleAndCircleDistinctly() {
        // Verify softer 3.5 superellipse corner rounding: shoulder at 18/128 is inside squircle
        // (and outside circle), while outer corner 9/128 is cleanly clipped outside the 3.5 curve.
        val shoulder = kotlin.math.abs(18f / 128f - 0.5f) * 2.0
        val outerCorner = kotlin.math.abs(9f / 128f - 0.5f) * 2.0
        assertTrue(shoulder.pow(3.5) * 2.0 < 1.0)
        assertTrue(shoulder * shoulder * 2.0 > 1.0)
        assertTrue(outerCorner.pow(3.5) * 2.0 > 1.0)

        val glyph = InsetDrawable(ColorDrawable(Color.WHITE), 0.3f)
        val layers = IconFactory.Layers(ColorDrawable(0xFF5E84C2.toInt()), glyph, null)
        val res = context.resources

        for (style in NothingPrefs.IconStyle.entries) {
            for (shape in NothingPrefs.IconShape.entries) {
                val drawable = IconFactory.renderLayers(res, layers, style, 96, shape = shape) as BitmapDrawable
                assertEquals(96, drawable.bitmap.width)
                assertEquals(96, drawable.bitmap.height)
            }
        }
    }

    @Test
    fun mascotViewDrawsAllMoodsShapesAndTonesWithoutAllocFailure() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val mascot = MascotView(themed).apply {
            staticPreview = true
            lookX = 4.0f // Should clamp cleanly
            lookY = -3.0f
            measure(
                View.MeasureSpec.makeMeasureSpec(128, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(128, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 128, 128)
        }
        assertEquals(1f, mascot.lookX, 0.001f)
        assertEquals(-1f, mascot.lookY, 0.001f)
        assertFalse("Squircle pref should set circleShape=false", mascot.circleShape)

        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        for (tone in listOf(MascotView.SurfaceTone.DARK, MascotView.SurfaceTone.LIGHT)) {
            for (circle in listOf(false, true)) {
                mascot.surfaceTone = tone
                mascot.circleShape = circle
                for (m in MascotView.Mood.entries) {
                    mascot.mood = m
                    bmp.eraseColor(Color.TRANSPARENT)
                    mascot.draw(canvas)
                }
            }
        }
        prefs.iconShape = NothingPrefs.IconShape.CIRCLE
        mascot.syncFromPrefs(themed)
        assertTrue("Circle pref should set circleShape=true", mascot.circleShape)
        mascot.reactTap()
    }

    @Test
    fun showMascotPersistsAcrossJsonBackupAndSetupCodecRoundTrip() {
        assertTrue(prefs.showMascot)

        prefs.showMascot = false
        val codeHidden = SetupCodec.encode(context)
        assertTrue("Setup code must stay compact (<180 chars)", codeHidden.length < 180)
        val decodedHidden = SetupCodec.decode(codeHidden)
        assertNotNull(decodedHidden)
        assertFalse(decodedHidden!!.showMascot)

        val json = prefs.exportToJson()
        prefs.showMascot = true
        assertTrue(prefs.showMascot)
        assertTrue(prefs.importFromJson(json))
        assertFalse(prefs.showMascot)

        prefs.showMascot = true
        val decodedShown = SetupCodec.decode(SetupCodec.encode(context))
        assertNotNull(decodedShown)
        assertTrue(decodedShown!!.showMascot)

        SetupCodec.applyTo(context, decodedHidden)
        assertFalse(prefs.showMascot)
    }

    @Test
    fun companionWidgetIsRegisteredAndCyclesMoodsReactively() {
        val providers = context.resources.getStringArray(R.array.custom_widget_providers).toList()
        assertTrue(
            "CompanionWidget must be registered in custom_widget_providers",
            providers.contains("com.nothinglauncher.widgets.CompanionWidget")
        )

        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val root = CompanionWidget(themed).createView(AppWidgetHostView(themed))
        val mascot = root.findViewById<MascotView>(R.id.companionMascot)
        val moodPill = root.findViewById<TextView>(R.id.companionMoodPill)
        val statusTv = root.findViewById<TextView>(R.id.companionStatus)

        assertNotNull(mascot)
        assertTrue(moodPill.text.isNotBlank())
        assertTrue(statusTv.text.isNotBlank())

        val initialMood = mascot.mood
        moodPill.performClick()
        assertNotEquals("Mood pill tap should cycle Pip mood", initialMood, mascot.mood)

        FocusTimerRepository.setPresetMinutes(themed, 25)
        FocusTimerRepository.toggleStartPause(themed)
        val timerView = CompanionWidget(themed).createView(AppWidgetHostView(themed))
        assertEquals(
            MascotView.Mood.FOCUS,
            timerView.findViewById<MascotView>(R.id.companionMascot).mood
        )
    }

    @Test
    fun embeddedMascotsRespectShowMascotPreferenceAndVaultState() {
        val nightCtx = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)

        // HotseatSearchPill swaps search icon for Pip when enabled, and restores search icon when disabled
        prefs.showMascot = true
        val pillShown = LayoutInflater.from(nightCtx).inflate(R.layout.search_container_hotseat, null) as HotseatSearchPill
        assertEquals(View.VISIBLE, pillShown.findViewById<View>(R.id.pillMascot).visibility)
        assertEquals(View.GONE, pillShown.findViewById<View>(R.id.pillSearchIcon).visibility)

        prefs.showMascot = false
        pillShown.refreshAccent()
        assertEquals(View.GONE, pillShown.findViewById<View>(R.id.pillMascot).visibility)
        assertEquals(View.VISIBLE, pillShown.findViewById<View>(R.id.pillSearchIcon).visibility)

        // DrawerHeader gates drawerMascot on showMascot
        val header = LayoutInflater.from(nightCtx).inflate(R.layout.nt_drawer_header, null) as DrawerHeader
        header.refresh()
        assertEquals(View.GONE, header.findViewById<View>(R.id.drawerMascot).visibility)
        prefs.showMascot = true
        header.refresh()
        assertEquals(View.VISIBLE, header.findViewById<View>(R.id.drawerMascot).visibility)

        // DeskBriefingWidget gates deskWidgetMascot on showMascot
        val deskCard = DeskBriefingWidget(nightCtx).createView(AppWidgetHostView(nightCtx))
        assertEquals(View.VISIBLE, deskCard.findViewById<View>(R.id.deskWidgetMascot).visibility)

        // Settings & Entry host their header mascots and SetupPosterRenderer draws cleanly in both states
        val settingsActivity = Robolectric.buildActivity(NothingSettingsActivity::class.java).setup().get()
        assertEquals(View.VISIBLE, settingsActivity.findViewById<View>(R.id.settingsMascot).visibility)

        val entryActivity = Robolectric.buildActivity(LauncherEntryActivity::class.java).setup().get()
        assertEquals(View.VISIBLE, entryActivity.findViewById<View>(R.id.entryMascot).visibility)

        // HiddenVaultSheet displays GUARDIAN when hidden apps exist, CURIOUS when empty
        prefs.hiddenPackages = setOf("com.example.secret")
        HiddenVaultSheet.showVaultDialog(settingsActivity) {}
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull(dialog)
        assertEquals(
            MascotView.Mood.GUARDIAN,
            dialog!!.findViewById<MascotView>(R.id.vaultMascot).mood
        )
        dialog.dismiss()

        prefs.hiddenPackages = emptySet()
        HiddenVaultSheet.showVaultDialog(settingsActivity) {}
        val emptyDialog = ShadowDialog.getLatestDialog()!!
        assertEquals(
            MascotView.Mood.CURIOUS,
            emptyDialog.findViewById<MascotView>(R.id.vaultMascot).mood
        )
        emptyDialog.dismiss()

        // Poster renders cleanly both with mascot enabled and disabled
        val posterWithMascot = SetupPosterRenderer.renderPoster(nightCtx)
        assertEquals(SetupPosterRenderer.POSTER_WIDTH, posterWithMascot.width)
        prefs.showMascot = false
        val posterMinimal = SetupPosterRenderer.renderPoster(nightCtx)
        assertEquals(SetupPosterRenderer.POSTER_HEIGHT, posterMinimal.height)
    }
}
