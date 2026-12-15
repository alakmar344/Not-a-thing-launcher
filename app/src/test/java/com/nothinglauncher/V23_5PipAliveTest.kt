package com.nothinglauncher

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.BatteryManager
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.drawer.DrawerHeader
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.pip.PipStageOverlay
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.settings.NothingSettingsActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V23_5PipAliveTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs
    private lateinit var themed: ContextThemeWrapper

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.showMascot = true
        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.STAGE
        prefs.pipWhispersEnabled = true
        prefs.pipAmbientEnabled = true
        prefs.pipSoundChirps = false
        prefs.resetPipPerch()
        prefs.focusMode = false
        prefs.habitDates = emptySet()
        VisualTier.setForTests(VisualTier.Tier.RICH)
        themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
    }

    @After
    fun tearDown() {
        FocusTimerRepository.reset(context)
        VisualTier.setForTests(null)
        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.STAGE
        prefs.pipWhispersEnabled = true
        prefs.pipAmbientEnabled = true
        prefs.pipSoundChirps = false
        prefs.resetPipPerch()
        prefs.focusMode = false
        prefs.habitDates = emptySet()
    }

    @Test
    fun mascotRigParticlesEdgePeekShadowAndDozeRenderCleanly() {
        val mascot = MascotView(themed).apply {
            staticPreview = false
            groundedShadow = true
            liftFactor = 0.8f
            windLeanDeg = 9f
            edgePeekSide = -1
            edgePeekAmount = 0.86f
            measure(
                View.MeasureSpec.makeMeasureSpec(160, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(160, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 160, 160)
        }

        val reactions = mutableListOf<MascotView.Reaction>()
        mascot.onMascotReaction = { reactions += it }

        mascot.reactDance()
        assertTrue(mascot.activeParticleCount() in 1..8)
        assertEquals(MascotView.Reaction.CELEBRATE, reactions.last())

        mascot.reactFlip()
        mascot.reactAntennaPoke()
        assertEquals(MascotView.Reaction.FLASH_BEACON, reactions.last())

        mascot.lookAtScreenPoint(800f, 100f, tiltToward = true)
        assertTrue("lookX should stay clamped cleanly in [-1, 1]", mascot.lookX in -1f..1f)
        assertTrue("lookY should stay clamped cleanly in [-1, 1]", mascot.lookY in -1f..1f)

        mascot.mood = MascotView.Mood.CALM
        mascot.forceIdleTickForTests()
        assertTrue("Sustained idle tick should transition CALM Pip into cozy doze", mascot.isDozing())
        mascot.wakeFromDoze()
        assertFalse("wakeFromDoze should wake Pip immediately", mascot.isDozing())

        val bmp = Bitmap.createBitmap(160, 160, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        for (side in listOf(-1, 0, 1)) {
            mascot.edgePeekSide = side
            mascot.edgePeekAmount = if (side == 0) 0f else 0.86f
            mascot.draw(canvas)
        }
    }

    @Test
    fun stageOverlayAnchorsEdgePeekDragDangerAndWhispersWorkCleanly() {
        val stage = (LayoutInflater.from(themed).inflate(R.layout.pip_stage_overlay, null) as PipStageOverlay).apply {
            setDockBoundsProviderForTests { Rect(40, 1600, 1040, 1780) }
            measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1080, 1920)
        }
        val mascot = stage.mascotViewForTests()
        assertEquals(View.VISIBLE, stage.visibility)
        assertTrue("Stage mascot must enable grounded dock shadow", mascot.groundedShadow)

        // Dock anchors position Pip cleanly above the top edge of the dock without clipping
        prefs.pipAnchor = NothingPrefs.PipAnchor.DOCK_LEFT
        stage.reposition(animate = false)
        val leftX = mascot.translationX

        prefs.pipAnchor = NothingPrefs.PipAnchor.DOCK_RIGHT
        stage.reposition(animate = false)
        val rightX = mascot.translationX
        assertTrue("DOCK_RIGHT X ($rightX) must sit right of DOCK_LEFT X ($leftX)", rightX > leftX)
        assertTrue("Dock perch Y (${mascot.translationY}) must sit on Dock horizon", mascot.translationY < 1600f)

        // Edge peek tucks into bezel side & resets cleanly when tapped
        prefs.pipAnchor = NothingPrefs.PipAnchor.EDGE_PEEK_RIGHT
        stage.reposition(animate = false)
        assertEquals(1, mascot.edgePeekSide)

        // Single tap on peeking Pip restores Dock perch
        val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 54f, 60f, 0)
        val up = MotionEvent.obtain(0L, 60L, MotionEvent.ACTION_UP, 54f, 60f, 0)
        mascot.dispatchTouchEvent(down)
        mascot.dispatchTouchEvent(up)
        down.recycle()
        up.recycle()
        assertEquals(NothingPrefs.PipAnchor.DOCK_RIGHT, prefs.pipAnchor)
        assertEquals(0, mascot.edgePeekSide)
        assertTrue("Tapping restored Pip should display welcome whisper", stage.isWhisperVisibleForTests())

        // Dragging over Uninstall/Remove zone triggers danger whisper
        stage.onDragSessionStart()
        stage.onDragMove(540f, 80f, overDangerBar = true)
        assertTrue("Danger bar hover should warn the user", stage.whisperTextForTests().isNotBlank())
        stage.onDragSessionEnd(dropped = true)
        assertEquals(context.getString(R.string.nt_pip_whisper_drag_drop), stage.whisperTextForTests())

        // Focus Mode cleanly suppresses whispers
        prefs.focusMode = true
        stage.refreshFromPrefs(reposition = false)
        stage.hideWhisper()
        stage.showWhisper("Should stay muted", forceInteractive = true)
        assertFalse("Quiet Focus Mode must mute whispers", stage.isWhisperVisibleForTests())

        // Presence modes hide Home stage cleanly when switched to PILL or WIDGET_ONLY
        prefs.focusMode = false
        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.PILL
        stage.refreshFromPrefs(reposition = false)
        assertEquals(View.GONE, stage.visibility)
        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.STAGE
        stage.refreshFromPrefs(reposition = false)
        assertEquals(View.VISIBLE, stage.visibility)

        // App launch + empty canvas gaze react without error
        stage.onEmptyCanvasTap(240f, 640f)
        stage.onAppLaunching(820f, 920f)
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun commandEngineAndPrefsSupportV235PipControls() {
        val dance = CommandEngine.evaluate(context, "pip dance").firstOrNull { it.badge == "PIP" }
        val flip = CommandEngine.evaluate(context, "pip flip").firstOrNull { it.badge == "PIP" }
        val ping = CommandEngine.evaluate(context, "pip ping").firstOrNull { it.badge == "PIP" }
        val reset = CommandEngine.evaluate(context, "pip reset").firstOrNull { it.badge == "PIP" }
        assertNotNull(dance)
        assertNotNull(flip)
        assertNotNull(ping)
        assertNotNull(reset)

        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.WIDGET_ONLY
        prefs.pipWhispersEnabled = false
        prefs.pipAmbientEnabled = false
        prefs.pipSoundChirps = true
        prefs.pipAnchor = NothingPrefs.PipAnchor.EDGE_PEEK_LEFT

        val exported = prefs.exportToJson()
        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.STAGE
        prefs.pipWhispersEnabled = true
        prefs.pipAmbientEnabled = true
        prefs.pipSoundChirps = false
        prefs.pipAnchor = NothingPrefs.PipAnchor.DOCK_RIGHT

        assertTrue(prefs.importFromJson(exported))
        assertEquals(NothingPrefs.PipPresenceMode.WIDGET_ONLY, prefs.pipPresenceMode)
        assertFalse(prefs.pipWhispersEnabled)
        assertFalse(prefs.pipAmbientEnabled)
        assertTrue(prefs.pipSoundChirps)
        assertEquals(NothingPrefs.PipAnchor.EDGE_PEEK_LEFT, prefs.pipAnchor)

        // Reset restores dock perch cleanly
        reset!!.action(context)
        assertEquals(NothingPrefs.PipAnchor.DOCK_RIGHT, prefs.pipAnchor)
    }

    @Test
    fun opticalDepthGreetingDrawerScrubAndSettingsControlsWorkCleanly() {
        val stage = (LayoutInflater.from(themed).inflate(R.layout.pip_stage_overlay, null) as PipStageOverlay).apply {
            setDockBoundsProviderForTests { Rect(40, 1600, 1040, 1780) }
            measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1080, 1920)
        }
        stage.hideWhisper()
        stage.onHomeReturnGreeting(awayMs = 15_000L)
        assertFalse("Short pause <90s should not spam return greeting", stage.isWhisperVisibleForTests())
        stage.onHomeReturnGreeting(awayMs = 180_000L)
        assertTrue("Returning after >=90s should surface greeting whisper", stage.isWhisperVisibleForTests())

        stage.setOpticalDepth(drawer = 0.85f, space = 0f, customize = 0f, folder = 0f)
        assertEquals(0f, stage.alpha, 0.01f)
        stage.setOpticalDepth(drawer = 0f, space = 0f, customize = 0f, folder = 0f)
        assertEquals(1f, stage.alpha, 0.01f)

        val header = LayoutInflater.from(themed).inflate(R.layout.nt_drawer_header, null) as DrawerHeader
        val scrubBadge = header.findViewById<android.widget.TextView>(R.id.drawerScrubBadge)
        assertEquals(View.GONE, scrubBadge.visibility)
        header.showScrubLetter("K")
        assertEquals(View.VISIBLE, scrubBadge.visibility)
        assertEquals("K", scrubBadge.text.toString())
        header.showScrubLetter(null)
        assertEquals(View.GONE, scrubBadge.visibility)

        val settingsActivity = Robolectric.buildActivity(NothingSettingsActivity::class.java).setup().get()
        assertNotNull(settingsActivity.findViewById(R.id.settingsMascot))
    }
}
