# Core Engine Deep Dive (`com.nothinglauncher.core.*`)

Introduced in **v26**, the `core/` package decouples **Not a Thing**'s product layer from both AOSP Launcher3 internals and raw Android system APIs. Before v26, widgets registered wildcard `SharedPreferences` listeners, screens duplicated `BroadcastReceiver`s and permission probes, and `MediaSessionRepository` could be paused by Home while Desk HUD was still open.

This document is the authoritative contract for every class in `core/` plus `NothingPrefs` batching.

---

## 1. [`LauncherStateStore`](../app/src/main/java/com/nothinglauncher/core/LauncherStateStore.kt)

A lightweight, allocation-minimal, typed pub/sub bus replacing 12 wildcard `OnSharedPreferenceChangeListener` registrations (`DrawerHeader`, `WeatherWidget`, `EssentialNoteWidget`, `QuickTogglesWidget`, `KineticMatrixWidget`, `YearDotsWidget`, `VitalsWidget`, `HabitMatrixWidget`, `DeskBriefingWidget`, `SmartFolderWidget`, `PipCompanionSheet`, and `BatteryCalendarWidget`).

### Topics & Triggered Keys

| Topic | Representative `NothingPrefs` Keys | Primary Subscribers |
| :--- | :--- | :--- |
| `BACKDROP` | `background`, `quality`, `ultra_eco`, `night_dim`, `focus_mode`, `home_mode`, `show_search_pill` | `NothingLauncher`, `NothingSettingsActivity` |
| `THEME` | Visual look, surfaces, accent, modes, `tactile_sound` | All widgets, sheets, headers |
| `ACCENT` | `accent_palette`, `focus_mode`, `home_mode`, `auto_schedule_modes` | Clock, Battery, Year Dots, Habit Matrix, Intention, Pip |
| `MODE` | `focus_mode`, `home_mode`, `auto_schedule_modes` | `IntentionWidget`, `EssentialSpaceOverlay`, `DeskHudActivity` |
| `SURFACE` | `widget_surfaces` | Every surface-themed widget |
| `ICONS` | `icon_style`, `icon_shape`, `icon_pack`, `custom_icons` | `DrawerHeader`, `SmartFolderWidget`, Home/Drawer |
| `LABELS` | `hide_home_labels`, `custom_labels`, `home_mode` | `DrawerHeader`, Home workspace |
| `DRAWER` | `drawer_mode`, icons, labels, `hidden_packages` | `NothingAllAppsContainerView` |
| `RECENTS` | `drawer_recents`, `recent_apps`, icons, labels, hidden | `DrawerHeader` |
| `PIP` | All `pip_*` keys, `show_mascot`, `icon_shape`, `focus_mode`, `ultra_eco` | `PipStageOverlay`, `PipCompanionSheet`, `CompanionWidget` |
| `HABITS` | `v13_habit_dates` (`K_HABIT_DATES`), `habit_title`, `habit_best_streak` | `HabitMatrixWidget`, `EssentialSpaceOverlay` |
| `HIDDEN_APPS` | `hidden_packages` | `MediaSessionRepository`, `NotificationDigestRepository`, Drawer |
| `TIMER` | `timer_*`, `sw_*`, `focus_auto_sound`, `focus_sessions_*` | `FocusTimerWidget`, `DeskBriefingWidget`, `DeskHudActivity` |
| `NOTE` | `essential_note` | `EssentialNoteWidget`, `EssentialSpaceOverlay`, `PipCompanionSheet` |
| `WEATHER` | `weather_city`, `weather_cache` | `WeatherWidget`, `DeskBriefingWidget`, `EssentialSpaceOverlay` |
| `DESK` | `desk_*`, `clock_face`, `world_zone`, `seconds`, `caffeine`, `kinetic_mode`, `soundscape_*` | `DeskHudActivity`, `ClockWidget`, `KineticMatrixWidget` |
| `QUALITY` | `quality`, `ultra_eco` | Auto-calls `VisualTier.invalidate()` before dispatch |
| `ECO` | `ultra_eco` | `IntentionWidget`, `MascotView`, `TactileEngine` |
| `MINDFUL` | `daily_intention*`, `mindful_*`, `home_mode`, `ultra_eco` | `IntentionWidget`, `MindfulPauseManager` |
| `BENTO` | `bento_page*`, `max_app`, `folder_*` | `BentoStackWidget`, `SmartFolderWidget` |
| `ALL` | `null` key / full reset | Global reload |

### Usage Pattern

```kotlin
val sub = LauncherStateStore.subscribeSimple(Topic.HABITS, Topic.ACCENT) {
    if (view.isAttachedToWindow) view.post { if (view.isAttachedToWindow) bind() }
}
// In onViewDetachedFromWindow:
sub.unsubscribe()
```

**Why it matters:**
- Works even in headless unit tests where `SharedPreferences` is absent (`memFallback` + `memListeners`).
- Multi-key writes (like `AccentTheme.applySurfacePreset()` or `NothingPrefs.importBackup()`) run inside `prefs.editBatch { ... }`, executing a **single** `SharedPreferences.Editor.apply()` and emitting **one** coalesced topic notification instead of N redundant widget re-binds.

---

## 2. [`SystemEventHub`](../app/src/main/java/com/nothinglauncher/core/SystemEventHub.kt)

A single process-wide, ref-counted multiplexer for system broadcasts using `applicationContext` and `ContextCompat.RECEIVER_NOT_EXPORTED`:

| Channel | Intent Actions | Ref-Count Behavior |
| :--- | :--- | :--- |
| **Rollover** | `ACTION_DATE_CHANGED`, `ACTION_TIME_CHANGED`, `ACTION_TIMEZONE_CHANGED` | Registers on first subscriber; unregisters immediately when count returns to `0` |
| **Battery** | `ACTION_BATTERY_CHANGED` (sticky) | Delivers immediate cached/sticky `BatterySnapshot` to new subscribers; unregisters at `0` |
| **Audio Noisy** | `AudioManager.ACTION_AUDIO_BECOMING_NOISY` | Used by `FocusSoundEngine` to auto-pause soundscapes when headphones/Bluetooth disconnect |

### Timezone-Safe Day Keys
Prior versions cached a `ThreadLocal<SimpleDateFormat>` whose timezone went stale when the user traveled or changed timezones mid-process. `SystemEventHub.dayKey(nowMs, timeZone)` and `dayKeyDaysAgo(daysAgo, nowMs, timeZone)` always bind the active `TimeZone` cleanly (verified by `V26ArchitectureAndAdaptiveTest.systemEventHub_timezoneSafeDayKeyAndRefCounting`).

`DayRolloverWatcher` delegates directly to `SystemEventHub.subscribeRollover`, eliminating per-widget duplicate `BroadcastReceiver` registrations (`YearDotsWidget`, `HabitMatrixWidget`, `CompanionWidget`, `IntentionWidget`, `EssentialSpaceOverlay`, `DeskHudActivity`).

---

## 3. [`LauncherBridge`](../app/src/main/java/com/nothinglauncher/core/LauncherBridge.kt)

The single explicit boundary between `:launcher3` (and platform quirks) and the upper Not a Thing product layer:

### Responsibilities
1. **Ref-counted media hosts:**
   - `attachMediaHost(hostId, context)` / `detachMediaHost(hostId)` track `"home"`, `"desk"`, and `"dream"` in a synchronized `LinkedHashSet<String>`.
   - Calls `MediaSessionRepository.start()` when count rises `0 → 1`, `resume()` for subsequent hosts, and `pause()` only when count drops `1 → 0`.
2. **Global `LaunchInterceptor`:**
   - Registered once in `NothingApplication.onCreate()` for `MindfulPauseManager`.
   - Invoked by `Intents.openApp()` (as well as Home/Drawer/Notification Digest launches) via `LauncherBridge.maybeInterceptLaunch(context, packageName) { proceed() }`.
   - Fail-open: exceptions inside the interceptor never brick app launches.
3. **Unified platform capability probes:**
   - `hasNotificationAccess(context)` — via `NotificationManagerCompat.getEnabledListenerPackages`.
   - `hasUsageAccess(context)` — uses `AppOpsManager.unsafeCheckOpNoThrow` on API 29+ (avoiding deprecated `checkOpNoThrow`).
   - `isDefaultHome(context)` / `promptDefaultHome(activity, requestCode)` — uses `RoleManager.ROLE_HOME` on API 29+, falling back gracefully to `ACTION_HOME_SETTINGS`.
4. **Additive view listener chaining:**
   - `addScrollListener(view, listener)` / `addHierarchyListener(viewGroup, listener)` attach `ScrollChain` / `HierarchyChain` via dedicated tag IDs (`R.id.nt_bridge_scroll_chain`, `R.id.nt_bridge_hierarchy_chain`) and return an unsubscribe closure—never clobbering AOSP Launcher3's own listeners.
5. **Isolated reflection seams:**
   - `readSearchBarController()` / `installSearchAlgorithm()` isolate `AppsSearchContainerLayout.mSearchBarController` (checked post-R8 by `tools/verify_release_reflection.py`).
   - `installProviderInfo(info, provider, ai)` isolates `AppWidgetProviderInfo.providerInfo` (reused by `NothingWidget` and `LauncherRuntimeTest` on Robolectric `4.16.1`).
6. **Unified memory trim coordinator:**
   - `trimCaches(level, releaseLow, releaseDeep)` routes `ComponentCallbacks2` trim events to every cache in one place.

---

## 4. [`NothingPrefs`](../app/src/main/java/com/nothinglauncher/NothingPrefs.kt) Batching & Constants

- Exposed canonical keys as `internal const val` (`K_HABIT_DATES`, `K_BACKGROUND`, etc.) so consumers like `PipStageOverlay` never hardcode raw strings like `"v13_habit_dates"`.
- `editBatch { ... }` supports re-entrant nesting via `batchDepth`, accumulates touched keys in a `LinkedHashSet`, flushes once with `ed.apply()`, and emits one batched notification to both `memListeners` (when `sp == null`) and `LauncherStateStore.notifyKeysChanged()`.
- `exportToJson()` and `importBackup()` preserve `hiddenIcons` alongside `hiddenPackages` and `hiddenLabels` (matching `BackupCrypto.VaultPayload`), with imports wrapped in `editBatch`.
