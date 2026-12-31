package com.nothinglauncher

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.feature.space.AwayTimeTracker
import com.nothinglauncher.feature.space.CollectorStore
import com.nothinglauncher.feature.space.NowBriefEngine
import com.nothinglauncher.home.BatchEditController
import com.nothinglauncher.home.FolderArchitect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class V0Phase5FeaturesTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun widgetArrayPreservesIndices0To16AndAppends17To19() {
        val widgets = context.resources.getStringArray(R.array.custom_widget_providers)
        assertEquals(20, widgets.size)
        assertEquals("com.nothinglauncher.widgets.ClockWidget", widgets[0])
        assertEquals("com.nothinglauncher.widgets.CompanionWidget", widgets[15])
        assertEquals("com.nothinglauncher.widgets.IntentionWidget", widgets[16])
        assertEquals("com.nothinglauncher.widgets.AwayTimeWidget", widgets[17])
        assertEquals("com.nothinglauncher.widgets.CollectorWidget", widgets[18])
        assertEquals("com.nothinglauncher.widgets.QuickTile1x1Widget", widgets[19])
    }

    @Test
    fun nowBriefEngineComposesOfflineDeckCleanly() {
        val deck = NowBriefEngine.compose(
            NowBriefEngine.BriefInput(
                localTime = LocalTime.of(8, 30),
                nextEventTitle = "Design sync",
                nextEventWhen = "10:00",
                weatherTempC = 24,
                weatherCondition = "Clear",
                rainChancePct = 40,
                priorityDigestCount = 2,
                activeFocusTimerMinutesLeft = 18,
                awayStreakMinutes = 75,
                dailyIntention = "Ship V0 calmly",
            )
        )
        assertEquals("Good morning", deck.greeting)
        assertEquals("Ship V0 calmly", deck.headline)
        assertEquals(4, deck.items.size)
        assertTrue(deck.items.any { it.badge == "NEXT" && it.title == "Design sync" })
        assertTrue(deck.items.any { it.badge == "WEATHER" && it.detail.contains("40% rain") })
    }

    @Test
    fun awayTimeTrackerHandlesMidnightAndDstTransitionsAccurately() {
        val ny = ZoneId.of("America/New_York")
        // Spring forward day (23 hours): 2026-03-08
        val springDay = LocalDate.of(2026, 3, 8)
        val offBeforeMidnight = ZonedDateTime.of(2026, 3, 7, 23, 30, 0, 0, ny).toInstant().toEpochMilli()
        val onAfterDst = ZonedDateTime.of(2026, 3, 8, 3, 30, 0, 0, ny).toInstant().toEpochMilli()
        val summary = AwayTimeTracker.computeDaySummary(
            transitions = listOf(
                AwayTimeTracker.ScreenTransition(offBeforeMidnight, interactive = false),
                AwayTimeTracker.ScreenTransition(onAfterDst, interactive = true),
            ),
            targetDate = springDay,
            zone = ny,
        )
        // 00:00 EST -> 03:30 EDT is exactly 2.5 real hours (150 minutes), NOT 3.5 hours!
        assertEquals(150L * 60_000L, summary.totalAwayMs)
        assertEquals(1, summary.breakCount)
    }

    @Test
    fun collectorStoreStrictlyRejectsPathTraversal() {
        val base = File(context.filesDir, "collector_test").apply { mkdirs() }
        assertNull(CollectorStore.resolveSafeFile(base, "../secret.png"))
        assertNull(CollectorStore.resolveSafeFile(base, "sub/file.png"))
        assertNull(CollectorStore.resolveSafeFile(base, "bad\\file.png"))
        assertNull(CollectorStore.resolveSafeFile(base, "script.sh"))
        assertNotNull(CollectorStore.resolveSafeFile(base, "col_1234abcd.png"))
    }

    @Test
    fun batchEditControllerPlansAtomicOperations() {
        val batch = BatchEditController()
        val a = BatchEditController.SelectedItem(1L, 0, 0, 0)
        val b = BatchEditController.SelectedItem(2L, 0, 1, 0)
        batch.toggle(a)
        assertTrue(batch.planGroupIntoFolder("Work") is BatchEditController.BatchPlan.NoOp)
        batch.toggle(b)
        val folderPlan = batch.planGroupIntoFolder("Work") as BatchEditController.BatchPlan.GroupIntoFolder
        assertEquals(listOf(1L, 2L), folderPlan.itemIds)
        assertEquals("Work", folderPlan.folderTitle)
        assertEquals(0, folderPlan.anchorX)

        val movePlan = batch.planMoveToPage(2) as BatchEditController.BatchPlan.MoveToPage
        assertEquals(2, movePlan.targetScreenId)
        assertEquals(2, movePlan.itemIds.size)

        val removePlan = batch.planRemoveSelected() as BatchEditController.BatchPlan.RemoveItems
        assertEquals(listOf(1L, 2L), removePlan.itemIds)
    }

    @Test
    fun folderArchitectAllSixLayoutsStayInNormalizedBounds() {
        for (layout in FolderArchitect.Layout.entries) {
            val slots = FolderArchitect.computeSlots(layout, 4)
            assertTrue("Expected slots for $layout", slots.isNotEmpty())
            for (s in slots) {
                assertTrue("$layout cx out of bounds: ${s.cx}", s.cx in 0f..1f)
                assertTrue("$layout cy out of bounds: ${s.cy}", s.cy in 0f..1f)
                assertTrue("$layout scale out of bounds: ${s.scale}", s.scale in 0.1f..0.8f)
            }
        }
    }

    @Test
    fun awayTimeTrackerClipsDanglingIntervalAtClipEndMs() {
        val utc = ZoneId.of("UTC")
        val day = LocalDate.of(2026, 12, 30)
        val screenOff = ZonedDateTime.of(2026, 12, 30, 8, 0, 0, 0, utc).toInstant().toEpochMilli()
        val nowMs = ZonedDateTime.of(2026, 12, 30, 9, 15, 0, 0, utc).toInstant().toEpochMilli()
        val summary = AwayTimeTracker.computeDaySummary(
            transitions = listOf(AwayTimeTracker.ScreenTransition(screenOff, interactive = false)),
            targetDate = day,
            zone = utc,
            clipEndMs = nowMs,
        )
        assertEquals(75L * 60_000L, summary.totalAwayMs)
        assertEquals(1, summary.breakCount)
    }
}
