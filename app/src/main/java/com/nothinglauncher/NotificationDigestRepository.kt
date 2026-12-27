package com.nothinglauncher

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import com.android.launcher3.dagger.LauncherComponentProvider
import com.android.launcher3.dot.DotInfo
import com.android.launcher3.util.Executors
import com.android.launcher3.util.PackageUserKey
import com.android.launcher3.util.SafeCloseable
import java.util.concurrent.CopyOnWriteArraySet

/**
 * On-device Notification Digest powered directly by Launcher3's [com.android.launcher3.notification.NotificationRepository]
 * (zero network, zero background services). Summarizes active notifications by app inside `-1`
 * Essential Space and StandBy Dream mode.
 */
object NotificationDigestRepository {

    data class DigestEntry(
        val key: String,
        val packageName: String,
        val appLabel: String,
        val title: String,
        val text: String,
        val postTime: Long,
        val isPriority: Boolean,
        val countInPkg: Int,
        val contentIntent: PendingIntent?
    )

    data class Snapshot(
        val permissionGranted: Boolean,
        val totalCount: Int,
        val priorityCount: Int,
        val entries: List<DigestEntry>
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<(Snapshot) -> Unit>()
    private val stateLock = Any()
    private val WHITESPACE_RE = Regex("[\\r\\n\\t]+")
    private val appLabelCache = java.util.concurrent.ConcurrentHashMap<String, String>()

    fun trimCaches() {
        appLabelCache.clear()
    }

    @Volatile
    private var latestSnapshot: Snapshot = Snapshot(
        permissionGranted = false,
        totalCount = 0,
        priorityCount = 0,
        entries = emptyList()
    )

    @Volatile
    private var attachedContext: Context? = null

    @Volatile
    private var attachedToAosp = false

    @Volatile
    private var repoSubscription: SafeCloseable? = null

    private val snapshotGen = java.util.concurrent.atomic.AtomicLong(0L)

    private fun refreshFromRepository(ctx: Context) {
        val gen = snapshotGen.incrementAndGet()
        if (!hasAccess(ctx)) {
            detachOnRevoke()
            return
        }
        val repoMap = try {
            LauncherComponentProvider.get(ctx).notificationRepository.packageUserToDotInfos
        } catch (_: Throwable) {
            emptyMap()
        }
        val (snap, pkgCounts) = summarizeDotMapWithCounts(ctx, repoMap)
        val committed = synchronized(stateLock) {
            if (gen != snapshotGen.get() || listeners.isEmpty()) return
            latestSnapshot = snap
            latestPkgCounts = pkgCounts
            snap
        }
        notifyListeners(committed)
    }

    private fun summarizeDotMapWithCounts(
        context: Context,
        dots: Map<PackageUserKey, DotInfo>
    ): Pair<Snapshot, Map<String, Pair<Int, Int>>> {
        if (!hasAccess(context)) return Snapshot(false, 0, 0, emptyList()) to emptyMap()
        val pm = context.packageManager
        val selfPkg = context.packageName
        val hiddenPkgs = NothingPrefs.get(context).hiddenPackages
        val now = System.currentTimeMillis()
        val entries = ArrayList<DigestEntry>()
        val pkgCounts = HashMap<String, Pair<Int, Int>>()
        var total = 0
        for ((pkgUser, info) in dots) {
            val pkg = pkgUser.mPackageName ?: continue
            if (pkg == selfPkg || pkg == "android" || pkg == "com.android.systemui" || pkg in hiddenPkgs) {
                continue
            }
            val count = info.notificationCount
            if (count <= 0) continue
            total += count
            val prev = pkgCounts[pkg]
            pkgCounts[pkg] = ((prev?.first ?: 0) + count) to (prev?.second ?: 0)
            val label = appLabelCache[pkg] ?: try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Throwable) {
                pkg.substringAfterLast('.')
            }.let { sanitizeText(it, 64) }
                .ifEmpty { pkg.substringAfterLast('.').take(64) }
                .also { if (appLabelCache.size < 256) appLabelCache[pkg] = it }
            entries += DigestEntry(
                key = "$pkg:${pkgUser.mUser}",
                packageName = pkg,
                appLabel = label,
                title = label,
                text = if (count == 1) "1 notification" else "$count notifications",
                postTime = now,
                isPriority = false,
                countInPkg = count,
                contentIntent = null
            )
        }
        entries.sortByDescending { it.countInPkg }
        return Snapshot(
            permissionGranted = true,
            totalCount = total,
            priorityCount = 0,
            entries = entries.take(5)
        ) to pkgCounts
    }

    private fun attachRepoIfNeeded(ctx: Context) {
        val appCtx = ctx.applicationContext ?: ctx
        val shouldAttach = synchronized(stateLock) {
            attachedContext = appCtx
            if (attachedToAosp) false else {
                attachedToAosp = true
                true
            }
        }
        if (!shouldAttach) return
        val gen = snapshotGen.incrementAndGet()
        try {
            val repo = LauncherComponentProvider.get(appCtx).notificationRepository
            val sub = repo.updateStream.forEach(Executors.MAIN_EXECUTOR) {
                scheduleRefresh()
            }
            val (snap, pkgCounts) = summarizeDotMapWithCounts(appCtx, repo.packageUserToDotInfos)
            synchronized(stateLock) {
                if (!attachedToAosp || listeners.isEmpty()) {
                    try { sub.close() } catch (_: Throwable) {}
                    return
                }
                repoSubscription = sub
                if (gen == snapshotGen.get()) {
                    latestSnapshot = snap
                    latestPkgCounts = pkgCounts
                }
            }
        } catch (_: Throwable) {
            synchronized(stateLock) {
                attachedToAosp = false
                repoSubscription = null
            }
        }
    }

    private fun detachRepo() {
        val sub = synchronized(stateLock) {
            attachedToAosp = false
            snapshotGen.incrementAndGet()
            repoSubscription.also { repoSubscription = null }
        }
        mainHandler.removeCallbacks(resyncRunnable)
        try {
            sub?.close()
        } catch (_: Throwable) {}
    }

    private val resyncRunnable = Runnable {
        if (listeners.isEmpty()) return@Runnable
        val ctx = attachedContext ?: return@Runnable
        refreshFromRepository(ctx)
    }

    private fun detachOnRevoke() {
        detachRepo()
        val empty = Snapshot(false, 0, 0, emptyList())
        synchronized(stateLock) {
            latestSnapshot = empty
            latestPkgCounts = emptyMap()
        }
        notifyListeners(empty)
    }

    fun hasAccess(context: Context): Boolean =
        com.nothinglauncher.core.LauncherBridge.hasNotificationAccess(context)

    @Volatile
    private var latestPkgCounts: Map<String, Pair<Int, Int>> = emptyMap()

    internal fun filterHidden(
        rawSnap: Snapshot,
        hiddenPkgs: Set<String>,
        allPkgCounts: Map<String, Pair<Int, Int>> = emptyMap()
    ): Snapshot {
        if (hiddenPkgs.isEmpty()) return rawSnap
        val hasHiddenInEntries = rawSnap.entries.any { it.packageName in hiddenPkgs }
        val hasHiddenInCounts = allPkgCounts.keys.any { it in hiddenPkgs }
        if (!hasHiddenInEntries && !hasHiddenInCounts) return rawSnap

        val filtered = rawSnap.entries.filter { it.packageName !in hiddenPkgs }
        val removedTotal: Int
        val removedPriority: Int
        if (allPkgCounts.isNotEmpty()) {
            var rt = 0
            var rp = 0
            for (pkg in hiddenPkgs) {
                val counts = allPkgCounts[pkg] ?: continue
                rt += counts.first
                rp += counts.second
            }
            removedTotal = rt
            removedPriority = rp
        } else {
            val hiddenEntries = rawSnap.entries.filter { it.packageName in hiddenPkgs }
            removedTotal = hiddenEntries.sumOf { it.countInPkg }
            removedPriority = hiddenEntries.filter { it.isPriority }.sumOf { it.countInPkg }
        }
        return rawSnap.copy(
            totalCount = (rawSnap.totalCount - removedTotal).coerceAtLeast(0),
            priorityCount = (rawSnap.priorityCount - removedPriority).coerceAtLeast(0),
            entries = filtered
        )
    }

    fun current(context: Context): Snapshot {
        val granted = hasAccess(context)
        if (!granted) {
            detachRepo()
            val empty = Snapshot(false, 0, 0, emptyList())
            synchronized(stateLock) {
                latestSnapshot = empty
                latestPkgCounts = emptyMap()
            }
            return empty
        }
        if (!attachedToAosp && listeners.isNotEmpty()) {
            attachRepoIfNeeded(context)
        }
        val hiddenPkgs = NothingPrefs.get(context).hiddenPackages
        val (rawSnap, pkgCounts) = synchronized(stateLock) {
            latestSnapshot.copy(permissionGranted = true) to latestPkgCounts
        }
        return filterHidden(rawSnap, hiddenPkgs, pkgCounts)
    }

    @Volatile private var hiddenSub: com.nothinglauncher.core.LauncherStateStore.Subscription? = null

    fun addListener(context: Context, listener: (Snapshot) -> Unit): Snapshot {
        val appCtx = context.applicationContext ?: context
        synchronized(stateLock) {
            attachedContext = appCtx
            listeners += listener
            if (hiddenSub == null) {
                hiddenSub = com.nothinglauncher.core.LauncherStateStore.subscribeSimple(
                    com.nothinglauncher.core.LauncherStateStore.Topic.HIDDEN_APPS
                ) {
                    appLabelCache.clear()
                    if (listeners.isNotEmpty()) {
                        mainHandler.removeCallbacks(resyncRunnable)
                        mainHandler.post(resyncRunnable)
                    }
                }
            }
            if (!hasAccess(appCtx)) {
                latestSnapshot = Snapshot(false, 0, 0, emptyList())
                latestPkgCounts = emptyMap()
            }
        }
        if (hasAccess(appCtx) && !attachedToAosp) {
            attachRepoIfNeeded(appCtx)
        }
        return current(appCtx)
    }

    fun removeListener(listener: (Snapshot) -> Unit) {
        listeners -= listener
        val shouldDetach = synchronized(stateLock) {
            if (listeners.isEmpty()) {
                hiddenSub?.unsubscribe()
                hiddenSub = null
                attachedContext = null
                latestSnapshot = Snapshot(false, 0, 0, emptyList())
                latestPkgCounts = emptyMap()
                true
            } else false
        }
        if (shouldDetach) detachRepo()
    }

    private fun scheduleRefresh() {
        mainHandler.removeCallbacks(resyncRunnable)
        // Coalesce bursty notification updates (downloads, chat storms) to slash IPC & wakeups.
        mainHandler.postDelayed(resyncRunnable, 900L)
    }

    private fun notifyListeners(snap: Snapshot) {
        val gen = snapshotGen.get()
        mainHandler.post {
            if (gen == snapshotGen.get()) {
                listeners.forEach { it(snap) }
            }
        }
    }

    internal data class RawNotification(
        val key: String,
        val packageName: String,
        val appLabel: String,
        val title: String,
        val text: String,
        val category: String?,
        val postTime: Long,
        val ongoing: Boolean,
        val isGroupSummary: Boolean,
        val contentIntent: PendingIntent? = null
    )

    fun summarize(context: Context, sbns: List<StatusBarNotification>): Snapshot {
        val granted = hasAccess(context)
        if (!granted) return Snapshot(false, 0, 0, emptyList())
        val pm = context.packageManager
        val selfPkg = context.packageName
        val hiddenPkgs = NothingPrefs.get(context).hiddenPackages
        val raw = sbns.mapNotNull { sbn ->
            val pkg = sbn.packageName ?: return@mapNotNull null
            if (pkg == selfPkg || pkg == "android" || pkg == "com.android.systemui" || pkg in hiddenPkgs) {
                return@mapNotNull null
            }
            val n = sbn.notification ?: return@mapNotNull null
            val extras = n.extras
            val title = sanitizeText(extras?.getCharSequence(Notification.EXTRA_TITLE), 120)
            val text = sanitizeText(extras?.getCharSequence(Notification.EXTRA_TEXT), 240)
            val label = appLabelCache[pkg] ?: try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Throwable) {
                pkg.substringAfterLast('.')
            }.let { sanitizeText(it, 64) }
                .ifEmpty { pkg.substringAfterLast('.').take(64) }
                .also { if (appLabelCache.size < 256) appLabelCache[pkg] = it }
            RawNotification(
                key = sbn.key ?: "$pkg:${sbn.id}",
                packageName = pkg,
                appLabel = label,
                title = title,
                text = text,
                category = n.category,
                postTime = sbn.postTime,
                ongoing = (n.flags and Notification.FLAG_ONGOING_EVENT) != 0,
                isGroupSummary = (n.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
                contentIntent = n.contentIntent
            )
        }
        return aggregateRaw(granted, raw)
    }

    private fun sanitizeText(cs: CharSequence?, maxLen: Int): String =
        cs?.toString()?.replace(WHITESPACE_RE, " ")?.trim()?.take(maxLen).orEmpty()

    fun formatRelativeAge(postTimeMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (postTimeMs <= 0L || nowMs <= postTimeMs) return "NOW"
        val deltaMin = ((nowMs - postTimeMs) / 60_000L).toInt()
        return when {
            deltaMin < 1 -> "NOW"
            deltaMin < 60 -> "${deltaMin}M"
            deltaMin < 24 * 60 -> "${deltaMin / 60}H"
            else -> "${deltaMin / (24 * 60)}D"
        }
    }

    internal fun aggregateRaw(permissionGranted: Boolean, raw: List<RawNotification>): Snapshot {
        val filtered = raw.filter {
            !it.ongoing && !it.isGroupSummary && (it.title.isNotBlank() || it.text.isNotBlank())
        }
        if (filtered.isEmpty()) {
            return Snapshot(permissionGranted, 0, 0, emptyList())
        }

        val grouped = filtered.groupBy { it.packageName }
        val entries = grouped.values.map { list ->
            val newest = list.maxBy { it.postTime }
            val priority = list.any {
                it.category == Notification.CATEGORY_MESSAGE ||
                    it.category == Notification.CATEGORY_CALL ||
                    it.category == Notification.CATEGORY_EMAIL ||
                    it.category == Notification.CATEGORY_ALARM ||
                    it.category == Notification.CATEGORY_REMINDER ||
                    it.category == Notification.CATEGORY_EVENT
            }
            DigestEntry(
                key = newest.key,
                packageName = newest.packageName,
                appLabel = newest.appLabel,
                title = newest.title.ifBlank { newest.appLabel },
                text = newest.text,
                postTime = newest.postTime,
                isPriority = priority,
                countInPkg = list.size,
                contentIntent = newest.contentIntent
            )
        }.sortedWith(
            compareByDescending<DigestEntry> { it.isPriority }
                .thenByDescending { it.postTime }
        ).take(5)

        val priorityCount = grouped.values.sumOf { list ->
            val p = list.any {
                it.category == Notification.CATEGORY_MESSAGE ||
                    it.category == Notification.CATEGORY_CALL ||
                    it.category == Notification.CATEGORY_EMAIL ||
                    it.category == Notification.CATEGORY_ALARM ||
                    it.category == Notification.CATEGORY_REMINDER ||
                    it.category == Notification.CATEGORY_EVENT
            }
            if (p) list.size else 0
        }
        return Snapshot(
            permissionGranted = permissionGranted,
            totalCount = filtered.size,
            priorityCount = priorityCount,
            entries = entries
        )
    }
}
