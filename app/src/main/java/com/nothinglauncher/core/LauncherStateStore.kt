package com.nothinglauncher.core

import com.nothinglauncher.NothingPrefs
import com.nothinglauncher.perf.VisualTier
import java.util.EnumSet
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Typed, topic-scoped reactive state bus sitting above [NothingPrefs] and theme resolvers.
 *
 * Replaces ad-hoc wildcard [android.content.SharedPreferences.OnSharedPreferenceChangeListener]
 * registrations and duplicated theme event buses so widgets, Home, Drawer, Space, Desk HUD,
 * and Pip only react to the exact domains they display — including inside headless unit tests
 * where real `SharedPreferences` is absent.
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
        RECENTS,
        PIP,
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

    /** Maps a persisted [NothingPrefs] key to the exact state [Topic]s it affects. */
    fun topicsForKey(key: String?): Set<Topic> {
        if (key == null) return ALL_SET
        val out = EnumSet.noneOf(Topic::class.java)
        when (key) {
            NothingPrefs.K_BACKGROUND -> {
                out.add(Topic.BACKDROP)
                out.add(Topic.THEME)
            }
            NothingPrefs.K_QUALITY -> {
                out.add(Topic.QUALITY)
                out.add(Topic.BACKDROP)
                out.add(Topic.THEME)
            }
            NothingPrefs.K_ULTRA_ECO -> {
                out.add(Topic.ECO)
                out.add(Topic.QUALITY)
                out.add(Topic.THEME)
                out.add(Topic.PIP)
                out.add(Topic.MINDFUL)
            }
            NothingPrefs.K_ACCENT_PALETTE -> {
                out.add(Topic.ACCENT)
                out.add(Topic.THEME)
                out.add(Topic.PIP)
            }
            NothingPrefs.K_NIGHT_DIM -> {
                out.add(Topic.BACKDROP)
                out.add(Topic.THEME)
                out.add(Topic.PIP)
            }
            NothingPrefs.K_FOCUS_MODE -> {
                out.add(Topic.MODE)
                out.add(Topic.ACCENT)
                out.add(Topic.THEME)
                out.add(Topic.BACKDROP)
                out.add(Topic.PIP)
            }
            NothingPrefs.K_HOME_MODE,
            NothingPrefs.K_AUTO_SCHEDULE_MODES -> {
                out.add(Topic.MODE)
                out.add(Topic.ACCENT)
                out.add(Topic.THEME)
                out.add(Topic.BACKDROP)
                out.add(Topic.LABELS)
                out.add(Topic.PIP)
                out.add(Topic.MINDFUL)
            }
            NothingPrefs.K_WIDGET_SURFACES -> {
                out.add(Topic.SURFACE)
                out.add(Topic.THEME)
            }
            NothingPrefs.K_ICON_STYLE,
            NothingPrefs.K_ICON_PACK,
            NothingPrefs.K_CUSTOM_ICONS -> {
                out.add(Topic.ICONS)
                out.add(Topic.DRAWER)
                out.add(Topic.RECENTS)
            }
            NothingPrefs.K_ICON_SHAPE -> {
                out.add(Topic.ICONS)
                out.add(Topic.PIP)
                out.add(Topic.DRAWER)
                out.add(Topic.RECENTS)
            }
            NothingPrefs.K_HIDE_HOME_LABELS -> {
                out.add(Topic.LABELS)
            }
            NothingPrefs.K_CUSTOM_LABELS -> {
                out.add(Topic.LABELS)
                out.add(Topic.DRAWER)
                out.add(Topic.RECENTS)
            }
            NothingPrefs.K_DRAWER_MODE -> {
                out.add(Topic.DRAWER)
            }
            NothingPrefs.K_DRAWER_RECENTS,
            NothingPrefs.K_RECENT_APPS -> {
                out.add(Topic.RECENTS)
            }
            NothingPrefs.K_HIDDEN_PACKAGES -> {
                out.add(Topic.HIDDEN_APPS)
                out.add(Topic.DRAWER)
                out.add(Topic.RECENTS)
            }
            NothingPrefs.K_SHOW_SEARCH_PILL -> {
                out.add(Topic.BACKDROP)
                out.add(Topic.PIP)
            }
            NothingPrefs.K_SHOW_MASCOT,
            NothingPrefs.K_PIP_PRESENCE,
            NothingPrefs.K_PIP_WHISPERS,
            NothingPrefs.K_PIP_AMBIENT,
            NothingPrefs.K_PIP_CHIRPS,
            NothingPrefs.K_PIP_ANCHOR,
            NothingPrefs.K_PIP_ANCHOR_X,
            NothingPrefs.K_PIP_ANCHOR_Y,
            NothingPrefs.K_PIP_FINISH,
            NothingPrefs.K_PIP_FLAIR,
            NothingPrefs.K_PIP_SIZE,
            NothingPrefs.K_PIP_TAP_ACTION,
            NothingPrefs.K_PIP_PINNED_MOOD,
            NothingPrefs.K_PIP_NAME -> {
                out.add(Topic.PIP)
            }
            NothingPrefs.K_HABIT_DATES,
            NothingPrefs.K_HABIT_TITLE,
            NothingPrefs.K_HABIT_BEST_STREAK -> {
                out.add(Topic.HABITS)
            }
            NothingPrefs.K_ESSENTIAL_NOTE -> {
                out.add(Topic.NOTE)
            }
            NothingPrefs.K_WEATHER_CITY,
            NothingPrefs.K_WEATHER_CACHE -> {
                out.add(Topic.WEATHER)
            }
            NothingPrefs.K_TIMER_DURATION,
            NothingPrefs.K_TIMER_REMAINING,
            NothingPrefs.K_TIMER_END_AT,
            NothingPrefs.K_TIMER_RUNNING,
            NothingPrefs.K_TIMER_STOPWATCH,
            NothingPrefs.K_SW_ACCUM,
            NothingPrefs.K_SW_START,
            NothingPrefs.K_FOCUS_AUTO_SOUND,
            NothingPrefs.K_FOCUS_SESSIONS_DATE,
            NothingPrefs.K_FOCUS_SESSIONS_COUNT,
            NothingPrefs.K_FOCUS_MINUTES_TODAY -> {
                out.add(Topic.TIMER)
            }
            NothingPrefs.K_DESK_KEEP_AWAKE,
            NothingPrefs.K_DESK_BURN_IN_SHIFT,
            NothingPrefs.K_DESK_MODE,
            NothingPrefs.K_DESK_GLYPH_PATTERN,
            NothingPrefs.K_CLOCK_FACE,
            NothingPrefs.K_WORLD_ZONE,
            NothingPrefs.K_SECONDS,
            NothingPrefs.K_CAFFEINE,
            NothingPrefs.K_KINETIC_MODE,
            NothingPrefs.K_SOUNDSCAPE_PRESET,
            NothingPrefs.K_SOUNDSCAPE_GAIN -> {
                out.add(Topic.DESK)
            }
            NothingPrefs.K_DAILY_INTENTION,
            NothingPrefs.K_DAILY_INTENTION_DATE,
            NothingPrefs.K_MINDFUL_ENABLED,
            NothingPrefs.K_MINDFUL_SECONDS,
            NothingPrefs.K_MINDFUL_STRENGTHEN,
            NothingPrefs.K_MINDFUL_PACKAGES,
            NothingPrefs.K_MINDFUL_SAVED_DATE,
            NothingPrefs.K_MINDFUL_SAVED_TODAY,
            NothingPrefs.K_MINDFUL_TOTAL_SAVED,
            NothingPrefs.K_MINDFUL_OPENS_DATE,
            NothingPrefs.K_MINDFUL_OPENS_JSON -> {
                out.add(Topic.MINDFUL)
            }
            NothingPrefs.K_BENTO_PAGE,
            NothingPrefs.K_BENTO_PAGES,
            NothingPrefs.K_MAX_APP,
            NothingPrefs.K_FOLDER_TITLE,
            NothingPrefs.K_FOLDER_APPS -> {
                out.add(Topic.BENTO)
            }
            NothingPrefs.K_TACTILE_SOUND -> {
                out.add(Topic.THEME)
            }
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
