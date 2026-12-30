package com.nothinglauncher

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.BatteryManager
import android.view.View
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.core.DateWeekUtils
import com.nothinglauncher.core.TactileEngine
import com.nothinglauncher.drawer.HiddenVaultSheet
import com.nothinglauncher.drawer.NothingSearchAlgorithm
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.share.ShareSetupSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Calendar

/**
 * Regression tests for the v28.6 live Android 12 emulator + static audit fixes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class V28_6AuditFixesTest {

    @Test
    fun liquidGlassDrawable_handlesTinyBoundsWithoutCrashing() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val drawable = LiquidGlassDrawable.forPill(ctx, darkMode = true, radiusPx = 12f)
        drawable.setBounds(0, 0, 10, 10)
        drawable.setBounds(0, 0, 100, 12)
        drawable.setBounds(0, 0, 1, 1)
    }

    @Test
    fun kineticMatrix_allowsSteppingIntoVacatingTailWhenNotEating() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val view = KineticMatrixView(ctx)
        view.mode = KineticMatrixView.Mode.SNAKE
        view.resetSnake()
        // Move in a 2x2-free square loop isn't possible with len 3, so step normally and verify alive.
        val bodyField = KineticMatrixView::class.java.getDeclaredField("snakeBody").apply { isAccessible = true }
        val dirXField = KineticMatrixView::class.java.getDeclaredField("snakeDirX").apply { isAccessible = true }
        val dirYField = KineticMatrixView::class.java.getDeclaredField("snakeDirY").apply { isAccessible = true }
        val foodField = KineticMatrixView::class.java.getDeclaredField("snakeFood").apply { isAccessible = true }
        val gameOverField = KineticMatrixView::class.java.getDeclaredField("snakeGameOver").apply { isAccessible = true }

        @Suppress("UNCHECKED_CAST")
        val body = bodyField.get(view) as ArrayDeque<Pair<Int, Int>>
        body.clear()
        // 4-cell ring where head (1,0) moving down-left -> stepping onto tail (0,0) must succeed if not eating.
        body.addLast(0 to 0)
        body.addLast(0 to 1)
        body.addLast(1 to 1)
        body.addLast(1 to 0)
        dirXField.setInt(view, -1)
        dirYField.setInt(view, 0)
        foodField.set(view, 5 to 5)

        view.stepSnake()
        assertFalse("Snake must survive steering onto vacating tail", gameOverField.getBoolean(view))
    }

    @Test
    fun hardwareControl_unknownBatteryIsMinusOneAndNegativeTempPreserved() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        HardwareControlRepository.clearCaches()
        val missing = HardwareControlRepository.readBattery(ctx, force = true)
        assertEquals(-1, missing.levelPct)

        @Suppress("DEPRECATION")
        ctx.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).apply {
            putExtra(BatteryManager.EXTRA_LEVEL, 42)
            putExtra(BatteryManager.EXTRA_SCALE, 100)
            putExtra(BatteryManager.EXTRA_TEMPERATURE, -50)
            putExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_DISCHARGING)
        })
        val neg = HardwareControlRepository.readBattery(ctx, force = true)
        assertEquals(42, neg.levelPct)
        assertEquals(-5.0f, neg.tempCelsius, 0.01f)
    }

    @Test
    fun weatherRepository_removesSilentLondonFallbackAndAlignsHourlyRain() {
        val f = File("src/main/java/com/nothinglauncher/WeatherRepository.kt").takeIf { it.exists() }
            ?: File("app/src/main/java/com/nothinglauncher/WeatherRepository.kt")
        val src = f.readText()
        assertFalse("Must not fall back silently to London", src.contains("""geocode("London")"""))
        val tBlock = src.indexOf("hTemps += tv.roundToInt()")
        val rBlock = src.indexOf("if (rp != null) hRain +=")
        assertTrue("Hourly rain append must stay inside valid-temperature block", tBlock > 0 && rBlock > tBlock && (rBlock - tBlock) < 160)
    }

    @Test
    fun weatherDotsView_titleCasesSpokenCondition() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val view = WeatherDotsView(ctx)
        view.bind(
            WeatherRepository.Weather(
                city = "Kane",
                temperature = -4,
                condition = "CLEAR",
                high = 0,
                low = -7,
                isDay = true,
                updatedAt = 0L,
                hourlyTemps = listOf(-4, -3),
                hourlyRainProbs = listOf(0, 10),
                windKmh = 8
            )
        )
        assertEquals("Kane, -4°, Clear", view.contentDescription.toString())
    }

    @Test
    fun commandEngine_weekUsesIso8601WeekNumber() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val results = CommandEngine.evaluate(ctx, "week")
        val expectedWeek = String.format("W%02d", DateWeekUtils.isoWeekNumber(Calendar.getInstance()))
        assertTrue(results.any { it.title.startsWith(expectedWeek) })
    }

    @Test
    fun searchAdapterItem_isContentSameChecksBadgeAndPreviewColor() {
        val a = NothingSearchAlgorithm.CommandAdapterItem(
            1,
            CommandEngine.CommandResult(CommandEngine.Kind.ANSWER, "COLOR", "#FFFFFF", "White", previewColor = Color.WHITE) {}
        )
        val b = NothingSearchAlgorithm.CommandAdapterItem(
            1,
            CommandEngine.CommandResult(CommandEngine.Kind.ANSWER, "COLOR", "#FFFFFF", "White", previewColor = Color.BLACK) {}
        )
        assertFalse(a.isContentSame(b))
    }

    @Test
    fun tactileEngine_trimMemoryDoesNotSpawnUnusedWorkerThread() {
        val field = TactileEngine::class.java.getDeclaredField("workerInitialized").apply { isAccessible = true }
        val wasInit = field.getBoolean(TactileEngine)
        TactileEngine.trimMemory()
        assertEquals(wasInit, field.getBoolean(TactileEngine))
    }

    @Test
    fun dismissActiveHelpers_areSafeWhenIdle() {
        HiddenVaultSheet.dismissActive()
        ShareSetupSheet.dismissActive()
        PipCompanionSheet.dismissActive()
    }

    @Test
    fun accentTheme_surfaceAwareTintDotRespectsFocusMode() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NothingPrefs.get(ctx)
        val origFocus = prefs.focusMode
        try {
            prefs.focusMode = true
            val sc = AccentTheme.surfaceColors(ctx, "clock", defaultLight = false)
            val dot = View(ctx)
            AccentTheme.tintDot(dot, ctx, sc)
            assertEquals(sc.textSecondary, dot.backgroundTintList?.defaultColor)
        } finally {
            prefs.focusMode = origFocus
        }
    }

    @Test
    fun systemBroadcastReceivers_doNotUseReceiverNotExported() {
        val files = listOf(
            "src/main/java/com/nothinglauncher/core/SystemEventHub.kt",
            "src/main/java/com/nothinglauncher/perf/HomeSurfaceVisibility.kt",
            "src/main/java/com/nothinglauncher/BatteryDotsView.kt",
            "src/main/java/com/nothinglauncher/NothingDreamService.kt",
            "src/main/java/com/nothinglauncher/pip/PipStageOverlay.kt",
            "src/main/java/com/nothinglauncher/widgets/ClockWidget.kt",
            "src/main/java/com/nothinglauncher/widgets/VitalsWidget.kt",
            "src/main/java/com/nothinglauncher/widgets/CompanionWidget.kt",
            "src/main/java/com/nothinglauncher/widgets/QuickTogglesWidget.kt",
            "src/main/java/com/nothinglauncher/widgets/BatteryCalendarWidget.kt"
        )
        for (rel in files) {
            val f = File(rel).takeIf { it.exists() } ?: File("app/$rel")
            assertTrue("Missing $rel", f.exists())
            assertFalse("$rel must not use RECEIVER_NOT_EXPORTED for system broadcasts", f.readText().contains("RECEIVER_NOT_EXPORTED"))
        }
    }
}
