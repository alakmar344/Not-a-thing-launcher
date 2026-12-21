package com.nothinglauncher

import android.content.Context
import android.graphics.Rect
import android.media.AudioManager
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.core.DevicePostureManager
import com.nothinglauncher.core.DevicePostureManager.DeskSplitMode
import com.nothinglauncher.core.DevicePostureManager.FoldPosture
import com.nothinglauncher.core.DevicePostureManager.HeightClass
import com.nothinglauncher.core.DevicePostureManager.PostureSnapshot
import com.nothinglauncher.core.DevicePostureManager.SpaceSplitMode
import com.nothinglauncher.core.DevicePostureManager.WidthClass
import com.nothinglauncher.core.LauncherBridge
import com.nothinglauncher.core.LauncherStateStore
import com.nothinglauncher.core.LauncherStateStore.Topic
import com.nothinglauncher.core.SystemEventHub
import com.nothinglauncher.core.TactileEngine
import com.nothinglauncher.core.TactileEngine.Cue
import com.nothinglauncher.security.BackupCrypto
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V26ArchitectureAndAdaptiveTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        DevicePostureManager.setSnapshotForTests(null)
        LauncherBridge.resetMediaHostsForTests()
        LauncherBridge.setLaunchInterceptor(null)
        SystemEventHub.resetForTests()
    }

    @After
    fun tearDown() {
        DevicePostureManager.setSnapshotForTests(null)
        LauncherBridge.resetMediaHostsForTests()
        LauncherBridge.setLaunchInterceptor(null)
        SystemEventHub.resetForTests()
    }

    @Test
    fun stateStore_scopesNotificationsToSubscribedTopicsOnly() {
        var habitHits = 0
        var weatherHits = 0
        val habitSub = LauncherStateStore.subscribeSimple(Topic.HABITS) { habitHits++ }
        val weatherSub = LauncherStateStore.subscribeSimple(Topic.WEATHER) { weatherHits++ }
        try {
            LauncherStateStore.notifyKeyChanged(NothingPrefs.K_HABIT_DATES)
            assertEquals(1, habitHits)
            assertEquals(0, weatherHits)

            LauncherStateStore.notifyKeyChanged(NothingPrefs.K_WEATHER_CITY)
            assertEquals(1, habitHits)
            assertEquals(1, weatherHits)
        } finally {
            habitSub.unsubscribe()
            weatherSub.unsubscribe()
        }
    }

    @Test
    fun stateStore_applySurfacePresetFiresSingleBatchedNotification() {
        var hits = 0
        val sub = LauncherStateStore.subscribeSimple(Topic.SURFACE, Topic.THEME) { hits++ }
        try {
            AccentTheme.applySurfacePreset(context, AccentTheme.SurfacePreset.LIQUID)
            assertEquals("applySurfacePreset should emit a single coalesced batch", 1, hits)
            assertEquals(AccentTheme.SurfacePreset.LIQUID, AccentTheme.activeSurfacePreset(context))
        } finally {
            sub.unsubscribe()
        }
    }

    @Test
    fun prefs_editBatchDeliversSingleCoalescedStateNotification() {
        var calls = 0
        val sub = LauncherStateStore.subscribeSimple(Topic.MODE, Topic.MINDFUL) { calls++ }
        try {
            val prevFocus = prefs.focusMode
            val prevSec = prefs.mindfulPauseSeconds
            prefs.editBatch {
                focusMode = !prevFocus
                mindfulPauseSeconds = if (prevSec == 5) 8 else 5
            }
            assertEquals("editBatch should emit one coalesced notification", 1, calls)
            assertEquals(!prevFocus, prefs.focusMode)
            assertEquals(if (prevSec == 5) 8 else 5, prefs.mindfulPauseSeconds)
            // Restore clean test state
            prefs.editBatch {
                focusMode = prevFocus
                mindfulPauseSeconds = prevSec
            }
        } finally {
            sub.unsubscribe()
        }
    }

    @Test
    fun backupCrypto_roundTripsHiddenIconsWithFullParity() {
        val hiddenPkgs = setOf("com.example.secret")
        val hiddenLabels = mapOf("com.example.secret/.Main" to "Notes")
        val hiddenIcons = mapOf("com.example.secret/.Main" to "pack|com.example.secret.icon")
        val vault = BackupCrypto.encryptVault(
            payload = BackupCrypto.VaultPayload(
                hiddenPackages = hiddenPkgs,
                hiddenLabels = hiddenLabels,
                hiddenIcons = hiddenIcons
            ),
            passphrase = "correct horse battery staple".toCharArray()
        )
        val decrypted = BackupCrypto.decryptVault(vault, "correct horse battery staple".toCharArray())!!
        assertEquals(hiddenPkgs, decrypted.hiddenPackages)
        assertEquals(hiddenLabels, decrypted.hiddenLabels)
        assertEquals(hiddenIcons, decrypted.hiddenIcons)
    }

    @Test
    fun postureManager_classifiesAllFormFactorsAndHinges() {
        // Compact phone portrait
        val phone = PostureSnapshot(412, 915, 412, 2.625f)
        assertEquals(WidthClass.COMPACT, phone.widthClass)
        assertEquals(HeightClass.TALL, phone.heightClass)
        assertFalse(phone.isLargeScreen)
        val phonePol = DevicePostureManager.policy(phone)
        assertEquals(1, phonePol.drawerListColumns)
        assertEquals(1, phonePol.searchCommandColumns)
        assertEquals(DeskSplitMode.PHONE_STACK, phonePol.deskSplitMode)
        assertEquals(SpaceSplitMode.PHONE_SINGLE, phonePol.spaceSplitMode)

        // Short landscape / split-screen phone
        val shortLand = PostureSnapshot(840, 390, 390, 2.625f, isMultiWindow = true)
        assertEquals(HeightClass.SHORT, shortLand.heightClass)
        assertEquals(0.94f, DevicePostureManager.policy(shortLand).maxSheetHeightFraction, 0.001f)

        // Unfolded foldable (673x841dp)
        val foldFlat = PostureSnapshot(673, 841, 673, 2.625f)
        assertEquals(WidthClass.MEDIUM, foldFlat.widthClass)
        assertTrue(foldFlat.isLargeScreen)
        val foldPol = DevicePostureManager.policy(foldFlat)
        assertEquals(2, foldPol.drawerListColumns)
        assertTrue(foldPol.compactWideHeader)
        assertEquals(2, foldPol.deskToggleColumns)
        assertEquals(DeskSplitMode.TABLET_COCKPIT, foldPol.deskSplitMode)

        // Foldable TABLETOP (horizontal half-opened hinge)
        val tabletop = PostureSnapshot(673, 841, 673, 2.625f, FoldPosture.TABLETOP, true, Rect(0, 1080, 1800, 1120))
        assertEquals(DeskSplitMode.TABLETOP_SPLIT, DevicePostureManager.policy(tabletop).deskSplitMode)

        // Foldable BOOK (vertical half-opened hinge)
        val book = PostureSnapshot(760, 841, 760, 2.625f, FoldPosture.BOOK, true, Rect(940, 0, 990, 2200))
        val bookPol = DevicePostureManager.policy(book)
        assertEquals(DeskSplitMode.BOOK_SPLIT, bookPol.deskSplitMode)
        assertEquals(SpaceSplitMode.BOOK_SPLIT, bookPol.spaceSplitMode)
        assertTrue(bookPol.maxSheetWidthDp in 300..480)

        // Ultra-wide tablet / desktop
        val tablet = PostureSnapshot(1280, 800, 800, 2.0f)
        assertEquals(WidthClass.LARGE, tablet.widthClass)
        assertTrue(tablet.isUltraWide)
        val tabPol = DevicePostureManager.policy(tablet)
        assertEquals(3, tabPol.drawerListColumns)
        assertEquals(2, tabPol.searchCommandColumns)
        assertFalse(tabPol.compactWideHeader)
        assertEquals(4, tabPol.deskToggleColumns)
    }

    @Test
    fun systemEventHub_timezoneSafeDayKeyAndRefCounting() {
        // 2026-12-21T23:30:00Z is Dec 21 in UTC but Dec 22 in Asia/Tokyo (+09:00)
        val instantMs = 1797895800000L
        val utcKey = SystemEventHub.dayKey(instantMs, TimeZone.getTimeZone("UTC"))
        val tokyoKey = SystemEventHub.dayKey(instantMs, TimeZone.getTimeZone("Asia/Tokyo"))
        assertNotEquals(utcKey, tokyoKey)
        assertEquals("2026-12-21", utcKey)
        assertEquals("2026-12-22", tokyoKey)

        val unsub1 = SystemEventHub.subscribeRollover(context) {}
        val unsub2 = SystemEventHub.subscribeRollover(context) {}
        assertEquals(2, SystemEventHub.activeReceiverCounts().first)
        unsub1()
        assertEquals(1, SystemEventHub.activeReceiverCounts().first)
        unsub2()
        assertEquals(0, SystemEventHub.activeReceiverCounts().first)
    }

    @Test
    fun launcherBridge_refCountsMediaHostsInterceptsLaunchesAndChainsListeners() {
        LauncherBridge.attachMediaHost("home", context)
        LauncherBridge.attachMediaHost("desk", context)
        assertEquals(2, LauncherBridge.activeMediaHostCount())
        LauncherBridge.detachMediaHost("home")
        assertEquals(1, LauncherBridge.activeMediaHostCount())
        LauncherBridge.detachMediaHost("desk")
        assertEquals(0, LauncherBridge.activeMediaHostCount())

        var interceptedPkg: String? = null
        LauncherBridge.setLaunchInterceptor { _, pkg, _ ->
            interceptedPkg = pkg
            pkg == "com.distracting.app"
        }
        assertTrue(LauncherBridge.maybeInterceptLaunch(context, "com.distracting.app") {})
        assertEquals("com.distracting.app", interceptedPkg)
        assertFalse(LauncherBridge.maybeInterceptLaunch(context, "com.calm.notes") {})

        val container = FrameLayout(context)
        var addedA = 0
        var addedB = 0
        val remA = LauncherBridge.addHierarchyListener(container, object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View?, child: View?) { addedA++ }
            override fun onChildViewRemoved(parent: View?, child: View?) {}
        })
        val remB = LauncherBridge.addHierarchyListener(container, object : ViewGroup.OnHierarchyChangeListener {
            override fun onChildViewAdded(parent: View?, child: View?) { addedB++ }
            override fun onChildViewRemoved(parent: View?, child: View?) {}
        })
        container.addView(View(context))
        assertEquals(1, addedA)
        assertEquals(1, addedB)
        remA()
        container.addView(View(context))
        assertEquals(1, addedA)
        assertEquals(2, addedB)
        remB()
    }

    @Test
    fun tactileEngine_enforcesCalmAudioEtiquetteMatrix() {
        // Normal mode allows ticks, focus bell, and Pip chirps
        assertTrue(TactileEngine.shouldPlayAudio(Cue.TICK, tactileSound = true, pipChirps = true, focusMode = false, ultraEco = false, muteWhispersInMode = false, ringerMode = AudioManager.RINGER_MODE_NORMAL, musicActive = false))
        assertTrue(TactileEngine.shouldPlayAudio(Cue.PIP_HAPPY, tactileSound = true, pipChirps = true, focusMode = false, ultraEco = false, muteWhispersInMode = false, ringerMode = AudioManager.RINGER_MODE_NORMAL, musicActive = false))

        // Vibrate & Silent mute everything
        assertFalse(TactileEngine.shouldPlayAudio(Cue.FOCUS_BELL, tactileSound = true, pipChirps = true, focusMode = false, ultraEco = false, muteWhispersInMode = false, ringerMode = AudioManager.RINGER_MODE_VIBRATE, musicActive = false))
        assertFalse(TactileEngine.shouldPlayAudio(Cue.TICK, tactileSound = true, pipChirps = true, focusMode = false, ultraEco = false, muteWhispersInMode = false, ringerMode = AudioManager.RINGER_MODE_SILENT, musicActive = false))

        // Ultra Eco mutes everything
        assertFalse(TactileEngine.shouldPlayAudio(Cue.FOCUS_BELL, tactileSound = true, pipChirps = true, focusMode = false, ultraEco = true, muteWhispersInMode = false, ringerMode = AudioManager.RINGER_MODE_NORMAL, musicActive = false))

        // Focus/Zen mutes ticks & Pip chirps, but keeps exempt cues (FOCUS_BELL, HABIT_DONE, MODE_SHIFT)
        assertFalse(TactileEngine.shouldPlayAudio(Cue.TICK, tactileSound = true, pipChirps = true, focusMode = true, ultraEco = false, muteWhispersInMode = true, ringerMode = AudioManager.RINGER_MODE_NORMAL, musicActive = false))
        assertFalse(TactileEngine.shouldPlayAudio(Cue.PIP_LOVE, tactileSound = true, pipChirps = true, focusMode = false, ultraEco = false, muteWhispersInMode = true, ringerMode = AudioManager.RINGER_MODE_NORMAL, musicActive = false))
        assertTrue(TactileEngine.shouldPlayAudio(Cue.FOCUS_BELL, tactileSound = true, pipChirps = true, focusMode = true, ultraEco = false, muteWhispersInMode = true, ringerMode = AudioManager.RINGER_MODE_NORMAL, musicActive = false))
        assertTrue(TactileEngine.shouldPlayAudio(Cue.MODE_SHIFT, tactileSound = true, pipChirps = true, focusMode = true, ultraEco = false, muteWhispersInMode = true, ringerMode = AudioManager.RINGER_MODE_NORMAL, musicActive = false))

        // Active music suppresses Pip chirps without blocking deliberate ticks
        assertFalse(TactileEngine.shouldPlayAudio(Cue.PIP_PING, tactileSound = true, pipChirps = true, focusMode = false, ultraEco = false, muteWhispersInMode = false, ringerMode = AudioManager.RINGER_MODE_NORMAL, musicActive = true))
        assertTrue(TactileEngine.shouldPlayAudio(Cue.TICK, tactileSound = true, pipChirps = true, focusMode = false, ultraEco = false, muteWhispersInMode = false, ringerMode = AudioManager.RINGER_MODE_NORMAL, musicActive = true))
    }

    @Test
    fun v26StringsAndContrastTokens_presentAndDistinct() {
        val secondaryLight = context.getColor(R.color.text_secondary)
        val tertiaryLight = context.getColor(R.color.text_tertiary)
        assertNotEquals(secondaryLight, tertiaryLight)
        assertTrue(context.getString(R.string.nt_desk_alarm_fmt, "07:30").contains("07:30"))
        assertTrue(context.getString(R.string.nt_year_days_left_fmt, 10).contains("10"))
        assertTrue(context.getString(R.string.nt_year_day_fmt, 355, 365).contains("355"))
        assertEquals("Icons", context.getString(R.string.nt_customize_icons_label))
    }
}
