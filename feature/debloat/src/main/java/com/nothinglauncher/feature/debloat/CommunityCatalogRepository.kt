package com.nothinglauncher.feature.debloat

import android.content.Context
import android.net.Uri
import com.nothinglauncher.core.data.HttpClients
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Layer 2 — Opt-in, license-clean community safety catalog loader.
 *
 * **Zero GPL/AGPL bundling:** No `UAD-ng` (GPL-3.0) or `android-debloat-list` (AGPL-3.0) JSON is
 * ever committed to this Apache-2.0 repository or shipped inside the APK. Users explicitly opt in
 * to fetch `uad_lists.json` over HTTPS via `OkHttp`, OR import a local Canta/UAD JSON via SAF.
 */
object CommunityCatalogRepository {

    const val DEFAULT_UAD_URL =
        "https://raw.githubusercontent.com/Universal-Debloater-Alliance/universal-android-debloater-next-generation/main/resources/assets/uad_lists.json"

    private const val MAX_CATALOG_BYTES = 8L * 1024L * 1024L // 8 MB cap
    private const val CACHE_FILE = "community_debloat_catalog.json"

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = false
    }

    enum class RemovalTier {
        RECOMMENDED,
        ADVANCED,
        EXPERT,
        UNSAFE,
        UNCATALOGED;

        companion object {
            fun parse(raw: String?): RemovalTier = when (raw?.trim()?.lowercase()) {
                "recommended" -> RECOMMENDED
                "advanced" -> ADVANCED
                "expert" -> EXPERT
                "unsafe" -> UNSAFE
                else -> UNCATALOGED
            }
        }
    }

    @Serializable
    data class CatalogEntry(
        val packageName: String,
        val list: String = "Misc",
        val description: String = "",
        val removal: String = "Uncataloged",
        val neededBy: List<String> = emptyList(),
    ) {
        val tier: RemovalTier get() = RemovalTier.parse(removal)
    }

    @Serializable
    data class LoadedCatalog(
        val source: String,
        val loadedAtMs: Long,
        val entries: Map<String, CatalogEntry>,
    )

    private fun exceedsUtf8Limit(s: String, maxBytes: Long): Boolean {
        if (s.length.toLong() > maxBytes) return true
        if (s.length.toLong() * 3L <= maxBytes) return false
        var bytes = 0L
        var i = 0
        while (i < s.length) {
            val c = s[i].code
            bytes += when {
                c < 0x80 -> 1L
                c < 0x800 -> 2L
                c in 0xD800..0xDBFF -> {
                    i++
                    4L
                }
                else -> 3L
            }
            if (bytes > maxBytes) return true
            i++
        }
        return false
    }

    /** Parses either `uad_lists.json` object schema OR Canta array schema strictly. */
    fun parseCatalogJson(rawJson: String, source: String, nowMs: Long = System.currentTimeMillis()): LoadedCatalog? {
        if (exceedsUtf8Limit(rawJson, MAX_CATALOG_BYTES)) return null
        return try {
            val root = json.parseToJsonElement(rawJson)
            val parsed = linkedMapOf<String, CatalogEntry>()
            when (root) {
                is JsonObject -> {
                    for ((pkg, value) in root.entries) {
                        if (!HardBlocklist.PACKAGE_REGEX.matches(pkg)) continue
                        val obj = value as? JsonObject ?: continue
                        val list = obj["list"]?.jsonPrimitive?.content ?: "Misc"
                        val desc = obj["description"]?.jsonPrimitive?.content ?: ""
                        val removal = obj["removal"]?.jsonPrimitive?.content ?: "Uncataloged"
                        val neededBy = (obj["neededBy"] as? JsonArray)
                            ?.mapNotNull { runCatching { it.jsonPrimitive.content }.getOrNull() }
                            .orEmpty()
                        parsed[pkg] = CatalogEntry(pkg, list, desc, removal, neededBy)
                    }
                }
                is JsonArray -> {
                    for (elem in root.jsonArray) {
                        val obj = elem as? JsonObject ?: continue
                        val pkg = obj["package"]?.jsonPrimitive?.content
                            ?: obj["id"]?.jsonPrimitive?.content
                            ?: continue
                        if (!HardBlocklist.PACKAGE_REGEX.matches(pkg)) continue
                        parsed[pkg] = CatalogEntry(
                            packageName = pkg,
                            list = obj["list"]?.jsonPrimitive?.content ?: "Imported",
                            description = obj["description"]?.jsonPrimitive?.content ?: "User preset entry",
                            removal = obj["removal"]?.jsonPrimitive?.content ?: "Uncataloged",
                        )
                    }
                }
                else -> return null
            }
            if (parsed.isEmpty()) return null
            LoadedCatalog(source = source, loadedAtMs = nowMs, entries = parsed)
        } catch (_: Throwable) {
            null
        }
    }

    private fun writeCacheAtomic(context: Context, raw: String) {
        val dir = context.filesDir
        val tmp = File(dir, "$CACHE_FILE.tmp")
        val dest = File(dir, CACHE_FILE)
        runCatching {
            tmp.writeText(raw, Charsets.UTF_8)
            if (!tmp.renameTo(dest)) {
                dest.writeText(raw, Charsets.UTF_8)
                tmp.delete()
            }
        }.onFailure { tmp.delete() }
    }

    private fun readUtf8Bounded(stream: java.io.InputStream, maxBytes: Long): String? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0L
        while (true) {
            val n = stream.read(buf)
            if (n == -1) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toString(Charsets.UTF_8.name())
    }

    fun loadCached(context: Context): LoadedCatalog? {
        val file = File(context.filesDir, CACHE_FILE)
        if (!file.exists() || file.length() > MAX_CATALOG_BYTES) return null
        return try {
            parseCatalogJson(file.readText(), source = "cached", nowMs = file.lastModified())
        } catch (_: Throwable) {
            null
        }
    }

    suspend fun fetchFromHttps(context: Context, url: String = DEFAULT_UAD_URL): LoadedCatalog? =
        withContext(Dispatchers.IO) {
            val raw = HttpClients.getUtf8Bounded(
                url = url,
                context = context,
                maxBytes = MAX_CATALOG_BYTES,
                followHttpsRedirects = true,
            ) ?: return@withContext null
            val parsed = parseCatalogJson(raw, source = url) ?: return@withContext null
            writeCacheAtomic(context, raw)
            parsed
        }

    suspend fun importFromUri(context: Context, uri: Uri): LoadedCatalog? =
        withContext(Dispatchers.IO) {
            val raw = try {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    readUtf8Bounded(stream, MAX_CATALOG_BYTES)
                }
            } catch (_: Throwable) {
                null
            } ?: return@withContext null
            val parsed = parseCatalogJson(raw, source = "saf-import") ?: return@withContext null
            writeCacheAtomic(context, raw)
            parsed
        }

    fun clearCache(context: Context) {
        File(context.filesDir, CACHE_FILE).delete()
        File(context.filesDir, "$CACHE_FILE.tmp").delete()
    }
}
