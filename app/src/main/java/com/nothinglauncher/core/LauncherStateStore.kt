package com.nothinglauncher.core

import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.core.data.BootPrefs
import com.nothinglauncher.perf.VisualTier
import java.util.EnumSet
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Single typed, topic-scoped reactive state bus sitting above [NothingPrefs], [BootPrefs],
 * and theme resolvers.
 *
 * Every surface (Home, Dock, Drawer, Search, Folders, Widgets, Sheets, -1 Space, StandBy HUD,
 * Settings, Pixel Lab, Onboarding, and Debloater) subscribes strictly to its domains and updates
 * synchronously on main thread — eliminating duplicate buses and notification storms.
 */
object LauncherStateStore {

    enum class Topic {
        BACKDROP,
        THEME,
        ACCENT,
        MODE,
        SURFACE,
        ICONS,
        LABELS,
        DRAWER,
        HABITS,
        HIDDEN_APPS,
        TIMER,
        NOTE,
        WEATHER,
        DESK,
        QUALITY,
        ECO,
        MINDFUL,
        BENTO,
        FONT,
        CORNER,
        DENSITY,
        ALL
    }

    fun interface Subscription {
        fun unsubscribe()
    }

    private class Entry(
        val topics: EnumSet<Topic>,
        val onChange: (Set<Topic>) -> Unit
    )

    private val entries = CopyOnWriteArrayList<Entry>()
    private val ALL_SET: EnumSet<Topic> = EnumSet.allOf(Topic::class.java)

    /** Maps a persisted [NothingPrefs] key (including inline v1/v1.5 keys) to exact [Topic]s. */
    fun topicsForKey(key: String?): Set<Topic> {
        if (key == null) return ALL_SET
        val out = EnumSet.noneOf(Topic::class.java)
        when {
            key == NothingPrefs.K_BACKGROUND -> {
                out.add(Topic.BACKDROP)
                out.add(Topic.THEME)
            }
            key == NothingPrefs.K_QUALITY -> {
                out.add(Topic.QUALITY)
                out.add(Topic.BACKDROP)
                out.add(Topic.THEME)
            }
            key == NothingPrefs.K_ULTRA_ECO -> {
                out.add(Topic.ECO)
                out.add(Topic.QUALITY)
                out.add(Topic.THEME)
                out.add(Topic.MINDFUL)
            }
            key == NothingPrefs.K_ACCENT_PALETTE -> {
                out.add(Topic.ACCENT)
                out.add(Topic.THEME)
            }
            key == NothingPrefs.K_NIGHT_DIM -> {
                out.add(Topic.BACKDROP)
                out.add(Topic.THEME)
            }
            key == NothingPrefs.K_FOCUS_MODE -> {
                out.add(Topic.MODE)
                out.add(Topic.ACCENT)
                out.add(Topic.THEME)
                out.add(Topic.BACKDROP)
            }
            key == NothingPrefs.K_HOME_MODE || key == NothingPrefs.K_AUTO_SCHEDULE_MODES -> {
                out.add(Topic.MODE)
                out.add(Topic.ACCENT)
                out.add(Topic.THEME)
                out.add(Topic.BACKDROP)
                out.add(Topic.LABELS)
                out.add(Topic.MINDFUL)
            }
            key == NothingPrefs.K_WIDGET_SURFACES -> {
                out.add(Topic.SURFACE)
                out.add(Topic.THEME)
            }
            key == NothingPrefs.K_ICON_STYLE ||
                key == NothingPrefs.K_ICON_PACK ||
                key == NothingPrefs.K_CUSTOM_ICONS ||
                key == NothingPrefs.K_ICON_SHAPE ||
                key == NothingPrefs.K_ICONS_NIGHT -> {
                out.add(Topic.ICONS)
                out.add(Topic.DRAWER)
            }
            key == NothingPrefs.K_HIDE_HOME_LABELS -> out.add(Topic.LABELS)
            key == NothingPrefs.K_CUSTOM_LABELS -> {
                out.add(Topic.LABELS)
                out.add(Topic.DRAWER)
            }
            key == NothingPrefs.K_DRAWER_MODE || key == NothingPrefs.K_RECENT_APPS -> out.add(Topic.DRAWER)
            key == NothingPrefs.K_HIDDEN_PACKAGES -> {
                out.add(Topic.HIDDEN_APPS)
                out.add(Topic.DRAWER)
            }
            key == NothingPrefs.K_SHOW_SEARCH_PILL || key == NothingPrefs.K_LOCK_HOME -> out.add(Topic.BACKDROP)
            key == NothingPrefs.K_GESTURE_DOWN ||
                key == NothingPrefs.K_GESTURE_DOUBLE_TAP ||
                key == NothingPrefs.K_GESTURE_PINCH ||
                key == NothingPrefs.K_TACTILE_SOUND ||
                key == NothingPrefs.K_ONBOARDING_DONE ||
                key == NothingPrefs.K_TILES_PLACED ||
                key == NothingPrefs.K_DEFAULTS_APPLIED ||
                key == NothingPrefs.K_MEM_PRESSURE ||
                key == NothingPrefs.K_EXIT_CHECK -> out.add(Topic.THEME)
            key == NothingPrefs.K_HABIT_DATES ||
                key == NothingPrefs.K_HABIT_TITLE ||
                key == NothingPrefs.K_HABIT_BEST_STREAK -> out.add(Topic.HABITS)
            key == NothingPrefs.K_ESSENTIAL_NOTE -> out.add(Topic.NOTE)
            key == NothingPrefs.K_WEATHER_CITY ||
                key == NothingPrefs.K_WEATHER_CACHE ||
                key == "v1_weather_detail_mode" -> out.add(Topic.WEATHER)
            key == NothingPrefs.K_TIMER_DURATION ||
                key == NothingPrefs.K_TIMER_REMAINING ||
                key == NothingPrefs.K_TIMER_END_AT ||
                key == NothingPrefs.K_TIMER_RUNNING ||
                key == NothingPrefs.K_TIMER_STOPWATCH ||
                key == NothingPrefs.K_SW_ACCUM ||
                key == NothingPrefs.K_SW_START ||
                key == NothingPrefs.K_FOCUS_AUTO_SOUND ||
                key == NothingPrefs.K_FOCUS_SESSIONS_DATE ||
                key == NothingPrefs.K_FOCUS_SESSIONS_COUNT ||
                key == NothingPrefs.K_FOCUS_MINUTES_TODAY -> out.add(Topic.TIMER)
            key == NothingPrefs.K_DESK_KEEP_AWAKE ||
                key == NothingPrefs.K_DESK_BURN_IN_SHIFT ||
                key == NothingPrefs.K_DESK_MODE ||
                key == NothingPrefs.K_DESK_GLYPH_PATTERN ||
                key == NothingPrefs.K_CLOCK_FACE ||
                key == NothingPrefs.K_CLOCK_FRAMELESS ||
                key == NothingPrefs.K_WORLD_ZONE ||
                key == NothingPrefs.K_SECONDS ||
                key == NothingPrefs.K_CAFFEINE ||
                key == NothingPrefs.K_KINETIC_MODE ||
                key == NothingPrefs.K_SOUNDSCAPE_PRESET ||
                key == NothingPrefs.K_SOUNDSCAPE_GAIN ||
                key == "v1_vitals_mode" ||
                key == "v1_year_show_remaining" -> out.add(Topic.DESK)
            key == NothingPrefs.K_DAILY_INTENTION ||
                key == NothingPrefs.K_DAILY_INTENTION_DATE ||
                key == NothingPrefs.K_MINDFUL_ENABLED ||
                key == NothingPrefs.K_MINDFUL_SECONDS ||
                key == NothingPrefs.K_MINDFUL_STRENGTHEN ||
                key == NothingPrefs.K_MINDFUL_PACKAGES ||
                key == NothingPrefs.K_MINDFUL_SAVED_DATE ||
                key == NothingPrefs.K_MINDFUL_SAVED_TODAY ||
                key == NothingPrefs.K_MINDFUL_TOTAL_SAVED ||
                key == NothingPrefs.K_MINDFUL_OPENS_DATE ||
                key == NothingPrefs.K_MINDFUL_OPENS_JSON -> out.add(Topic.MINDFUL)
            key == NothingPrefs.K_BENTO_PAGE ||
                key == NothingPrefs.K_BENTO_PAGES ||
                key == NothingPrefs.K_MAX_APP ||
                key == NothingPrefs.K_FOLDER_TITLE ||
                key == NothingPrefs.K_FOLDER_APPS ||
                key == "folder_layout_v0" ||
                key.startsWith("v1_folder_title_") ||
                key.startsWith("v1_folder_apps_") -> out.add(Topic.BENTO)
        }
        return out
    }

    /** Computes exact [Topic] delta between two [BootPrefs.BootSnapshot] revisions. */
    fun topicsForBootChange(prev: BootPrefs.BootSnapshot?, next: BootPrefs.BootSnapshot): Set<Topic> {
        if (prev == null) return ALL_SET
        val out = EnumSet.noneOf(Topic::class.java)
        if (prev.themeMode != next.themeMode) {
            out.add(Topic.THEME)
            out.add(Topic.BACKDROP)
            out.add(Topic.SURFACE)
            out.add(Topic.ICONS)
        }
        if (prev.lookPreset != next.lookPreset || prev.frostLevelPct != next.frostLevelPct) {
            out.add(Topic.THEME)
            out.add(Topic.SURFACE)
            out.add(Topic.BACKDROP)
        }
        if (prev.fontFamily != next.fontFamily) {
            out.add(Topic.FONT)
            out.add(Topic.THEME)
        }
        if (prev.accentHueDeg != next.accentHueDeg || prev.accentIntensityPct != next.accentIntensityPct) {
            out.add(Topic.ACCENT)
            out.add(Topic.THEME)
            if (next.wallpaperTintIcons) out.add(Topic.ICONS)
        }
        if (prev.wallpaperTintIcons != next.wallpaperTintIcons ||
            prev.iconStyle != next.iconStyle ||
            prev.iconShape != next.iconShape
        ) {
            out.add(Topic.ICONS)
            out.add(Topic.DRAWER)
        }
        if (prev.cornerLanguage != next.cornerLanguage) {
            out.add(Topic.CORNER)
            out.add(Topic.THEME)
            out.add(Topic.SURFACE)
        }
        if (prev.densityMode != next.densityMode) {
            out.add(Topic.DENSITY)
            out.add(Topic.THEME)
            out.add(Topic.SURFACE)
        }
        if (prev.folderLayout != next.folderLayout) {
            out.add(Topic.BENTO)
            out.add(Topic.BACKDROP)
        }
        if (prev.clockFrameless != next.clockFrameless) {
            out.add(Topic.DESK)
        }
        if (prev.visualBlurEnabled != next.visualBlurEnabled ||
            prev.animationBlurEnabled != next.animationBlurEnabled
        ) {
            out.add(Topic.SURFACE)
            out.add(Topic.THEME)
            out.add(Topic.BACKDROP)
        }
        return out
    }

    fun subscribe(vararg topics: Topic, listener: (Set<Topic>) -> Unit): Subscription {
        val set = EnumSet.noneOf(Topic::class.java)
        if (topics.isEmpty()) set.add(Topic.ALL) else topics.forEach { set.add(it) }
        val entry = Entry(set, listener)
        entries.add(entry)
        return Subscription { entries.remove(entry) }
    }

    fun subscribeSimple(vararg topics: Topic, listener: () -> Unit): Subscription =
        subscribe(*topics) { listener() }

    fun notifyKeyChanged(key: String) {
        val topics = topicsForKey(key)
        if (topics.isNotEmpty()) notifyTopics(topics)
    }

    fun notifyKeysChanged(keys: Collection<String>) {
        if (keys.isEmpty()) return
        val merged = EnumSet.noneOf(Topic::class.java)
        for (k in keys) {
            merged.addAll(topicsForKey(k))
        }
        if (merged.isNotEmpty()) notifyTopics(merged)
    }

    fun notifyThemeChanged() {
        notifyTopics(EnumSet.of(Topic.THEME, Topic.ACCENT, Topic.SURFACE))
    }

    fun notifyTopics(topics: Set<Topic>) {
        if (topics.isEmpty()) return
        if (Topic.QUALITY in topics || Topic.ALL in topics) {
            VisualTier.invalidate()
        }
        val dispatchAll = Topic.ALL in topics
        for (entry in entries) {
            val match = dispatchAll ||
                Topic.ALL in entry.topics ||
                topics.any { it in entry.topics }
            if (match) {
                try {
                    entry.onChange(topics)
                } catch (t: Throwable) {
                    if (t is VirtualMachineError) throw t
                }
            }
        }
    }

    @androidx.annotation.VisibleForTesting
    internal fun subscriberCount(): Int = entries.size
}
