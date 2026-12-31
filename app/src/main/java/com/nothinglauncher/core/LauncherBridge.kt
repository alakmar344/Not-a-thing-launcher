package com.nothinglauncher.core

import android.app.Activity
import android.app.AppOpsManager
import android.app.role.RoleManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import androidx.core.app.NotificationManagerCompat
import com.android.launcher3.allapps.search.AllAppsSearchBarController
import com.android.launcher3.allapps.search.AppsSearchContainerLayout
import com.android.launcher3.search.SearchAlgorithm
import com.nothinglauncher.DotFont
import com.nothinglauncher.DotGridDrawable
import com.nothinglauncher.HardwareControlRepository
import com.nothinglauncher.IconFactory
import com.nothinglauncher.MediaSessionRepository
import com.nothinglauncher.NotificationDigestRepository
import com.nothinglauncher.drawer.AppCategorizer
import com.nothinglauncher.icons.IconPackManager
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Single explicit bridge between unmodified AOSP Launcher3 (`:launcher3`) and the upper
 * Not a Thing product layer (`com.nothinglauncher`).
 *
 * Isolates:
 * - Ref-counted media session host lifecycle so `NothingLauncher.onStop()` never disconnects
 *   `DeskHudActivity` or `NothingDreamService`.
 * - Shared platform capability probes (`hasNotificationAccess`, `hasUsageAccess`, `isDefaultHome`).
 * - Global app launch interception so Mindful Pause protects launches from every surface
 *   (including Essential Space Notification Digest and Quick Shortcuts).
 * - Additive view listener chains so we never silently overwrite AOSP's own listeners.
 * - Reflection boundaries (`mSearchBarController`, `AppWidgetProviderInfo.providerInfo`).
 */
object LauncherBridge {

    fun interface LaunchInterceptor {
        /** Returns `true` if the launch was intercepted (e.g. Mindful Pause sheet shown). */
        fun intercept(context: Context, packageName: String, proceed: () -> Unit): Boolean
    }

    private val mediaHosts = LinkedHashSet<String>()
    private val mediaLock = Any()

    @Volatile
    private var launchInterceptor: LaunchInterceptor? = null

    fun setLaunchInterceptor(interceptor: LaunchInterceptor?) {
        launchInterceptor = interceptor
    }

    fun maybeInterceptLaunch(context: Context, packageName: String, proceed: () -> Unit): Boolean {
        val interceptor = launchInterceptor ?: return false
        return try {
            interceptor.intercept(context, packageName, proceed)
        } catch (_: Throwable) {
            false
        }
    }

    // --- Ref-counted MediaSession host lifecycle ---

    fun attachMediaHost(hostId: String, context: Context) {
        val shouldStart: Boolean
        synchronized(mediaLock) {
            shouldStart = mediaHosts.isEmpty()
            mediaHosts.add(hostId)
        }
        val app = context.applicationContext ?: context
        if (shouldStart) {
            MediaSessionRepository.start(app)
        } else {
            MediaSessionRepository.resume(app)
        }
    }

    fun detachMediaHost(hostId: String) {
        val shouldPause: Boolean
        synchronized(mediaLock) {
            mediaHosts.remove(hostId)
            shouldPause = mediaHosts.isEmpty()
        }
        if (shouldPause) {
            MediaSessionRepository.pause()
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun activeMediaHostCount(): Int = synchronized(mediaLock) { mediaHosts.size }

    @androidx.annotation.VisibleForTesting
    internal fun resetMediaHostsForTests() = synchronized(mediaLock) { mediaHosts.clear() }

    // --- Unified platform capability checks ---

    fun hasNotificationAccess(context: Context): Boolean = try {
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    } catch (_: Throwable) {
        false
    }

    @Suppress("DEPRECATION")
    fun hasUsageAccess(context: Context): Boolean = try {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (_: Throwable) {
        false
    }

    fun isDefaultHome(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = context.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME)) {
                    return rm.isRoleHeld(RoleManager.ROLE_HOME)
                }
            }
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            val info = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
            info?.activityInfo?.packageName == context.packageName
        } catch (_: Throwable) {
            false
        }
    }

    fun promptDefaultHome(activity: Activity, requestCode: Int = 1001) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val rm = activity.getSystemService(RoleManager::class.java)
                if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
                    @Suppress("DEPRECATION")
                    activity.startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_HOME), requestCode)
                    return
                }
            }
            activity.startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (_: Throwable) {
            try {
                activity.startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Throwable) {
            }
        }
    }

    // --- Additive view listener chaining (never overwrites Launcher3's own listeners) ---

    private val SCROLL_TAG = com.nothinglauncher.R.id.nt_bridge_scroll_chain
    private val HIERARCHY_TAG = com.nothinglauncher.R.id.nt_bridge_hierarchy_chain

    private class ScrollChain : View.OnScrollChangeListener {
        val listeners = CopyOnWriteArrayList<View.OnScrollChangeListener>()
        override fun onScrollChange(v: View?, scrollX: Int, scrollY: Int, oldScrollX: Int, oldScrollY: Int) {
            for (l in listeners) l.onScrollChange(v, scrollX, scrollY, oldScrollX, oldScrollY)
        }
    }

    fun addScrollListener(view: View, listener: View.OnScrollChangeListener): () -> Unit {
        val chain = (view.getTag(SCROLL_TAG) as? ScrollChain) ?: ScrollChain().also {
            view.setTag(SCROLL_TAG, it)
            view.setOnScrollChangeListener(it)
        }
        chain.listeners.add(listener)
        return { chain.listeners.remove(listener) }
    }

    private class HierarchyChain : ViewGroup.OnHierarchyChangeListener {
        val listeners = CopyOnWriteArrayList<ViewGroup.OnHierarchyChangeListener>()
        override fun onChildViewAdded(parent: View?, child: View?) {
            for (l in listeners) l.onChildViewAdded(parent, child)
        }

        override fun onChildViewRemoved(parent: View?, child: View?) {
            for (l in listeners) l.onChildViewRemoved(parent, child)
        }
    }

    fun addHierarchyListener(viewGroup: ViewGroup, listener: ViewGroup.OnHierarchyChangeListener): () -> Unit {
        val chain = (viewGroup.getTag(HIERARCHY_TAG) as? HierarchyChain) ?: HierarchyChain().also {
            viewGroup.setTag(HIERARCHY_TAG, it)
            viewGroup.setOnHierarchyChangeListener(it)
        }
        chain.listeners.add(listener)
        return { chain.listeners.remove(listener) }
    }

    // --- Isolated reflection seams ---

    private val searchControllerField by lazy(LazyThreadSafetyMode.PUBLICATION) {
        try {
            AppsSearchContainerLayout::class.java.getDeclaredField("mSearchBarController").apply {
                isAccessible = true
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun readSearchBarController(layout: AppsSearchContainerLayout): AllAppsSearchBarController? = try {
        searchControllerField?.get(layout) as? AllAppsSearchBarController
    } catch (_: Throwable) {
        null
    }

    private val searchAlgorithmField by lazy(LazyThreadSafetyMode.PUBLICATION) {
        try {
            AllAppsSearchBarController::class.java.getDeclaredField("mSearchAlgorithm").apply {
                isAccessible = true
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun installSearchAlgorithm(
        layout: AppsSearchContainerLayout,
        algorithm: SearchAlgorithm<*>
    ): Boolean {
        val controller = readSearchBarController(layout) ?: return false
        val field = searchAlgorithmField
        if (field != null) {
            try {
                field.set(controller, algorithm)
                return true
            } catch (_: Throwable) {
            }
        }
        return try {
            // Fallback: avoid leaving duplicate TextWatcher/EditorAction listeners attached.
            layout.removeTextChangedListener(controller)
            @Suppress("UNCHECKED_CAST")
            controller.initialize(
                algorithm as SearchAlgorithm<com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem>,
                layout,
                com.android.launcher3.views.ActivityContext.lookupContext(layout.context),
                layout
            )
            true
        } catch (_: Throwable) {
            false
        }
    }

    private val providerInfoField by lazy(LazyThreadSafetyMode.PUBLICATION) {
        try {
            AppWidgetProviderInfo::class.java.getDeclaredField("providerInfo").apply {
                isAccessible = true
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun installProviderInfo(info: AppWidgetProviderInfo, provider: ComponentName, ai: ActivityInfo): Boolean {
        info.provider = provider
        return try {
            providerInfoField?.set(info, ai)
            true
        } catch (_: Throwable) {
            false
        }
    }

    // --- Unified memory trim coordinator ---

    fun trimCaches(level: Int, releaseLow: Boolean, releaseDeep: Boolean) {
        if (releaseLow) {
            DotFont.clearCache()
            DotGridDrawable.clearTileCache()
            IconFactory.trimMemory(level)
            TactileEngine.trimMemory()
        }
        if (releaseDeep) {
            AppCategorizer.clearCache()
            IconPackManager.clearCache()
            NotificationDigestRepository.trimCaches()
            HardwareControlRepository.clearCaches()
            MediaSessionRepository.trimCaches()
            com.nothinglauncher.widgets.CollectorWidget.invalidateCache()
        }
    }
}
