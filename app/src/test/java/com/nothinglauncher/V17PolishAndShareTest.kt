package com.nothinglauncher

import android.Manifest
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.location.Location
import android.location.LocationManager
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.drawer.DotWaveIndexView
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.share.QrMatrixEncoder
import com.nothinglauncher.share.SetupCodec
import com.nothinglauncher.share.SetupPosterRenderer
import com.nothinglauncher.space.EssentialSpaceOverlay
import com.nothinglauncher.widgets.BentoStackWidget
import com.nothinglauncher.widgets.YearDotsWidget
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
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V17PolishAndShareTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.clearAllWidgetSurfaces()
        prefs.hiddenPackages = emptySet()
        prefs.customAppIcons = emptyMap()
        prefs.lockHomeLayout = false
        prefs.accentPalette = AccentTheme.Palette.RED
        prefs.iconStyle = NothingPrefs.IconStyle.MONO
    }

    @After
    fun tearDown() {
        prefs.clearAllWidgetSurfaces()
        prefs.hiddenPackages = emptySet()
        prefs.customAppIcons = emptyMap()
        prefs.lockHomeLayout = false
        prefs.accentPalette = AccentTheme.Palette.RED
        prefs.iconStyle = NothingPrefs.IconStyle.MONO
    }

    @Test
    fun liquidGlassDrawableAndSurfacePresetLiquidWorkInLightAndDarkModes() {
        val canvas = Canvas(Bitmap.createBitmap(240, 140, Bitmap.Config.ARGB_8888))
        listOf(
            LucentSurfaces.forCard(context, darkMode = true),
            LucentSurfaces.forCard(context, darkMode = false),
            LucentSurfaces.forPill(context, darkMode = true),
            LucentSurfaces.forSheet(context, darkMode = false)
        ).forEach { drawable ->
            drawable.bounds = Rect(0, 0, 240, 140)
            drawable.draw(canvas)
        }

        AccentTheme.applySurfacePreset(context, AccentTheme.SurfacePreset.LIQUID)
        assertEquals(AccentTheme.SurfacePreset.LIQUID, AccentTheme.activeSurfacePreset(context))
        assertEquals(AccentTheme.WidgetSurface.GLASS, prefs.widgetSurface("clock"))
        assertEquals(AccentTheme.WidgetSurface.PAPER, prefs.widgetSurface("battery"))
    }

    @Test
    fun weatherCoarseLocationManifestDeclaredAndResolvesWhenGranted() {
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        assertTrue(pkgInfo.requestedPermissions.orEmpty().contains(Manifest.permission.ACCESS_COARSE_LOCATION))

        val app = context as android.app.Application
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        assertNull(WeatherRepository.resolveCoarseLocation(context))

        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = Location(LocationManager.NETWORK_PROVIDER).apply {
            latitude = 51.5074
            longitude = -0.1278
        }
        shadowOf(lm).setLastKnownLocation(LocationManager.NETWORK_PROVIDER, loc)
        val resolved = WeatherRepository.resolveCoarseLocation(context)
        assertNotNull(resolved)
        assertEquals(51.51, resolved!!.first, 0.0001)
        assertEquals(-0.13, resolved.second, 0.0001)
    }

    @Test
    fun commandEngineCalmDisplayBadgesDateOffsetAndThemeListenerFire() {
        assertEquals("=", CommandEngine.displayBadge("CALC"))
        assertEquals("Code", CommandEngine.displayBadge("DEV"))
        assertEquals("Theme", CommandEngine.displayBadge("LOOK"))

        val future = CommandEngine.evaluate(context, "today + 14d").firstOrNull { it.badge == "DATE" }
        assertNotNull(future)
        assertTrue(future!!.subtitle.contains("Today +14d"))

        var themeNotified = 0
        val listener: () -> Unit = { themeNotified++ }
        AccentTheme.addThemeListener(listener)
        try {
            val liquidCmd = CommandEngine.evaluate(context, "liquid").firstOrNull { it.badge == "LOOK" }
            assertNotNull(liquidCmd)
            liquidCmd!!.action(context)
            assertEquals(AccentTheme.SurfacePreset.LIQUID, AccentTheme.activeSurfacePreset(context))
            assertTrue(themeNotified >= 1)
        } finally {
            AccentTheme.removeThemeListener(listener)
        }
    }

    @Test
    fun iconFactoryGlassAndDuotoneStencilExtractCleanContrastAndPrefsIsolateHiddenIcons() {
        IconFactory.clearCache()
        val layers = IconFactory.Layers(
            ColorDrawable(Color.rgb(20, 120, 60)),
            InsetDrawable(ColorDrawable(Color.WHITE), 0.28f),
            null
        )
        val glass = IconFactory.renderLayers(context.resources, layers, NothingPrefs.IconStyle.GLASS, 96)
        assertNotNull(glass)
        assertEquals(96, glass.intrinsicWidth)

        // Contrast pixel stencil test: bright square center inside dark green outer ring
        val px = IntArray(96 * 96) { idx ->
            val x = idx % 96
            val y = idx / 96
            if (x in 34..62 && y in 34..62) Color.WHITE else Color.rgb(18, 84, 38)
        }
        IconFactory.computeDuotoneStencilPixels(px, isLight = false)
        assertEquals(255, Color.alpha(px[48 * 96 + 48]))
        assertEquals(0, Color.alpha(px[12 * 96 + 48]))

        // Custom icon override + lockHomeLayout export/import privacy
        prefs.hiddenPackages = setOf("com.secret.bank")
        prefs.lockHomeLayout = true
        prefs.customAppIcons = mapOf(
            "com.secret.bank/.Main" to "nt|lock",
            "com.visible.app/.Main" to "nt|timer"
        )
        val exported = prefs.exportToJson()
        assertFalse(exported.contains("com.secret.bank"))
        val exportedIcons = org.json.JSONObject(exported).getJSONObject("customAppIcons")
        assertTrue(exportedIcons.has("com.visible.app/.Main"))
        assertFalse(exportedIcons.has("com.secret.bank/.Main"))

        prefs.lockHomeLayout = false
        prefs.customAppIcons = emptyMap()
        assertTrue(prefs.importFromJson(exported))
        assertTrue(prefs.lockHomeLayout)
        assertEquals("nt|timer", prefs.customAppIcons["com.visible.app/.Main"])
    }

    @Test
    fun essentialSpaceChecklistTogglesDotWaveMapsLettersAndSereneWidgetsWork() {
        val rawNote = "[ ] Draft spec\n- Review UI\n[x] Ship build"
        val toggled1 = EssentialSpaceOverlay.toggleChecklistLine(rawNote, 0)
        assertTrue(toggled1.startsWith("[x] Draft spec"))
        val toggled2 = EssentialSpaceOverlay.toggleChecklistLine(toggled1, 1)
        assertTrue(toggled2.lines()[1].startsWith("[x] Review UI"))

        assertEquals(0, DotWaveIndexView.indexForY(0f, 0f, 540f))
        assertEquals(26, DotWaveIndexView.indexForY(539f, 0f, 540f))

        val calLeap = Calendar.getInstance().apply { set(2024, Calendar.DECEMBER, 31) }
        assertEquals(366, YearDotsWidget.yearProgress(calLeap).totalDays)
        val calReg = Calendar.getInstance().apply { set(2026, Calendar.DECEMBER, 31) }
        assertEquals(365, YearDotsWidget.yearProgress(calReg).totalDays)

        val host = AppWidgetHostView(context)
        assertNotNull(YearDotsWidget(context).createView(host))
        assertNotNull(BentoStackWidget(context).createView(host))
        assertEquals(1, BentoStackWidget.cycleDirection(prefs, 1))
        assertEquals(0, BentoStackWidget.cycleDirection(prefs, -1))
    }

    @Test
    fun qrCodecSetupCodeZeroVaultLeakAndMuseumPosterRender() {
        prefs.hiddenPackages = setOf("com.secret.vault")
        prefs.essentialNote = "PRIVATE NOTE SHOULD NOT LEAK"
        prefs.accentPalette = AccentTheme.Palette.COBALT
        prefs.iconStyle = NothingPrefs.IconStyle.GLASS
        AccentTheme.applySurfacePreset(context, AccentTheme.SurfacePreset.LIQUID)

        val code = SetupCodec.encode(context)
        assertTrue(code.startsWith("NT2:"))
        assertTrue("Compact QR code expected < 180 chars, was ${code.length}", code.length < 180)
        assertFalse(code.contains("secret", ignoreCase = true))

        val uri = SetupCodec.toUri(code)
        assertTrue(uri.startsWith("nothing://setup?c="))
        val decoded = SetupCodec.decode(uri)
        assertNotNull(decoded)
        assertEquals(AccentTheme.Palette.COBALT, decoded!!.accentPalette)
        assertEquals(NothingPrefs.IconStyle.GLASS, decoded.iconStyle)
        assertEquals(AccentTheme.SurfacePreset.LIQUID.name, decoded.surfacePresetName)

        // Applying shared code must preserve existing Hidden Vault and personal note untouched
        prefs.accentPalette = AccentTheme.Palette.RED
        SetupCodec.applyTo(context, decoded)
        assertEquals(AccentTheme.Palette.COBALT, prefs.accentPalette)
        assertEquals(setOf("com.secret.vault"), prefs.hiddenPackages)
        assertEquals("PRIVATE NOTE SHOULD NOT LEAK", prefs.essentialNote)

        val matrix = QrMatrixEncoder.encode(uri)
        assertTrue(matrix.size in 21..57)
        // Standard top-left 7x7 finder outer corners + center + dark module
        assertTrue(matrix.get(0, 0))
        assertTrue(matrix.get(3, 3))
        assertFalse(matrix.get(1, 1))
        assertTrue(matrix.get(8, matrix.size - 8))

        val qrBmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        QrMatrixEncoder.drawDotMatrixQr(
            Canvas(qrBmp),
            matrix,
            RectF(0f, 0f, 256f, 256f),
            Color.BLACK,
            Color.RED,
            Color.WHITE
        )

        val poster = SetupPosterRenderer.renderPoster(context, code)
        assertEquals(SetupPosterRenderer.POSTER_WIDTH, poster.width)
        assertEquals(SetupPosterRenderer.POSTER_HEIGHT, poster.height)
    }

    @Test
    fun entryChooseLookAndCustomizeCardsRenderCleanly() {
        val entry = Robolectric.buildActivity(LauncherEntryActivity::class.java).setup().get()
        val content = entry.findViewById<android.view.ViewGroup>(android.R.id.content)
        assertTrue(content != null && content.childCount > 0)
        assertNull(entry.findViewById<View?>(R.id.entryCapsContainer))

        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val sheet = LayoutInflater.from(themed).inflate(R.layout.sheet_customize, null)
        assertNotNull(sheet.findViewById<View>(R.id.themeCardObsidian))
        assertNotNull(sheet.findViewById<View>(R.id.themeCardPaper))
        assertNotNull(sheet.findViewById<View>(R.id.themeCardMonolith))
        assertNotNull(sheet.findViewById<View>(R.id.themeCardLiquid))
        assertNotNull(sheet.findViewById<TextView>(R.id.chipIconGlass))
    }
}
