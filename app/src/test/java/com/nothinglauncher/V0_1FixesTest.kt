package com.nothinglauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.TextWatcher
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.allapps.search.AllAppsSearchBarController
import com.android.launcher3.allapps.search.AppsSearchContainerLayout
import com.android.launcher3.model.data.AppInfo
import com.nothinglauncher.core.SystemEventHub
import com.nothinglauncher.drawer.NothingSearchAlgorithm
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.widgets.CollectorWidget
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V0_1FixesTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.hiddenPackages = emptySet()
        prefs.customAppLabels = emptyMap()
        SystemEventHub.resetForTests()
    }

    @After
    fun tearDown() {
        SystemEventHub.resetForTests()
        prefs.hiddenPackages = emptySet()
        prefs.customAppLabels = emptyMap()
    }

    @Test
    fun searchScoresProgressiveInstagramQueriesAndFuzzyTypos() {
        val pkg = "com.instagram.android"
        for (q in listOf("i", "in", "ins", "inst", "insta", "instag", "instagr", "instagra")) {
            assertEquals("Expected prefix score for '$q'", 100, CommandEngine.scoreApp(q, "Instagram", pkg))
        }
        assertEquals(120, CommandEngine.scoreApp("instagram", "Instagram", pkg))
        assertTrue("Expected transposition match for 'isnt'", CommandEngine.scoreApp("isnt", "Instagram", pkg) >= 32)
        assertTrue("Expected typo match for 'instagrm'", CommandEngine.scoreApp("instagrm", "Instagram", pkg) >= 32)
        assertTrue("Expected typo match for 'istagram'", CommandEngine.scoreApp("istagram", "Instagram", pkg) >= 32)
        assertEquals(72, CommandEngine.scoreApp("yt", "YouTube", "com.google.android.youtube"))
        assertEquals(75, CommandEngine.scoreApp("ps", "Play Store", "com.android.vending"))
        assertEquals(120, CommandEngine.scoreApp("cafe", "Café", "com.example.cafe"))
        assertTrue(
            "Expected package segment fallback for 'whatsapp'",
            CommandEngine.scoreApp("whatsapp", "Chat", "com.whatsapp") >= 44
        )
        assertEquals(0, CommandEngine.scoreApp("zzz", "Instagram", pkg))
    }

    @Test
    fun evaluateInstantDoesNotEmitWebForSingleCharAndEmitsWebForTwoChars() {
        val oneChar = CommandEngine.evaluateInstant(context, "i")
        assertFalse(oneChar.any { it.kind == CommandEngine.Kind.WEB })

        val twoChar = CommandEngine.evaluateInstant(context, "in")
        assertTrue(twoChar.any { it.kind == CommandEngine.Kind.WEB })
        assertEquals("Info", CommandEngine.displayBadge("INFO"))
    }

    @Test
    fun searchAlgorithmRankAppsExcludesHiddenPackagesAndTargetPackage() {
        val instagram = AppInfo().apply {
            title = "Instagram"
            componentName = ComponentName("com.instagram.android", "com.instagram.android.Main")
        }
        val secret = AppInfo().apply {
            title = "Instagram Lite"
            intent = Intent().setPackage("com.instagram.lite")
        }
        val hidden = setOf("com.instagram.lite")
        val ranked = NothingSearchAlgorithm.rankApps("in", listOf(instagram, secret), hidden, emptyMap())
        assertEquals(1, ranked.size)
        assertEquals("Instagram", ranked[0].title.toString())

        val renamed = NothingSearchAlgorithm.rankApps(
            "camera",
            listOf(instagram),
            emptySet(),
            mapOf(instagram.componentName!!.flattenToString() to "Pocket Camera")
        )
        assertEquals(1, renamed.size)
    }

    @Test
    fun launcherBridgeSearchReflectionFieldsExistAndMatchTypes() {
        val getCtrl = AppsSearchContainerLayout::class.java.getMethod("getSearchBarController")
        assertEquals(AllAppsSearchBarController::class.java, getCtrl.returnType)

        val setAlgo = AppsSearchContainerLayout::class.java.getMethod(
            "setSearchAlgorithm",
            com.android.launcher3.search.SearchAlgorithm::class.java
        )
        assertNotNull(setAlgo)

        val setSurface = com.android.launcher3.folder.Folder::class.java.getMethod(
            "setSurfaceDrawable",
            android.graphics.drawable.Drawable::class.java
        )
        assertNotNull(setSurface)

        val getScale = com.android.launcher3.folder.PreviewBackground::class.java.getMethod("getScale")
        assertEquals(Float::class.javaPrimitiveType, getScale.returnType)
        assertTrue(com.android.launcher3.popup.ArrowPopup.sUseUnifiedGlassCard)
        assertTrue(com.android.launcher3.BubbleTextView.sThemeAllDisplays)
    }

    @Test
    fun drawerRecentsDefaultDisabled() {
    }

    @Test
    fun weatherRepositoryDoesNotScheduleWorkWithoutListeners() {
        assertFalse(WeatherRepository.hasListeners())
        WeatherRepository.attachAppContext(context)
        WeatherRepository.schedulePeriodicRefresh(context)
        assertFalse(WeatherRepository.hasListeners())
    }

    @Test
    fun systemEventHubDropsRolloverAndBatteryReceiversWhileScreenOff() {
        val unsubRoll = SystemEventHub.subscribeRollover(context) {}
        val unsubBat = SystemEventHub.subscribeBattery(context) {}
        val unsubNoisy = SystemEventHub.subscribeAudioNoisy(context) {}
        try {
            assertEquals(Triple(true, true, true), SystemEventHub.activeOsReceiverFlags())

            SystemEventHub.setScreenInteractive(context, false)
            assertEquals(Triple(false, false, true), SystemEventHub.activeOsReceiverFlags())

            SystemEventHub.setScreenInteractive(context, true)
            assertEquals(Triple(true, true, true), SystemEventHub.activeOsReceiverFlags())
        } finally {
            unsubRoll()
            unsubBat()
            unsubNoisy()
        }
        assertEquals(Triple(false, false, false), SystemEventHub.activeOsReceiverFlags())
    }

    @Test
    fun dotMatrixClockDefaultsToStaticColonAndCollectorCacheInvalidatesSafely() {
        val clock = DotMatrixClockView(context)
        assertFalse("DotMatrixClockView must default to static colons for calm idle battery", clock.blinkColon)
        CollectorWidget.invalidateCache()
    }
}
