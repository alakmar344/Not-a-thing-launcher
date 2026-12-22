package com.nothinglauncher

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageInstaller
import android.content.pm.ShortcutInfo
import android.graphics.Color
import android.graphics.Path
import android.graphics.Region
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.InsetDrawable
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.LauncherSettings
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.uioverrides.plugins.NothingPluginManagerWrapper
import com.android.launcher3.widget.LauncherAppWidgetHostView
import com.android.launcher3.widget.LauncherAppWidgetProviderInfo
import com.android.launcher3.widget.LauncherWidgetHolder
import com.android.launcher3.widget.NothingWidgetHolder
import com.android.launcher3.widget.PendingAppWidgetHostView
import com.android.launcher3.widget.custom.CustomWidgetManager
import com.nothinglauncher.core.LauncherBridge
import com.nothinglauncher.home.NothingLauncher
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.widgets.BatteryCalendarWidget
import com.nothinglauncher.widgets.ClockWidget
import com.nothinglauncher.widgets.DateTimeWidgetProvider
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
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowDevicePolicyManager
import org.robolectric.shadows.ShadowLauncherApps

/**
 * Regression tests for v27.1.1:
 * - Custom widgets survive AOSP 16's bindInflatedItems() -> attachViewToHostAndGetAttachedView()
 *   path both before and after AppWidgetHost.startListening() completes (never replaced by
 *   PendingAppWidgetHostView or "Can't load widget").
 * - Real system widgets preserve tags on deferred placeholders so PendingAppWidgetHostView.reInflate()
 *   does not abort silently after reboot.
 * - NothingPluginManagerWrapper recovers cleanly if AppWidgetManager returned empty during boot.
 * - OpticalShapes builds a symmetric G2-continuous squircle path distinct from squares & circles.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    shadows = [
        V27_1_1WidgetAndSquircleTest.LauncherAppsShadow::class,
        V27_1_1WidgetAndSquircleTest.DevicePolicyManagerShadow::class,
    ],
)
class V27_1_1WidgetAndSquircleTest {

    @Implements(LauncherApps::class)
    class LauncherAppsShadow : ShadowLauncherApps() {
        @Implementation
        override fun getAllPackageInstallerSessions(): List<PackageInstaller.SessionInfo> = emptyList()

        @Implementation
        override fun getShortcuts(query: LauncherApps.ShortcutQuery, user: UserHandle): List<ShortcutInfo> = emptyList()

        @Implementation
        override fun registerPackageInstallerSessionCallback(
            executor: java.util.concurrent.Executor,
            callback: PackageInstaller.SessionCallback,
        ) {}

        @Implementation
        override fun unregisterPackageInstallerSessionCallback(
            callback: PackageInstaller.SessionCallback,
        ) {}
    }

    @Implements(android.app.admin.DevicePolicyManager::class)
    class DevicePolicyManagerShadow : ShadowDevicePolicyManager() {
        @Implementation
        fun getManagedSubscriptionsPolicy(): android.app.admin.ManagedSubscriptionsPolicy =
            android.app.admin.ManagedSubscriptionsPolicy(
                android.app.admin.ManagedSubscriptionsPolicy.TYPE_ALL_PERSONAL_SUBSCRIPTIONS,
            )
    }

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        NothingIconLogic.registerThemeBridge()
        registerTestProvider()
        IconFactory.clearCache()
    }

    private fun registerTestProvider() {
        val provider = AppWidgetProviderInfo().apply {
            @Suppress("DEPRECATION")
            label = "Date & time"
            minWidth = 180
            minHeight = 80
            resizeMode = AppWidgetProviderInfo.RESIZE_BOTH
            LauncherBridge.installProviderInfo(
                this,
                ComponentName(context, DateTimeWidgetProvider::class.java),
                ActivityInfo().apply {
                    packageName = context.packageName
                    name = DateTimeWidgetProvider::class.java.name
                    applicationInfo = context.applicationInfo
                },
            )
        }
        shadowOf(AppWidgetManager.getInstance(context)).apply {
            addInstalledProvider(provider)
            addInstalledProvidersForProfile(Process.myUserHandle(), provider)
        }
    }

    @Test
    fun customWidgetsSurviveBindInflatedItemsBeforeAndAfterStartListening() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val controller = Robolectric.buildActivity(NothingLauncher::class.java, home).setup()
        val launcher = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        val holder = launcher.appWidgetHolder!!
        assertTrue("Dagger must bind NothingWidgetHolder", holder is NothingWidgetHolder)

        val customManager = CustomWidgetManager.INSTANCE.get(launcher)
        NothingPluginManagerWrapper.tryReconnect(launcher)
        val clockCn = ComponentName(
            launcher.packageName,
            LauncherAppWidgetProviderInfo.CLS_CUSTOM_WIDGET_PREFIX + ClockWidget::class.java.name,
        )
        val batCn = ComponentName(
            launcher.packageName,
            LauncherAppWidgetProviderInfo.CLS_CUSTOM_WIDGET_PREFIX + BatteryCalendarWidget::class.java.name,
        )
        val clockInfo = customManager.getWidgetProvider(clockCn)!!
        val batInfo = customManager.getWidgetProvider(batCn)!!
        assertTrue(clockInfo.isCustomWidget)
        assertEquals(R.mipmap.ic_launcher, clockInfo.icon)

        val flagsField = LauncherWidgetHolder::class.java.getDeclaredField("mFlags").apply {
            isAccessible = true
        }
        val flags = flagsField.get(holder) as java.util.concurrent.atomic.AtomicInteger

        // Bind onto a dedicated empty workspace screen so placeDefaultTiles() on screen 0 never collides.
        val testScreenId = 99
        launcher.workspace.insertNewWorkspaceScreen(testScreenId)

        // Simulate both cold boot (FLAG_LISTENING == 0) and live runtime (FLAG_LISTENING == 1).
        for (listening in listOf(false, true)) {
            flags.set(if (listening) 15 else 14)

            val clockView = holder.createView(-100, clockInfo) as LauncherAppWidgetHostView
            val batView = holder.createView(-101, batInfo) as LauncherAppWidgetHostView
            assertTrue("ClockWidget should inflate children", clockView.childCount > 0)
            assertTrue("BatteryCalendarWidget should inflate children", batView.childCount > 0)

            val clockItem = LauncherAppWidgetInfo(-100, clockCn).apply {
                itemType = LauncherSettings.Favorites.ITEM_TYPE_CUSTOM_APPWIDGET
                container = LauncherSettings.Favorites.CONTAINER_DESKTOP
                screenId = testScreenId
                cellX = 0
                cellY = 0
                spanX = 4
                spanY = 2
            }
            val batItem = LauncherAppWidgetInfo(-101, batCn).apply {
                itemType = LauncherSettings.Favorites.ITEM_TYPE_CUSTOM_APPWIDGET
                container = LauncherSettings.Favorites.CONTAINER_DESKTOP
                screenId = testScreenId
                cellX = 0
                cellY = 2
                spanX = 4
                spanY = 2
            }
            clockView.tag = clockItem
            batView.tag = batItem

            val attachedClock = holder.attachViewToHostAndGetAttachedView(clockView)
            val attachedBat = holder.attachViewToHostAndGetAttachedView(batView)

            assertSame("listening=$listening: ClockWidget must stay untouched", clockView, attachedClock)
            assertSame("listening=$listening: BatteryCalendarWidget must stay untouched", batView, attachedBat)
            assertFalse(attachedClock is PendingAppWidgetHostView)
            assertFalse(attachedBat is PendingAppWidgetHostView)
            assertTrue(attachedClock.childCount > 0)
            assertTrue(attachedBat.childCount > 0)
            assertFalse(containsErrorText(attachedClock))
            assertFalse(containsErrorText(attachedBat))

            val pairs = listOf<android.util.Pair<ItemInfo, View>>(
                android.util.Pair.create(clockItem, clockView),
                android.util.Pair.create(batItem, batView),
            )
            launcher.bindInflatedItems(pairs, null)
            shadowOf(Looper.getMainLooper()).idle()

            assertNotNull("ClockWidget must stay attached to workspace", clockView.parent)
            assertNotNull("BatteryCalendarWidget must stay attached to workspace", batView.parent)
            assertFalse("ClockWidget must never render error view", containsErrorText(clockView))
            assertFalse("BatteryCalendarWidget must never render error view", containsErrorText(batView))

            launcher.workspace.removeWorkspaceItem(clockView)
            launcher.workspace.removeWorkspaceItem(batView)
        }

        controller.pause().stop().destroy()
    }

    @Test
    fun deferredRealWidgetPreservesTagAcrossRecycle() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val controller = Robolectric.buildActivity(NothingLauncher::class.java, home).setup()
        val launcher = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        val holder = launcher.appWidgetHolder!!
        val flagsField = LauncherWidgetHolder::class.java.getDeclaredField("mFlags").apply {
            isAccessible = true
        }
        val flags = flagsField.get(holder) as java.util.concurrent.atomic.AtomicInteger
        flags.set(14) // FLAG_LISTENING == 0

        val provider = AppWidgetManager.getInstance(launcher)
            .getInstalledProvidersForProfile(Process.myUserHandle())
            .first()
        val lInfo = LauncherAppWidgetProviderInfo.fromProviderInfo(launcher, provider)
        val realItem = LauncherAppWidgetInfo(42, provider.provider).apply {
            container = LauncherSettings.Favorites.CONTAINER_DESKTOP
            screenId = 0
            spanX = 3
            spanY = 1
        }
        val original = LauncherAppWidgetHostView(launcher).apply {
            setAppWidget(42, lInfo)
            tag = realItem
            isFocusable = true
        }

        val attached = holder.attachViewToHostAndGetAttachedView(original)
        assertTrue("Expected deferred PendingAppWidgetHostView while not listening", attached is PendingAppWidgetHostView)
        assertSame("Deferred placeholder must preserve LauncherAppWidgetInfo tag for reInflate()", realItem, attached.tag)

        controller.pause().stop().destroy()
    }

    @Test
    fun pluginManagerRecoversAfterEmptyProviderWindowWithoutDuplicates() {
        val wrapper = NothingPluginManagerWrapper(context)
        val connected = mutableListOf<String>()
        val listener = object : com.android.systemui.plugins.PluginListener<com.android.systemui.plugins.CustomWidgetPlugin> {
            override fun onPluginConnected(
                plugin: com.android.systemui.plugins.CustomWidgetPlugin,
                pluginContext: Context,
            ) {
                connected += plugin.javaClass.name
            }
        }
        val expectedCount = context.resources.getStringArray(R.array.custom_widget_providers).size

        // Initial register with empty provider list simulates early cold boot.
        val awmShadow = shadowOf(AppWidgetManager.getInstance(context))
        val emptyProviders = emptyList<AppWidgetProviderInfo>()
        try {
            val field = awmShadow.javaClass.getDeclaredField("installedProvidersForProfile").apply {
                isAccessible = true
            }
            val multimap = field.get(awmShadow)!!
            val replaceValues = multimap.javaClass.methods.first {
                it.name == "replaceValues" && it.parameterCount == 2
            }
            val saved = AppWidgetManager.getInstance(context)
                .getInstalledProvidersForProfile(Process.myUserHandle())
                .toList()
            replaceValues.invoke(multimap, Process.myUserHandle(), emptyProviders)

            wrapper.addPluginListener(listener, com.android.systemui.plugins.CustomWidgetPlugin::class.java, true)
            assertEquals("No plugins should connect while AppWidgetManager is empty", 0, connected.size)

            replaceValues.invoke(multimap, Process.myUserHandle(), saved)
        } catch (_: ReflectiveOperationException) {
            wrapper.addPluginListener(listener, com.android.systemui.plugins.CustomWidgetPlugin::class.java, true)
        }

        wrapper.ensurePluginsConnected()
        assertEquals("All custom widgets must connect once providers appear", expectedCount, connected.size)

        // Calling reconnect again must never duplicate entries.
        wrapper.ensurePluginsConnected()
        assertEquals("Reconnect must be idempotent", expectedCount, connected.size)
        assertEquals(expectedCount, connected.toSet().size)
    }

    @Test
    @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
    fun opticalSquircleIsSymmetricContinuousAndDistinctFromSquareAndCircle() {
        val path = Path()
        OpticalShapes.buildSquirclePath(path, 0f, 0f, 100f, 100f)
        assertFalse(path.isEmpty)

        val clip = Region(0, 0, 100, 100)
        val region = Region().apply { setPath(path, clip) }

        // Straight crown center is inside
        assertTrue(region.contains(50, 2))
        assertTrue(region.contains(50, 98))
        assertTrue(region.contains(2, 50))
        assertTrue(region.contains(98, 50))

        // Extreme outer corner is outside (not a sharp square)
        assertFalse(region.contains(2, 2))
        assertFalse(region.contains(98, 2))
        assertFalse(region.contains(2, 98))
        assertFalse(region.contains(98, 98))

        // Inner corner (12, 12) lies inside the continuous squircle yet outside a circle of r=50
        assertTrue(region.contains(12, 12))
        assertTrue(region.contains(88, 12))
        assertTrue(region.contains(12, 88))
        assertTrue(region.contains(88, 88))
        val dx = 12f - 50f
        val dy = 12f - 50f
        assertTrue("Inner corner must be outside inscribed circle", dx * dx + dy * dy > 50f * 50f)

        // Confirm IconFactory renders all 4 styles x 2 shapes cleanly with transparent outer corners.
        val layers = IconFactory.Layers(
            ColorDrawable(Color.rgb(45, 110, 220)),
            InsetDrawable(ColorDrawable(Color.WHITE), 0.28f),
            null,
        )
        for (style in NothingPrefs.IconStyle.entries) {
            for (shape in NothingPrefs.IconShape.entries) {
                val bmp = (IconFactory.renderLayers(context.resources, layers, style, 128, shape) as BitmapDrawable).bitmap
                assertEquals(128, bmp.width)
                assertEquals(128, bmp.height)
                assertEquals(
                    "Outer corner pixel must remain transparent for $style/$shape",
                    0,
                    Color.alpha(bmp.getPixel(1, 1)),
                )
            }
        }
    }

    private fun containsErrorText(view: View): Boolean {
        if (view is TextView && view.text?.toString()?.contains("Can't load widget", ignoreCase = true) == true) {
            return true
        }
        if (view is android.view.ViewGroup) {
            for (i in 0 until view.childCount) {
                if (containsErrorText(view.getChildAt(i))) return true
            }
        }
        return false
    }
}
