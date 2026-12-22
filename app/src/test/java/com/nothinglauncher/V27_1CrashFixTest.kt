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
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import androidx.test.core.app.ApplicationProvider
import com.android.launcher3.Launcher
import com.android.launcher3.LauncherState
import com.android.launcher3.PagedView
import com.android.launcher3.dagger.LauncherComponentProvider
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.statemanager.StateManager
import com.android.launcher3.widget.LauncherAppWidgetHostView
import com.nothinglauncher.core.LauncherBridge
import com.nothinglauncher.home.NothingLauncher
import com.nothinglauncher.icons.NothingIconLogic
import com.nothinglauncher.widgets.DateTimeWidgetProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
 * Regression tests for the v27 startup crash where R8 inlined `WidgetVisibilityTracker.destroy()`
 * into `Launcher.onDestroy()`, leaving the API 36.1+ visibility tracker active on older releases.
 */
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    shadows = [
        V27_1CrashFixTest.LauncherAppsShadow::class,
        V27_1CrashFixTest.DevicePolicyManagerShadow::class,
    ],
)
class V27_1CrashFixTest {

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
    fun unsupportedWidgetVisibilityTrackerIsDetachedWithoutReflectiveDestroy() {
        // Also exercise the real v27 default NothingIconThemeFactory path during launcher startup.
        val themePref = LauncherComponentProvider.get(context).themePreference
        themePref.setValue(NothingIconLogic.currentThemeValue(context))

        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val controller = Robolectric.buildActivity(NothingLauncher::class.java, home).setup()
        val launcher = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        assertFalse(
            "API 34 AppWidgetHostView must report visibility tracking unsupported",
            launcher.supportsWidgetVisibilityTracking,
        )

        val trackerField = Launcher::class.java.getDeclaredField("mWidgetVisibilityTracker").apply {
            isAccessible = true
        }
        assertNull(
            "mWidgetVisibilityTracker must be nulled out when API 36.1+ methods are absent",
            trackerField.get(launcher),
        )

        val savedField = NothingLauncher::class.java.getDeclaredField("disabledVisibilityTracker").apply {
            isAccessible = true
        }
        val savedTracker = savedField.get(launcher)
        assertNotNull("Original tracker must be stashed for Launcher.onDestroy()", savedTracker)

        val pageListenersField = PagedView::class.java.getDeclaredField("mPageSwitchListeners").apply {
            isAccessible = true
        }
        val pageListeners = pageListenersField.get(launcher.workspace) as List<*>
        assertFalse(
            "Tracker must be unregistered from workspace page switch listeners",
            pageListeners.contains(savedTracker),
        )

        val stateListenersField = StateManager::class.java.getDeclaredField("mListeners").apply {
            isAccessible = true
        }
        val stateListeners = stateListenersField.get(launcher.stateManager) as List<*>
        assertFalse(
            "Tracker must be unregistered from stateManager listeners",
            stateListeners.contains(savedTracker),
        )

        // Attach a tagged widget host view and trigger all paths that used to invoke updateVisibility().
        val widgetView = LauncherAppWidgetHostView(launcher).apply {
            tag = LauncherAppWidgetInfo(1, ComponentName(context, DateTimeWidgetProvider::class.java)).apply {
                screenId = 0
            }
        }
        launcher.appWidgetHolder!!.views.put(1, widgetView)
        launcher.onDragLayerHierarchyChanged()
        launcher.stateManager.goToState(LauncherState.ALL_APPS, false)
        shadowOf(Looper.getMainLooper()).idle()
        launcher.stateManager.goToState(LauncherState.NORMAL, false)
        shadowOf(Looper.getMainLooper()).idle()

        // Destroy must restore the stashed tracker so Launcher.onDestroy() never NPEs.
        controller.pause().stop().destroy()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(
            "mWidgetVisibilityTracker should be restored before super.onDestroy()",
            trackerField.get(launcher) === savedTracker,
        )
    }
}
