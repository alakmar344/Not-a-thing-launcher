package com.nothinglauncher.core.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BootPrefsV15Test {

    @Test
    fun migrateFromLegacyIfNeeded_mapsTrueIconStyleAndBackgroundOrdinals() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        BootPrefs.resetForTest()
        ctx.getSharedPreferences(BootPrefs.FILE, Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("not_a_thing", Context.MODE_PRIVATE).edit().clear()
            .putInt("background", 2) // WALLPAPER
            .putInt("v13_icon_style", 0) // MONO
            .putInt("v18_icon_shape", 0) // SQUIRCLE
            .putInt("v13_accent_palette", 3) // COBALT
            .commit()

        BootPrefs.init(ctx)
        BootPrefs.migrateFromLegacyIfNeeded(ctx)

        assertEquals(BootPrefs.LookPreset.ADAPTIVE, BootPrefs.snapshot.lookPreset)
        assertEquals("MONO", BootPrefs.snapshot.iconStyle)
        assertEquals("SQUIRCLE", BootPrefs.snapshot.iconShape)
        assertEquals(-1f, BootPrefs.snapshot.accentHueDeg, 0.01f)
    }

    @Test
    fun migrateFromLegacyIfNeeded_mapsAllIconStyleOrdinalsCorrectly() {
        val expected = listOf("MONO", "COLOR", "DOTS", "GLASS")
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        expected.forEachIndexed { ordinal, name ->
            BootPrefs.resetForTest()
            ctx.getSharedPreferences(BootPrefs.FILE, Context.MODE_PRIVATE).edit().clear().commit()
            ctx.getSharedPreferences("not_a_thing", Context.MODE_PRIVATE).edit().clear()
                .putInt("v13_icon_style", ordinal)
                .commit()
            BootPrefs.init(ctx)
            BootPrefs.migrateFromLegacyIfNeeded(ctx)
            assertEquals("Ordinal $ordinal must map to $name", name, BootPrefs.snapshot.iconStyle)
        }
    }

    @Test
    fun update_sanitizesNonFiniteHueAndPersistsCornerAndDensity() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        BootPrefs.resetForTest()
        ctx.getSharedPreferences(BootPrefs.FILE, Context.MODE_PRIVATE).edit().clear().commit()
        BootPrefs.init(ctx)

        val updated = BootPrefs.update(ctx) { prev ->
            prev.copy(
                accentHueDeg = Float.NaN,
                cornerLanguage = BootPrefs.CornerLanguage.SOFT,
                densityMode = BootPrefs.DensityMode.COMPACT,
            )
        }
        assertEquals(-1f, updated.accentHueDeg, 0.01f)
        assertEquals(BootPrefs.CornerLanguage.SOFT, updated.cornerLanguage)
        assertEquals(BootPrefs.DensityMode.COMPACT, updated.densityMode)
        assertTrue(updated.cornerLanguage.scale > 1.0f)
        assertTrue(updated.densityMode.scale < 1.0f)
    }
}
