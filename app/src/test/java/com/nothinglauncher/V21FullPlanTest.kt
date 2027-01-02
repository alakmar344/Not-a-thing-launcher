package com.nothinglauncher

import android.content.Context
import android.graphics.Color
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.Flags
import com.android.launcher3.Launcher
import com.android.launcher3.allapps.AllAppsTransitionController
import com.android.launcher3.dragndrop.DragView
import com.android.launcher3.icons.DotRenderer
import com.android.launcher3.pageindicators.PageIndicatorDots
import com.android.launcher3.views.SpringRelativeLayout
import com.android.launcher3.widget.RoundedCornerEnforcement
import com.nothinglauncher.core.LauncherStateStore
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.core.design.LucentGlassShader
import com.nothinglauncher.drawer.DrawerFoldersSheet
import com.nothinglauncher.drawer.DrawerMenuSheet
import com.nothinglauncher.home.NothingLauncher
import com.nothinglauncher.space.EssentialSpaceOverlay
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
class V21FullPlanTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        BootPrefs.init(context)
    }

    @Test
    fun aospV21MotionAndVisualSeams_areEnabledAndAccessible() {
        assertTrue("DragView velocity tilt must be enabled", DragView.sUseVelocityTilt)
        assertTrue("SpringRelativeLayout rubber-band overscroll must be enabled", SpringRelativeLayout.sUseRubberBandOverscroll)
        assertTrue("PageIndicatorDots expressive pill spring must be enabled", PageIndicatorDots.sUseExpressivePillSpring)
        assertTrue("DotRenderer high-contrast border must be enabled", DotRenderer.sHighContrastBorder)
        assertEquals(1.0f, DotRenderer.sDotSizeScale, 0.001f)
        assertEquals(BootPrefs.snapshot.cornerLanguage.scale, RoundedCornerEnforcement.sCornerRadiusScale, 0.001f)

        val method = AllAppsTransitionController::class.java.getMethod(
            "animateToProgressWithVelocity",
            Float::class.javaPrimitiveType,
            Float::class.javaPrimitiveType
        )
        assertNotNull(method)

        assertTrue(Flags.clearScrimOnReset())
        assertTrue(Flags.useNewIconForArchivedApps())
        assertTrue(Flags.restoreArchivedAppIconsFromDb())
        assertTrue(Flags.enableLauncherVisualRefresh())
        // Intentionally kept false so HomeAppearanceController owns overlay blur without double-blurring.
        assertFalse(Flags.allAppsBlur())
    }

    @Test
    fun blurSplitPrefs_gateSettledAndAnimatingBlurIndependently() {
        val orig = BootPrefs.snapshot
        try {
            BootPrefs.update(context) {
                it.copy(visualBlurEnabled = true, animationBlurEnabled = false)
            }
            val deltaTopics = LauncherStateStore.topicsForBootChange(orig.copy(visualBlurEnabled = true, animationBlurEnabled = true), BootPrefs.snapshot)
            assertTrue(LauncherStateStore.Topic.SURFACE in deltaTopics)
            assertTrue(LauncherStateStore.Topic.BACKDROP in deltaTopics)

            val prevTier = NothingPrefs.get(context).visualQuality
            try {
                NothingPrefs.get(context).visualQuality = NothingPrefs.VisualQuality.FULL
                com.nothinglauncher.perf.VisualTier.invalidate()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    assertTrue(LucentSurfaces.canBlurSibling(context, animating = false))
                    assertFalse(LucentSurfaces.canBlurSibling(context, animating = true))
                }
                BootPrefs.update(context) {
                    it.copy(visualBlurEnabled = false, animationBlurEnabled = true)
                }
                assertFalse(LucentSurfaces.canBlurSibling(context, animating = false))
                assertFalse(LucentSurfaces.canBlurSibling(context, animating = true))
                assertFalse(LucentSurfaces.canBlurOverlay(context))
            } finally {
                NothingPrefs.get(context).visualQuality = prevTier
                com.nothinglauncher.perf.VisualTier.invalidate()
            }
        } finally {
            BootPrefs.update(context) {
                it.copy(
                    visualBlurEnabled = orig.visualBlurEnabled,
                    animationBlurEnabled = orig.animationBlurEnabled
                )
            }
        }
    }

    @Test
    fun cornerLanguage_updatesRoundedCornerEnforcementScale() {
        val orig = BootPrefs.snapshot.cornerLanguage
        try {
            BootPrefs.update(context) { it.copy(cornerLanguage = BootPrefs.CornerLanguage.CRISP) }
            // NothingApplication registers bootListener synchronously on main thread in Robolectric.
            assertEquals(BootPrefs.CornerLanguage.CRISP.scale, RoundedCornerEnforcement.sCornerRadiusScale, 0.001f)
            BootPrefs.update(context) { it.copy(cornerLanguage = BootPrefs.CornerLanguage.SOFT) }
            assertEquals(BootPrefs.CornerLanguage.SOFT.scale, RoundedCornerEnforcement.sCornerRadiusScale, 0.001f)
        } finally {
            BootPrefs.update(context) { it.copy(cornerLanguage = orig) }
        }
    }

    @Test
    fun lucentContourShader_respectsContourEnabledFlag() {
        val prev = LucentGlassShader.contourEnabled
        try {
            LucentGlassShader.contourEnabled = false
            assertEquals(null, LucentGlassShader.contourShader(200f, 100f, 24f, 0.85f, Color.WHITE, 10f, 12f))
        } finally {
            LucentGlassShader.contourEnabled = prev
        }
    }

    @Test
    fun drawerMenu_containsFoldersRowAndPredictiveBackOverrideExists() {
        val resId = context.resources.getIdentifier("menuDrawerFolders", "id", context.packageName)
        assertTrue("sheet_drawer_menu must expose menuDrawerFolders row", resId != 0)
        assertNotNull(DrawerMenuSheet::class.java)
        assertNotNull(DrawerFoldersSheet::class.java)

        val callbackMethod = NothingLauncher::class.java.getDeclaredMethod("getOnBackAnimationCallback")
        assertTrue(callbackMethod.declaringClass == NothingLauncher::class.java)
        assertNotNull(EssentialSpaceOverlay::class.java.getMethod("scrubBackProgress", Float::class.javaPrimitiveType))
        assertNotNull(EssentialSpaceOverlay::class.java.getMethod("cancelBackScrub"))
        assertTrue(Launcher::class.java.isAssignableFrom(NothingLauncher::class.java))
    }

    @Test
    fun batteryDotsView_usesSystemEventHubInsteadOfDirectReceiver() {
        val srcFields = BatteryDotsView::class.java.declaredFields.map { it.name }
        assertTrue("BatteryDotsView must store batteryUnsub", "batteryUnsub" in srcFields)
        assertFalse("BatteryDotsView must not hold legacy batteryReceiver", "batteryReceiver" in srcFields)
    }
}
