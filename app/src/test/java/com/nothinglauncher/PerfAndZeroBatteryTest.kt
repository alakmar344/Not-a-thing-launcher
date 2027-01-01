package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.os.Looper
import android.os.SystemClock
import android.view.ContextThemeWrapper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.model.data.AppInfo
import com.nothinglauncher.drawer.AppCategorizer
import com.nothinglauncher.perf.HomeSurfaceVisibility
import com.nothinglauncher.perf.VisualTier
import com.nothinglauncher.widgets.ClockWidget
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@LooperMode(LooperMode.Mode.PAUSED)
class PerfAndZeroBatteryTest {

    private lateinit var context: Context
    private lateinit var prefs: NothingPrefs

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        prefs = NothingPrefs.get(context)
        IconFactory.clearCache()
        AppCategorizer.clearCache()
    }

    @After
    fun tearDown() {
        IconFactory.clearCache()
        AppCategorizer.clearCache()
        prefs.showSeconds = true
    }

    @Test
    fun homeSurfaceVisibilityGatesStartedOcclusionAndActiveWorkspacePage() {
        val controller = Robolectric.buildActivity(LauncherEntryActivity::class.java).setup()
        val activity = controller.get()
        val decor = activity.window.decorView
        val workspace = FrameLayout(activity)
        val page0 = FrameLayout(activity)
        val page1 = FrameLayout(activity)
        val widget0 = View(activity)
        val widget1 = View(activity)
        page0.addView(widget0)
        page1.addView(widget1)
        workspace.addView(page0)
        workspace.addView(page1)
        activity.findViewById<ViewGroup>(android.R.id.content).addView(workspace)
        activity.findViewById<ViewGroup>(android.R.id.content).dispatchWindowVisibilityChanged(View.VISIBLE)
        shadowOf(Looper.getMainLooper()).idle()

        HomeSurfaceVisibility.registerHost(decor, workspace)
        try {
            assertFalse("Hidden window visibility must pause surface", HomeSurfaceVisibility.isActive(widget0, false))
            assertTrue(HomeSurfaceVisibility.isActive(widget0, true))
            assertTrue(HomeSurfaceVisibility.isActive(widget1, true))

            HomeSurfaceVisibility.setActivePage(decor, 1)
            assertFalse("Off-screen workspace page must pause", HomeSurfaceVisibility.isActive(widget0, true))
            assertTrue("Active workspace page must stay active", HomeSurfaceVisibility.isActive(widget1, true))

            HomeSurfaceVisibility.setWorkspaceVisible(decor, false)
            assertFalse(HomeSurfaceVisibility.isActive(widget1, true))

            HomeSurfaceVisibility.setWorkspaceVisible(decor, true)
            HomeSurfaceVisibility.setStarted(decor, false)
            assertFalse(HomeSurfaceVisibility.isActive(widget1, true))

            HomeSurfaceVisibility.setStarted(decor, true)
            assertTrue(HomeSurfaceVisibility.isActive(widget1, true))
        } finally {
            HomeSurfaceVisibility.unregisterHost(decor)
            controller.pause().stop().destroy()
        }
    }

    @Test
    fun kineticMatrixGravitySleepsAfterSettlingAndWakesOnTouch() {
        val controller = Robolectric.buildActivity(LauncherEntryActivity::class.java).setup()
        val activity = controller.get()
        val root = activity.findViewById<ViewGroup>(android.R.id.content)
        val matrix = KineticMatrixView(ContextThemeWrapper(activity, R.style.NtTheme_Backdrop_Dark))
        root.addView(matrix, ViewGroup.LayoutParams(600, 400))
        root.measure(
            View.MeasureSpec.makeMeasureSpec(600, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(400, View.MeasureSpec.EXACTLY)
        )
        root.layout(0, 0, 600, 400)
        root.dispatchWindowVisibilityChanged(View.VISIBLE)
        shadowOf(Looper.getMainLooper()).idle()

        VisualTier.setForTests(null)
        matrix.mode = KineticMatrixView.Mode.GRAVITY
        // Step through initial settle period (~6s simulated main looper) until equilibrium sleep engages.
        shadowOf(Looper.getMainLooper()).idleFor(6000, TimeUnit.MILLISECONDS)
        assertTrue("Gravity beads must enter idle sleep once settled at rest", matrix.isGravitySleeping())

        val now = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 200f, 150f, 0)
        matrix.onTouchEvent(down)
        down.recycle()
        assertFalse("Touch must wake Gravity physics from idle sleep", matrix.isGravitySleeping())

        controller.pause().stop().destroy()
    }

    @Test
    fun clockWidgetPropagatesShowSecondsToMinuteOnlyBlinkAndHand() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val host = AppWidgetHostView(themed)
        prefs.showSeconds = false
        val prevFrameless = prefs.clockFrameless
        try {
            prefs.clockFrameless = false
            val clockRoot = ClockWidget(themed).createView(host)
            val editorial = clockRoot.findViewById<EditorialClockView?>(R.id.clockEditorial)
            val matrixClock = clockRoot.findViewById<DotMatrixClockView>(R.id.clock)
            val analog = clockRoot.findViewById<AnalogDotClockView>(R.id.clockAnalog)

            editorial?.let { assertFalse(it.blinkColon) }
            assertFalse(matrixClock.blinkColon)
            assertFalse(analog.showSeconds)
        } finally {
            prefs.clockFrameless = prevFrameless
        }
    }

    @Test
    fun liquidGlassDrawableMatchesConfigReusesSurfaceAndDrawsCachedHotspot() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val v = View(themed)
        prefs.clearAllWidgetSurfaces()
        AccentTheme.applyWidgetSurface(v, themed, "clock", defaultLight = false)
        val firstBg = v.background as? com.nothinglauncher.core.design.LucentSurfaceDrawable
        assertNotNull(firstBg)
        val radius = themed.resources.getDimension(R.dimen.tile_radius)
        val expectDark = LucentSurfaces.isNight(themed)
        assertTrue(firstBg!!.matchesConfig(radius, expectDark, com.nothinglauncher.core.design.LucentSurfaceDrawable.Style.CARD))
        assertFalse(firstBg.matchesConfig(radius, !expectDark, com.nothinglauncher.core.design.LucentSurfaceDrawable.Style.CARD))

        AccentTheme.applyWidgetSurface(v, themed, "clock", defaultLight = false)
        assertSame("Re-applying identical widget surface must reuse existing drawable", firstBg, v.background)

        firstBg.bounds = Rect(0, 0, 320, 180)
        val bmp = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        firstBg.state = intArrayOf(android.R.attr.state_pressed, android.R.attr.state_enabled)
        firstBg.setHotspot(80f, 60f)
        firstBg.draw(canvas)
        firstBg.setHotspot(200f, 110f)
        firstBg.draw(canvas)
        bmp.recycle()
    }

    @Test
    fun iconFactoryScratchReuseAndAppCategorizerMainThreadFastPathStayConsistent() {
        val pxA = IntArray(96 * 96) { Color.WHITE }
        val pxB = IntArray(96 * 96) { Color.TRANSPARENT }
        val outAlpha = IntArray(96 * 96)
        val rawContrast = FloatArray(96 * 96)
        IconFactory.computeDuotoneStencilPixels(pxA, isLight = false, outAlpha = outAlpha, rawContrast = rawContrast)
        IconFactory.computeDuotoneStencilPixels(pxB, isLight = false, outAlpha = outAlpha, rawContrast = rawContrast)
        assertEquals(0, Color.alpha(pxB[48 * 96 + 48]))

        val info = AppInfo().apply {
            componentName = android.content.ComponentName("com.whatsapp", "com.whatsapp.Main")
        }
        assertEquals(AppCategorizer.Bucket.COMMUNICATION, AppCategorizer.bucketFor(context, info))
    }
}
