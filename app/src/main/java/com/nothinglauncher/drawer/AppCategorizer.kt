package com.nothinglauncher.drawer

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import android.os.Looper
import com.android.launcher3.model.data.AppInfo
import com.android.launcher3.util.Executors
import com.nothinglauncher.R
import java.util.concurrent.ConcurrentHashMap

/**
 * Classifies drawer apps into clean dot-matrix sections using Android [ApplicationInfo.category]
 * with package fallbacks and an in-memory per-package cache so drawer rebinds avoid repeated
 * PackageManager Binder IPC on the UI thread.
 */
object AppCategorizer {

    private val bucketCache = ConcurrentHashMap<String, Bucket>()

    enum class Bucket(val titleRes: Int) {
        COMMUNICATION(R.string.nt_cat_comm),
        MEDIA(R.string.nt_cat_media),
        PRODUCTIVITY(R.string.nt_cat_prod),
        WEB_NAV(R.string.nt_cat_web),
        GAMES(R.string.nt_cat_games),
        UTILITIES(R.string.nt_cat_utils)
    }

    fun clearCache() {
        bucketCache.clear()
    }

    /** Pre-resolves OS category metadata off the UI thread so drawer switching has zero Binder stalls. */
    fun prewarmAsync(context: Context, apps: Array<AppInfo>?, onUpdated: (() -> Unit)? = null) {
        if (apps == null || apps.isEmpty()) return
        val appCtx = context.applicationContext ?: context
        val pkgs = HashSet<String>(apps.size)
        for (i in apps.indices) {
            val pkg = apps[i].componentName?.packageName?.lowercase()?.takeIf { it.isNotEmpty() } ?: continue
            if (!bucketCache.containsKey(pkg)) pkgs.add(pkg)
        }
        if (pkgs.isEmpty()) return
        Executors.MODEL_EXECUTOR.execute {
            var changed = false
            for (pkg in pkgs) {
                val resolved = resolveBucket(appCtx, pkg)
                val prev = bucketCache.put(pkg, resolved)
                if (prev != resolved) changed = true
            }
            if (bucketCache.size > 1000) bucketCache.clear()
            if (changed && onUpdated != null) {
                Executors.MAIN_EXECUTOR.execute { onUpdated() }
            }
        }
    }

    fun bucketFor(context: Context, info: AppInfo): Bucket {
        val pkg = info.componentName?.packageName.orEmpty().lowercase()
        if (pkg.isNotEmpty()) {
            bucketCache[pkg]?.let { return it }
            // Never stall the UI thread with synchronous PackageManager Binder IPC for uncached apps.
            if (Looper.myLooper() == Looper.getMainLooper()) {
                val quick = heuristicBucket(pkg)
                Executors.MODEL_EXECUTOR.execute {
                    if (!bucketCache.containsKey(pkg)) {
                        bucketCache[pkg] = resolveBucket(context.applicationContext ?: context, pkg)
                    }
                }
                return quick
            }
        }
        val bucket = resolveBucket(context, pkg)
        if (pkg.isNotEmpty()) {
            if (bucketCache.size > 1000) bucketCache.clear()
            bucketCache[pkg] = bucket
        }
        return bucket
    }

    private fun resolveBucket(context: Context, pkg: String): Bucket {
        val pm = context.packageManager
        val appInfo = try {
            if (pkg.isNotEmpty()) pm.getApplicationInfo(pkg, 0) else null
        } catch (_: Throwable) {
            null
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && appInfo != null) {
            when (appInfo.category) {
                ApplicationInfo.CATEGORY_GAME -> return Bucket.GAMES
                ApplicationInfo.CATEGORY_AUDIO,
                ApplicationInfo.CATEGORY_VIDEO,
                ApplicationInfo.CATEGORY_IMAGE -> return Bucket.MEDIA
                ApplicationInfo.CATEGORY_SOCIAL -> return Bucket.COMMUNICATION
                ApplicationInfo.CATEGORY_NEWS,
                ApplicationInfo.CATEGORY_MAPS -> return Bucket.WEB_NAV
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> return Bucket.PRODUCTIVITY
                ApplicationInfo.CATEGORY_ACCESSIBILITY -> return Bucket.UTILITIES
                ApplicationInfo.CATEGORY_UNDEFINED -> Unit
                else -> Unit
            }
        }
        @Suppress("DEPRECATION")
        if (appInfo != null && (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0) {
            return Bucket.GAMES
        }
        return heuristicBucket(pkg)
    }

    private fun heuristicBucket(pkg: String): Bucket = when {
            pkg == "com.google.android.gm" || pkg.endsWith(".gm") ||
                pkg.contains("dialer") || pkg.contains("mms") || pkg.contains("messaging") ||
                pkg.contains("whatsapp") || pkg.contains("telegram") || pkg.contains("signal") ||
                pkg.contains("discord") || pkg.contains("slack") || pkg.contains("mail") ||
                pkg.contains("gmail") || pkg.contains("contacts") || pkg.contains("chat") ->
                Bucket.COMMUNICATION
            pkg.contains("camera") || pkg.contains("gallery") || pkg.contains("photos") ||
                pkg.contains("music") || pkg.contains("spotify") || pkg.contains("youtube") ||
                pkg.contains("vlc") || pkg.contains("podcast") || pkg.contains("video") ||
                pkg.contains("recorder") ->
                Bucket.MEDIA
            pkg.contains("maps") || pkg.contains("browser") || pkg.contains("chrome") ||
                pkg.contains("firefox") || pkg.contains("webview") || pkg.contains("waze") ||
                pkg.contains("weather") ->
                Bucket.WEB_NAV
            pkg.contains("docs") || pkg.contains("sheets") || pkg.contains("notes") ||
                pkg.contains("keep") || pkg.contains("calendar") || pkg.contains("drive") ||
                pkg.contains("tasks") || pkg.contains("office") || pkg.contains("notion") ->
                Bucket.PRODUCTIVITY
            pkg.contains("game") -> Bucket.GAMES
            else -> Bucket.UTILITIES
        }
}
