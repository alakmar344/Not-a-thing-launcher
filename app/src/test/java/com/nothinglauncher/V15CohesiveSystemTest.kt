package com.nothinglauncher

import com.nothinglauncher.core.ThemePresets
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.HctColorEngine
import com.nothinglauncher.core.design.ThemeSnapshot
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.share.SetupCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V15CohesiveSystemTest {

    @Test
    fun themeSnapshot_satisfiesWcagAaAcrossAllSurfacesAndAccents() {
        val modes = listOf(false to false, true to false, true to true) // Paper, Obsidian, AMOLED
        val accentsLight = listOf(
            DesignTokens.SIGNAL_RED_LIGHT,
            DesignTokens.AMBER_LIGHT,
            DesignTokens.PHOSPHOR_LIGHT,
            DesignTokens.COBALT_LIGHT,
            DesignTokens.MONO_LIGHT,
        )
        val accentsDark = listOf(
            DesignTokens.SIGNAL_RED_DARK,
            DesignTokens.AMBER_DARK,
            DesignTokens.PHOSPHOR_DARK,
            DesignTokens.COBALT_DARK,
            DesignTokens.MONO_DARK,
        )
        for ((isDark, isAmoled) in modes) {
            val accents = if (isDark) accentsDark else accentsLight
            for (rawAccent in accents) {
                val snap = ThemeSnapshot.resolve(isDark = isDark, isAmoled = isAmoled, rawAccent = rawAccent)
                assertTrue("ink contrast", DesignTokens.contrastRatio(snap.ink, snap.surfaceRaised) >= 4.5)
                assertTrue("inkSecondary contrast", DesignTokens.contrastRatio(snap.inkSecondary, snap.surfaceRaised) >= 4.5)
                assertTrue("accent contrast", DesignTokens.contrastRatio(snap.accent, snap.surfaceRaised) >= 4.5)
                assertTrue("destructive contrast", DesignTokens.contrastRatio(snap.destructive, snap.surfaceRaised) >= 4.5)
                assertTrue("activePill contrast", DesignTokens.contrastRatio(snap.activePillText, snap.activePillBg) >= 4.5)
            }
        }
    }

    @Test
    fun hctColorEngine_fullHueSweepAlwaysMeetsWcagAa() {
        for (deg in 0 until 360 step 15) {
            val scheme = HctColorEngine.derive(deg.toFloat(), 75)
            assertTrue(
                "Light accent at $deg° must be AA on Paper",
                DesignTokens.contrastRatio(scheme.accentLight, DesignTokens.PAPER_SURFACE) >= 4.5
            )
            assertTrue(
                "Dark accent at $deg° must be AA on Obsidian",
                DesignTokens.contrastRatio(scheme.accentDark, DesignTokens.OBSIDIAN_RAISED) >= 4.5
            )
        }
    }

    @Test
    fun setupCodec_nt3RoundTripsAllV15AxesUnderQrCeiling() {
        val original = SetupCodec.SetupPayload(
            background = NothingPrefs.Background.SILK,
            accentPalette = AccentTheme.Palette.COBALT,
            iconStyle = NothingPrefs.IconStyle.GLASS,
            drawerLayoutMode = NothingPrefs.DrawerLayoutMode.CATEGORIES,
            showSeconds = true,
            hideHomeLabels = true,
            showSearchPill = false,
            lockHomeLayout = true,
            focusAutoSound = true,
            nightDimDots = true,
            clockFaceMode = 2,
            visualQuality = NothingPrefs.VisualQuality.FULL,
            bentoStackPage = 1,
            surfacePresetName = AccentTheme.SurfacePreset.LIQUID.name,
            iconPackPackage = "",
            explicitSurfaces = mapOf("clock" to AccentTheme.WidgetSurface.PAPER),
            iconShape = NothingPrefs.IconShape.CIRCLE,
            themeMode = BootPrefs.ThemeMode.BLACK,
            lookPreset = BootPrefs.LookPreset.ADAPTIVE,
            frostLevelPct = 62,
            fontFamily = BootPrefs.FontFamily.SPACE_GROTESK,
            cornerLanguage = BootPrefs.CornerLanguage.SOFT,
            densityMode = BootPrefs.DensityMode.COMPACT,
            wallpaperTintIcons = true,
            clockFrameless = true,
            accentHueDeg = 210f,
            accentIntensityPct = 80,
        )
        val encoded = SetupCodec.encodePayload(original)
        assertTrue("Expected NT3: prefix", encoded.startsWith("NT3:"))
        val uri = SetupCodec.toUri(encoded)
        assertTrue("QR payload should stay compact (<=213B), got ${uri.length}", uri.length <= 213)
        val decoded = SetupCodec.decode(uri)
        assertNotNull(decoded)
        assertEquals(BootPrefs.ThemeMode.BLACK, decoded!!.themeMode)
        assertEquals(BootPrefs.LookPreset.ADAPTIVE, decoded.lookPreset)
        assertEquals(62, decoded.frostLevelPct)
        assertEquals(BootPrefs.FontFamily.SPACE_GROTESK, decoded.fontFamily)
        assertEquals(BootPrefs.CornerLanguage.SOFT, decoded.cornerLanguage)
        assertEquals(BootPrefs.DensityMode.COMPACT, decoded.densityMode)
        assertEquals(true, decoded.wallpaperTintIcons)
        assertEquals(true, decoded.clockFrameless)
        assertEquals(210f, decoded.accentHueDeg, 0.01f)
        assertEquals(80, decoded.accentIntensityPct)
    }

    @Test
    fun deskHudAndCommandEngineHelpersAreConsistent() {
        assertEquals(1, DeskHudActivity.nextClockFaceMode(0))
        assertEquals(1, DeskHudActivity.nextClockFaceMode(4))
        assertEquals(2, DeskHudActivity.nextClockFaceMode(1))
        assertEquals(3, DeskHudActivity.nextClockFaceMode(2))
        assertEquals(0, DeskHudActivity.nextClockFaceMode(3))
        assertEquals("Theme", CommandEngine.displayBadge("LOOK"))
        assertEquals("Setting", CommandEngine.displayBadge("SETTING"))
        assertTrue(CommandEngine.webSearchUrl("hello world").contains("duckduckgo.com/?q=hello%20world"))
        assertEquals(6, ThemePresets.ALL.size)
    }
}
