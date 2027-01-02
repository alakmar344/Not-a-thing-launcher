/*
 * Derivative override of third_party/aosp/launcher3/src/com/android/launcher3/model/FirstScreenBroadcastHelper.kt.
 * Accepts a nullable `userKeyToSessionMap` so LoaderTask.sendFirstScreenActiveInstallsBroadcast()
 * does not throw NullPointerException on Android 12-14 (API 31-34) when
 * Flags.enableSupportForArchiving() returns false and mInstallingPkgsCached stays null.
 */
package com.android.launcher3.model

import android.content.pm.PackageInstaller.SessionInfo
import android.os.Process
import android.provider.Settings
import androidx.annotation.AnyThread
import androidx.annotation.VisibleForTesting
import androidx.annotation.WorkerThread
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_DESKTOP
import com.android.launcher3.LauncherSettings.Favorites.CONTAINER_HOTSEAT
import com.android.launcher3.model.data.CollectionInfo
import com.android.launcher3.model.data.ItemInfo
import com.android.launcher3.model.data.LauncherAppWidgetInfo
import com.android.launcher3.model.data.WorkspaceItemInfo
import com.android.launcher3.util.Executors
import com.android.launcher3.util.PackageManagerHelper
import com.android.launcher3.util.PackageUserKey
import javax.inject.Inject

/**
 * Helper class to send broadcasts to package installers that have:
 * - Pending Items on first screen
 * - Installed/Archived Items on first screen
 * - Installed/Archived Widgets on every screen
 */
class FirstScreenBroadcastHelper
@Inject
constructor(private val packageManagerHelper: PackageManagerHelper) {

    @WorkerThread
    fun createModelsForFirstScreenBroadcast(
        firstScreenItems: List<ItemInfo>,
        userKeyToSessionMap: Map<PackageUserKey, SessionInfo>?,
        allWidgets: List<ItemInfo>,
        shouldAttachArchivingExtras: Boolean,
    ): List<FirstScreenBroadcastModel> {

        // Treat null session cache (API < 35 with archiving flag off) as empty map.
        val pendingItemInstallerMap: Map<String, Set<String>> =
            createPendingItemsMap(userKeyToSessionMap ?: emptyMap())

        // NT-v2: Skip expensive per-package getAppInstallerPackage() Binder IPC on non-restore boots.
        if (!shouldAttachArchivingExtras && pendingItemInstallerMap.isEmpty()) {
            return emptyList()
        }

        val installingPackages = pendingItemInstallerMap.values.flatten().toSet()

        val installerAppCache = mutableMapOf<String, String?>()
        val installedItemInstallerMap: Map<String, List<ItemInfo>> =
            if (shouldAttachArchivingExtras) {
                createInstalledItemsMap(firstScreenItems, installingPackages, installerAppCache)
            } else {
                emptyMap()
            }

        val allInstalledWidgetsMap: Map<String, List<ItemInfo>> =
            if (shouldAttachArchivingExtras) {
                createInstalledItemsMap(allWidgets, installingPackages, installerAppCache)
            } else {
                emptyMap()
            }

        val allInstallers: Set<String> =
            pendingItemInstallerMap.keys +
                installedItemInstallerMap.keys +
                allInstalledWidgetsMap.keys

        return allInstallers.map { installer ->
            FirstScreenBroadcastModel(
                    installerPackage = installer,
                    shouldAttachArchivingExtras = shouldAttachArchivingExtras,
                )
                .apply {
                    addPendingItems(pendingItemInstallerMap[installer], firstScreenItems)

                    if (shouldAttachArchivingExtras) {
                        addInstalledItems(installer, installedItemInstallerMap)
                        addAllScreenWidgets(installer, allInstalledWidgetsMap)
                    }
                    truncateModelForBroadcast()
                }
        }
    }

    private fun createPendingItemsMap(
        userKeyToSessionMap: Map<PackageUserKey, SessionInfo>
    ): Map<String, Set<String>> {
        val myUser = Process.myUserHandle()
        @Suppress("UNCHECKED_CAST")
        return userKeyToSessionMap.values
            .filter { it.user == myUser && !it.installerPackageName.isNullOrEmpty() }
            .groupBy(
                keySelector = { it.installerPackageName },
                valueTransform = { it.appPackageName },
            )
            .mapValues { it.value.filterNotNull().toSet() } as Map<String, Set<String>>
    }

    private fun createInstalledItemsMap(
        allItems: Iterable<ItemInfo>,
        installingPackages: Set<String>,
        installerAppCache: MutableMap<String, String?>,
    ): Map<String, List<ItemInfo>> {
        @Suppress("UNCHECKED_CAST")
        return allItems
            .sortedBy { it.screenId }
            .groupByTo(mutableMapOf()) {
                getPackageName(it)?.let { pkg ->
                    if (installingPackages.contains(pkg)) {
                        null
                    } else {
                        installerAppCache.getOrPut(pkg) {
                            packageManagerHelper.getAppInstallerPackage(pkg)
                        }
                    }
                }
            }
            .apply { remove(null) } as Map<String, List<ItemInfo>>
    }

    private fun FirstScreenBroadcastModel.addPendingItems(
        installingItems: Set<String>?,
        firstScreenItems: List<ItemInfo>,
    ) {
        if (installingItems == null) return
        for (info in firstScreenItems) {
            addCollectionItems(info, installingItems)
            val packageName = getPackageName(info) ?: continue
            if (!installingItems.contains(packageName)) continue
            when {
                info is LauncherAppWidgetInfo -> pendingWidgetItems.add(packageName)
                info.container == CONTAINER_HOTSEAT -> pendingHotseatItems.add(packageName)
                info.container == CONTAINER_DESKTOP -> pendingWorkspaceItems.add(packageName)
            }
        }
    }

    private fun FirstScreenBroadcastModel.addInstalledItems(
        installer: String,
        installedItemInstallerMap: Map<String, List<ItemInfo>>,
    ) {
        installedItemInstallerMap[installer]?.forEach { info ->
            val packageName: String = getPackageName(info) ?: return@forEach
            when (info.container) {
                CONTAINER_HOTSEAT -> installedHotseatItems.add(packageName)
                CONTAINER_DESKTOP -> installedWorkspaceItems.add(packageName)
            }
        }
    }

    private fun FirstScreenBroadcastModel.addAllScreenWidgets(
        installer: String,
        allInstalledWidgetsMap: Map<String, List<ItemInfo>>,
    ) {
        allInstalledWidgetsMap[installer]?.forEach { widget ->
            val packageName: String = getPackageName(widget) ?: return@forEach
            if (widget.screenId == 0) {
                installedWidgets.add(packageName)
            } else {
                installedWidgets.addLast(packageName)
            }
        }
    }

    private fun FirstScreenBroadcastModel.addCollectionItems(
        info: ItemInfo,
        installingPackages: Set<String>,
    ) {
        if (info !is CollectionInfo) return
        pendingCollectionItems.addAll(
            cloneOnMainThread(info.getAppContents())
                .mapNotNull { getPackageName(it) }
                .filter { installingPackages.contains(it) }
        )
    }

    private fun getPackageName(info: ItemInfo): String? = info.targetComponent?.packageName

    @AnyThread
    private fun cloneOnMainThread(list: List<WorkspaceItemInfo>): List<WorkspaceItemInfo> {
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            return ArrayList(list)
        }
        return try {
            Executors.MAIN_EXECUTOR.submit<ArrayList<WorkspaceItemInfo>> { ArrayList(list) }.get()
        } catch (e: Exception) {
            emptyList()
        }
    }

    companion object {
        @VisibleForTesting const val MAX_BROADCAST_SIZE = 70

        @VisibleForTesting
        fun FirstScreenBroadcastModel.truncateModelForBroadcast() {
            val totalItemCount = getTotalItemCount()
            if (totalItemCount <= MAX_BROADCAST_SIZE) return
            var extraItemCount = totalItemCount - MAX_BROADCAST_SIZE

            fun trimTail(set: MutableSet<String>) {
                val trim = minOf(extraItemCount, set.size)
                if (trim <= 0) return
                val keep = set.size - trim
                val it = set.iterator()
                var idx = 0
                while (it.hasNext()) {
                    it.next()
                    if (idx++ >= keep) it.remove()
                }
                extraItemCount -= trim
            }
            trimTail(pendingCollectionItems)
            trimTail(pendingHotseatItems)
            trimTail(installedHotseatItems)
            trimTail(installedWidgets)
            trimTail(pendingWidgetItems)
            trimTail(pendingWorkspaceItems)
            trimTail(installedWorkspaceItems)
        }

        @JvmField
        val DISABLE_INSTALLED_APPS_BROADCAST =
            Settings.Secure.getUriFor("disable_launcher_broadcast_installed_apps")
    }
}
