package com.nothinglauncher

import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.Flags
import com.android.launcher3.icons.BitmapRenderer
import com.android.launcher3.model.FirstScreenBroadcastHelper
import com.android.launcher3.util.PackageManagerHelper
import com.nothinglauncher.core.DateWeekUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

/**
 * Regression tests for the v28.5 runtime & Android CLI audit fixes:
 * - API-guarded archiving flag (API 31-34 safety)
 * - Nullable FirstScreenBroadcastHelper map (no NPE when archiving is off)
 * - BitmapRenderer.createHardwareBitmap non-null fallback
 * - ISO 8601 week numbering across year boundaries
 * - NotificationDigestRepository hidden-app count accuracy beyond top-5 slice
 */
@RunWith(RobolectricTestRunner::class)
class V28_5RuntimeAuditTest {

    @Test
    @Config(sdk = [34])
    fun archivingFlag_isFalseOnApi34() {
        assertFalse(Flags.enableSupportForArchiving())
    }

    @Test
    @Config(sdk = [35])
    fun archivingFlag_isTrueOnApi35() {
        assertTrue(Flags.enableSupportForArchiving())
    }

    @Test
    @Config(sdk = [34])
    fun firstScreenBroadcastHelper_handlesNullSessionMap() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val helper = FirstScreenBroadcastHelper(PackageManagerHelper.INSTANCE.get(ctx))
        val models = helper.createModelsForFirstScreenBroadcast(
            firstScreenItems = emptyList(),
            userKeyToSessionMap = null,
            allWidgets = emptyList(),
            shouldAttachArchivingExtras = false
        )
        assertTrue(models.isEmpty())
    }

    @Test
    @Config(sdk = [35])
    fun bitmapRenderer_createHardwareBitmapReturnsNonNull() {
        val bmp = BitmapRenderer.createHardwareBitmap(16, 16) { canvas ->
            canvas.drawColor(0xFF123456.toInt())
        }
        assertNotNull(bmp)
        assertEquals(16, bmp.width)
        assertEquals(16, bmp.height)
    }

    @Test
    @Config(sdk = [35])
    fun isoWeekNumber_matchesIso8601Boundaries() {
        val utc = TimeZone.getTimeZone("UTC")
        fun weekOf(year: Int, monthZeroBased: Int, day: Int): Int {
            val c = Calendar.getInstance(utc).apply {
                set(year, monthZeroBased, day, 12, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }
            return DateWeekUtils.isoWeekNumber(c)
        }
        assertEquals(1, weekOf(2025, Calendar.DECEMBER, 29))
        assertEquals(52, weekOf(2026, Calendar.DECEMBER, 26))
        assertEquals(53, weekOf(2027, Calendar.JANUARY, 1))
        assertEquals(1, weekOf(2027, Calendar.JANUARY, 4))
    }

    @Test
    @Config(sdk = [35])
    fun notificationDigest_filterHiddenSubtractsPackagesOutsideTopFiveAndPriority() {
        val topEntry = NotificationDigestRepository.DigestEntry(
            key = "k1",
            packageName = "com.visible.chat",
            appLabel = "Chat",
            title = "Hi",
            text = "Hello",
            postTime = 100L,
            isPriority = true,
            countInPkg = 2,
            contentIntent = null
        )
        val raw = NotificationDigestRepository.Snapshot(
            permissionGranted = true,
            totalCount = 12,
            priorityCount = 5,
            entries = listOf(topEntry)
        )
        val counts = mapOf(
            "com.visible.chat" to (2 to 2),
            "com.hidden.overflow" to (7 to 3),
            "com.other.pkg" to (3 to 0)
        )
        val filtered = NotificationDigestRepository.filterHidden(
            rawSnap = raw,
            hiddenPkgs = setOf("com.hidden.overflow"),
            allPkgCounts = counts
        )
        assertEquals(5, filtered.totalCount)
        assertEquals(2, filtered.priorityCount)
        assertEquals(1, filtered.entries.size)
        assertEquals("com.visible.chat", filtered.entries[0].packageName)
        assertTrue(Build.VERSION.SDK_INT >= 31)
    }
}
