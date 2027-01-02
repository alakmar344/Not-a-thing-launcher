package com.nothinglauncher.icons

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import android.util.Xml
import androidx.core.content.ContextCompat
import com.nothinglauncher.R
import org.xmlpull.v1.XmlPullParser
import java.util.concurrent.ConcurrentHashMap

/**
 * Discovers installed third-party Android icon packs (ADW/Nova/Apex/Nothing icon packs) and
 * resolves `appfilter.xml` component -> drawable mappings on demand.
 */
object IconPackManager {

    data class IconPack(val packageName: String, val label: String)

    private val THEME_ACTIONS = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.anddoes.launcher.THEME",
        "com.teslacoilsw.launcher.THEME"
    )

    private val componentMapCache = ConcurrentHashMap<String, Map<String, String>>()
    private val packResCache = ConcurrentHashMap<String, Resources>()

    fun listInstalledPacks(context: Context): List<IconPack> {
        val pm = context.packageManager
        val found = LinkedHashMap<String, IconPack>()
        for (action in THEME_ACTIONS) {
            val resolved = try {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(Intent(action), PackageManager.GET_META_DATA)
            } catch (_: Throwable) {
                emptyList()
            }
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == context.packageName || found.containsKey(pkg)) continue
                val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                found[pkg] = IconPack(pkg, label)
            }
        }
        return found.values.sortedBy { it.label.lowercase() }
    }

    fun clearCache() {
        componentMapCache.clear()
        packResCache.clear()
    }

    val BUILTIN_SYMBOLS: List<Pair<String, Int>> = listOf(
        "home" to R.drawable.ic_home,
        "timer" to R.drawable.ic_timer,
        "note" to R.drawable.ic_note,
        "globe" to R.drawable.ic_globe,
        "bolt" to R.drawable.ic_bolt,
        "flashlight" to R.drawable.ic_flashlight,
        "alarm" to R.drawable.ic_alarm,
        "play" to R.drawable.ic_play,
        "search" to R.drawable.ic_search,
        "tune" to R.drawable.ic_tune,
        "volume" to R.drawable.ic_volume,
        "lock" to R.drawable.ic_lock,
        "mic" to R.drawable.ic_mic,
        "focus" to R.drawable.ic_focus,
        "caffeine" to R.drawable.ic_caffeine,
        "info" to R.drawable.ic_info
    )

    fun loadOverrideDrawable(context: Context, spec: String): Drawable? {
        if (spec.isBlank()) return null
        val sep = spec.indexOf('|')
        if (sep <= 0 || sep >= spec.length - 1) return null
        val source = spec.substring(0, sep)
        val drawableName = spec.substring(sep + 1)
        if (source == "nt") {
            val resId = BUILTIN_SYMBOLS.firstOrNull { it.first == drawableName }?.second ?: return null
            return ContextCompat.getDrawable(context, resId)
        }
        return loadPackDrawable(context, source, drawableName)
    }

    private val drawableIdCache = java.util.concurrent.ConcurrentHashMap<String, Int>()
    private val parseLock = Any()

    private fun resolveDrawableId(packRes: Resources, packPackage: String, drawableName: String): Int {
        val key = "$packPackage:$drawableName"
        drawableIdCache[key]?.let { return it }
        val resId = packRes.getIdentifier(drawableName, "drawable", packPackage)
        if (drawableIdCache.size < 4096) drawableIdCache[key] = resId
        return resId
    }

    private fun getOrParseComponentMap(packRes: Resources, packPackage: String): Map<String, String> {
        componentMapCache[packPackage]?.let { return it }
        synchronized(parseLock) {
            componentMapCache[packPackage]?.let { return it }
            val parsed = parseAppFilter(packRes, packPackage)
            if (parsed.isNotEmpty() && componentMapCache.size < 16) {
                componentMapCache[packPackage] = parsed
            }
            return parsed
        }
    }

    fun loadPackDrawable(context: Context, packPackage: String, drawableName: String): Drawable? {
        if (packPackage.isBlank() || drawableName.isBlank()) return null
        return try {
            val packRes = packResCache[packPackage]
                ?: context.packageManager.getResourcesForApplication(packPackage).also {
                    if (packResCache.size < 16) packResCache[packPackage] = it
                }
            val resId = resolveDrawableId(packRes, packPackage, drawableName)
            if (resId != 0) androidx.core.content.res.ResourcesCompat.getDrawable(packRes, resId, null)
            else null
        } catch (_: Throwable) {
            null
        }
    }

    fun listPackDrawables(context: Context, packPackage: String, limit: Int = 120): List<String> {
        if (packPackage.isBlank()) return emptyList()
        return try {
            val packRes = packResCache[packPackage]
                ?: context.packageManager.getResourcesForApplication(packPackage).also {
                    if (packResCache.size < 16) packResCache[packPackage] = it
                }
            val map = getOrParseComponentMap(packRes, packPackage)
            map.values.asSequence().filter { it.isNotBlank() }.distinct().sorted().take(limit).toList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun loadIconForComponent(context: Context, packPackage: String, component: ComponentName): Drawable? {
        if (packPackage.isBlank()) return null
        return try {
            val packRes = packResCache[packPackage]
                ?: context.packageManager.getResourcesForApplication(packPackage).also {
                    if (packResCache.size < 16) packResCache[packPackage] = it
                }
            val map = getOrParseComponentMap(packRes, packPackage)
            val key = "ComponentInfo{${component.packageName}/${component.className}}"
            val drawableName = map[key]
                ?: map["ComponentInfo{${component.packageName}/${component.shortClassName}}"]
                ?: return null
            val resId = resolveDrawableId(packRes, packPackage, drawableName)
            if (resId != 0) androidx.core.content.res.ResourcesCompat.getDrawable(packRes, resId, null)
            else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun parseAppFilter(res: Resources, pkg: String): Map<String, String> {
        val out = HashMap<String, String>(256)
        val xmlId = res.getIdentifier("appfilter", "xml", pkg)
        if (xmlId != 0) {
            try {
                res.getXml(xmlId).use { parser -> readParser(parser, out) }
                if (out.isNotEmpty()) return out
            } catch (_: Throwable) {}
        }
        try {
            res.assets.open("appfilter.xml").use { stream ->
                val parser = Xml.newPullParser()
                runCatching {
                    parser.setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false)
                }
                parser.setInput(stream, "UTF-8")
                readParser(parser, out)
            }
        } catch (_: Throwable) {}
        return out
    }

    private const val MAX_APPFILTER_ENTRIES = 8192

    private fun readParser(parser: XmlPullParser, out: MutableMap<String, String>) {
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && out.size < MAX_APPFILTER_ENTRIES) {
            if (event == XmlPullParser.START_TAG && parser.name == "item") {
                val comp = parser.getAttributeValue(null, "component")
                val drawable = parser.getAttributeValue(null, "drawable")
                if (!comp.isNullOrBlank() && !drawable.isNullOrBlank() &&
                    comp.length <= 256 && drawable.length <= 128
                ) {
                    out[comp] = drawable
                }
            }
            event = parser.next()
        }
    }
}
