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
    fun redesignedDrawerHeaderExposesSegmentedModeBarAndUtilityDiscs() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val header = LayoutInflater.from(themed).inflate(R.layout.nt_drawer_header, null) as DrawerHeader
        assertNotNull(header.findViewById<View>(R.id.drawerModeBar))
        assertNotNull(header.findViewById<TextView>(R.id.drawerModeGrid))
        assertNotNull(header.findViewById<TextView>(R.id.drawerModeList))
        assertNotNull(header.findViewById<TextView>(R.id.drawerModeGroups))
        assertNotNull(header.findViewById<View>(R.id.drawerVault))
        assertNotNull(header.findViewById<View>(R.id.drawerSettings))
        val listRow = LayoutInflater.from(themed).inflate(R.layout.item_drawer_list_app, null)
        assertNotNull(listRow.findViewById<View>(R.id.listAppDivider))
    }

    @Test
    fun defaultWidgetsHaveBatteryEyebrowAndNonDuplicateCalendarWeekBadge() {
        val themed = ContextThemeWrapper(context, R.style.NtTheme_Backdrop_Dark)
        val batCalRoot = BatteryCalendarWidget(themed).createView(AppWidgetHostView(themed))
        val batLabel = batCalRoot.findViewById<TextView>(R.id.batteryLabel)
        assertNotNull("Battery tile must have matching eyebrow label", batLabel)
        assertEquals("Battery", batLabel.text.toString())

        val calPill = batCalRoot.findViewById<TextView>(R.id.calWeekdayPill).text.toString()
        val calDay = batCalRoot.findViewById<TextView>(R.id.calWeekday).text.toString()
        assertTrue("Calendar top badge should show ISO week (e.g. W52), got: $calPill", calPill.startsWith("W"))
        assertNotEquals(calPill.lowercase(), calDay.take(calPill.length).lowercase())

        val clockRoot = ClockWidget(themed).createView(AppWidgetHostView(themed))
        val clockDate = clockRoot.findViewById<TextView>(R.id.clockDate)
        val liveDot = clockRoot.findViewById<View>(R.id.liveDot)
        assertTrue(clockDate.text.isNotEmpty())
        assertEquals(View.VISIBLE, liveDot.visibility)
    }
}
