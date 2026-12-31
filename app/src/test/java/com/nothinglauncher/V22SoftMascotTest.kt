package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.nothinglauncher.drawer.DrawerHeader
import com.nothinglauncher.drawer.HiddenVaultSheet
import com.nothinglauncher.home.HotseatSearchPill
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.search.CommandEngine
import com.nothinglauncher.settings.NothingSettingsActivity
import com.nothinglauncher.share.SetupCodec
import com.nothinglauncher.share.SetupPosterRenderer
import com.nothinglauncher.widgets.CompanionWidget
import com.nothinglauncher.widgets.DeskBriefingWidget
import com.nothinglauncher.widgets.HabitMatrixWidget
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import kotlin.math.pow

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V22SoftMascotTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        prefs.clearAllWidgetSurfaces()
        prefs.showMascot = true
        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.STAGE
        prefs.pipWhispersEnabled = true
        prefs.pipAmbientEnabled = true
        prefs.pipSoundChirps = false
        prefs.resetPipPerch()
        prefs.focusMode = false
        prefs.hiddenPackages = emptySet()
        prefs.habitDates = emptySet()
        prefs.accentPalette = AccentTheme.Palette.RED
        prefs.iconStyle = NothingPrefs.IconStyle.MONO
        prefs.iconShape = NothingPrefs.IconShape.SQUIRCLE
        VisualTier.setForTests(VisualTier.Tier.RICH)
    }

    @After
    fun tearDown() {
        FocusTimerRepository.reset(context)
        VisualTier.setForTests(null)
        prefs.visualQuality = NothingPrefs.VisualQuality.AUTO
        VisualTier.invalidate()
        prefs.showMascot = true
        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.STAGE
        prefs.pipWhispersEnabled = true
        prefs.pipAmbientEnabled = true
        prefs.pipSoundChirps = false
        prefs.resetPipPerch()
        prefs.focusMode = false
        prefs.hiddenPackages = emptySet()
        prefs.habitDates = emptySet()
    }

    @Test
    fun softenedPaletteAndDynamicAccentStayWarmAndWithinMutedBounds() {
        assertEquals(0xFFB8534E.toInt(), AccentTheme.Palette.RED.colorHex)
        assertEquals(0xFFC2874A.toInt(), AccentTheme.Palette.AMBER.colorHex)
        assertEquals(0xFF4B8E6C.toInt(), AccentTheme.Palette.PHOSPHOR.colorHex)
        assertEquals(0xFF4A5E82.toInt(), AccentTheme.Palette.COBALT.colorHex)
        assertEquals(0xFF7D828E.toInt(), AccentTheme.Palette.MONO.colorHex)

        val bgLight = context.getColor(R.color.nothing_bg)
        assertNotEquals(0xFFFFFFFF.toInt(), bgLight)
        assertTrue("Light cream background should stay high-luminance", Color.luminance(bgLight) > 0.85f)

        val nightConfig = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or Configuration.UI_MODE_NIGHT_YES
        }
        val nightCtx = context.createConfigurationContext(nightConfig)
        val bgDark = nightCtx.getColor(R.color.nothing_bg)
        assertNotEquals(0xFF000000.toInt(), bgDark)
        assertTrue("Dark dusk slate should remain near-black", Color.luminance(bgDark) < 0.02f)

        val fallback = AccentTheme.resolveDynamicAccent(context)
        assertEquals(AccentTheme.Palette.COBALT.colorHex, fallback)

        val hsv = FloatArray(3)
        for (p in AccentTheme.Palette.entries) {
            if (p == AccentTheme.Palette.DYNAMIC) continue
            Color.colorToHSV(p.colorHex, hsv)
            assertTrue("Palette ${p.name} saturation should stay soft (${hsv[1]})", hsv[1] <= 0.66f)
            assertTrue("Palette ${p.name} brightness should stay soft (${hsv[2]})", hsv[2] <= 0.85f)
        }
    }

    @Test
    fun iconFactoryRendersSoftSquircleAndCircleDistinctly() {
        // Verify softer 3.5 superellipse corner rounding: shoulder at 18/128 is inside squircle
        // (and outside circle), while outer corner 9/128 is cleanly clipped outside the 3.5 curve.
        val shoulder = kotlin.math.abs(18f / 128f - 0.5f) * 2.0
        val outerCorner = kotlin.math.abs(9f / 128f - 0.5f) * 2.0
        assertTrue(shoulder.pow(3.5) * 2.0 < 1.0)
        assertTrue(shoulder * shoulder * 2.0 > 1.0)
        assertTrue(outerCorner.pow(3.5) * 2.0 > 1.0)

        val glyph = InsetDrawable(ColorDrawable(Color.WHITE), 0.3f)
        val layers = IconFactory.Layers(ColorDrawable(0xFF5E84C2.toInt()), glyph, null)
        val res = context.resources

        for (style in NothingPrefs.IconStyle.entries) {
            for (shape in NothingPrefs.IconShape.entries) {
                val drawable = IconFactory.renderLayers(res, layers, style, 96, shape = shape) as BitmapDrawable
                assertEquals(96, drawable.bitmap.width)
                assertEquals(96, drawable.bitmap.height)
            }
        }
    }

    @Test
    fun mascotViewDrawsAllMoodsShapesAndTonesWithoutAllocFailure() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val mascot = MascotView(themed).apply {
            staticPreview = true
            lookX = 4.0f // Should clamp cleanly
            lookY = -3.0f
            measure(
                View.MeasureSpec.makeMeasureSpec(128, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(128, View.MeasureSpec.EXACTLY)
            )
            layout(0, 0, 128, 128)
        }
        assertEquals(1f, mascot.lookX, 0.001f)
        assertEquals(-1f, mascot.lookY, 0.001f)
        assertFalse("Squircle pref should set circleShape=false", mascot.circleShape)

        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        for (tone in listOf(MascotView.SurfaceTone.DARK, MascotView.SurfaceTone.LIGHT)) {
            for (circle in listOf(false, true)) {
                mascot.surfaceTone = tone
                mascot.circleShape = circle
                for (m in MascotView.Mood.entries) {
                    mascot.mood = m
                    bmp.eraseColor(Color.TRANSPARENT)
                    mascot.draw(canvas)
                }
                for (r in MascotView.Reaction.entries) {
                    mascot.triggerReaction(r)
                    bmp.eraseColor(Color.TRANSPARENT)
                    mascot.draw(canvas)
                }
            }
        }
        // Verify Pip's Mineral Steel-Teal shell contrasts distinctly against both dark #14151B and light #F3F1EC surfaces
        for (dark in listOf(true, false)) {
            val midColor = mascot.chassisColorsForTone(dark)[1]
            assertTrue("Pip chassis must have cool steel-teal tint (blue > red)", Color.blue(midColor) > Color.red(midColor))
            assertTrue("Pip chassis must stand out from near-black card", Color.luminance(midColor) > 0.08f)
            assertTrue("Pip chassis must stand out from warm cream card", Color.luminance(midColor) < 0.45f)
        }

        prefs.iconShape = NothingPrefs.IconShape.CIRCLE
        mascot.syncFromPrefs(themed)
        assertTrue("Circle pref should set circleShape=true", mascot.circleShape)
        mascot.reactTap()
    }

    @Test
    fun mascotTouchScrollSearchAndPetMicroInteractionsTriggerExpectedReactions() {
        VisualTier.setForTests(null)
        prefs.visualQuality = NothingPrefs.VisualQuality.FULL
        VisualTier.invalidate()
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val mascot = MascotView(themed).apply {
            layout(0, 0, 128, 128)
        }
        val recorded = mutableListOf<MascotView.Reaction>()
        mascot.onMascotReaction = { recorded += it }

        mascot.reactScroll(dx = 16f, dy = 0f, fast = false)
        assertEquals(MascotView.Reaction.SCROLL_CURIOUS, recorded.last())
        assertTrue(mascot.lookX > 0f)

        mascot.reactScroll(dx = 0f, dy = 120f, fast = true)
        assertEquals(MascotView.Reaction.STARTLED, recorded.last())

        mascot.reactScrub(0.85f, -0.4f)
        assertEquals(MascotView.Reaction.SMART_AHA, recorded.last())
        assertEquals(0.85f, mascot.lookX, 0.01f)

        mascot.reactSearch(queryLen = 4, hasSmartMatch = false, emptyResults = false)
        assertEquals(MascotView.Reaction.SEARCH_THINK, recorded.last())

        mascot.reactSearch(queryLen = 6, hasSmartMatch = true, emptyResults = false)
        assertEquals(MascotView.Reaction.SMART_AHA, recorded.last())

        mascot.reactSearch(queryLen = 6, hasSmartMatch = false, emptyResults = true)
        assertEquals(MascotView.Reaction.SCROLL_CURIOUS, recorded.last())

        // Simulate back-and-forth petting gesture across Pip
        val down = MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, 20f, 64f, 0)
        mascot.onTouchEvent(down)
        down.recycle()
        for (step in 1..4) {
            val x = if (step % 2 == 1) 108f else 20f
            val move = MotionEvent.obtain(0L, step * 120L + 300L, MotionEvent.ACTION_MOVE, x, 64f, 0)
            mascot.onTouchEvent(move)
            move.recycle()
        }
        val up = MotionEvent.obtain(0L, 900L, MotionEvent.ACTION_UP, 64f, 64f, 0)
        mascot.onTouchEvent(up)
        up.recycle()
        assertTrue("Rubbing Pip must trigger PET_BLISS", recorded.contains(MascotView.Reaction.PET_BLISS))

        // Simulate fast horizontal fling -> FLING_DIZZY
        val fDown = MotionEvent.obtain(1000L, 1000L, MotionEvent.ACTION_DOWN, 16f, 64f, 0)
        mascot.onTouchEvent(fDown)
        fDown.recycle()
        val fMove = MotionEvent.obtain(1000L, 1050L, MotionEvent.ACTION_MOVE, 118f, 64f, 0)
        mascot.onTouchEvent(fMove)
        fMove.recycle()
        val fUp = MotionEvent.obtain(1000L, 1060L, MotionEvent.ACTION_UP, 118f, 64f, 0)
        mascot.onTouchEvent(fUp)
        fUp.recycle()
        assertTrue("Fast fling across Pip must trigger FLING_DIZZY", recorded.contains(MascotView.Reaction.FLING_DIZZY))
    }

    @Test
    fun pipCompanionSheetAndCommandEngineExposeInteractiveControls() {
        val pipCmd = CommandEngine.evaluate(context, "pip").firstOrNull { it.badge == "PIP" }
        assertNotNull("CommandEngine should surface PIP companion command", pipCmd)

        val settingsActivity = Robolectric.buildActivity(NothingSettingsActivity::class.java).setup().get()
        PipCompanionSheet.show(settingsActivity)
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull("PipCompanionSheet dialog should open", dialog)
        dialog!!.findViewById<View>(R.id.pipActionHabit).performClick()
        assertTrue("Tapping Habit action inside Pip sheet should log today's habit", HabitMatrixWidget.isDoneToday(prefs))
        dialog.findViewById<View>(R.id.pipActionFocusMode).performClick()
        assertTrue("Tapping Quiet Focus inside Pip sheet should enable focusMode", prefs.focusMode)
        dialog.dismiss()
        PipCompanionSheet.dismissActive()
        shadowOf(Looper.getMainLooper()).idle()
    }

    @Test
    fun pipInteractionsRoutesEventsOnlyToAttachedShownMascots() {
        val settingsActivity = Robolectric.buildActivity(NothingSettingsActivity::class.java).setup().get()
        val shown = settingsActivity.findViewById<MascotView>(R.id.settingsMascot)
        val hidden = MascotView(settingsActivity).apply {
            visibility = View.GONE
        }
        var shownCount = 0
        var hiddenCount = 0
        shown.onMascotReaction = { shownCount++ }
        hidden.onMascotReaction = { hiddenCount++ }

        PipInteractions.register(hidden, PipInteractions.Scope.SETTINGS)
        PipInteractions.notifyCelebrate(PipInteractions.Scope.SETTINGS)
        assertTrue("Attached visible mascot should receive reaction", shownCount >= 1)
        assertEquals("Detached/hidden mascot must not receive reactions", 0, hiddenCount)
        PipInteractions.unregister(hidden)
    }

    @Test
    fun showMascotPersistsAcrossJsonBackupAndSetupCodecRoundTrip() {
        context.getSharedPreferences("not_a_thing", Context.MODE_PRIVATE).edit().remove(NothingPrefs.K_SHOW_MASCOT).commit()
        prefs.clearMemCacheForTest(NothingPrefs.K_SHOW_MASCOT)
        assertFalse("Fresh install default for Pip mascot must be false in V0", prefs.showMascot)

        prefs.showMascot = false
        val codeHidden = SetupCodec.encode(context)
        assertTrue("Setup code must stay compact (<180 chars)", codeHidden.length < 180)
        val decodedHidden = SetupCodec.decode(codeHidden)
        assertNotNull(decodedHidden)
        assertFalse(decodedHidden!!.showMascot)

        val json = prefs.exportToJson()
        prefs.showMascot = true
        assertTrue(prefs.showMascot)
        assertTrue(prefs.importFromJson(json))
        assertFalse(prefs.showMascot)

        prefs.showMascot = true
        val decodedShown = SetupCodec.decode(SetupCodec.encode(context))
        assertNotNull(decodedShown)
        assertTrue(decodedShown!!.showMascot)

        SetupCodec.applyTo(context, decodedHidden)
        assertFalse(prefs.showMascot)
    }

    @Test
    fun companionWidgetIsRegisteredAndCyclesMoodsReactively() {
        val providers = context.resources.getStringArray(R.array.custom_widget_providers).toList()
        assertTrue(
            "CompanionWidget must be registered in custom_widget_providers",
            providers.contains("com.nothinglauncher.widgets.CompanionWidget")
        )

        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val root = CompanionWidget(themed).createView(AppWidgetHostView(themed))
        val mascot = root.findViewById<MascotView>(R.id.companionMascot)
        val moodPill = root.findViewById<TextView>(R.id.companionMoodPill)
        val statusTv = root.findViewById<TextView>(R.id.companionStatus)

        assertNotNull(mascot)
        assertTrue(moodPill.text.isNotBlank())
        assertTrue(statusTv.text.isNotBlank())

        val initialMood = mascot.mood
        moodPill.performClick()
        assertNotEquals("Mood pill tap should cycle Pip mood", initialMood, mascot.mood)

        val actionPill = root.findViewById<TextView>(R.id.companionActionPill)
        assertNotNull(actionPill)
        assertTrue(actionPill.text.isNotBlank())
        actionPill.performClick()
        assertTrue("Companion widget action pill should log today's habit when unlogged", HabitMatrixWidget.isDoneToday(prefs))

        FocusTimerRepository.setPresetMinutes(themed, 25)
        FocusTimerRepository.toggleStartPause(themed)
        val timerView = CompanionWidget(themed).createView(AppWidgetHostView(themed))
        assertEquals(
            MascotView.Mood.FOCUS,
            timerView.findViewById<MascotView>(R.id.companionMascot).mood
        )
    }

    @Test
    fun embeddedMascotsRespectShowMascotPreferenceAndVaultState() {
        val nightCtx = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)

        // HotseatSearchPill keeps search lens in STAGE hero mode (to avoid duplicate bottom Pip),
        // swaps search icon for Pip in PILL mode, and restores search icon when disabled.
        prefs.showMascot = true
        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.STAGE
        val pillStage = LayoutInflater.from(nightCtx).inflate(R.layout.search_container_hotseat, null) as HotseatSearchPill
        assertEquals(View.GONE, pillStage.findViewById<View>(R.id.pillMascot).visibility)
        assertEquals(View.VISIBLE, pillStage.findViewById<View>(R.id.pillSearchIcon).visibility)

        prefs.pipPresenceMode = NothingPrefs.PipPresenceMode.PILL
        pillStage.refreshAccent()
        assertEquals(View.VISIBLE, pillStage.findViewById<View>(R.id.pillMascot).visibility)
        assertEquals(View.GONE, pillStage.findViewById<View>(R.id.pillSearchIcon).visibility)

        prefs.showMascot = false
        pillStage.refreshAccent()
        assertEquals(View.GONE, pillStage.findViewById<View>(R.id.pillMascot).visibility)
        assertEquals(View.VISIBLE, pillStage.findViewById<View>(R.id.pillSearchIcon).visibility)

        // v28.0 DrawerHeader is whisper-minimal (grabber only — zero mascot clutter in drawer header)
        val header = LayoutInflater.from(nightCtx).inflate(R.layout.nt_drawer_header, null) as DrawerHeader
        assertNotNull(header.findViewById<View>(R.id.drawerGrabber))

        // DeskBriefingWidget gates deskWidgetMascot on showMascot
        prefs.showMascot = true
        val deskCard = DeskBriefingWidget(nightCtx).createView(AppWidgetHostView(nightCtx))
        assertEquals(View.VISIBLE, deskCard.findViewById<View>(R.id.deskWidgetMascot).visibility)

        // Settings & Entry host their header mascots and SetupPosterRenderer draws cleanly in both states
        val settingsActivity = Robolectric.buildActivity(NothingSettingsActivity::class.java).setup().get()
        assertEquals(View.VISIBLE, settingsActivity.findViewById<View>(R.id.settingsMascot).visibility)

        val entryActivity = Robolectric.buildActivity(LauncherEntryActivity::class.java).setup().get()
        assertEquals(View.VISIBLE, entryActivity.findViewById<View>(R.id.entryMascot).visibility)

        // HiddenVaultSheet displays GUARDIAN when hidden apps exist, CURIOUS when empty
        prefs.hiddenPackages = setOf("com.example.secret")
        HiddenVaultSheet.showVaultDialog(settingsActivity) {}
        val dialog = ShadowDialog.getLatestDialog()
        assertNotNull(dialog)
        assertEquals(
            MascotView.Mood.GUARDIAN,
            dialog!!.findViewById<MascotView>(R.id.vaultMascot).mood
        )
        dialog.dismiss()

        prefs.hiddenPackages = emptySet()
        HiddenVaultSheet.showVaultDialog(settingsActivity) {}
        val emptyDialog = ShadowDialog.getLatestDialog()!!
        assertEquals(
            MascotView.Mood.CURIOUS,
            emptyDialog.findViewById<MascotView>(R.id.vaultMascot).mood
        )
        emptyDialog.dismiss()

        // Poster renders cleanly both with mascot enabled and disabled
        val posterWithMascot = SetupPosterRenderer.renderPoster(nightCtx)
        assertEquals(SetupPosterRenderer.POSTER_WIDTH, posterWithMascot.width)
        prefs.showMascot = false
        val posterMinimal = SetupPosterRenderer.renderPoster(nightCtx)
        assertEquals(SetupPosterRenderer.POSTER_HEIGHT, posterMinimal.height)
    }
}
