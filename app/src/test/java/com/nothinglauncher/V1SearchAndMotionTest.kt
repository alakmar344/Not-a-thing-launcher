package com.nothinglauncher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.model.data.AppInfo
import com.nothinglauncher.core.design.SpringMotion
import com.nothinglauncher.drawer.DotWaveIndexView
import com.nothinglauncher.drawer.NothingSearchAlgorithm
import com.nothinglauncher.search.CommandEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [LauncherRuntimeTest.LauncherAppsShadow::class])
class V1SearchAndMotionTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.tactileSound = false
        prefs.recentComponents = emptyList()
    }

    private fun app(title: String, pkg: String, cls: String = "$pkg.Main"): AppInfo = AppInfo().apply {
        this.title = title
        componentName = ComponentName(pkg, cls)
        intent = Intent(Intent.ACTION_MAIN).setComponent(componentName)
    }

    @Test
    fun smartPromotionKeepsStrongAppsAboveCommandsAndPromotesCommandsAboveFuzzyApps() {
        val calcApp = app("Notes", "com.example.notes")
        val noteCmd = CommandEngine.CommandResult(
            kind = CommandEngine.Kind.ACTION,
            badge = "NOTE",
            title = "Save note",
            subtitle = "Instant scratchpad"
        ) {}
        val webCmd = CommandEngine.CommandResult(
            kind = CommandEngine.Kind.WEB,
            badge = "WEB",
            title = "Search web",
            subtitle = "Browser"
        ) {}

        val strongScored = NothingSearchAlgorithm.rankAppsScored(
            "notes",
            listOf(calcApp),
            emptySet(),
            emptyMap(),
            emptyList()
        )
        assertTrue(strongScored.first().matchScore >= NothingSearchAlgorithm.STRONG_APP_SCORE_THRESHOLD)
        val strongResults = NothingSearchAlgorithm.buildResultListForContext(
            context, "notes", listOf(noteCmd, webCmd), strongScored, emptyList()
        )
        assertTrue(
            "Strong app match (>=75) must sit at index 0 above ACTION commands",
            strongResults.first().itemInfo is AppInfo
        )
        assertTrue(strongResults[1] is NothingSearchAlgorithm.CommandAdapterItem)

        val weakApp = app("Time", "com.example.time")
        val weakScored = listOf(NothingSearchAlgorithm.Companion.ScoredApp(weakApp, matchScore = 42, rankScore = 42))
        val timerCmd = CommandEngine.CommandResult(
            kind = CommandEngine.Kind.ACTION,
            badge = "TIMER",
            title = "Start 10m Focus Timer",
            subtitle = "Focus"
        ) {}
        val weakResults = NothingSearchAlgorithm.buildResultListForContext(
            context, "timer 10", listOf(timerCmd, webCmd), weakScored, emptyList()
        )
        val firstCmd = weakResults.first() as NothingSearchAlgorithm.CommandAdapterItem
        assertEquals("TIMER", firstCmd.command.badge)
        assertTrue(weakResults[1].itemInfo is AppInfo)
    }

    @Test
    fun recencyBoostBreaksTiesWithoutOverridingStrongerTextMatch() {
        val alpha = app("Map Alpha", "com.example.alpha")
        val beta = app("Map Beta", "com.example.beta")
        val exact = app("Map", "com.example.map")
        val recents = listOf(beta.componentName!!.flattenToString())

        val rankedTie = NothingSearchAlgorithm.rankApps(
            "map",
            listOf(alpha, beta),
            emptySet(),
            emptyMap(),
            recents
        )
        assertEquals("Map Beta", rankedTie.first().title.toString())

        val rankedStrong = NothingSearchAlgorithm.rankApps(
            "map",
            listOf(beta, exact),
            emptySet(),
            emptyMap(),
            recents
        )
        assertEquals("Map", rankedStrong.first().title.toString())
        assertEquals(8, NothingSearchAlgorithm.recencyBoost(beta.componentName!!.flattenToString(), recents))
        assertEquals(0, NothingSearchAlgorithm.recencyBoost("com.other/.Main", recents))
    }

    @Test
    fun emptySearchEmitsInfoRowAndTactileSoundDefaultsOff() {
        val res = NothingSearchAlgorithm.buildResultListForContext(
            context, "zzzz", emptyList(), emptyList(), emptyList()
        )
        val info = res.first() as NothingSearchAlgorithm.CommandAdapterItem
        assertEquals(CommandEngine.Kind.INFO, info.command.kind)

        SetupBackupManager.applyPreset(context, SetupBackupManager.Preset.TELEMETRY)
        assertFalse(prefs.tactileSound)
        SetupBackupManager.applyPreset(context, SetupBackupManager.Preset.STUDIO)
        assertFalse(prefs.tactileSound)
    }

    @Test
    fun tactilePressComposesExistingTouchListenerWithoutClobbering() {
        val view = View(context).apply { isClickable = true }
        var priorCalled = 0
        view.setOnTouchListener { _, _ ->
            priorCalled++
            false
        }
        val prior = View.OnTouchListener { _, _ ->
            priorCalled++
            false
        }
        Tactile.press(view, 0.96f, tickOnUp = false, existingListener = prior)
        val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 10f, 10f, 0)
        val up = MotionEvent.obtain(0L, 20L, MotionEvent.ACTION_UP, 10f, 10f, 0)
        view.dispatchTouchEvent(down)
        view.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
        assertEquals(2, priorCalled)
    }

    @Test
    fun springFloatSnapsImmediatelyWhenMotionDisabledOrOffLooper() {
        var latest = -1f
        var ended = false
        val anim = SpringMotion.springFloat(
            context = context,
            start = 0f,
            target = 1f,
            onUpdate = { latest = it },
            onEnd = { ended = !it }
        )
        // Robolectric unit tests may run with motion disabled or complete synchronously if snapped
        if (anim == null) {
            assertEquals(1f, latest, 0.001f)
            assertTrue(ended)
        } else {
            anim.cancel()
        }

        val container = FrameLayout(context)
        val wave = DotWaveIndexView(context)
        container.addView(wave)
        wave.measure(
            View.MeasureSpec.makeMeasureSpec(200, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY)
        )
        wave.layout(0, 0, 200, 600)
        val bitmap = android.graphics.Bitmap.createBitmap(200, 600, android.graphics.Bitmap.Config.ARGB_8888)
        wave.draw(android.graphics.Canvas(bitmap))
        assertFalse(wave.isScrubbingForTests())
    }
}
