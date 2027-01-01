package com.nothinglauncher.drawer

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.android.launcher3.LauncherAppState
import com.android.launcher3.allapps.BaseAllAppsAdapter.AdapterItem
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.search.SearchAlgorithm
import com.android.launcher3.search.SearchCallback
import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.R
import com.nothinglauncher.search.CommandEngine
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * Replaces stock [com.android.launcher3.allapps.search.DefaultAppSearchAlgorithm]:
 * - Runs on a dedicated single-thread search executor so keystrokes never block behind MODEL_EXECUTOR
 * - Excludes apps hidden in Vault (including targetPackage fallback)
 * - Scores apps via [CommandEngine.scoreApp] backed by `java-string-similarity` (MIT: Damerau + Jaro-Winkler)
 *   plus exact/prefix/word-prefix/initials/CamelCase/diacritic-folded/package-name signals
 * - Emits instant app + offline [CommandEngine] results first, merging optional Contacts non-blockingly
 * - Displays a calm "No matching apps" hint instead of silently leaving only a web search link
 */
class NothingSearchAlgorithm(
    context: Context,
    private val appsSnapshotProvider: (() -> Array<AppInfo>?)? = null
) : SearchAlgorithm<AdapterItem> {

    private val context: Context = context.applicationContext ?: context
    private val appState by lazy(LazyThreadSafetyMode.PUBLICATION) { LauncherAppState.getInstance(this.context) }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val searchSeq = AtomicInteger(0)

    class CommandAdapterItem(
        viewType: Int,
        val command: CommandEngine.CommandResult
    ) : AdapterItem(viewType) {
        override fun isSameAs(other: AdapterItem): Boolean =
            other is CommandAdapterItem &&
                other.viewType == viewType &&
                other.command.badge == command.badge &&
                other.command.title == command.title

        override fun isContentSame(other: AdapterItem): Boolean =
            other is CommandAdapterItem &&
                other.command.badge == command.badge &&
                other.command.title == command.title &&
                other.command.subtitle == command.subtitle &&
                other.command.previewColor == command.previewColor
    }

    override fun cancel(interruptActiveRequests: Boolean) {
        searchSeq.incrementAndGet()
        if (interruptActiveRequests) {
            mainHandler.removeCallbacksAndMessages(null)
        }
    }

    override fun doSearch(query: String, callback: SearchCallback<AdapterItem>) {
        val gen = searchSeq.incrementAndGet()
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            mainHandler.post {
                if (gen == searchSeq.get()) callback.onSearchResult(query, ArrayList())
            }
            return
        }
        val snapshot: List<AppInfo>? = try {
            val arr = appsSnapshotProvider?.invoke()
            if (arr != null && arr.isNotEmpty()) arr.toList() else null
        } catch (_: Throwable) {
            null
        }
        if (snapshot != null) {
            searchExecutor.execute {
                executeSearch(gen, query, trimmed, snapshot, callback)
            }
        } else {
            appState.model.enqueueModelUpdateTask { _, _, apps ->
                if (gen != searchSeq.get()) return@enqueueModelUpdateTask
                val fallbackSnapshot = ArrayList<AppInfo>(apps.data.size).apply { addAll(apps.data) }
                executeSearch(gen, query, trimmed, fallbackSnapshot, callback)
            }
        }
    }

    private fun executeSearch(
        gen: Int,
        rawQuery: String,
        trimmed: String,
        apps: List<AppInfo>,
        callback: SearchCallback<AdapterItem>
    ) {
        try {
            if (gen != searchSeq.get()) return
            val prefs = NothingPrefs.get(context)
            val hidden = prefs.hiddenPackages
            val customLabels = prefs.customAppLabels
            val recents = prefs.recentComponents
            val commands = CommandEngine.evaluateInstant(context, trimmed)
            if (gen != searchSeq.get()) return

            val scoredApps = rankAppsScored(trimmed, apps, hidden, customLabels, recents)
            if (gen != searchSeq.get()) return

            val results = buildResultList(trimmed, commands, scoredApps, emptyList())
            mainHandler.post {
                if (gen == searchSeq.get()) {
                    callback.onSearchResult(rawQuery, results)
                }
            }

            if (trimmed.length >= 2 &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED
            ) {
                contactsExecutor.execute {
                    if (gen != searchSeq.get()) return@execute
                    val contacts = CommandEngine.evaluateContacts(context, trimmed)
                    if (contacts.isEmpty() || gen != searchSeq.get()) return@execute
                    val merged = buildResultList(trimmed, commands, scoredApps, contacts)
                    mainHandler.post {
                        if (gen == searchSeq.get()) {
                            callback.onSearchResult(rawQuery, merged)
                        }
                    }
                }
            }
        } catch (t: Throwable) {
            if (t is VirtualMachineError) throw t
            mainHandler.post {
                if (gen == searchSeq.get()) {
                    val fallback = ArrayList<AdapterItem>(1)
                    if (trimmed.length >= 2) {
                        fallback += CommandAdapterItem(
                            NothingSearchAdapterProvider.VIEW_TYPE_COMMAND,
                            CommandEngine.CommandResult(
                                kind = CommandEngine.Kind.WEB,
                                badge = "WEB",
                                title = "Search web for \"$trimmed\"",
                                subtitle = "Open in default browser"
                            ) { ctx ->
                                val url = "https://duckduckgo.com/?q=" + android.net.Uri.encode(trimmed)
                                com.nothinglauncher.Intents.start(
                                    ctx,
                                    android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
                                )
                            }
                        )
                    }
                    callback.onSearchResult(rawQuery, fallback)
                }
            }
        }
    }

    internal fun buildResultList(
        trimmed: String,
        commands: List<CommandEngine.CommandResult>,
        scoredApps: List<ScoredApp>,
        contacts: List<CommandEngine.CommandResult>
    ): ArrayList<AdapterItem> =
        buildResultListForContext(context, trimmed, commands, scoredApps, contacts)

    companion object {
        private const val MAX_APP_RESULTS = 8
        internal const val STRONG_APP_SCORE_THRESHOLD = 75
        private val searchExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "nt-drawer-search").apply { isDaemon = true }
        }
        private val contactsExecutor = Executors.newSingleThreadExecutor { r ->
            Thread(r, "nt-search-contacts").apply { isDaemon = true }
        }

        internal data class ScoredApp(
            val info: AppInfo,
            val matchScore: Int,
            val rankScore: Int
        )

        /** Small capped tie-breaker (+1..+8) so recently opened apps surface cleanly without beating stronger text matches. */
        internal fun recencyBoost(componentFlat: String?, recentComponents: List<String>): Int {
            if (componentFlat.isNullOrBlank() || recentComponents.isEmpty()) return 0
            val idx = recentComponents.indexOf(componentFlat)
            return if (idx in 0..7) (8 - idx) else 0
        }

        /**
         * App-first with smart promotion:
         * - Strong app matches (`matchScore >= 75`: exact, prefix, word-prefix, initials) stay at index 0
         *   right above the bottom Search capsule (`reverseLayout = true`).
         * - Exact `CommandEngine` ANSWER/ACTION rows promote above weak/fuzzy apps (`matchScore < 75`).
         */
        internal fun buildResultListForContext(
            context: Context,
            trimmed: String,
            commands: List<CommandEngine.CommandResult>,
            scoredApps: List<ScoredApp>,
            contacts: List<CommandEngine.CommandResult>
        ): ArrayList<AdapterItem> {
            val nonWeb = commands.filter { it.kind != CommandEngine.Kind.WEB }
            val web = commands.filter { it.kind == CommandEngine.Kind.WEB }
            val topAppMatchScore = scoredApps.firstOrNull()?.matchScore ?: 0
            val strongAppWins = topAppMatchScore >= STRONG_APP_SCORE_THRESHOLD

            val results = ArrayList<AdapterItem>(nonWeb.size + scoredApps.size + contacts.size + web.size + 1)
            if (strongAppWins) {
                for (entry in scoredApps) results += AdapterItem.asApp(entry.info)
                for (c in nonWeb) results += CommandAdapterItem(NothingSearchAdapterProvider.VIEW_TYPE_COMMAND, c)
                for (c in contacts) results += CommandAdapterItem(NothingSearchAdapterProvider.VIEW_TYPE_COMMAND, c)
            } else {
                val promoted = nonWeb.filter {
                    it.kind == CommandEngine.Kind.ANSWER || it.kind == CommandEngine.Kind.ACTION
                }
                val rest = nonWeb.filter {
                    it.kind != CommandEngine.Kind.ANSWER && it.kind != CommandEngine.Kind.ACTION
                }
                for (c in promoted) results += CommandAdapterItem(NothingSearchAdapterProvider.VIEW_TYPE_COMMAND, c)
                for (entry in scoredApps) results += AdapterItem.asApp(entry.info)
                for (c in contacts) results += CommandAdapterItem(NothingSearchAdapterProvider.VIEW_TYPE_COMMAND, c)
                for (c in rest) results += CommandAdapterItem(NothingSearchAdapterProvider.VIEW_TYPE_COMMAND, c)
            }
            if (scoredApps.isEmpty() && nonWeb.isEmpty() && contacts.isEmpty()) {
                results += CommandAdapterItem(
                    NothingSearchAdapterProvider.VIEW_TYPE_COMMAND,
                    CommandEngine.CommandResult(
                        kind = CommandEngine.Kind.INFO,
                        badge = "INFO",
                        title = context.getString(R.string.nt_drawer_search_no_apps, trimmed),
                        subtitle = context.getString(R.string.nt_drawer_search_no_apps_sub)
                    ) {}
                )
            }
            for (c in web) {
                results += CommandAdapterItem(NothingSearchAdapterProvider.VIEW_TYPE_COMMAND, c)
            }
            return results
        }

        internal fun rankApps(
            trimmed: String,
            apps: List<AppInfo>,
            hidden: Set<String>,
            customLabels: Map<String, String>,
            recentComponents: List<String> = emptyList()
        ): List<AppInfo> = rankAppsScored(trimmed, apps, hidden, customLabels, recentComponents).map { it.info }

        internal fun rankAppsScored(
            trimmed: String,
            apps: List<AppInfo>,
            hidden: Set<String>,
            customLabels: Map<String, String>,
            recentComponents: List<String> = emptyList()
        ): List<ScoredApp> {
            val topEntries = arrayOfNulls<ScoredApp>(MAX_APP_RESULTS)
            var topCount = 0
            for (i in apps.indices) {
                val info = apps[i]
                val pkg = info.componentName?.packageName ?: info.targetPackage
                if (pkg != null && hidden.contains(pkg)) continue
                val title = info.title?.toString() ?: continue
                val compKey = info.componentName?.flattenToString()
                val custom = compKey?.let { customLabels[it] }
                val matchScore = if (!custom.isNullOrBlank()) {
                    maxOf(
                        CommandEngine.scoreApp(trimmed, custom, pkg),
                        CommandEngine.scoreApp(trimmed, title, pkg)
                    )
                } else {
                    CommandEngine.scoreApp(trimmed, title, pkg)
                }
                if (matchScore <= 0) continue
                val rankScore = matchScore + recencyBoost(compKey, recentComponents)
                val entry = ScoredApp(info = info, matchScore = matchScore, rankScore = rankScore)
                if (topCount < MAX_APP_RESULTS || rankScore > topEntries[topCount - 1]!!.rankScore) {
                    val limit = if (topCount < MAX_APP_RESULTS) topCount++ else MAX_APP_RESULTS - 1
                    var pos = limit
                    while (pos > 0 && (topEntries[pos - 1]!!.rankScore < rankScore ||
                            (topEntries[pos - 1]!!.rankScore == rankScore && topEntries[pos - 1]!!.matchScore < matchScore))
                    ) {
                        topEntries[pos] = topEntries[pos - 1]
                        pos--
                    }
                    topEntries[pos] = entry
                }
            }
            if (topCount == 0) return emptyList()
            return ArrayList<ScoredApp>(topCount).apply {
                for (i in 0 until topCount) add(topEntries[i]!!)
            }
        }
    }
}
