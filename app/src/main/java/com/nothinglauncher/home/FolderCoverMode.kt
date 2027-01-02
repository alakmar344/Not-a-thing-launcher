package com.nothinglauncher.home

import android.content.Context

/**
 * **Folder Cover Mode** (v2.0): lets a user turn any home folder into a cover tile where a
 * single tap launches the folder's lead app and a swipe-up (or long-press menu) opens the folder.
 */
object FolderCoverStore {
    private const val PREFS_NAME = "nt_folder_covers"
    private const val KEY_IDS = "cover_folder_ids"

    fun isCover(context: Context, folderId: Long): Boolean {
        if (folderId < 0L) return false
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sp.getStringSet(KEY_IDS, emptySet())?.contains(folderId.toString()) == true
    }

    fun setCover(context: Context, folderId: Long, enabled: Boolean) {
        if (folderId < 0L) return
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cur = sp.getStringSet(KEY_IDS, emptySet())?.toMutableSet() ?: mutableSetOf()
        val key = folderId.toString()
        val changed = if (enabled) cur.add(key) else cur.remove(key)
        if (changed) {
            sp.edit().putStringSet(KEY_IDS, cur).apply()
        }
    }

    fun toggle(context: Context, folderId: Long): Boolean {
        val next = !isCover(context, folderId)
        setCover(context, folderId, next)
        return next
    }

    fun listCoverIds(context: Context): Set<Long> {
        val sp = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return sp.getStringSet(KEY_IDS, emptySet())
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()
    }
}
