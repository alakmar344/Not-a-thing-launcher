package com.nothinglauncher.feature.space

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class SpaceEnginesTest {

    @Test
    fun checklistLogic_handlesBareAndSpacedCheckboxesWithoutDoublePrefixing() {
        val raw = "[x]\n[ ]\n[ ] Ship v1.5\n[x] Archive v1.0"
        assertEquals(2 to 4, ChecklistLogic.progress(raw))
        val t0 = ChecklistLogic.toggleLine(raw, 0)
        assertTrue(t0.startsWith("[ ]\n"))
        val t1 = ChecklistLogic.toggleLine(raw, 1)
        assertTrue(t1.contains("\n[x]\n"))
        val t2 = ChecklistLogic.toggleLine(raw, 2)
        assertTrue(t2.contains("[x] Ship v1.5"))
    }

    @Test
    fun nowBriefEngine_retainsDigestAndListCardsByDefault() {
        val deck = NowBriefEngine.compose(
            NowBriefEngine.BriefInput(
                localTime = LocalTime.of(9, 30),
                nextEventTitle = "Design review",
                weatherTempC = 22,
                weatherCondition = "Clear",
                activeFocusTimerMinutesLeft = 20,
                awayStreakMinutes = 45,
                priorityDigestCount = 3,
                checklistDone = 2,
                checklistTotal = 5,
            )
        )
        val badges = deck.items.map { it.badge }.toSet()
        assertTrue("Expected DIGEST card to be retained", "DIGEST" in badges)
        assertTrue("Expected LIST card to be retained", "LIST" in badges)
        assertEquals(6, deck.items.size)
    }

    @Test
    fun collectorStore_computeInSampleSizeBoundsLargeImages() {
        assertEquals(1, CollectorStore.computeInSampleSize(256, 256, 512))
        assertEquals(2, CollectorStore.computeInSampleSize(1200, 900, 512))
        assertEquals(8, CollectorStore.computeInSampleSize(4096, 3072, 512))
    }
}
