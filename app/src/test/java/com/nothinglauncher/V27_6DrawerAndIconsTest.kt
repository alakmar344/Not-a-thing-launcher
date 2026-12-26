package com.nothinglauncher

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.BubbleTextView
import com.android.launcher3.graphics.NothingIconThemeFactory
import com.android.launcher3.icons.BaseIconFactory
import com.android.launcher3.icons.BitmapInfo
import com.android.launcher3.icons.IconShape
import com.android.launcher3.icons.ThemedBitmap
import com.nothinglauncher.drawer.DrawerHeader
import com.nothinglauncher.home.NothingLauncher
import com.nothinglauncher.icons.NothingBubbleTextView
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.widgets.BatteryCalendarWidget
import com.nothinglauncher.widgets.ClockWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/**
 * Regression suite for v27.6:
 * - Full App Drawer icon shape and Ink/Glass/Matrix/Pure parity via NothingBubbleTextView
 * - Synthetic legacy adaptive wrapper unwrapping in IconFactory
 * - Redesigned App Drawer segmented header & search capsule layout contracts
 * - Default Home Screen widget masthead & non-duplicate calendar weekday badge
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    shadows = [
        LauncherRuntimeTest.LauncherAppsShadow::class,
        LauncherRuntimeTest.DevicePolicyManagerShadow::class,
    ],
)
@LooperMode(LooperMode.Mode.PAUSED)
class V27_6DrawerAndIconsTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        NothingIconLogic.registerThemeBridge()
    }

    @Test
    fun allAppsIconLayoutsUseNothingBubbleTextViewAndPassThemedFlag() {
        val launcher = Robolectric.buildActivity(NothingLauncher::class.java).setup().get()
        val layouts = listOf(
            R.layout.all_apps_icon,
            R.layout.all_apps_icon_twoline,
            R.layout.all_apps_prediction_row_icon,
        )
        for (resId in layouts) {
            val view = LayoutInflater.from(launcher).inflate(resId, null)
            assertTrue("Expected NothingBubbleTextView in layout $resId", view is NothingBubbleTextView)
            val btv = view as BubbleTextView
            val info = com.android.launcher3.model.data.AppInfo().apply {
                bitmap = BitmapInfo.of(Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888), Color.BLUE, IconShape.EMPTY)
            }
            val flags = btv.getIconCreationFlagsForInfo(info)
            assertTrue(
                "Drawer BubbleTextView must pass FLAG_THEMED so Ink/Glass/Matrix/Squircle apply in App Drawer",
                (flags and BitmapInfo.FLAG_THEMED) != 0
            )
        }
    }

    @Test
    fun iconFactoryUnwrapsSyntheticLegacyAdaptiveWrappers() {
        val rawBmp = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val inner = BitmapDrawable(context.resources, rawBmp)
        val synthetic = AdaptiveIconDrawable(ColorDrawable(Color.WHITE), InsetDrawable(inner, 0.25f))
        assertSame("Synthetic wrapper should unwrap to original drawable", inner, IconFactory.unwrapSyntheticAdaptive(synthetic))

        val nativeAdaptive = AdaptiveIconDrawable(ColorDrawable(Color.BLUE), ColorDrawable(Color.GREEN))
        assertSame("Native colored adaptive icon must stay intact", nativeAdaptive, IconFactory.unwrapSyntheticAdaptive(nativeAdaptive))
    }

    @Test
    fun nothingIconLogicResolvesThemedDrawableForListAndRecents() {
        NothingPrefs.get(context).iconStyle = NothingPrefs.IconStyle.MONO
        val raw = BitmapInfo.of(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), Color.BLUE, IconShape.EMPTY)
        assertFalse(NothingIconLogic.hasThemedBitmap(raw))

        val factory = BaseIconFactory(context, 480, 64)
        val adaptive = AdaptiveIconDrawable(ColorDrawable(Color.RED), ColorDrawable(Color.WHITE))
        val controller = NothingIconThemeFactory(context).createController("v2-mono-squircle-dark")!!
        val themedBmp = controller.createThemedBitmap(adaptive, raw, factory, null)
        assertTrue(themedBmp !== ThemedBitmap.NOT_SUPPORTED)

        val themedInfo = raw.copy(themedBitmap = themedBmp)
        assertTrue(NothingIconLogic.hasThemedBitmap(themedInfo))
        val drawable = NothingIconLogic.drawableForInfo(context, themedInfo)
        assertNotNull(drawable)
        assertTrue("Expected FastBitmapDrawable for themed BitmapInfo", drawable is com.android.launcher3.icons.FastBitmapDrawable)
    }

    @Test
    fun v28DrawerMenuAndSmartClusterLayoutsExposeExpectedControls() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val header = LayoutInflater.from(themed).inflate(R.layout.nt_drawer_header, null) as DrawerHeader
        assertNotNull(header.findViewById<View>(R.id.drawerGrabber))

        val menu = LayoutInflater.from(themed).inflate(R.layout.sheet_drawer_menu, null)
        com.nothinglauncher.drawer.DrawerMenuSheet.bind(menu, visibleAppCount = 48)
        assertNotNull(menu.findViewById<View>(R.id.drawerMenuModeBar))
        assertNotNull(menu.findViewById<TextView>(R.id.menuModeGrid))
        assertNotNull(menu.findViewById<TextView>(R.id.menuModeSmart))
        assertNotNull(menu.findViewById<TextView>(R.id.menuModeList))
        assertNotNull(menu.findViewById<View>(R.id.menuHiddenVault))
        assertNotNull(menu.findViewById<View>(R.id.menuLauncherSettings))
        assertEquals("48 apps", menu.findViewById<TextView>(R.id.menuAppCount).text.toString())

        val frequentRow = LayoutInflater.from(themed).inflate(R.layout.item_drawer_frequent_row, null)
        assertNotNull(frequentRow.findViewById<View>(R.id.frequentIconsRow))
        assertNotNull(frequentRow.findViewById<View>(R.id.frequentDivider))

        val clusterPair = LayoutInflater.from(themed).inflate(R.layout.item_drawer_cluster_pair, null)
        assertNotNull(clusterPair.findViewById<View>(R.id.clusterLeftCard))
        assertNotNull(clusterPair.findViewById<View>(R.id.clusterRightMiniQuad))

        val listRow = LayoutInflater.from(themed).inflate(R.layout.item_drawer_list_app, null)
        assertNotNull(listRow.findViewById<View>(R.id.listAppDivider))
    }

    @Test
    fun framelessHeroDefaultAndBoxedBatteryCalendarStayIntact() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val prefs = NothingPrefs.get(context)
        val prev = prefs.clockFrameless
        try {
            prefs.clockFrameless = true
            val heroRoot = ClockWidget(themed).createView(AppWidgetHostView(themed))
            assertNotNull("Frameless hero clock must render by default", heroRoot.findViewById<TextView>(R.id.heroClock))
            assertTrue(heroRoot.findViewById<TextView>(R.id.heroDate).text.toString().contains("· W"))
            assertEquals(View.VISIBLE, heroRoot.findViewById<View>(R.id.heroAccentDot).visibility)

            val batCalRoot = BatteryCalendarWidget(themed).createView(AppWidgetHostView(themed))
            val batLabel = batCalRoot.findViewById<TextView>(R.id.batteryLabel)
            assertEquals("Battery", batLabel.text.toString())
            val calPill = batCalRoot.findViewById<TextView>(R.id.calWeekdayPill).text.toString()
            val calDay = batCalRoot.findViewById<TextView>(R.id.calWeekday).text.toString()
            assertTrue("Calendar top badge should show ISO week (e.g. W52), got: $calPill", calPill.startsWith("W"))
            assertNotEquals(calPill.lowercase(), calDay.take(calPill.length).lowercase())
        } finally {
            prefs.clockFrameless = prev
        }
    }
}
