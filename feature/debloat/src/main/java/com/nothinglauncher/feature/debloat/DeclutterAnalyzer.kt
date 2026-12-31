package com.nothinglauncher.feature.debloat

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import java.util.concurrent.TimeUnit

/**
 * Mode 1 Instant Declutter analyzer (zero root, zero Shizuku, zero deletion).
 *
 * Groups installed apps into calm actionable categories so users can immediately tidy their app
 * drawer or jump straight to Android's native App Info / Archive controls.
 */
object DeclutterAnalyzer {

    enum class Category(val label: String) {
        OEM_CARRIER("Preinstalled / OEM"),
        DUPLICATE_UTILITY("Duplicate utilities"),
        RARELY_USED("Unused 30+ days"),
        ARCHIVED("Archived"),
    }

    data class AppCandidate(
        val packageName: String,
        val label: String,
        val isSystemApp: Boolean,
        val isUpdatedSystemApp: Boolean,
        val isArchived: Boolean,
        val lastUsedMs: Long,
        val categories: Set<Category>,
        val duplicateGroup: String? = null,
        val isHidden: Boolean = false,
    )

    private val UTILITY_PATTERNS: List<Pair<String, Regex>> = listOf(
        "Browser" to Regex("(?<![a-z])(browser|chrome|firefox|brave|edge|opera|kiwi|vivaldi|duckduckgo|sbrowser)(?![a-z])|mi\\.globalbrowser|heytap\\.browser|vivo\\.browser", RegexOption.IGNORE_CASE),
        "Gallery" to Regex("(?<![a-z])(gallery|photos|album)(?![a-z])|miui\\.gallery|sec\\.android\\.gallery|coloros\\.gallery", RegexOption.IGNORE_CASE),
        "Notes" to Regex("\\.(notes?|keep|memo)(?![a-z])|(?<![a-z])(onenote|evernote|notion|obsidian|notes|notebook)(?![a-z])", RegexOption.IGNORE_CASE),
        "Calculator" to Regex("(?<![a-z])(calculator|calc)(?![a-z])", RegexOption.IGNORE_CASE),
        "App Store" to Regex("(?<![a-z])(vending|galaxyapps|appstore|f-droid|fdroid|aurora)(?![a-z])|heytap\\.market|bbk\\.appstore|xiaomi\\.market", RegexOption.IGNORE_CASE),
        "Mail" to Regex("(?<![a-z])(gmail|e-?mail|outlook|thunderbird|k9|protonmail|mail)(?![a-z])", RegexOption.IGNORE_CASE),
        "Clock" to Regex("(?<![a-z])(deskclock|alarmclock|clock)(?![a-z])", RegexOption.IGNORE_CASE),
        "Calendar" to Regex("(?<![a-z])calendar(?![a-z])", RegexOption.IGNORE_CASE),
    )

    private val CORE_ESSENTIAL_PREFIXES = setOf(
        "android",
        "com.android.settings",
        "com.android.systemui",
        "com.android.phone",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.android.contacts",
        "com.google.android.contacts",
        "com.android.camera",
        "com.android.camera2",
        "com.android.documentsui",
        "com.google.android.documentsui",
        "com.android.mms",
        "com.google.android.apps.messaging",
        "com.android.voicemail",
    )

    /** Pure classification helper so unit tests run instantaneously on JVM without PackageManager. */
    fun classify(
        rawApps: List<RawApp>,
        nowMs: Long,
        hasUsageAccess: Boolean,
        hiddenSet: Set<String>,
        selfPackage: String,
    ): List<AppCandidate> {
        val groupCounts = mutableMapOf<String, Int>()
        val detectedGroup = mutableMapOf<String, String>()
        for (app in rawApps) {
            if (app.packageName == selfPackage) continue
            val group = matchUtilityGroup(app.packageName, app.label)
            if (group != null) {
                detectedGroup[app.packageName] = group
                groupCounts[group] = (groupCounts[group] ?: 0) + 1
            }
        }
        val thirtyDaysAgo = nowMs - TimeUnit.DAYS.toMillis(30)
        return rawApps
            .asSequence()
            .filter { it.packageName != selfPackage }
            .mapNotNull { app ->
                val cats = linkedSetOf<Category>()
                val group = detectedGroup[app.packageName]
                val isDuplicate = group != null && (groupCounts[group] ?: 0) >= 2
                if (app.isSystemApp && app.packageName !in CORE_ESSENTIAL_PREFIXES &&
                    !CORE_ESSENTIAL_PREFIXES.any { app.packageName.startsWith("$it.") }
                ) {
                    cats += Category.OEM_CARRIER
                }
                if (isDuplicate) cats += Category.DUPLICATE_UTILITY
                if (app.isArchived) cats += Category.ARCHIVED
                if (hasUsageAccess && app.lastUsedMs in 1..thirtyDaysAgo) {
                    cats += Category.RARELY_USED
                }
                if (cats.isEmpty()) return@mapNotNull null
                AppCandidate(
                    packageName = app.packageName,
                    label = app.label,
                    isSystemApp = app.isSystemApp,
                    isUpdatedSystemApp = app.isUpdatedSystemApp,
                    isArchived = app.isArchived,
                    lastUsedMs = app.lastUsedMs,
                    categories = cats,
                    duplicateGroup = if (isDuplicate) group else null,
                    isHidden = app.packageName in hiddenSet,
                )
            }
            .sortedWith(compareBy<AppCandidate> { it.isHidden }.thenBy { it.label.lowercase() })
            .toList()
    }

    fun matchUtilityGroup(packageName: String, label: String): String? {
        if (packageName.contains("voicemail", ignoreCase = true)) return null
        for ((group, regex) in UTILITY_PATTERNS) {
            if (regex.containsMatchIn(packageName) || regex.containsMatchIn(label)) {
                return group
            }
        }
        return null
    }

    data class RawApp(
        val packageName: String,
        val label: String,
        val isSystemApp: Boolean,
        val isUpdatedSystemApp: Boolean,
        val isArchived: Boolean,
        val lastUsedMs: Long,
    )

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = appOps.unsafeCheckOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun scan(context: Context): Pair<List<AppCandidate>, Boolean> {
        val pm = context.packageManager
        val now = System.currentTimeMillis()
        val usageOk = hasUsageAccess(context)
        val usageMap = if (usageOk) queryLastUsedMap(context, now) else emptyMap()
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(launchIntent, PackageManager.MATCH_ALL)
        val seen = LinkedHashSet<String>()
        val raw = mutableListOf<RawApp>()
        for (ri in resolved) {
            val ai = ri.activityInfo?.applicationInfo ?: continue
            if (!seen.add(ai.packageName)) continue
            val isSystem = (ai.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val isUpdated = (ai.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
            val isArchived = if (Build.VERSION.SDK_INT >= 35) {
                try {
                    ai.isArchived
                } catch (_: Throwable) {
                    false
                }
            } else {
                false
            }
            val label = try {
                pm.getApplicationLabel(ai).toString()
            } catch (_: Throwable) {
                ai.packageName
            }
            raw += RawApp(
                packageName = ai.packageName,
                label = label,
                isSystemApp = isSystem,
                isUpdatedSystemApp = isUpdated,
                isArchived = isArchived,
                lastUsedMs = usageMap[ai.packageName] ?: 0L,
            )
        }
        val hidden = DeclutterBridge.hiddenPackages(context)
        return classify(raw, now, usageOk, hidden, context.packageName) to usageOk
    }

    private fun queryLastUsedMap(context: Context, nowMs: Long): Map<String, Long> {
        val usm = context.getSystemService(UsageStatsManager::class.java) ?: return emptyMap()
        return try {
            val start = nowMs - TimeUnit.DAYS.toMillis(90)
            val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_MONTHLY, start, nowMs).orEmpty()
            val out = HashMap<String, Long>(stats.size)
            for (s in stats) {
                val prev = out[s.packageName] ?: 0L
                if (s.lastTimeUsed > prev) out[s.packageName] = s.lastTimeUsed
            }
            out
        } catch (_: Throwable) {
            emptyMap()
        }
    }
}
