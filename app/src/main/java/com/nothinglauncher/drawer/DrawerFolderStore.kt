package com.nothinglauncher.drawer

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * **Manual In-Drawer Folders** (v2.0): lightweight, zero-Room-migration store letting users
 * curate custom named folders inside the App Drawer alongside automatic Smart Clusters.
 */
object DrawerFolderStore {

    data class DrawerFolder(
        val id: String,
        val name: String,
        val packages: List<String>,
    )

    private const val PREFS_NAME = "nt_drawer_folders"
    private const val KEY_FOLDERS = "folders_json"
    private const val MAX_FOLDERS = 24
    private const val MAX_NAME_LEN = 24
    private const val MAX_PACKAGES_PER_FOLDER = 64

    fun list(context: Context): List<DrawerFolder> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FOLDERS, null) ?: return emptyList()
        return decode(raw)
    }

    fun saveFolder(context: Context, name: String, packages: Collection<String>, existingId: String? = null): DrawerFolder? {
        val cleanName = name.trim().take(MAX_NAME_LEN)
        if (cleanName.isEmpty()) return null
        val cleanPkgs = packages.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX_PACKAGES_PER_FOLDER)
        val current = list(context).toMutableList()
        val id = existingId?.takeIf { it.isNotBlank() } ?: "df_${System.currentTimeMillis()}"
        val updated = DrawerFolder(id, cleanName, cleanPkgs)
        val idx = current.indexOfFirst { it.id == id }
        if (idx >= 0) {
            current[idx] = updated
        } else {
            if (current.size >= MAX_FOLDERS) return null
            current += updated
        }
        persist(context, current)
        return updated
    }

    fun deleteFolder(context: Context, id: String): Boolean {
        val current = list(context).toMutableList()
        val removed = current.removeAll { it.id == id }
        if (removed) persist(context, current)
        return removed
    }

    internal fun encode(folders: List<DrawerFolder>): String {
        val arr = JSONArray()
        for (f in folders) {
            val pkgs = JSONArray()
            f.packages.forEach { pkgs.put(it) }
            arr.put(
                JSONObject()
                    .put("id", f.id)
                    .put("name", f.name)
                    .put("packages", pkgs)
            )
        }
        return arr.toString()
    }

    internal fun decode(raw: String): List<DrawerFolder> = try {
        val arr = JSONArray(raw)
        val out = ArrayList<DrawerFolder>(arr.length().coerceAtMost(MAX_FOLDERS))
        for (i in 0 until arr.length().coerceAtMost(MAX_FOLDERS)) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id").trim()
            val name = obj.optString("name").trim().take(MAX_NAME_LEN)
            if (id.isEmpty() || name.isEmpty()) continue
            val pkgArr = obj.optJSONArray("packages") ?: JSONArray()
            val pkgs = ArrayList<String>(pkgArr.length().coerceAtMost(MAX_PACKAGES_PER_FOLDER))
            for (j in 0 until pkgArr.length().coerceAtMost(MAX_PACKAGES_PER_FOLDER)) {
                val p = pkgArr.optString(j).trim()
                if (p.isNotEmpty() && p !in pkgs) pkgs += p
            }
            out += DrawerFolder(id, name, pkgs)
        }
        out
    } catch (_: Throwable) {
        emptyList()
    }

    private fun persist(context: Context, folders: List<DrawerFolder>) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FOLDERS, encode(folders))
            .apply()
    }
}
