package com.nothinglauncher

import com.nothinglauncher.core.design.PipFinish
import com.nothinglauncher.core.design.PipFlair

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Settings and persistent workspace state owned by the Not a Thing layer.
 * Launcher3 keeps its own LauncherPrefs for workspace grid, icon placement, and rotation;
 * this singleton owns visual personality, Essential Space notes/timers, gestures, and vault.
 */
class NothingPrefs private constructor(context: Context) {

    private val boundContext: Context = context.applicationContext ?: context

    private val sp: SharedPreferences? = try {
        boundContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    } catch (_: Exception) {
        null
    }

    /**
     * In-memory cache + Robolectric/layoutlib fallback. Uses [NULL] sentinel because
     * ConcurrentHashMap rejects null values.
     */
    private val hasRealSp: Boolean get() = sp != null

    private val memFallback = ConcurrentHashMap<String, Any>()
    private val memListeners = java.util.concurrent.CopyOnWriteArraySet<SharedPreferences.OnSharedPreferenceChangeListener>()
    private class BatchState(val editor: SharedPreferences.Editor?) {
        var depth: Int = 0
        val keys = LinkedHashSet<String>()
        val rollback = LinkedHashMap<String, Any?>()
    }

    private val batchStateTL = ThreadLocal<BatchState>()

    private fun clearAllParsedCaches() {
        cacheHiddenPkgs = null
        cacheCustomLabels = null
        cacheCustomIcons = null
        cacheRecentComps = null
        cacheFolderApps = null
        cacheHabitDates = null
        cacheWidgetSurfaces = null
        cacheBentoPages = null
        cacheMindfulPkgs = null
    }

    /** Groups multiple preference writes into a single SharedPreferences apply() and single state notification. */
    fun editBatch(block: NothingPrefs.() -> Unit) {
        val existing = batchStateTL.get()
        val outer = existing == null
        val state = existing ?: BatchState(sp?.edit()).also { batchStateTL.set(it) }
        state.depth++
        var succeeded = false
        try {
            block()
            succeeded = true
        } finally {
            state.depth--
            if (outer) {
                batchStateTL.remove()
                val keys = ArrayList(state.keys)
                if (succeeded) {
                    state.editor?.apply()
                    if (keys.isNotEmpty()) {
                        val dispatch = {
                            if (!hasRealSp) {
                                keys.forEach { k -> memListeners.forEach { it.onSharedPreferenceChanged(null, k) } }
                            }
                            com.nothinglauncher.core.LauncherStateStore.notifyKeysChanged(keys)
                        }
                        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
                            dispatch()
                        } else {
                            android.os.Handler(android.os.Looper.getMainLooper()).post(dispatch)
                        }
                    }
                } else {
                    for ((k, prev) in state.rollback) {
                        if (prev == null) memFallback.remove(k) else memFallback[k] = prev
                    }
                    clearAllParsedCaches()
                }
            }
        }
    }

    private fun put(key: String, value: Any?, write: SharedPreferences.Editor.() -> Unit) {
        val activeBatch = batchStateTL.get()
        if (activeBatch != null && activeBatch.depth > 0) {
            if (!activeBatch.rollback.containsKey(key)) {
                activeBatch.rollback[key] = memFallback[key]
            }
            memFallback[key] = value ?: NULL
            activeBatch.editor?.write()
            activeBatch.keys.add(key)
            return
        }
        memFallback[key] = value ?: NULL
        sp?.edit()?.apply {
            write()
            // Asynchronous disk flush avoids main-thread fsync stalls; memFallback stays immediately consistent.
            apply()
        }
        if (!hasRealSp) {
            memListeners.forEach { it.onSharedPreferenceChanged(null, key) }
        }
        com.nothinglauncher.core.LauncherStateStore.notifyKeyChanged(key)
    }

    private fun mem(key: String): Any? = when (val v = memFallback[key]) {
        null -> Unset
        NULL -> null
        else -> v
    }

    @androidx.annotation.VisibleForTesting
    internal fun clearMemCacheForTest(key: String) {
        memFallback.remove(key)
    }

    private object Unset

    private fun getBool(key: String, def: Boolean): Boolean {
        mem(key).let { if (it !== Unset) return it as? Boolean ?: def }
        val loaded = sp?.getBoolean(key, def) ?: def
        memFallback[key] = loaded
        return loaded
    }

    private fun putBool(key: String, v: Boolean) = put(key, v) { putBoolean(key, v) }

    private fun getInt(key: String, def: Int): Int {
        mem(key).let { if (it !== Unset) return it as? Int ?: def }
        val loaded = sp?.getInt(key, def) ?: def
        memFallback[key] = loaded
        return loaded
    }

    private fun putInt(key: String, v: Int) = put(key, v) { putInt(key, v) }

    private fun getLong(key: String, def: Long): Long {
        mem(key).let { if (it !== Unset) return it as? Long ?: def }
        val loaded = sp?.getLong(key, def) ?: def
        memFallback[key] = loaded
        return loaded
    }

    private fun putLong(key: String, v: Long) = put(key, v) { putLong(key, v) }

    private fun getStr(key: String, def: String = ""): String {
        mem(key).let { if (it !== Unset) return (it as? String) ?: def }
        val loaded = sp?.getString(key, def) ?: def
        memFallback[key] = loaded
        return loaded
    }

    private fun getNullableStr(key: String): String? {
        mem(key).let { if (it !== Unset) return it as? String }
        val loaded = sp?.getString(key, null)
        memFallback[key] = loaded ?: NULL
        return loaded
    }

    private fun putStr(key: String, v: String?) = put(key, v) {
        if (v == null) remove(key) else putString(key, v)
    }

    var weatherCity: String
        get() = getStr(K_WEATHER_CITY)
        set(value) = putStr(K_WEATHER_CITY, value.trim())

    var weatherCache: String?
        get() = getNullableStr(K_WEATHER_CACHE)
        set(value) = putStr(K_WEATHER_CACHE, value)

    var background: Background
        get() = Background.entries.getOrElse(getInt(K_BACKGROUND, Background.SILK.ordinal)) { Background.SILK }
        set(value) = putInt(K_BACKGROUND, value.ordinal)

    var showSeconds: Boolean
        get() = getBool(K_SECONDS, false)
        set(value) = putBool(K_SECONDS, value)

    var iconsRenderedNight: Int
        get() = getInt(K_ICONS_NIGHT, -1)
        set(value) = putInt(K_ICONS_NIGHT, value)

    var defaultTilesPlaced: Boolean
        get() = getBool(K_TILES_PLACED, false)
        set(value) = putBool(K_TILES_PLACED, value)

    var visualQuality: VisualQuality
        get() = VisualQuality.entries.getOrElse(getInt(K_QUALITY, 0)) { VisualQuality.AUTO }
        set(value) = putInt(K_QUALITY, value.ordinal)

    var memoryPressureSeen: Boolean
        get() = getBool(K_MEM_PRESSURE, false)
        set(value) = putBool(K_MEM_PRESSURE, value)

    var lastExitCheck: Long
        get() = getLong(K_EXIT_CHECK, 0L)
        set(value) = putLong(K_EXIT_CHECK, value)

    var defaultsApplied: Boolean
        get() = getBool(K_DEFAULTS_APPLIED, false)
        set(value) = putBool(K_DEFAULTS_APPLIED, value)

    // --- v13 personalization, physics, Essential Space & tools ---

    var accentPalette: AccentTheme.Palette
        get() = AccentTheme.Palette.entries.getOrElse(getInt(K_ACCENT_PALETTE, AccentTheme.Palette.COBALT.ordinal)) { AccentTheme.Palette.COBALT }
        set(value) = putInt(K_ACCENT_PALETTE, value.ordinal)

    var iconStyle: IconStyle
        get() = IconStyle.entries.getOrElse(getInt(K_ICON_STYLE, IconStyle.COLOR.ordinal)) { IconStyle.COLOR }
        set(value) = putInt(K_ICON_STYLE, value.ordinal)

    var iconShape: IconShape
        get() = IconShape.entries.getOrElse(getInt(K_ICON_SHAPE, IconShape.SQUIRCLE.ordinal)) { IconShape.SQUIRCLE }
        set(value) = putInt(K_ICON_SHAPE, value.ordinal)

    var iconPackPackage: String
        get() = getStr(K_ICON_PACK)
        set(value) = putStr(K_ICON_PACK, value.trim())

    var hideHomeLabels: Boolean
        get() = getBool(K_HIDE_HOME_LABELS, false)
        set(value) = putBool(K_HIDE_HOME_LABELS, value)

    var showSearchPill: Boolean
        get() = getBool(K_SHOW_SEARCH_PILL, true)
        set(value) = putBool(K_SHOW_SEARCH_PILL, value)

    var showMascot: Boolean
        get() = getBool(K_SHOW_MASCOT, false)
        set(value) = putBool(K_SHOW_MASCOT, value)

    var pipPresenceMode: PipPresenceMode
        get() = PipPresenceMode.entries.getOrElse(getInt(K_PIP_PRESENCE, PipPresenceMode.WIDGET_ONLY.ordinal)) {
            PipPresenceMode.WIDGET_ONLY
        }
        set(value) = putInt(K_PIP_PRESENCE, value.ordinal)

    var pipWhispersEnabled: Boolean
        get() = getBool(K_PIP_WHISPERS, true)
        set(value) = putBool(K_PIP_WHISPERS, value)

    var pipAmbientEnabled: Boolean
        get() = getBool(K_PIP_AMBIENT, true)
        set(value) = putBool(K_PIP_AMBIENT, value)

    var pipSoundChirps: Boolean
        get() = getBool(K_PIP_CHIRPS, false)
        set(value) = putBool(K_PIP_CHIRPS, value)

    var pipAnchor: PipAnchor
        get() = PipAnchor.entries.getOrElse(getInt(K_PIP_ANCHOR, PipAnchor.DOCK_RIGHT.ordinal)) {
            PipAnchor.DOCK_RIGHT
        }
        set(value) = putInt(K_PIP_ANCHOR, value.ordinal)

    var pipAnchorX01: Float
        get() = (getInt(K_PIP_ANCHOR_X, 860).coerceIn(0, 1000)) / 1000f
        set(value) = putInt(K_PIP_ANCHOR_X, (value.coerceIn(0f, 1f) * 1000f).toInt())

    var pipAnchorY01: Float
        get() = (getInt(K_PIP_ANCHOR_Y, 800).coerceIn(0, 1000)) / 1000f
        set(value) = putInt(K_PIP_ANCHOR_Y, (value.coerceIn(0f, 1f) * 1000f).toInt())

    var pipFinish: PipFinish
        get() = PipFinish.entries.getOrElse(getInt(K_PIP_FINISH, PipFinish.STEEL.ordinal)) {
            PipFinish.STEEL
        }
        set(value) = putInt(K_PIP_FINISH, value.ordinal)

    var pipFlair: PipFlair
        get() = PipFlair.entries.getOrElse(getInt(K_PIP_FLAIR, PipFlair.BEACON.ordinal)) {
            PipFlair.BEACON
        }
        set(value) = putInt(K_PIP_FLAIR, value.ordinal)

    var folderLayoutName: String
        get() = getStr("folder_layout_v0", "GRID")
        set(value) = putStr("folder_layout_v0", value)

    var pipStageSize: PipStageSize
        get() = PipStageSize.entries.getOrElse(getInt(K_PIP_SIZE, PipStageSize.STANDARD.ordinal)) {
            PipStageSize.STANDARD
        }
        set(value) = putInt(K_PIP_SIZE, value.ordinal)

    var pipTapAction: PipTapAction
        get() = PipTapAction.entries.getOrElse(getInt(K_PIP_TAP_ACTION, PipTapAction.WHISPER.ordinal)) {
            PipTapAction.WHISPER
        }
        set(value) = putInt(K_PIP_TAP_ACTION, value.ordinal)

    var pipPinnedMood: String
        get() = getStr(K_PIP_PINNED_MOOD)
        set(value) = putStr(K_PIP_PINNED_MOOD, value.trim())

    var pipName: String
        get() = getStr(K_PIP_NAME, "Pip").ifBlank { "Pip" }
        set(value) = putStr(K_PIP_NAME, value.trim().take(16).ifBlank { "Pip" })

    var pipInteractionCount: Int
        get() = getInt(K_PIP_INTERACTIONS, 0).coerceIn(0, 999_999)
        set(value) = putInt(K_PIP_INTERACTIONS, value.coerceIn(0, 999_999))

    var pipLastGreetDate: String
        get() = getStr(K_PIP_LAST_GREET_DATE)
        set(value) = putStr(K_PIP_LAST_GREET_DATE, value.trim())

    fun recordPipInteraction(weight: Int = 1) {
        if (weight <= 0) return
        pipInteractionCount = (pipInteractionCount + weight).coerceAtMost(999_999)
    }

    fun resolvePinnedMood(): MascotView.Mood? {
        val raw = pipPinnedMood
        if (raw.isBlank()) return null
        return MascotView.Mood.entries.firstOrNull { it.name == raw }
    }

    fun resetPipPerch() {
        pipAnchor = PipAnchor.DOCK_RIGHT
        pipAnchorX01 = 0.86f
        pipAnchorY01 = 0.80f
    }

    var drawerLayoutMode: DrawerLayoutMode
        get() = DrawerLayoutMode.entries.getOrElse(getInt(K_DRAWER_MODE, 0)) { DrawerLayoutMode.GRID }
        set(value) = putInt(K_DRAWER_MODE, value.ordinal)

    var showDrawerRecents: Boolean
        get() = getBool(K_DRAWER_RECENTS, false)
        set(value) = putBool(K_DRAWER_RECENTS, value)

    var tactileSound: Boolean
        get() = getBool(K_TACTILE_SOUND, false)
        set(value) = putBool(K_TACTILE_SOUND, value)

    var nightDimDots: Boolean
        get() = getBool(K_NIGHT_DIM, false)
        set(value) = putBool(K_NIGHT_DIM, value)

    var focusMode: Boolean
        get() = getBool(K_FOCUS_MODE, false)
        set(value) = putBool(K_FOCUS_MODE, value)

    var caffeineEnabled: Boolean
        get() = getBool(K_CAFFEINE, false)
        set(value) = putBool(K_CAFFEINE, value)

    var essentialNote: String
        get() = getStr(K_ESSENTIAL_NOTE)
        set(value) = putStr(K_ESSENTIAL_NOTE, value.trim())

    var clockFaceMode: Int
        get() = getInt(K_CLOCK_FACE, 0).coerceIn(0, 4)
        set(value) = putInt(K_CLOCK_FACE, value.coerceIn(0, 4))

    var clockFrameless: Boolean
        get() = getBool(K_CLOCK_FRAMELESS, true)
        set(value) = putBool(K_CLOCK_FRAMELESS, value)

    var worldClockZoneId: String
        get() = getStr(K_WORLD_ZONE, "UTC").ifBlank { "UTC" }
        set(value) = putStr(K_WORLD_ZONE, value.trim().ifBlank { "UTC" })

    var swipeDownAction: GestureAction
        get() = GestureAction.entries.getOrElse(getInt(K_GESTURE_DOWN, GestureAction.NOTIFICATIONS.ordinal)) { GestureAction.NOTIFICATIONS }
        set(value) = putInt(K_GESTURE_DOWN, value.ordinal)

    var doubleTapAction: GestureAction
        get() = GestureAction.entries.getOrElse(getInt(K_GESTURE_DOUBLE_TAP, GestureAction.LOCK_SCREEN.ordinal)) { GestureAction.LOCK_SCREEN }
        set(value) = putInt(K_GESTURE_DOUBLE_TAP, value.ordinal)

    var pinchAction: GestureAction
        get() = GestureAction.entries.getOrElse(getInt(K_GESTURE_PINCH, GestureAction.CUSTOMIZE.ordinal)) { GestureAction.CUSTOMIZE }
        set(value) = putInt(K_GESTURE_PINCH, value.ordinal)

    var onboardingDone: Boolean
        get() = getBool(K_ONBOARDING_DONE, false)
        set(value) = putBool(K_ONBOARDING_DONE, value)

    var lockHomeLayout: Boolean
        get() = getBool(K_LOCK_HOME, false)
        set(value) = putBool(K_LOCK_HOME, value)

    var bentoStackPage: Int
        get() = getInt(K_BENTO_PAGE, 0).coerceIn(0, 4)
        set(value) = putInt(K_BENTO_PAGE, value.coerceIn(0, 4))

    var habitTitle: String
        get() = getStr(K_HABIT_TITLE, "FOCUS").ifBlank { "FOCUS" }
        set(value) = putStr(K_HABIT_TITLE, value.trim().ifBlank { "FOCUS" })

    private class ParsedCache<T>(val raw: String, val value: T)

    @Volatile private var cacheHabitDates: ParsedCache<Set<String>>? = null
    @Volatile private var cacheHiddenPkgs: ParsedCache<Set<String>>? = null
    @Volatile private var cacheCustomLabels: ParsedCache<Map<String, String>>? = null
    @Volatile private var cacheCustomIcons: ParsedCache<Map<String, String>>? = null
    @Volatile private var cacheRecentComps: ParsedCache<List<String>>? = null
    @Volatile private var cacheFolderApps: ParsedCache<List<String>>? = null
    @Volatile private var cacheBentoPages: ParsedCache<List<String>>? = null
    @Volatile private var cacheWidgetSurfaces: ParsedCache<Map<String, String>>? = null

    var habitDates: Set<String>
        get() {
            val raw = getStr(K_HABIT_DATES)
            val hit = cacheHabitDates
            if (hit != null && hit.raw == raw) return hit.value
            val parsed = parseStringSet(raw)
            cacheHabitDates = ParsedCache(raw, parsed)
            return parsed
        }
        set(value) {
            val snapshot = value.toSet()
            val encoded = encodeStringSet(snapshot)
            cacheHabitDates = ParsedCache(encoded, snapshot)
            putStr(K_HABIT_DATES, encoded)
            val streak = com.nothinglauncher.widgets.HabitMatrixWidget.computeStreak(snapshot)
            if (streak > habitBestStreak) habitBestStreak = streak
        }

    var hiddenPackages: Set<String>
        get() {
            val raw = getStr(K_HIDDEN_PACKAGES)
            val hit = cacheHiddenPkgs
            if (hit != null && hit.raw == raw) return hit.value
            val parsed = parseStringSet(raw)
            cacheHiddenPkgs = ParsedCache(raw, parsed)
            return parsed
        }
        set(value) {
            val snapshot = value.toSet()
            val encoded = encodeStringSet(snapshot)
            cacheHiddenPkgs = ParsedCache(encoded, snapshot)
            putStr(K_HIDDEN_PACKAGES, encoded)
            if (snapshot.isNotEmpty()) {
                val filteredRecent = recentComponents.filter { it.substringBefore('/') !in snapshot }
                if (filteredRecent != recentComponents) recentComponents = filteredRecent
                val filteredFolder = quickFolderApps.filter { it.substringBefore('/') !in snapshot }
                if (filteredFolder != quickFolderApps) quickFolderApps = filteredFolder
                if (maxAppComponent.isNotBlank() && maxAppComponent.substringBefore('/') in snapshot) {
                    maxAppComponent = ""
                }
                val rawMindful = parseStringSet(getStr(K_MINDFUL_PACKAGES))
                val filteredMindful = rawMindful.filter { it !in snapshot }.toSet()
                if (filteredMindful != rawMindful) {
                    val mindfulEncoded = encodeStringSet(filteredMindful)
                    cacheMindfulPkgs = ParsedCache(mindfulEncoded, filteredMindful)
                    putStr(K_MINDFUL_PACKAGES, mindfulEncoded)
                }
            }
        }

    var customAppLabels: Map<String, String>
        get() {
            val raw = getStr(K_CUSTOM_LABELS)
            val hit = cacheCustomLabels
            if (hit != null && hit.raw == raw) return hit.value
            val parsed = parseStringMap(raw)
            cacheCustomLabels = ParsedCache(raw, parsed)
            return parsed
        }
        set(value) {
            val snapshot = LinkedHashMap(value)
            val encoded = encodeStringMap(snapshot)
            cacheCustomLabels = ParsedCache(encoded, snapshot)
            putStr(K_CUSTOM_LABELS, encoded)
        }

    var customAppIcons: Map<String, String>
        get() {
            val raw = getStr(K_CUSTOM_ICONS)
            val hit = cacheCustomIcons
            if (hit != null && hit.raw == raw) return hit.value
            val parsed = parseStringMap(raw)
            cacheCustomIcons = ParsedCache(raw, parsed)
            return parsed
        }
        set(value) {
            val snapshot = LinkedHashMap(value)
            val encoded = encodeStringMap(snapshot)
            cacheCustomIcons = ParsedCache(encoded, snapshot)
            putStr(K_CUSTOM_ICONS, encoded)
        }

    var bentoStackPages: List<String>
        get() {
            val raw = getStr(K_BENTO_PAGES)
            val hit = cacheBentoPages
            if (hit != null && hit.raw == raw) return hit.value
            val parsed = parseStringList(raw).ifEmpty { DEFAULT_BENTO_PAGES }
            cacheBentoPages = ParsedCache(raw, parsed)
            return parsed
        }
        set(value) {
            val snapshot = value.filter { it in DEFAULT_BENTO_PAGES }.distinct().ifEmpty { DEFAULT_BENTO_PAGES }
            val encoded = JSONArray(snapshot).toString()
            cacheBentoPages = ParsedCache(encoded, snapshot)
            putStr(K_BENTO_PAGES, encoded)
        }

    var recentComponents: List<String>
        get() {
            val raw = getStr(K_RECENT_APPS)
            val hit = cacheRecentComps
            if (hit != null && hit.raw == raw) return hit.value
            val parsed = parseStringList(raw)
            cacheRecentComps = ParsedCache(raw, parsed)
            return parsed
        }
        set(value) {
            val snapshot = value.take(8)
            val encoded = JSONArray(snapshot).toString()
            cacheRecentComps = ParsedCache(encoded, snapshot)
            putStr(K_RECENT_APPS, encoded)
        }

    fun recordAppLaunch(componentFlat: String) {
        if (componentFlat.isBlank()) return
        val pkg = componentFlat.substringBefore('/')
        if (pkg.isNotEmpty() && pkg in hiddenPackages) return
        val current = recentComponents
        if (current.firstOrNull() == componentFlat) return
        val next = ArrayList<String>(8)
        next += componentFlat
        for (item in current) {
            if (item != componentFlat) {
                next += item
                if (next.size == 8) break
            }
        }
        recentComponents = next
    }

    // Focus timer & stopwatch shared state
    var timerDurationMs: Long
        get() = getLong(K_TIMER_DURATION, 25 * 60_000L).coerceAtLeast(60_000L)
        set(value) = putLong(K_TIMER_DURATION, value.coerceAtLeast(60_000L))

    var timerRemainingMs: Long
        get() = getLong(K_TIMER_REMAINING, timerDurationMs).coerceAtLeast(0L)
        set(value) = putLong(K_TIMER_REMAINING, value.coerceAtLeast(0L))

    var timerEndAtMs: Long
        get() = getLong(K_TIMER_END_AT, 0L)
        set(value) = putLong(K_TIMER_END_AT, value)

    var timerRunning: Boolean
        get() = getBool(K_TIMER_RUNNING, false)
        set(value) = putBool(K_TIMER_RUNNING, value)

    var timerStopwatchMode: Boolean
        get() = getBool(K_TIMER_STOPWATCH, false)
        set(value) = putBool(K_TIMER_STOPWATCH, value)

    var stopwatchAccumMs: Long
        get() = getLong(K_SW_ACCUM, 0L)
        set(value) = putLong(K_SW_ACCUM, value)

    var stopwatchStartMs: Long
        get() = getLong(K_SW_START, 0L)
        set(value) = putLong(K_SW_START, value)

    // Pinned quick folder / max app tile bindings
    var maxAppComponent: String
        get() = getStr(K_MAX_APP)
        set(value) = putStr(K_MAX_APP, value.trim())

    var quickFolderTitle: String
        get() = getStr(K_FOLDER_TITLE, "ESSENTIALS").ifBlank { "ESSENTIALS" }
        set(value) = putStr(K_FOLDER_TITLE, value.trim().ifBlank { "ESSENTIALS" })

    var quickFolderApps: List<String>
        get() {
            val raw = getStr(K_FOLDER_APPS)
            val hit = cacheFolderApps
            if (hit != null && hit.raw == raw) return hit.value
            val parsed = parseStringList(raw)
            cacheFolderApps = ParsedCache(raw, parsed)
            return parsed
        }
        set(value) {
            val snapshot = value.take(4)
            val encoded = JSONArray(snapshot).toString()
            cacheFolderApps = ParsedCache(encoded, snapshot)
            putStr(K_FOLDER_APPS, encoded)
        }

    fun widgetSurface(widgetKey: String): AccentTheme.WidgetSurface {
        val name = allWidgetSurfaces()[widgetKey] ?: return AccentTheme.WidgetSurface.DEFAULT
        return AccentTheme.WidgetSurface.entries.firstOrNull { it.name == name }
            ?: AccentTheme.WidgetSurface.DEFAULT
    }

    fun setWidgetSurface(widgetKey: String, surface: AccentTheme.WidgetSurface) {
        val map = allWidgetSurfaces().toMutableMap()
        if (surface == AccentTheme.WidgetSurface.DEFAULT) map.remove(widgetKey) else map[widgetKey] = surface.name
        val encoded = encodeStringMap(map)
        cacheWidgetSurfaces = ParsedCache(encoded, map)
        putStr(K_WIDGET_SURFACES, encoded)
    }

    fun clearAllWidgetSurfaces() {
        cacheWidgetSurfaces = ParsedCache("", emptyMap())
        putStr(K_WIDGET_SURFACES, "")
    }

    var focusAutoSound: Boolean
        get() = getBool(K_FOCUS_AUTO_SOUND, false)
        set(value) = putBool(K_FOCUS_AUTO_SOUND, value)

    var focusSessionsDate: String
        get() = getStr(K_FOCUS_SESSIONS_DATE)
        set(value) = putStr(K_FOCUS_SESSIONS_DATE, value.trim())

    var focusSessionsCount: Int
        get() = getInt(K_FOCUS_SESSIONS_COUNT, 0).coerceIn(0, 500)
        set(value) = putInt(K_FOCUS_SESSIONS_COUNT, value.coerceIn(0, 500))

    var focusMinutesToday: Int
        get() = getInt(K_FOCUS_MINUTES_TODAY, 0).coerceIn(0, 1440)
        set(value) = putInt(K_FOCUS_MINUTES_TODAY, value.coerceIn(0, 1440))

    var deskKeepAwake: Boolean
        get() = getBool(K_DESK_KEEP_AWAKE, true)
        set(value) = putBool(K_DESK_KEEP_AWAKE, value)

    var deskBurnInShift: Boolean
        get() = getBool(K_DESK_BURN_IN_SHIFT, true)
        set(value) = putBool(K_DESK_BURN_IN_SHIFT, value)

    var deskMode: Int
        get() = getInt(K_DESK_MODE, 0).coerceIn(0, 3)
        set(value) = putInt(K_DESK_MODE, value.coerceIn(0, 3))

    var kineticMode: Int
        get() = getInt(K_KINETIC_MODE, 0).coerceIn(0, 2)
        set(value) = putInt(K_KINETIC_MODE, value.coerceIn(0, 2))

    var soundscapePreset: Int
        get() = getInt(K_SOUNDSCAPE_PRESET, 1).coerceIn(1, 3)
        set(value) = putInt(K_SOUNDSCAPE_PRESET, value.coerceIn(1, 3))

    var deskGlyphPattern: Int
        get() = getInt(K_DESK_GLYPH_PATTERN, 0).coerceIn(0, 3)
        set(value) = putInt(K_DESK_GLYPH_PATTERN, value.coerceIn(0, 3))

    var soundscapeGain: Float
        get() = (getInt(K_SOUNDSCAPE_GAIN, 70).coerceIn(25, 100)) / 100f
        set(value) = putInt(K_SOUNDSCAPE_GAIN, (value * 100f).toInt().coerceIn(25, 100))

    var habitBestStreak: Int
        get() = getInt(K_HABIT_BEST_STREAK, 0).coerceIn(0, 3650)
        set(value) = putInt(K_HABIT_BEST_STREAK, value.coerceIn(0, 3650))

    // --- v25 Living Modes, Mindful Pause, Daily Intention & Ultra Zero-Idle ---

    var ultraEcoMode: Boolean
        get() = getBool(K_ULTRA_ECO, false)
        set(value) = putBool(K_ULTRA_ECO, value)

    var homeMode: com.nothinglauncher.mindful.FocusModes.HomeMode
        get() = com.nothinglauncher.mindful.FocusModes.HomeMode.entries
            .getOrElse(getInt(K_HOME_MODE, com.nothinglauncher.mindful.FocusModes.HomeMode.AUTO.ordinal)) {
                com.nothinglauncher.mindful.FocusModes.HomeMode.AUTO
            }
        set(value) = putInt(K_HOME_MODE, value.ordinal)

    var autoScheduleModes: Boolean
        get() = getBool(K_AUTO_SCHEDULE_MODES, false)
        set(value) = putBool(K_AUTO_SCHEDULE_MODES, value)

    var dailyIntention: String
        get() = getStr(K_DAILY_INTENTION)
        set(value) = putStr(K_DAILY_INTENTION, value.trim().take(72))

    var dailyIntentionDate: String
        get() = getStr(K_DAILY_INTENTION_DATE)
        set(value) = putStr(K_DAILY_INTENTION_DATE, value.trim())

    var mindfulPauseEnabled: Boolean
        get() = getBool(K_MINDFUL_ENABLED, true)
        set(value) = putBool(K_MINDFUL_ENABLED, value)

    var mindfulPauseSeconds: Int
        get() = getInt(K_MINDFUL_SECONDS, 4).coerceIn(2, 15)
        set(value) = putInt(K_MINDFUL_SECONDS, value.coerceIn(2, 15))

    var mindfulStrengthenInModes: Boolean
        get() = getBool(K_MINDFUL_STRENGTHEN, true)
        set(value) = putBool(K_MINDFUL_STRENGTHEN, value)

    @Volatile private var cacheMindfulPkgs: ParsedCache<Set<String>>? = null

    var mindfulPackages: Set<String>
        get() {
            val raw = getStr(K_MINDFUL_PACKAGES)
            val hidden = hiddenPackages
            val hit = cacheMindfulPkgs
            if (hit != null && hit.raw == raw) {
                return if (hidden.isEmpty()) hit.value else hit.value.filterNot { it in hidden }.toSet()
            }
            val parsed = parseStringSet(raw)
            cacheMindfulPkgs = ParsedCache(raw, parsed)
            return if (hidden.isEmpty()) parsed else parsed.filterNot { it in hidden }.toSet()
        }
        set(value) {
            val hidden = hiddenPackages
            val snapshot = value.filter { PACKAGE_REGEX.matches(it) && it !in hidden }.toSet()
            val encoded = encodeStringSet(snapshot)
            cacheMindfulPkgs = ParsedCache(encoded, snapshot)
            putStr(K_MINDFUL_PACKAGES, encoded)
        }

    var mindfulSavedDate: String
        get() = getStr(K_MINDFUL_SAVED_DATE)
        set(value) = putStr(K_MINDFUL_SAVED_DATE, value.trim())

    var mindfulSavedToday: Int
        get() = getInt(K_MINDFUL_SAVED_TODAY, 0).coerceIn(0, 9999)
        set(value) = putInt(K_MINDFUL_SAVED_TODAY, value.coerceIn(0, 9999))

    var mindfulTotalSaved: Int
        get() = getInt(K_MINDFUL_TOTAL_SAVED, 0).coerceIn(0, 999_999)
        set(value) = putInt(K_MINDFUL_TOTAL_SAVED, value.coerceIn(0, 999_999))

    var mindfulOpensDate: String
        get() = getStr(K_MINDFUL_OPENS_DATE)
        set(value) = putStr(K_MINDFUL_OPENS_DATE, value.trim())

    var mindfulOpensJson: String
        get() = getStr(K_MINDFUL_OPENS_JSON)
        set(value) = putStr(K_MINDFUL_OPENS_JSON, value)

    fun allWidgetSurfaces(): Map<String, String> {
        val raw = getStr(K_WIDGET_SURFACES)
        val hit = cacheWidgetSurfaces
        if (hit != null && hit.raw == raw) return hit.value
        val parsed = parseStringMap(raw)
        cacheWidgetSurfaces = ParsedCache(raw, parsed)
        return parsed
    }

    enum class ImportStatus {
        SUCCESS,
        INVALID_FORMAT,
        PASSPHRASE_REQUIRED,
        WRONG_PASSPHRASE
    }

    @JvmOverloads
    fun exportToJson(vaultPassphrase: CharArray? = null): String = JSONObject().apply {
        val hidden = hiddenPackages
        val visibleLabels = if (hidden.isEmpty()) {
            customAppLabels
        } else {
            customAppLabels.filterKeys { it.substringBefore('/') !in hidden }
        }
        val visibleCustomIcons = if (hidden.isEmpty()) {
            customAppIcons
        } else {
            customAppIcons.filterKeys { it.substringBefore('/') !in hidden }
        }
        val safeMaxComp = maxAppComponent
            .takeIf { it.isNotBlank() && it.substringBefore('/') !in hidden }
            .orEmpty()
        val safeFolderApps = quickFolderApps.filter { it.substringBefore('/') !in hidden }

        put("version", 18)
        put("background", background.name)
        put("visualQuality", visualQuality.name)
        put("accentPalette", accentPalette.name)
        put("iconStyle", iconStyle.name)
        put("iconShape", iconShape.name)
        put("iconPackPackage", iconPackPackage)
        put("showSeconds", showSeconds)
        put("hideHomeLabels", hideHomeLabels)
        put("showSearchPill", showSearchPill)
        put("showMascot", showMascot)
        put("pipPresenceMode", pipPresenceMode.name)
        put("pipWhispersEnabled", pipWhispersEnabled)
        put("pipAmbientEnabled", pipAmbientEnabled)
        put("pipSoundChirps", pipSoundChirps)
        put("pipAnchor", pipAnchor.name)
        put("pipAnchorX01", (pipAnchorX01 * 1000f).toInt())
        put("pipAnchorY01", (pipAnchorY01 * 1000f).toInt())
        put("pipFinish", pipFinish.name)
        put("pipFlair", pipFlair.name)
        put("pipStageSize", pipStageSize.name)
        put("pipTapAction", pipTapAction.name)
        put("pipPinnedMood", pipPinnedMood)
        put("pipName", pipName)
        put("pipInteractionCount", pipInteractionCount)
        put("drawerLayoutMode", drawerLayoutMode.name)
        put("showDrawerRecents", showDrawerRecents)
        put("tactileSound", tactileSound)
        put("nightDimDots", nightDimDots)
        put("focusMode", focusMode)
        put("weatherCity", weatherCity)
        put("essentialNote", essentialNote)
        put("clockFaceMode", clockFaceMode)
        put("clockFrameless", clockFrameless)
        put("worldClockZoneId", worldClockZoneId)
        put("swipeDownAction", swipeDownAction.name)
        put("doubleTapAction", doubleTapAction.name)
        put("pinchAction", pinchAction.name)
        put("habitTitle", habitTitle)
        put("habitDates", JSONArray(habitDates.toList()))
        // Security: never emit cleartext hiddenPackages in JSON exports.
        put("customAppLabels", JSONObject(visibleLabels))
        put("customAppIcons", JSONObject(visibleCustomIcons))
        put("lockHomeLayout", lockHomeLayout)
        put("bentoStackPage", bentoStackPage)
        put("bentoStackPages", JSONArray(bentoStackPages))
        put("maxAppComponent", safeMaxComp)
        put("quickFolderTitle", quickFolderTitle)
        put("quickFolderApps", JSONArray(safeFolderApps))
        put("widgetSurfaces", JSONObject(allWidgetSurfaces()))
        put("deskKeepAwake", deskKeepAwake)
        put("deskBurnInShift", deskBurnInShift)
        put("deskMode", deskMode)
        put("kineticMode", kineticMode)
        put("soundscapePreset", soundscapePreset)
        put("deskGlyphPattern", deskGlyphPattern)
        put("soundscapeGain", (soundscapeGain * 100f).toInt())
        put("habitBestStreak", habitBestStreak)
        put("focusAutoSound", focusAutoSound)
        put("focusSessionsDate", focusSessionsDate)
        put("focusSessionsCount", focusSessionsCount)
        put("focusMinutesToday", focusMinutesToday)
        put("ultraEcoMode", ultraEcoMode)
        put("homeMode", homeMode.name)
        put("autoScheduleModes", autoScheduleModes)
        put("dailyIntention", dailyIntention)
        put("dailyIntentionDate", dailyIntentionDate)
        put("mindfulPauseEnabled", mindfulPauseEnabled)
        put("mindfulPauseSeconds", mindfulPauseSeconds)
        put("mindfulStrengthenInModes", mindfulStrengthenInModes)
        put("mindfulPackages", JSONArray(mindfulPackages.filter { it !in hidden }.sorted()))
        put("mindfulTotalSaved", mindfulTotalSaved)
        if (vaultPassphrase != null && vaultPassphrase.isNotEmpty()) {
            val hiddenLabels = customAppLabels.filterKeys { it.substringBefore('/') in hidden }
            val hiddenIcons = customAppIcons.filterKeys { it.substringBefore('/') in hidden }
            put(
                "encryptedVault",
                com.nothinglauncher.security.BackupCrypto.encryptVault(
                    com.nothinglauncher.security.BackupCrypto.VaultPayload(hidden, hiddenLabels, hiddenIcons),
                    vaultPassphrase
                )
            )
        }
    }.toString(2)

    @JvmOverloads
    fun importFromJson(
        raw: String,
        vaultPassphrase: CharArray? = null,
        allowLegacyPlaintextVault: Boolean = false
    ): Boolean = importBackup(raw, vaultPassphrase, allowLegacyPlaintextVault) == ImportStatus.SUCCESS

    /**
     * Validates schema and decrypts any `"encryptedVault"` payload BEFORE mutating any preference,
     * failing closed on invalid JSON, bad schema version, deeply nested JSON, or missing/wrong passphrase.
     */
    fun importBackup(
        raw: String,
        vaultPassphrase: CharArray? = null,
        allowLegacyPlaintextVault: Boolean = false
    ): ImportStatus {
        if (raw.length > MAX_IMPORT_JSON_CHARS || !isSafeJsonDepth(raw)) return ImportStatus.INVALID_FORMAT
        return try {
            val o = JSONObject(raw)
            val schemaVersion = o.opt("version") as? Int ?: return ImportStatus.INVALID_FORMAT
            if (schemaVersion !in 1..1000) return ImportStatus.INVALID_FORMAT

            if (o.has("encryptedVault") && o.optJSONObject("encryptedVault") == null) {
                return ImportStatus.INVALID_FORMAT
            }
            val encryptedVault = o.optJSONObject("encryptedVault")
            val decryptedVault = if (encryptedVault != null) {
                val pass = vaultPassphrase
                if (pass == null || pass.isEmpty()) {
                    return ImportStatus.PASSPHRASE_REQUIRED
                }
                com.nothinglauncher.security.BackupCrypto.decryptVault(encryptedVault, pass)
                    ?: return ImportStatus.WRONG_PASSPHRASE
            } else {
                null
            }

            // Apply all validated settings in a single batched commit only after schema & vault crypto pass.
            editBatch {
                o.optString("background").takeIf { it.isNotEmpty() }?.let { n ->
                    Background.entries.firstOrNull { it.name == n }?.let { background = it }
                }
                o.optString("visualQuality").takeIf { it.isNotEmpty() }?.let { n ->
                    VisualQuality.entries.firstOrNull { it.name == n }?.let { visualQuality = it }
                }
                o.optString("accentPalette").takeIf { it.isNotEmpty() }?.let { n ->
                    AccentTheme.Palette.entries.firstOrNull { it.name == n }?.let { accentPalette = it }
                }
                o.optString("iconStyle").takeIf { it.isNotEmpty() }?.let { n ->
                    IconStyle.entries.firstOrNull { it.name == n }?.let { iconStyle = it }
                }
                o.optString("iconShape").takeIf { it.isNotEmpty() }?.let { n ->
                    IconShape.entries.firstOrNull { it.name == n }?.let { iconShape = it }
                }
                if (o.has("iconPackPackage")) {
                    val pkg = o.optString("iconPackPackage", "").trim().take(256)
                    if (pkg.isEmpty() || PACKAGE_REGEX.matches(pkg)) iconPackPackage = pkg
                }
                if (o.has("showSeconds")) showSeconds = o.optBoolean("showSeconds", showSeconds)
                if (o.has("hideHomeLabels")) hideHomeLabels = o.optBoolean("hideHomeLabels", hideHomeLabels)
                if (o.has("showSearchPill")) showSearchPill = o.optBoolean("showSearchPill", showSearchPill)
                if (o.has("showMascot")) showMascot = o.optBoolean("showMascot", showMascot)
                o.optString("pipPresenceMode").takeIf { it.isNotEmpty() }?.let { n ->
                    PipPresenceMode.entries.firstOrNull { it.name == n }?.let { pipPresenceMode = it }
                }
                if (o.has("pipWhispersEnabled")) pipWhispersEnabled = o.optBoolean("pipWhispersEnabled", pipWhispersEnabled)
                if (o.has("pipAmbientEnabled")) pipAmbientEnabled = o.optBoolean("pipAmbientEnabled", pipAmbientEnabled)
                if (o.has("pipSoundChirps")) pipSoundChirps = o.optBoolean("pipSoundChirps", pipSoundChirps)
                o.optString("pipAnchor").takeIf { it.isNotEmpty() }?.let { n ->
                    PipAnchor.entries.firstOrNull { it.name == n }?.let { pipAnchor = it }
                }
                if (o.has("pipAnchorX01")) {
                    pipAnchorX01 = o.optInt("pipAnchorX01", 860).coerceIn(0, 1000) / 1000f
                }
                if (o.has("pipAnchorY01")) {
                    pipAnchorY01 = o.optInt("pipAnchorY01", 800).coerceIn(0, 1000) / 1000f
                }
                o.optString("pipFinish").takeIf { it.isNotEmpty() }?.let { n ->
                    PipFinish.entries.firstOrNull { it.name == n }?.let { pipFinish = it }
                }
                o.optString("pipFlair").takeIf { it.isNotEmpty() }?.let { n ->
                    PipFlair.entries.firstOrNull { it.name == n }?.let { pipFlair = it }
                }
                o.optString("pipStageSize").takeIf { it.isNotEmpty() }?.let { n ->
                    PipStageSize.entries.firstOrNull { it.name == n }?.let { pipStageSize = it }
                }
                o.optString("pipTapAction").takeIf { it.isNotEmpty() }?.let { n ->
                    PipTapAction.entries.firstOrNull { it.name == n }?.let { pipTapAction = it }
                }
                if (o.has("pipPinnedMood")) {
                    val rawMood = o.optString("pipPinnedMood", "").trim()
                    pipPinnedMood = if (rawMood.isEmpty() || MascotView.Mood.entries.any { it.name == rawMood }) {
                        rawMood
                    } else {
                        ""
                    }
                }
                if (o.has("pipName")) {
                    pipName = o.optString("pipName", "Pip").trim().take(16).ifBlank { "Pip" }
                }
                if (o.has("pipInteractionCount")) {
                    pipInteractionCount = o.optInt("pipInteractionCount", pipInteractionCount).coerceIn(0, 999_999)
                }
                o.optString("drawerLayoutMode").takeIf { it.isNotEmpty() }?.let { n ->
                    DrawerLayoutMode.entries.firstOrNull { it.name == n }?.let { drawerLayoutMode = it }
                }
                if (o.has("showDrawerRecents")) showDrawerRecents = o.optBoolean("showDrawerRecents", showDrawerRecents)
                if (o.has("tactileSound")) tactileSound = o.optBoolean("tactileSound", tactileSound)
                if (o.has("nightDimDots")) nightDimDots = o.optBoolean("nightDimDots", nightDimDots)
                if (o.has("focusMode")) focusMode = o.optBoolean("focusMode", focusMode)
                if (o.has("weatherCity")) weatherCity = o.optString("weatherCity", "").trim().take(80)
                if (o.has("essentialNote")) essentialNote = o.optString("essentialNote", "").take(2000)
                if (o.has("clockFaceMode")) clockFaceMode = o.optInt("clockFaceMode", 0).coerceIn(0, 4)
                if (o.has("clockFrameless")) clockFrameless = o.optBoolean("clockFrameless", clockFrameless)
                if (o.has("worldClockZoneId")) {
                    val z = o.optString("worldClockZoneId", "UTC").trim()
                    if (isValidZoneId(z)) worldClockZoneId = z
                }
                o.optString("swipeDownAction").takeIf { it.isNotEmpty() }?.let { n ->
                    GestureAction.entries.firstOrNull { it.name == n }?.let { swipeDownAction = it }
                }
                o.optString("doubleTapAction").takeIf { it.isNotEmpty() }?.let { n ->
                    GestureAction.entries.firstOrNull { it.name == n }?.let { doubleTapAction = it }
                }
                o.optString("pinchAction").takeIf { it.isNotEmpty() }?.let { n ->
                    GestureAction.entries.firstOrNull { it.name == n }?.let { pinchAction = it }
                }
                if (o.has("habitTitle")) habitTitle = o.optString("habitTitle", "FOCUS").trim().take(32)
                o.optJSONArray("habitDates")?.let { arr ->
                    val cap = arr.length().coerceAtMost(500)
                    habitDates = (0 until cap)
                        .mapNotNull { arr.optString(it).trim().takeIf { s -> HABIT_DATE_REGEX.matches(s) } }
                        .toSet()
                }

                if (decryptedVault != null) {
                    hiddenPackages = decryptedVault.hiddenPackages
                } else if (allowLegacyPlaintextVault) {
                    o.optJSONArray("hiddenPackages")?.let { arr ->
                        val cap = arr.length().coerceAtMost(500)
                        hiddenPackages = (0 until cap)
                            .mapNotNull { arr.optString(it).trim().takeIf { s -> PACKAGE_REGEX.matches(s) } }
                            .toSet()
                    }
                }

                val currentHidden = hiddenPackages
                o.optJSONObject("customAppLabels")?.let { obj ->
                    val preservedHiddenLabels = if (decryptedVault == null) {
                        customAppLabels.filterKeys { it.substringBefore('/') in currentHidden }
                    } else {
                        emptyMap()
                    }
                    val m = LinkedHashMap<String, String>(preservedHiddenLabels)
                    val keys = obj.keys()
                    while (keys.hasNext() && m.size < 500) {
                        val k = keys.next()
                        val pkg = k.substringBefore('/')
                        if (k.length <= 256 && PACKAGE_REGEX.matches(pkg) && pkg !in currentHidden) {
                            val v = obj.optString(k, "").trim().take(64)
                            if (v.isNotBlank()) m[k] = v
                        }
                    }
                    if (decryptedVault != null && decryptedVault.hiddenLabels.isNotEmpty()) {
                        m.putAll(decryptedVault.hiddenLabels)
                    }
                    customAppLabels = m
                } ?: run {
                    if (decryptedVault != null) {
                        val cleaned = customAppLabels.filterKeys { it.substringBefore('/') !in currentHidden }
                        customAppLabels = if (decryptedVault.hiddenLabels.isNotEmpty()) {
                            cleaned + decryptedVault.hiddenLabels
                        } else {
                            cleaned
                        }
                    }
                }

                if (o.has("maxAppComponent")) {
                    val rawComp = o.optString("maxAppComponent", "").trim().take(256)
                    val pkg = rawComp.substringBefore('/')
                    maxAppComponent = if (rawComp.isNotEmpty() && PACKAGE_REGEX.matches(pkg) && pkg !in currentHidden) {
                        rawComp
                    } else {
                        ""
                    }
                }
                if (o.has("quickFolderTitle")) {
                    quickFolderTitle = o.optString("quickFolderTitle", "ESSENTIALS").trim().take(32)
                }
                o.optJSONArray("quickFolderApps")?.let { arr ->
                    val cap = arr.length().coerceAtMost(24)
                    quickFolderApps = (0 until cap)
                        .mapNotNull { arr.optString(it).trim().take(256).takeIf(String::isNotBlank) }
                        .filter { comp ->
                            val pkg = comp.substringBefore('/')
                            PACKAGE_REGEX.matches(pkg) && pkg !in currentHidden
                        }
                }
                o.optJSONObject("widgetSurfaces")?.let { obj ->
                    val m = LinkedHashMap<String, String>()
                    val keys = obj.keys()
                    while (keys.hasNext() && m.size < 100) {
                        val k = keys.next()
                        val v = obj.optString(k, "")
                        if (k.length <= 64 && AccentTheme.WidgetSurface.entries.any { it.name == v }) {
                            m[k] = v
                        }
                    }
                    val encoded = encodeStringMap(m)
                    cacheWidgetSurfaces = ParsedCache(encoded, m)
                    putStr(K_WIDGET_SURFACES, encoded)
                }
                if (o.has("deskKeepAwake")) deskKeepAwake = o.optBoolean("deskKeepAwake", deskKeepAwake)
                if (o.has("deskBurnInShift")) deskBurnInShift = o.optBoolean("deskBurnInShift", deskBurnInShift)
                if (o.has("deskMode")) deskMode = o.optInt("deskMode", deskMode).coerceIn(0, 3)
                if (o.has("kineticMode")) kineticMode = o.optInt("kineticMode", kineticMode).coerceIn(0, 2)
                if (o.has("soundscapePreset")) soundscapePreset = o.optInt("soundscapePreset", soundscapePreset).coerceIn(1, 3)
                if (o.has("deskGlyphPattern")) deskGlyphPattern = o.optInt("deskGlyphPattern", deskGlyphPattern).coerceIn(0, 3)
                if (o.has("soundscapeGain")) soundscapeGain = o.optInt("soundscapeGain", 70).coerceIn(25, 100) / 100f
                if (o.has("habitBestStreak")) habitBestStreak = o.optInt("habitBestStreak", habitBestStreak).coerceIn(0, 3650)
                if (o.has("focusAutoSound")) focusAutoSound = o.optBoolean("focusAutoSound", focusAutoSound)
                if (o.has("focusSessionsDate")) {
                    val d = o.optString("focusSessionsDate", "").trim()
                    if (d.isEmpty() || HABIT_DATE_REGEX.matches(d)) focusSessionsDate = d
                }
                if (o.has("focusSessionsCount")) focusSessionsCount = o.optInt("focusSessionsCount", focusSessionsCount).coerceIn(0, 500)
                if (o.has("focusMinutesToday")) focusMinutesToday = o.optInt("focusMinutesToday", focusMinutesToday).coerceIn(0, 1440)
                if (o.has("ultraEcoMode")) ultraEcoMode = o.optBoolean("ultraEcoMode", ultraEcoMode)
                o.optString("homeMode").takeIf { it.isNotEmpty() }?.let { n ->
                    com.nothinglauncher.mindful.FocusModes.HomeMode.entries.firstOrNull { it.name == n }?.let { homeMode = it }
                }
                if (o.has("autoScheduleModes")) autoScheduleModes = o.optBoolean("autoScheduleModes", autoScheduleModes)
                if (o.has("dailyIntention")) dailyIntention = o.optString("dailyIntention", "").trim().take(72)
                if (o.has("dailyIntentionDate")) {
                    val d = o.optString("dailyIntentionDate", "").trim()
                    if (d.isEmpty() || HABIT_DATE_REGEX.matches(d)) dailyIntentionDate = d
                }
                if (o.has("mindfulPauseEnabled")) mindfulPauseEnabled = o.optBoolean("mindfulPauseEnabled", mindfulPauseEnabled)
                if (o.has("mindfulPauseSeconds")) mindfulPauseSeconds = o.optInt("mindfulPauseSeconds", mindfulPauseSeconds).coerceIn(2, 15)
                if (o.has("mindfulStrengthenInModes")) mindfulStrengthenInModes = o.optBoolean("mindfulStrengthenInModes", mindfulStrengthenInModes)
                o.optJSONArray("mindfulPackages")?.let { arr ->
                    val cap = arr.length().coerceAtMost(300)
                    mindfulPackages = (0 until cap)
                        .mapNotNull { arr.optString(it).trim().takeIf { s -> PACKAGE_REGEX.matches(s) } }
                        .toSet()
                }
                if (o.has("mindfulTotalSaved")) mindfulTotalSaved = o.optInt("mindfulTotalSaved", mindfulTotalSaved).coerceIn(0, 999_999)
                if (o.has("lockHomeLayout")) lockHomeLayout = o.optBoolean("lockHomeLayout", lockHomeLayout)
                if (o.has("bentoStackPage")) bentoStackPage = o.optInt("bentoStackPage", bentoStackPage).coerceIn(0, 4)
                o.optJSONArray("bentoStackPages")?.let { arr ->
                    val list = (0 until arr.length().coerceAtMost(8)).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
                    if (list.isNotEmpty()) bentoStackPages = list
                }
                o.optJSONObject("customAppIcons")?.let { obj ->
                    val preservedHiddenIcons = if (decryptedVault == null) {
                        customAppIcons.filterKeys { it.substringBefore('/') in currentHidden }
                    } else {
                        emptyMap()
                    }
                    val m = LinkedHashMap<String, String>(preservedHiddenIcons)
                    val keys = obj.keys()
                    while (keys.hasNext() && m.size < 500) {
                        val k = keys.next()
                        val pkg = k.substringBefore('/')
                        if (k.length <= 256 && PACKAGE_REGEX.matches(pkg) && pkg !in currentHidden) {
                            val v = obj.optString(k, "").trim().take(180)
                            if (v.contains('|')) m[k] = v
                        }
                    }
                    if (decryptedVault != null && decryptedVault.hiddenIcons.isNotEmpty()) {
                        m.putAll(decryptedVault.hiddenIcons)
                    }
                    customAppIcons = m
                } ?: run {
                    if (decryptedVault != null) {
                        val cleaned = customAppIcons.filterKeys { it.substringBefore('/') !in currentHidden }
                        customAppIcons = if (decryptedVault.hiddenIcons.isNotEmpty()) {
                            cleaned + decryptedVault.hiddenIcons
                        } else {
                            cleaned
                        }
                    }
                }
            }
            ImportStatus.SUCCESS
        } catch (_: Throwable) {
            ImportStatus.INVALID_FORMAT
        }
    }

    fun addListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        if (sp != null) sp.registerOnSharedPreferenceChangeListener(listener)
        else memListeners.add(listener)
    }

    fun removeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        if (sp != null) sp.unregisterOnSharedPreferenceChangeListener(listener)
        else memListeners.remove(listener)
    }

    enum class Background { DOTS, BLACK, WALLPAPER, SILK }

    /** Settings -> Look -> Visual quality. AUTO follows [com.nothinglauncher.perf.VisualTier]. */
    enum class VisualQuality { AUTO, LITE, FULL }

    enum class IconStyle { MONO, COLOR, DOTS, GLASS }

    enum class IconShape { SQUIRCLE, CIRCLE }

    enum class DrawerLayoutMode { GRID, LIST, CATEGORIES }

    enum class PipPresenceMode { STAGE, PILL, WIDGET_ONLY }

    enum class PipAnchor { DOCK_RIGHT, DOCK_CENTER, DOCK_LEFT, EDGE_PEEK_LEFT, EDGE_PEEK_RIGHT, CUSTOM }

    enum class PipStageSize(val dp: Int) { COMPACT(56), STANDARD(68), HERO(80) }

    enum class PipTapAction { WHISPER, HUB, FOCUS, CHECKLIST, HABIT }

    enum class GestureAction { NONE, NOTIFICATIONS, SEARCH, ESSENTIAL_SPACE, DESK_HUD, LOCK_SCREEN, CUSTOMIZE, VAULT }

    companion object {
        internal fun isSafeJsonDepth(raw: String, maxDepth: Int = 16): Boolean {
            var depth = 0
            var inString = false
            var escaped = false
            for (i in 0 until raw.length) {
                val ch = raw[i]
                if (inString) {
                    if (escaped) {
                        escaped = false
                    } else if (ch == '\\') {
                        escaped = true
                    } else if (ch == '"') {
                        inString = false
                    }
                    continue
                }
                when (ch) {
                    '"' -> inString = true
                    '{', '[' -> {
                        depth++
                        if (depth > maxDepth) return false
                    }
                    '}', ']' -> if (depth > 0) depth--
                }
            }
            return true
        }

        internal const val K_DESK_KEEP_AWAKE = "v14_desk_keep_awake"
        internal const val K_DESK_BURN_IN_SHIFT = "v14_desk_burn_in_shift"
        internal const val K_DESK_MODE = "v14_desk_mode"
        private const val FILE = "not_a_thing"
        private val NULL = Any()
        internal const val K_WEATHER_CITY = "weather_city"
        internal const val K_WEATHER_CACHE = "weather_cache"
        internal const val K_BACKGROUND = "background"
        internal const val K_SECONDS = "show_seconds"
        private const val K_ICONS_NIGHT = "icons_rendered_night"
        private const val K_TILES_PLACED = "default_tiles_placed"
        private const val K_DEFAULTS_APPLIED = "defaults_applied_v11"
        internal const val K_QUALITY = "visual_quality"
        private const val K_MEM_PRESSURE = "memory_pressure_seen"
        private const val K_EXIT_CHECK = "last_exit_check"

        internal const val K_ACCENT_PALETTE = "v13_accent_palette"
        internal const val K_ICON_STYLE = "v13_icon_style"
        internal const val K_ICON_SHAPE = "v18_icon_shape"
        internal const val K_ICON_PACK = "v13_icon_pack"
        internal const val K_HIDE_HOME_LABELS = "v13_hide_home_labels"
        internal const val K_SHOW_SEARCH_PILL = "v13_show_search_pill"
        internal const val K_SHOW_MASCOT = "v22_show_mascot"
        internal const val K_PIP_PRESENCE = "v23_5_pip_presence"
        internal const val K_PIP_WHISPERS = "v23_5_pip_whispers"
        internal const val K_PIP_AMBIENT = "v23_5_pip_ambient"
        internal const val K_PIP_CHIRPS = "v23_5_pip_chirps"
        internal const val K_PIP_ANCHOR = "v23_5_pip_anchor"
        internal const val K_PIP_ANCHOR_X = "v23_5_pip_anchor_x"
        internal const val K_PIP_ANCHOR_Y = "v23_5_pip_anchor_y"
        internal const val K_PIP_FINISH = "v23_7_pip_finish"
        internal const val K_PIP_FLAIR = "v23_7_pip_flair"
        internal const val K_PIP_SIZE = "v23_7_pip_size"
        internal const val K_PIP_TAP_ACTION = "v23_7_pip_tap_action"
        internal const val K_PIP_PINNED_MOOD = "v23_7_pip_pinned_mood"
        internal const val K_PIP_NAME = "v23_7_pip_name"
        internal const val K_PIP_INTERACTIONS = "v23_7_pip_interactions"
        internal const val K_PIP_LAST_GREET_DATE = "v23_7_pip_last_greet_date"
        internal const val K_DRAWER_MODE = "v13_drawer_mode"
        internal const val K_DRAWER_RECENTS = "v13_drawer_recents"
        internal const val K_TACTILE_SOUND = "v13_tactile_sound"
        internal const val K_NIGHT_DIM = "v13_night_dim"
        internal const val K_FOCUS_MODE = "v13_focus_mode"
        internal const val K_CAFFEINE = "v13_caffeine"
        internal const val K_ESSENTIAL_NOTE = "v13_essential_note"
        internal const val K_CLOCK_FACE = "v13_clock_face"
        internal const val K_CLOCK_FRAMELESS = "v28_clock_frameless"
        internal const val K_WORLD_ZONE = "v13_world_zone"
        private const val K_GESTURE_DOWN = "v13_gesture_down"
        private const val K_GESTURE_DOUBLE_TAP = "v13_gesture_double_tap"
        private const val K_GESTURE_PINCH = "v13_gesture_pinch"
        private const val K_ONBOARDING_DONE = "v13_onboarding_done"
        internal const val K_HABIT_TITLE = "v13_habit_title"
        internal const val K_HABIT_DATES = "v13_habit_dates"
        internal const val K_HIDDEN_PACKAGES = "v13_hidden_packages"
        internal const val K_CUSTOM_LABELS = "v13_custom_labels"
        internal const val K_RECENT_APPS = "v13_recent_apps"
        internal const val K_TIMER_DURATION = "v13_timer_duration"
        internal const val K_TIMER_REMAINING = "v13_timer_remaining"
        internal const val K_TIMER_END_AT = "v13_timer_end_at"
        internal const val K_TIMER_RUNNING = "v13_timer_running"
        internal const val K_TIMER_STOPWATCH = "v13_timer_stopwatch"
        internal const val K_SW_ACCUM = "v13_sw_accum"
        internal const val K_SW_START = "v13_sw_start"
        internal const val K_MAX_APP = "v13_max_app"
        internal const val K_FOLDER_TITLE = "v13_folder_title"
        internal const val K_FOLDER_APPS = "v13_folder_apps"
        internal const val K_WIDGET_SURFACES = "v13_widget_surfaces"
        internal const val K_KINETIC_MODE = "v14_kinetic_mode"
        internal const val K_SOUNDSCAPE_PRESET = "v14_soundscape_preset"
        internal const val K_DESK_GLYPH_PATTERN = "v16_desk_glyph_pattern"
        internal const val K_SOUNDSCAPE_GAIN = "v16_soundscape_gain"
        internal const val K_HABIT_BEST_STREAK = "v16_habit_best_streak"
        internal const val K_FOCUS_AUTO_SOUND = "v16_focus_auto_sound"
        internal const val K_FOCUS_SESSIONS_DATE = "v16_focus_sessions_date"
        internal const val K_FOCUS_SESSIONS_COUNT = "v16_focus_sessions_count"
        internal const val K_FOCUS_MINUTES_TODAY = "v16_focus_minutes_today"
        private const val K_LOCK_HOME = "v17_lock_home"
        internal const val K_CUSTOM_ICONS = "v17_custom_icons"
        internal const val K_BENTO_PAGE = "v17_bento_page"
        internal const val K_BENTO_PAGES = "v17_bento_pages"

        internal const val K_ULTRA_ECO = "v25_ultra_eco"
        internal const val K_HOME_MODE = "v25_home_mode"
        internal const val K_AUTO_SCHEDULE_MODES = "v25_auto_schedule_modes"
        internal const val K_DAILY_INTENTION = "v25_daily_intention"
        internal const val K_DAILY_INTENTION_DATE = "v25_daily_intention_date"
        internal const val K_MINDFUL_ENABLED = "v25_mindful_enabled"
        internal const val K_MINDFUL_SECONDS = "v25_mindful_seconds"
        internal const val K_MINDFUL_STRENGTHEN = "v25_mindful_strengthen"
        internal const val K_MINDFUL_PACKAGES = "v25_mindful_packages"
        internal const val K_MINDFUL_SAVED_DATE = "v25_mindful_saved_date"
        internal const val K_MINDFUL_SAVED_TODAY = "v25_mindful_saved_today"
        internal const val K_MINDFUL_TOTAL_SAVED = "v25_mindful_total_saved"
        internal const val K_MINDFUL_OPENS_DATE = "v25_mindful_opens_date"
        internal const val K_MINDFUL_OPENS_JSON = "v25_mindful_opens_json"

        val DEFAULT_BENTO_PAGES = listOf("CLOCK", "WEATHER", "BATTERY", "FOCUS", "YEAR")

        private const val MAX_IMPORT_JSON_CHARS = 512 * 1024
        private val HABIT_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")
        private val PACKAGE_REGEX = Regex("""^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$""")
        private val VALID_ZONE_IDS: Set<String> by lazy { java.util.TimeZone.getAvailableIDs().toHashSet() }

        fun isValidZoneId(id: String): Boolean = id.isNotBlank() && id in VALID_ZONE_IDS

        @Volatile private var instance: NothingPrefs? = null
        // Keeps one stable NothingPrefs per Application context so background threads holding an old
        // Robolectric Application cannot evict the active context's in-memory cache.
        private val perContextCache = java.util.WeakHashMap<Context, NothingPrefs>()

        fun get(context: Context): NothingPrefs {
            val targetCtx = context.applicationContext ?: context
            val current = instance
            if (current != null && current.hasRealSp && current.boundContext === targetCtx) return current
            return synchronized(this) {
                val again = instance
                if (again == null) {
                    // Explicit singleton reset (e.g. cold-start tests): drop cached instances too.
                    perContextCache.clear()
                }
                if (again != null && again.hasRealSp && again.boundContext === targetCtx) {
                    again
                } else {
                    val cached = perContextCache[targetCtx]
                    if (cached != null && cached.hasRealSp) {
                        instance = cached
                        cached
                    } else {
                        val created = NothingPrefs(targetCtx)
                        if (created.hasRealSp || cached == null) {
                            perContextCache[targetCtx] = created
                            instance = created
                            created
                        } else {
                            instance = cached
                            cached
                        }
                    }
                }
            }
        }

        private fun parseStringSet(raw: String): Set<String> = parseStringList(raw).toSet()

        private fun encodeStringSet(set: Set<String>): String = JSONArray(set.toList()).toString()

        private fun parseStringList(raw: String): List<String> {
            if (raw.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { arr.optString(it).takeIf(String::isNotBlank) }
            } catch (_: Exception) {
                emptyList()
            }
        }

        private fun parseStringMap(raw: String): Map<String, String> {
            if (raw.isBlank()) return emptyMap()
            return try {
                val obj = JSONObject(raw)
                val out = LinkedHashMap<String, String>()
                obj.keys().forEach { k -> out[k] = obj.optString(k, "") }
                out
            } catch (_: Exception) {
                emptyMap()
            }
        }

        private fun encodeStringMap(map: Map<String, String>): String = JSONObject(map).toString()
    }
}
