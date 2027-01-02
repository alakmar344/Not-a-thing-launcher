package com.nothinglauncher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import com.nothinglauncher.core.data.AwaySessionEntity
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.data.ChecklistItemEntity
import com.nothinglauncher.core.data.CollectorItemEntity
import com.nothinglauncher.core.data.DebloatJournalEntity
import com.nothinglauncher.core.data.HabitLogEntity
import com.nothinglauncher.core.data.HttpClients
import com.nothinglauncher.core.data.NoteEntity
import com.nothinglauncher.core.data.NothingDatabase
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.share.QrMatrixEncoder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V0Phase1LibraryMigrationTest {

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun qrMatrixEncoder_roundTripsThroughZxingReader() {
        val payload = "nothing://setup?c=NT2:test-v0-zxing"
        val matrix = QrMatrixEncoder.encode(payload)
        // 1. Direct matrix round-trip (4-module quiet zone)
        val quiet = 4
        val scale = 8
        val full = (matrix.size + quiet * 2) * scale
        val pixels = IntArray(full * full) { Color.WHITE }
        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (!matrix.get(x, y)) continue
                for (dy in 0 until scale) {
                    val py = (y + quiet) * scale + dy
                    for (dx in 0 until scale) {
                        val px = (x + quiet) * scale + dx
                        pixels[py * full + px] = Color.BLACK
                    }
                }
            }
        }
        val decodedMatrix = try {
            QRCodeReader().decode(
                BinaryBitmap(HybridBinarizer(RGBLuminanceSource(full, full, pixels))),
                mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)
            )
        } catch (e: Exception) {
            throw AssertionError("Direct matrix decode failed (size=${matrix.size}, v=${matrix.version})", e)
        }
        assertEquals(payload, decodedMatrix.text)

        // 2. Dot-matrix Canvas draw round-trip (poster resolution; GlobalHistogramBinarizer handles synthetic dots cleanly)
        val sizePx = 600
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)
        QrMatrixEncoder.drawDotMatrixQr(
            canvas = canvas,
            matrix = matrix,
            bounds = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
            darkColor = Color.BLACK,
            accentColor = Color.BLACK,
            cardBgColor = Color.WHITE
        )
        val canvasPixels = IntArray(sizePx * sizePx)
        bmp.getPixels(canvasPixels, 0, sizePx, 0, 0, sizePx, sizePx)
        val decodedCanvas = try {
            QRCodeReader().decode(
                BinaryBitmap(HybridBinarizer(RGBLuminanceSource(sizePx, sizePx, canvasPixels))),
                mapOf(com.google.zxing.DecodeHintType.TRY_HARDER to true)
            )
        } catch (e: Exception) {
            throw AssertionError("Dot-matrix Canvas decode failed (size=${matrix.size}, v=${matrix.version})", e)
        }
        assertEquals(payload, decodedCanvas.text)
    }

    @Test
    fun commandEngine_exp4jEvaluatesArithmeticFunctionsAndPercentages() {
        assertEquals("42", CommandEngine.evalMath("6 * 7"))
        assertEquals("120", CommandEngine.evalMath("100 + 20%"))
        assertEquals("85", CommandEngine.evalMath("100 - 15%"))
        assertEquals("10", CommandEngine.evalMath("20% of 50"))
        assertEquals("0.7", CommandEngine.evalMath("50% + 20%"))
        assertEquals("2", CommandEngine.evalMath("log(100)"))
        assertEquals("1", CommandEngine.evalMath("ln(e)"))
        assertEquals("4", CommandEngine.evalMath("sqrt(16)"))
        assertNull(CommandEngine.evalMath("10 / 0"))
        assertNull(CommandEngine.evalMath("12345"))
    }

    @Test
    fun httpClients_rejectsNonHttpsUrlsImmediately() {
        assertNull(HttpClients.getUtf8Bounded("http://example.com/test.json"))
    }

    @Test
    fun setupBackup_inspectsSchemaWithKotlinxSerialization() {
        val valid = SetupBackupManager.inspectBackup("""{"version":2,"encryptedVault":{"ct":"abc"},"hiddenPackages":[]}""")
        assertNotNull(valid)
        assertEquals(2, valid!!.schemaVersion)
        assertTrue(valid.hasEncryptedVault)
        assertNull(SetupBackupManager.inspectBackup("""{"version":2,"encryptedVault":"bad"}"""))
        assertNull(SetupBackupManager.inspectBackup("""{"version":0}"""))
    }

    @Test
    fun bootPrefs_syncInitAndLegacyMigrationWorkWithoutRunBlocking() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        BootPrefs.resetForTest()
        ctx.getSharedPreferences(BootPrefs.FILE, Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("not_a_thing", Context.MODE_PRIVATE).edit()
            .putString("background", "BLACK")
            .putBoolean("v28_clock_frameless", false)
            .putString("v13_icon_style", "MONO")
            .putString("v18_icon_shape", "CIRCLE")
            .putBoolean("defaults_applied_v11", true)
            .commit()

        val initial = BootPrefs.init(ctx)
        assertEquals(BootPrefs.LookPreset.LUCENT, initial.lookPreset)
        BootPrefs.migrateFromLegacyIfNeeded(ctx)
        val migrated = BootPrefs.snapshot
        assertEquals(BootPrefs.ThemeMode.BLACK, migrated.themeMode)
        assertEquals(false, migrated.clockFrameless)
        assertEquals("MONO", migrated.iconStyle)
        assertEquals("CIRCLE", migrated.iconShape)
        assertTrue(migrated.v29Migrated)
        assertTrue(migrated.defaultsApplied)
    }

    @Test
    fun roomDatabase_crudAcrossAllV0Entities() = runBlocking {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(ctx, NothingDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            db.habitLogDao().upsert(HabitLogEntity("2026-12-30", 100L))
            assertEquals(listOf("2026-12-30"), db.habitLogDao().getAllDates())

            db.noteDao().upsert(NoteEntity(content = "Calm desk"))
            db.checklistDao().upsert(ChecklistItemEntity(text = "Ship V0"))
            db.awaySessionDao().insertAll(listOf(AwaySessionEntity(dayKey = "2026-12-30", startAtMs = 0L, endAtMs = 60_000L, durationMs = 60_000L)))
            assertEquals(60_000L, db.awaySessionDao().totalAwayMsForDay("2026-12-30"))

            db.collectorDao().insert(CollectorItemEntity(fileName = "mug.png", label = "Mug"))
            assertEquals(1, db.collectorDao().getAll().size)

            val jid = db.debloatJournalDao().insert(
                DebloatJournalEntity(
                    batchId = "b1",
                    packageName = "com.example.bloat",
                    appLabel = "Bloat",
                    action = "DISABLE",
                    previousState = "ENABLED",
                    listTier = "RECOMMENDED"
                )
            )
            assertEquals(1, db.debloatJournalDao().getActiveEntries().size)
            db.debloatJournalDao().markRestored(jid)
            assertEquals(0, db.debloatJournalDao().getActiveEntries().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun bootPrefs_updateInvokesTransformOnceAndMigratesIntOrdinals() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        BootPrefs.resetForTest()
        ctx.getSharedPreferences(BootPrefs.FILE, Context.MODE_PRIVATE).edit().clear().commit()
        ctx.getSharedPreferences("not_a_thing", Context.MODE_PRIVATE).edit()
            .putInt("background", 2) // WALLPAPER ordinal (DOTS=0, BLACK=1, WALLPAPER=2, SILK=3)
            .putInt("v13_icon_style", 3) // GLASS ordinal (MONO=0, COLOR=1, DOTS=2, GLASS=3)
            .putInt("v18_icon_shape", 1) // CIRCLE ordinal
            .putInt("v13_accent_palette", 0) // RED ordinal
            .commit()

        BootPrefs.init(ctx)
        BootPrefs.migrateFromLegacyIfNeeded(ctx)
        assertEquals(BootPrefs.LookPreset.ADAPTIVE, BootPrefs.snapshot.lookPreset)
        assertEquals("GLASS", BootPrefs.snapshot.iconStyle)
        assertEquals("CIRCLE", BootPrefs.snapshot.iconShape)
        assertEquals(-1f, BootPrefs.snapshot.accentHueDeg, 0.01f)

        var calls = 0
        val updated = BootPrefs.update(ctx) { prev ->
            calls++
            prev.copy(frostLevelPct = 140, accentIntensityPct = -5)
        }
        assertEquals("transform must run exactly once per update", 1, calls)
        assertEquals(100, updated.frostLevelPct)
        assertEquals(0, updated.accentIntensityPct)
    }

    @Test
    fun dataStoreAndHttpClients_keepSafetyInvariants() {
        val repoRoot = java.io.File(".").canonicalFile.let {
            if (java.io.File(it, "settings.gradle").exists()) it else it.parentFile
        }
        val dsSource = java.io.File(repoRoot, "core/data/src/main/java/com/nothinglauncher/core/data/LauncherDataStore.kt")
            .readText()
            .replace(Regex("/\\*[\\s\\S]*?\\*/"), "")
            .replace(Regex("//.*"), "")
        assertTrue(
            "SharedPreferencesMigration must NOT wipe legacy not_a_thing prefs",
            !dsSource.contains("SharedPreferencesMigration")
        )
        val httpSource = java.io.File(repoRoot, "core/data/src/main/java/com/nothinglauncher/core/data/HttpClients.kt").readText()
        assertTrue(
            "HttpClients must keep followSslRedirects(false) so HTTPS never downgrades to HTTP mid-redirect",
            httpSource.contains(".followSslRedirects(false)") && !httpSource.contains(".followSslRedirects(followHttpsRedirects)")
        )
    }
}
