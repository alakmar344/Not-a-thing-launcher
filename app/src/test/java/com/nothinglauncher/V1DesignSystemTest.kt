package com.nothinglauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.MotionEvent
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.core.FontHelper
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.design.DesignTokens
import com.nothinglauncher.core.design.LucentSurfaceDrawable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Wave 2 regression suite: Signal Red WCAG AA, preset-clears-HCT, Lucent Adaptive tint, FontHelper, Tactile chaining. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V1DesignSystemTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BootPrefs.resetForTest()
        BootPrefs.init(context)
        context.getSharedPreferences("not_a_thing", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun signalRedMeetsWcagAaOnPaperAndObsidian() {
        assertTrue(
            DesignTokens.contrastRatio(DesignTokens.SIGNAL_RED_LIGHT, DesignTokens.PAPER_SURFACE) >=
                DesignTokens.MIN_CONTRAST_AA
        )
        assertTrue(
            DesignTokens.contrastRatio(DesignTokens.SIGNAL_RED_DARK, DesignTokens.OBSIDIAN_SURFACE) >=
                DesignTokens.MIN_CONTRAST_AA
        )
        assertEquals(DesignTokens.SIGNAL_RED_LIGHT, AccentTheme.Palette.RED.colorHex)
    }

    @Test
    fun pickingPresetAccentClearsCustomHctHue() {
        val prefs = NothingPrefs.get(context)
        assertEquals(AccentTheme.Palette.RED, prefs.accentPalette)

        BootPrefs.update(context) { it.copy(accentHueDeg = 180f, accentIntensityPct = 80) }
        assertEquals(180f, BootPrefs.snapshot.accentHueDeg, 0.01f)

        prefs.accentPalette = AccentTheme.Palette.PHOSPHOR
        assertTrue("Preset swatch must clear custom HCT hue", BootPrefs.snapshot.accentHueDeg < 0f)
        assertEquals(AccentTheme.Palette.PHOSPHOR, prefs.accentPalette)
    }

    @Test
    fun lucentAdaptiveBlendsWallpaperTintIntoRenderedSurface() {
        val neutral = LucentSurfaceDrawable(
            cornerRadiusPx = 12f,
            darkMode = true,
            density = 2f,
            frostPct = 85,
            tintColor = Color.TRANSPARENT,
            look = LucentSurfaceDrawable.Look.LUCENT,
            style = LucentSurfaceDrawable.Style.CARD,
            dynamicRuntime = false
        )
        val tinted = LucentSurfaceDrawable(
            cornerRadiusPx = 12f,
            darkMode = true,
            density = 2f,
            frostPct = 85,
            tintColor = 0xFF22AA66.toInt(),
            look = LucentSurfaceDrawable.Look.ADAPTIVE,
            style = LucentSurfaceDrawable.Style.CARD,
            dynamicRuntime = false
        )
        val neutralRgb = neutral.resolveBaseColor()
        val tintedRgb = tinted.resolveBaseColor()
        assertNotEquals("Adaptive look must tint surface toward wallpaper color", neutralRgb, tintedRgb)
        assertTrue(Color.green(tintedRgb) > Color.green(neutralRgb))
        val bmp = Bitmap.createBitmap(80, 80, Bitmap.Config.ARGB_8888)
        tinted.setBounds(0, 0, 80, 80)
        tinted.draw(Canvas(bmp))
    }

    @Test
    fun fontHelperResolvesAllFamiliesAndWeightsWithoutThrowing() {
        for (family in BootPrefs.FontFamily.entries) {
            for (weight in FontHelper.Weight.entries) {
                FontHelper.resolveTypeface(context, weight, family)
            }
        }
    }

    @Test
    fun tactilePressComposesWithExistingTouchListenerWithoutClobbering() {
        var priorCalled = 0
        val v = View(context).apply {
            isClickable = true
            isEnabled = true
        }
        val prior = View.OnTouchListener { _, _ ->
            priorCalled++
            false
        }
        Tactile.press(v, existingListener = prior)
        val down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 10f, 10f, 0)
        val up = MotionEvent.obtain(0, 20, MotionEvent.ACTION_UP, 10f, 10f, 0)
        v.dispatchTouchEvent(down)
        v.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
        assertFalse(priorCalled == 0)
    }
}
