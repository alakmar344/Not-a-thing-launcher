package com.nothinglauncher

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.feature.debloat.DeclutterAnalyzer
import com.nothinglauncher.feature.debloat.DeclutterAnalyzer.Category
import com.nothinglauncher.feature.debloat.DeclutterAnalyzer.RawApp
import com.nothinglauncher.settings.PixelLabActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class V0Phase4UxAndDeclutterTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun declutterAnalyzerClassifiesOemDuplicatesUnusedAndArchivedSafely() {
        val now = 1_800_000_000_000L
        val old = now - TimeUnit.DAYS.toMillis(45)
        val recent = now - TimeUnit.DAYS.toMillis(2)
        val raw = listOf(
            RawApp("com.nothinglauncher", "Not a Thing", false, false, false, recent),
            RawApp("com.android.settings", "Settings", true, false, false, recent),
            RawApp("com.vendor.promo", "Vendor Promo", true, false, false, old),
            RawApp("com.sec.android.app.sbrowser", "Samsung Internet", true, false, false, recent),
            RawApp("com.android.chrome", "Chrome", false, false, false, recent),
            RawApp("com.example.archived", "Old Game", false, false, true, old),
        )
        val out = DeclutterAnalyzer.classify(
            rawApps = raw,
            nowMs = now,
            hasUsageAccess = true,
            hiddenSet = setOf("com.vendor.promo"),
            selfPackage = "com.nothinglauncher",
        )
        assertFalse("Self package must never appear", out.any { it.packageName == "com.nothinglauncher" })
        assertFalse("Core Settings must never appear", out.any { it.packageName == "com.android.settings" })

        val promo = out.first { it.packageName == "com.vendor.promo" }
        assertTrue(Category.OEM_CARRIER in promo.categories)
        assertTrue(Category.RARELY_USED in promo.categories)
        assertTrue(promo.isHidden)

        val chrome = out.first { it.packageName == "com.android.chrome" }
        assertTrue(Category.DUPLICATE_UTILITY in chrome.categories)
        assertEquals("Browser", chrome.duplicateGroup)

        val archived = out.first { it.packageName == "com.example.archived" }
        assertTrue(Category.ARCHIVED in archived.categories)
        assertTrue(Category.RARELY_USED in archived.categories)
    }

    @Test
    fun pixelLabActivityLaunchesAndPreservesBootPrefs() {
        BootPrefs.update(context) { it.copy(frostLevelPct = 70, lookPreset = BootPrefs.LookPreset.LUCENT) }
        val act = Robolectric.buildActivity(PixelLabActivity::class.java).setup().get()
        assertFalse(act.isFinishing)
        assertEquals(70, BootPrefs.snapshot.frostLevelPct)
        assertEquals(BootPrefs.LookPreset.LUCENT, BootPrefs.snapshot.lookPreset)
    }

    @Test
    fun matchUtilityGroupUsesWordBoundariesAndAvoidsFalsePositives() {
        val falsePositives = listOf(
            "com.ledger.wallet" to "Ledger",
            "com.example.voicemail" to "Voicemail",
            "com.math.calculus" to "Calculus Tutor",
            "com.coop.operator" to "Operator Hub",
            "com.books.bookkeeper" to "Bookkeeper",
            "com.bench.overclock" to "Overclock",
        )
        for ((pkg, label) in falsePositives) {
            assertEquals("Unexpected utility group for $pkg / $label", null, DeclutterAnalyzer.matchUtilityGroup(pkg, label))
        }
        assertEquals("Browser", DeclutterAnalyzer.matchUtilityGroup("com.microsoft.emmx", "Edge"))
        assertEquals("Calculator", DeclutterAnalyzer.matchUtilityGroup("com.android.calculator2", "Calculator"))
    }
}
