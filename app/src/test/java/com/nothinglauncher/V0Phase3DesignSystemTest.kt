package com.nothinglauncher

import android.app.Application
import android.content.Context
import android.graphics.Color
import android.view.ContextThemeWrapper
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.HctColorEngine
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import com.nothinglauncher.core.design.WindowBlurHelper
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.perf.VisualTier
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class V0Phase3DesignSystemTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        VisualTier.setForTests(null)
        BootPrefs.update(context) { BootPrefs.BootSnapshot() }
    }

    @Test
    fun geistSansAndMonoFontsResolve() {
        val themed = ContextThemeWrapper(context, R.style.Theme_NothingLauncher)
        assertNotNull(ResourcesCompat.getFont(themed, R.font.geist_regular))
        assertNotNull(ResourcesCompat.getFont(themed, R.font.geist_medium))
        assertNotNull(ResourcesCompat.getFont(themed, R.font.geist_semibold))
        assertNotNull(ResourcesCompat.getFont(themed, R.font.geist_bold))
        assertNotNull(ResourcesCompat.getFont(themed, R.font.geist_mono_regular))
        assertNotNull(ResourcesCompat.getFont(themed, R.font.geist_mono_bold))
    }

    @Test
    fun hctColorEngineGuaranteesWcagAaAcrossAllHuesAndIntensities() {
        val intensities = listOf(0, 35, 65, 100)
        for (hue in 0 until 360 step 15) {
            for (intensity in intensities) {
                val scheme = HctColorEngine.derive(hue.toFloat(), intensity)
                val lightRatio = DesignTokens.contrastRatio(scheme.accentLight, DesignTokens.PAPER_SURFACE)
                val darkRatio = DesignTokens.contrastRatio(scheme.accentDark, DesignTokens.OBSIDIAN_SURFACE)
                assertTrue("Light contrast $lightRatio failed for hue=$hue int=$intensity", lightRatio >= 4.5)
                assertTrue("Dark contrast $darkRatio failed for hue=$hue int=$intensity", darkRatio >= 4.5)
            }
        }
    }

    @Test
    fun lucentSurfaceAlphaFollowsLookAndFrostSlider() {
        val lucent0 = LucentSurfaceDrawable.computeSurfaceAlpha(LucentSurfaceDrawable.Look.LUCENT, 0, darkMode = false)
        val lucent70 = LucentSurfaceDrawable.computeSurfaceAlpha(LucentSurfaceDrawable.Look.LUCENT, 70, darkMode = false)
        val lucent100 = LucentSurfaceDrawable.computeSurfaceAlpha(LucentSurfaceDrawable.Look.LUCENT, 100, darkMode = false)
        val classic70 = LucentSurfaceDrawable.computeSurfaceAlpha(LucentSurfaceDrawable.Look.CLASSIC, 70, darkMode = false)
        assertTrue(lucent0 < lucent70 && lucent70 < lucent100)
        assertTrue("Classic stays crisper than Lucent at 70%", classic70 > lucent70)

        val readable = LucentSurfaceDrawable.effectiveTextColor(
            darkMode = false,
            frostPct = 70,
            preferred = Color.parseColor("#888888"),
            backdropEstimate = Color.BLACK,
        )
        val surfaceAlpha = LucentSurfaceDrawable.computeSurfaceAlpha(LucentSurfaceDrawable.Look.LUCENT, 70, false)
        val composited = DesignTokens.compositeOver(
            (DesignTokens.PAPER_SURFACE and 0x00FFFFFF) or (surfaceAlpha shl 24),
            Color.BLACK,
        )
        assertTrue(DesignTokens.contrastRatio(readable, composited) >= 4.5)
    }

    @Test
    fun windowBlurHelperFallsBackCleanlyUnderLiteTier() {
        VisualTier.setForTests(VisualTier.Tier.LITE)
        assertFalse(WindowBlurHelper.isSupported(context))
    }

    @Test
    fun iconThemeKeyUsesV3AndReflectsWallpaperTintToggle() {
        BootPrefs.update(context) { it.copy(wallpaperTintIcons = false) }
        val plain = NothingIconLogic.currentThemeValue(context)
        assertTrue(plain.themeId.startsWith("v3-"))
        assertFalse(plain.themeId.contains("-wt"))

        BootPrefs.update(context) { it.copy(wallpaperTintIcons = true, accentHueDeg = 12f, accentIntensityPct = 70) }
        val tintedA = NothingIconLogic.currentThemeValue(context)
        assertTrue(tintedA.themeId.startsWith("v3-"))
        assertTrue(tintedA.themeId.contains("-wt"))
        assertEquals(plain.factoryId, tintedA.factoryId)

        BootPrefs.update(context) { it.copy(wallpaperTintIcons = true, accentHueDeg = 210f, accentIntensityPct = 70) }
        val tintedB = NothingIconLogic.currentThemeValue(context)
        assertTrue("Changing accent hue with wallpaper tint on must invalidate icon cache key", tintedA.themeId != tintedB.themeId)
    }

    @Test
    fun lucentSurfaceDrawableDrawsOpenTopRimWhenTopOnlyCorners() {
        val drawable = LucentSurfaceDrawable(
            cornerRadiusPx = 24f,
            darkMode = true,
            density = 2f,
            frostPct = 70,
            look = LucentSurfaceDrawable.Look.LUCENT,
            topOnlyCorners = true,
        )
        drawable.setBounds(0, 0, 200, 120)
        var drawPathCount = 0
        var drawRoundRectCount = 0
        val spyCanvas = object : android.graphics.Canvas(
            android.graphics.Bitmap.createBitmap(200, 120, android.graphics.Bitmap.Config.ARGB_8888)
        ) {
            override fun drawPath(path: android.graphics.Path, paint: android.graphics.Paint) {
                drawPathCount++
                super.drawPath(path, paint)
            }

            override fun drawRoundRect(
                rect: android.graphics.RectF,
                rx: Float,
                ry: Float,
                paint: android.graphics.Paint
            ) {
                drawRoundRectCount++
                super.drawRoundRect(rect, rx, ry, paint)
            }
        }
        drawable.draw(spyCanvas)
        assertTrue("topOnlyCorners must draw both fill path and open topRimPath", drawPathCount >= 2)
        assertEquals("topOnlyCorners must NOT stroke closed bottom-rounded drawRoundRect", 0, drawRoundRectCount)
    }
}
