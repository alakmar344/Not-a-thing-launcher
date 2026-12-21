package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageInstaller
import android.content.pm.ShortcutInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.BatteryManager
import android.os.Looper
import android.os.SystemClock
import android.os.UserHandle
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.LauncherPrefs
import com.android.launcher3.LauncherState
import com.nothinglauncher.drawer.DrawerHeader
import com.nothinglauncher.home.NothingLauncher
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.pip.PipStageOverlay
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.settings.NothingSettingsActivity
import com.nothinglauncher.widgets.CompanionWidget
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
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLauncherApps

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [V23_5PipAliveTest.LauncherAppsShadow::class])
class V23_5PipAliveTest {

    @Implements(LauncherApps::class)
    class LauncherAppsShadow : ShadowLauncherApps() {
        @Implementation
        override fun getAllPackageInstallerSessions(): List<PackageInstaller.SessionInfo> = emptyList()

        @Implementation
        override fun getShortcuts(query: LauncherApps.ShortcutQuery, user: UserHandle): List<ShortcutInfo> = emptyList()

        @Implementation
        override fun registerPackageInstallerSessionCallback(
            executor: java.util.concurrent.Executor,
            callback: PackageInstaller.SessionCallback
        ) {}

        @Implementation
        override fun unregisterPackageInstallerSessionCallback(
            callback: PackageInstaller.SessionCallback
        ) {}
    }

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
        prefs.showMascot = true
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

    @Test
    fun settingsPipControlsPersistAcrossReloadAndMotion() {
        VisualTier.setForTests(null)
        val controller = Robolectric.buildActivity(NothingSettingsActivity::class.java).setup()
        val act = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        fun findRowByTitle(root: ViewGroup, title: String): ViewGroup? {
            for (i in 0 until root.childCount) {
                val c = root.getChildAt(i)
                if (c is ViewGroup) {
                    val tv = c.findViewById<android.widget.TextView?>(R.id.rowTitle)
                    if (tv?.text?.toString() == title && c.childCount >= 2 && tv.parent?.parent?.parent === c) {
                        return c
                    }
                    findRowByTitle(c, title)?.let { return it }
                }
            }
            return null
        }

        fun findByDesc(root: View, desc: String): View? {
            if (root.contentDescription?.toString() == desc) return root
            if (root is ViewGroup) {
                for (i in 0 until root.childCount) {
                    findByDesc(root.getChildAt(i), desc)?.let { return it }
                }
            }
            return null
        }

        val root = act.findViewById<ViewGroup>(android.R.id.content)
        val pillOption = findByDesc(root, "${act.getString(R.string.nt_setting_pip_presence)}: ${act.getString(R.string.nt_pip_presence_pill)}")
        val widgetOption = findByDesc(root, "${act.getString(R.string.nt_setting_pip_presence)}: ${act.getString(R.string.nt_pip_presence_widget)}")
        val whispersRow = findRowByTitle(root, act.getString(R.string.nt_setting_pip_whispers))
        val ambientRow = findRowByTitle(root, act.getString(R.string.nt_setting_pip_ambient))
        val chirpsRow = findRowByTitle(root, act.getString(R.string.nt_setting_pip_chirps))
        val mascotRow = findRowByTitle(root, act.getString(R.string.nt_setting_show_mascot))

        assertNotNull(pillOption)
        assertNotNull(widgetOption)
        assertNotNull(whispersRow)
        assertNotNull(ambientRow)
        assertNotNull(chirpsRow)
        assertNotNull(mascotRow)

        pillOption!!.performClick()
        assertEquals(NothingPrefs.PipPresenceMode.PILL, prefs.pipPresenceMode)
        widgetOption!!.performClick()
        assertEquals(NothingPrefs.PipPresenceMode.WIDGET_ONLY, prefs.pipPresenceMode)
        whispersRow!!.performClick()
        assertFalse(prefs.pipWhispersEnabled)
        ambientRow!!.performClick()
        assertFalse(prefs.pipAmbientEnabled)
        chirpsRow!!.performClick()
        assertTrue(prefs.pipSoundChirps)
        mascotRow!!.performClick()
        assertFalse(prefs.showMascot)
        shadowOf(Looper.getMainLooper()).idle()

        controller.pause().stop().destroy()

        // Force fresh NothingPrefs singleton from SharedPreferences
        val instField = NothingPrefs::class.java.getDeclaredField("instance")
        instField.isAccessible = true
        instField.set(null, null)
        val reloadedPrefs = NothingPrefs.get(context)
        assertEquals(NothingPrefs.PipPresenceMode.WIDGET_ONLY, reloadedPrefs.pipPresenceMode)
        assertFalse(reloadedPrefs.pipWhispersEnabled)
        assertFalse(reloadedPrefs.pipAmbientEnabled)
        assertTrue(reloadedPrefs.pipSoundChirps)
        assertFalse(reloadedPrefs.showMascot)

        val controller2 = Robolectric.buildActivity(NothingSettingsActivity::class.java).setup()
        controller2.pause().resume()
        val act2 = controller2.get()
        shadowOf(Looper.getMainLooper()).idle()
        val root2 = act2.findViewById<ViewGroup>(android.R.id.content)
        val widgetOpt2 = findByDesc(root2, "${act2.getString(R.string.nt_setting_pip_presence)}: ${act2.getString(R.string.nt_pip_presence_widget)}")
        assertTrue(widgetOpt2!!.isSelected)
        val whispersRow2 = findRowByTitle(root2, act2.getString(R.string.nt_setting_pip_whispers))!!
        val sw2 = (0 until whispersRow2.findViewById<ViewGroup>(R.id.rowTrailing).childCount)
            .map { whispersRow2.findViewById<ViewGroup>(R.id.rowTrailing).getChildAt(it) }
            .filterIsInstance<NothingSwitch>()
            .first()
        assertFalse(sw2.isChecked)
        controller2.pause().stop().destroy()
    }

    @Test
    fun stageDraggingWorksThroughNothingLauncherDragLayerAndIgnoresSwipeControllers() {
        val themeManager = com.android.launcher3.graphics.ThemeManager.INSTANCE.get(context)
        val prevThemed = themeManager.isMonoThemeEnabled
        val prevDoubleTap = prefs.doubleTapAction
        themeManager.isMonoThemeEnabled = false
        prefs.doubleTapAction = NothingPrefs.GestureAction.DESK_HUD

        try {
            val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val controller = Robolectric.buildActivity(NothingLauncher::class.java, home).setup()
            val launcher = controller.get()
            shadowOf(Looper.getMainLooper()).idle()

            val root = launcher.rootView
            root.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY)
            )
            root.layout(0, 0, 1080, 2400)
            shadowOf(Looper.getMainLooper()).idle()

            val stage = launcher.pipStageForTests()!!
            val mascot = stage.mascotViewForTests()
            assertTrue("Pip Home stage mascot should scale up to >= 64dp", mascot.width >= (64f * context.resources.displayMetrics.density).toInt())

            val startX = mascot.translationX + mascot.width * 0.5f
            val startY = mascot.translationY + mascot.height * 0.5f
            val t0 = SystemClock.uptimeMillis()

            fun sendDragLayer(action: Int, dt: Long, x: Float, y: Float) {
                val ev = MotionEvent.obtain(t0, t0 + dt, action, x, y, 0)
                launcher.dragLayer.dispatchTouchEvent(ev)
                ev.recycle()
            }

            // Drag upward with slight horizontal finger jitter — must move Pip to CUSTOM without opening All Apps or triggering pet!
            sendDragLayer(MotionEvent.ACTION_DOWN, 0L, startX, startY)
            sendDragLayer(MotionEvent.ACTION_MOVE, 20L, startX - 6f, startY - 40f)
            sendDragLayer(MotionEvent.ACTION_MOVE, 40L, startX + 8f, startY - 140f)
            sendDragLayer(MotionEvent.ACTION_MOVE, 60L, startX - 4f, startY - 380f)
            sendDragLayer(MotionEvent.ACTION_MOVE, 80L, startX - 180f, startY - 620f)
            sendDragLayer(MotionEvent.ACTION_UP, 100L, startX - 180f, startY - 620f)
            shadowOf(Looper.getMainLooper()).idle()

            assertTrue("Dragging Pip vertically must keep launcher in NORMAL state", launcher.isInState(LauncherState.NORMAL))
            assertEquals("Dragging off dock onto workspace must persist CUSTOM anchor", NothingPrefs.PipAnchor.CUSTOM, prefs.pipAnchor)
            assertTrue("Pip Y should move significantly upward onto workspace", mascot.translationY < startY - 300f)

            // Re-layout/reposition must keep CUSTOM perch rather than snapping back to dock
            val savedY = mascot.translationY
            stage.reposition(animate = false)
            assertEquals(savedY, mascot.translationY, 2f)

            // Double-tapping Pip must trigger LOVE whisper and NOT trigger workspace double-tap action
            val tapX = mascot.translationX + mascot.width * 0.5f
            val tapY = mascot.translationY + mascot.height * 0.5f
            val t1 = SystemClock.uptimeMillis() + 200L
            fun sendTap(time: Long) {
                val d = MotionEvent.obtain(time, time, MotionEvent.ACTION_DOWN, tapX, tapY, 0)
                val u = MotionEvent.obtain(time, time + 35L, MotionEvent.ACTION_UP, tapX, tapY, 0)
                launcher.dragLayer.dispatchTouchEvent(d)
                launcher.dragLayer.dispatchTouchEvent(u)
                d.recycle()
                u.recycle()
            }
            sendTap(t1)
            sendTap(t1 + 90L)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(context.getString(R.string.nt_pip_whisper_love), stage.whisperTextForTests())

            controller.pause().stop().destroy()
        } finally {
            prefs.doubleTapAction = prevDoubleTap
            themeManager.isMonoThemeEnabled = prevThemed
        }
    }

    @Test
    fun pipWhispersAmbientAndCompanionWidgetRespectSettingsChanges() {
        val stage = (LayoutInflater.from(themed).inflate(R.layout.pip_stage_overlay, null) as PipStageOverlay).apply {
            setDockBoundsProviderForTests { Rect(40, 1600, 1040, 1780) }
            measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 1080, 1920)
        }
        stage.showWhisper("Visible whisper", forceInteractive = true)
        assertTrue(stage.isWhisperVisibleForTests())

        // Turning off pipWhispersEnabled dismisses visible whisper cleanly
        prefs.pipWhispersEnabled = false
        stage.refreshFromPrefs(reposition = false)
        assertFalse("Disabling pipWhispersEnabled must hide active whisper immediately", stage.isWhisperVisibleForTests())

        // Disabling pipAmbientEnabled prevents idle cozy doze
        val mascot = stage.mascotViewForTests()
        prefs.pipAmbientEnabled = false
        stage.refreshFromPrefs(reposition = false)
        assertFalse(mascot.ambientIdleEnabled)
        mascot.forceIdleTickForTests()
        assertFalse("Disabling ambient idle must keep Pip from entering idle doze", mascot.isDozing())

        // CompanionWidget hides mascot cleanly when showMascot is false
        val actController = Robolectric.buildActivity(android.app.Activity::class.java).setup()
        val activity = actController.get()
        val host = AppWidgetHostView(themed)
        val view = CompanionWidget(themed).createView(host)
        host.addView(view)
        activity.setContentView(host)
        shadowOf(Looper.getMainLooper()).idle()
        val wMascot = view.findViewById<MascotView>(R.id.companionMascot)
        assertEquals(View.VISIBLE, wMascot.visibility)
        prefs.showMascot = false
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(View.GONE, wMascot.visibility)
        actController.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
    }
}
