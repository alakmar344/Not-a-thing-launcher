# How Not a Thing Launcher Works

Not a Thing Launcher (`com.nothinglauncher`) is an Android home screen built like a quiet, finely machined pocket instrument. Under the hood, it does **not** re-implement Android's home screen from scratch—since v11.0 it runs directly on **unmodified AOSP Launcher3** (`android-14.0.0_r75`) with a decoupled product layer on top.

This guide explains **how the whole system works end to end**, from the moment Android boots the app to every tap, swipe, app launch, fold transition, and midnight rollover.

> **Companion guides:**
> - What's new & working in v26: [`V26_DEEP_DIVE.md`](V26_DEEP_DIVE.md)
> - Why we built it this way: [`MOTIVES_AND_PRINCIPLES.md`](MOTIVES_AND_PRINCIPLES.md)
> - Where we're going next: [`WHAT_WE_WOULD_DO_NEXT.md`](WHAT_WE_WOULD_DO_NEXT.md)
> - Detailed class reference: [`ARCHITECTURE.md`](ARCHITECTURE.md) · [`CORE_ENGINE.md`](CORE_ENGINE.md)

---

## 1. The Big Picture (Two Layers, One Process)

```mermaid
flowchart LR
    OS["Android OS (API 26–36)\nWindowManager, Audio, Role, Sensors"]
    AOSP["Unmodified AOSP Launcher3\nWorkspace, Drag & Drop, Folders,\nWidget Host, SQLite DB, Loader"]
    BRIDGE["v26 Core Layer (com.nothinglauncher.core.*)\nLauncherStateStore · SystemEventHub · LauncherBridge\nDevicePostureManager · TactileEngine"]
    PRODUCT["Not a Thing Product Layer\nHome · Drawer · Command Search · Essential Space\nDesk HUD · StandBy Dream · Pip · 17 Widgets · Vault"]

    OS <--> AOSP
    OS <--> BRIDGE
    BRIDGE <--> AOSP
    BRIDGE <--> PRODUCT
    PRODUCT --> AOSP
```

- **AOSP Launcher3 (`third_party/aosp/**`, `:launcher3`)** owns the hard invariants: SQLite icon layout database, drag-and-drop physics, folders, native Android widget hosting/resizing, work profiles, and accessibility semantics. **We never edit `third_party/aosp/**`.**
- **Not a Thing (`app/src/main/java/com/nothinglauncher/**`)** owns the calm aesthetic, iconography, custom widgets, `-1` Essential Space, Desk HUD, StandBy Dream, Pip companion, Living Modes, Mindful Pause, Studio audio/haptics, privacy vault, and adaptive foldable/tablet layouts.

---

## 2. What Happens from Cold Boot to First Frame

1. **`NothingApplication.onCreate()`** starts the lightweight process essentials:
   - Initializes `LauncherStateStore` and `NothingPrefs` (read-through in-memory cache so UI never stalls on disk).
   - Registers the global **`LaunchInterceptor`** inside `LauncherBridge` pointing at `MindfulPauseManager`—so distracting apps are intercepted no matter *which* surface launches them.
   - Pre-warms `VisualTier` off-thread so the launcher picks the right render quality (`FULL` / `LITE`) without blocking frame 1.
2. **`NothingLauncher`** (our subclass of AOSP `Launcher`) inflates the workspace, dock, and overlays:
   - Attaches **`PipStageOverlay`** inside `DragLayer` (above icons/hotseat, strictly below Drawer, Overview, and folders).
   - Attaches **`EssentialSpaceOverlay`** as the `-1` left-hand page via `LauncherOverlayManager`.
   - Applies the active Studio Look (*Obsidian · Alabaster · Monolith · Crystal*), dock Liquid Glass, and dot-grid backdrop.
   - Starts observing **`DevicePostureManager`** (`WindowInfoTracker`) so phone, cover, unfolded foldable, `BOOK`/`TABLETOP` hinge, and tablet layouts react live.
   - Registers media host `"home"` through `LauncherBridge.attachMediaHost()`.
3. **`NothingIconLogic`** (`ResourceBasedOverride` for `launcher_activity_logic_class`) intercepts icon creation in both Home and Drawer to render *Pure · Ink · Glass · Matrix* housings, *Squircle · Circle* shapes, icon packs, custom icons, and custom labels.
4. **ProfileInstaller + `baseline-prof.txt`** ensures Android AOT-compiles hot startup, workspace layout, dock glass, drawer scroll, and icon-factory paths on sideloads and first boot.

---

## 3. What Happens During Everyday Actions

### A. Tapping an App Icon (or Notification / Shortcut)
1. Any launch path (`NothingLauncher.startActivitySafely()`, `Intents.openApp()`, Notification Digest, or Quick Shortcuts) calls `LauncherBridge.maybeInterceptLaunch(context, packageName)`.
2. If that app is **not** on your Mindful Pause list, it launches immediately with full Launcher3 animations.
3. If it **is** on your Mindful Pause list, `MindfulPauseManager` opens a frosted breathing gate (`3s` / `5s` / `8s`, plus extra time in `Deep Work` / `Night`) showing today's open count, your Daily Intention, and active Living Mode:
   - **`Stay focused`** closes the gate and increments your local **impulses saved** counter.
   - Continuing triggers a one-shot bypass so the app opens normally.
   - Zero `AccessibilityService`, zero `UsageStats` polling, **0% background battery**.
4. Pip gives a subtle launch salute when you leave Home.

### B. Changing a Theme, Setting, or Habit
1. Every preference change goes through `NothingPrefs` (non-blocking `apply()`, never main-thread `commit()` fsync).
2. Multi-key updates (like applying a Studio Look or importing a backup) run inside **`prefs.editBatch { ... }`** so all writes coalesce into **one** disk commit and **one** event wave.
3. **`LauncherStateStore`** maps the changed keys to specific typed **`Topic`** channels (`BACKDROP`, `ACCENT`, `HABITS`, `HIDDEN_APPS`, `PIP`, `ECO`, etc.) and notifies **only** the widgets and screens subscribed to that topic.
   - Example: hiding an app fires `Topic.HIDDEN_APPS`, which immediately scrubs that app from `MediaSessionRepository` and `NotificationDigestRepository` as well as the Drawer.

### C. Opening the App Drawer & Searching
1. Pulling up from Home opens `NothingAllAppsContainerView`:
   - Supports **Grid**, **List** (1/2/3 columns depending on screen width), and collapsible **Categories** (`MAIN` / `WORK`).
   - Features the thumb-friendly right-edge **`DotWaveIndexView`** A–Z scrubber.
2. Typing in the search bar runs **`DrawerSearchBox`** → **`NothingSearchAlgorithm`** (installed via `LauncherBridge.installSearchAlgorithm()`), which simultaneously searches:
   - Installed apps (including your **custom renamed labels**).
   - Offline **`CommandEngine`** actions (`mode work`, `intent ...`, `pip dance`, `log`, `habits`, `eco`, calculator math, unit conversions, and quick toggles).
3. Hardware keyboard users can jump straight in with **`Ctrl+K` / `Meta+K`** (Search), **`Ctrl+D`** (Desk HUD), **`Ctrl+Shift+C`** (Customize Studio), and **`Esc`** (dismiss).

### D. Midnight Rollover, Battery & Headphones
Instead of every widget registering its own `BroadcastReceiver`, **`SystemEventHub`** holds **one process-wide ref-counted receiver** per channel:
- **Rollover** (`ACTION_DATE_CHANGED`, `ACTION_TIME_CHANGED`, `ACTION_TIMEZONE_CHANGED`) updates `YearDotsWidget`, `HabitMatrixWidget`, `CompanionWidget`, `IntentionWidget`, `EssentialSpaceOverlay`, and `DeskHudActivity` using **timezone-safe day keys**.
- **Battery** (`ACTION_BATTERY_CHANGED`) delivers sticky snapshots to active listeners and unregisters at `0`.
- **Audio Noisy** (`ACTION_AUDIO_BECOMING_NOISY`) auto-pauses `FocusSoundEngine` ambient soundscapes the instant headphones or Bluetooth disconnect.

### E. Going to Desk HUD or StandBy Dream
1. Launching **`DeskHudActivity`** registers media host `"desk"` with `LauncherBridge`.
2. When `NothingLauncher.onStop()` runs, it calls `detachMediaHost("home")`—because the ref count drops `2 → 1` (not `1 → 0`), **`MediaSessionRepository` stays connected** and music/album art keep flowing without interruption.
3. **`NothingDreamService`** reuses the same clock, focus timer, and media infrastructure when your phone docks or charges.

### F. Going Idle or Turning the Screen Off
Not a Thing is designed for **zero idle drain**:
- **`HomeSurfaceVisibility`** tracks foreground lifecycle, Drawer/`-1` Space occlusion, active workspace page, and `PowerManager.isInteractive`.
- The instant Home is hidden, off-page, or the screen turns off:
  - Live clocks stop ticking (and when visible with seconds off, tick **once per minute** instead of 60×/hr).
  - Resting Pip sits at **0 fps** (blinks disabled entirely in Ultra Zero-Idle).
  - `MediaDotsView` stops equalizing.
  - `KineticMatrixView` sleeps at physical equilibrium and unregisters sensors in Ultra Eco.
  - `CompassStepWidget` listens only to the active mode's single sensor with FIFO batching.

---

## 4. The 17 Custom Widgets & Surface System

Every Not a Thing widget is a `CustomWidgetPlugin` subclass of `NothingWidget` registered in `R.array.custom_widget_providers` (`app/src/main/res/values/nt_config.xml`)—so Android treats them as first-class resizable Launcher3 widgets:

- **Time & Calendar:** `ClockWidget` (Editorial / Dot Matrix / Analog), `YearDotsWidget`, `BatteryCalendarWidget`
- **Mindful & Habits:** `IntentionWidget`, `HabitMatrixWidget` (interactive 28-day pegboard), `FocusTimerWidget`
- **Media, Context & Utilities:** `MediaWidget` (vinyl cover + halftone dots), `WeatherWidget`, `VitalsWidget`, `QuickTogglesWidget`, `DeskBriefingWidget`, `EssentialNoteWidget`, `SmartFolderWidget`, `BentoStackWidget`
- **Companion & Tactile:** `CompanionWidget` (Pip), `CompassStepWidget`, `KineticMatrixWidget`

All widgets share the `AccentTheme` surface palette (Obsidian / Alabaster / Monolith / Crystal Glass) and receive scoped updates via `LauncherStateStore`.

---

## 5. Sound, Haptics & Privacy Boundaries

- **Audio & Haptics (`TactileEngine`):** Synthesizes mechanical relay clicks, chimes, Pip chirps, and the 528Hz singing-bowl Focus Bell purely in memory on a single daemon thread (`nt-tactile-engine`, max 6 pooled `AudioTrack`s, **zero bundled MP3 bloat**). Automatically respects Silent/Vibrate, Ultra Zero-Idle, Focus/Zen/Night modes, and active music playback.
- **Privacy & Vault:**
  - **Zero accounts, zero analytics SDKs, zero ads, zero cloud sync.**
  - `NT2:` QR setup posters strip personal data automatically.
  - Encrypted Vault backups (`BackupCrypto`) use `DeviceAuthGate` + `PBKDF2-HMAC-SHA256` + `AES-256-GCM`, now including `hiddenIcons` parity alongside `hiddenPackages` and `hiddenLabels`.

---

## 6. How Releases Stay Safe (No Hidden R8 Bugs)

Because Launcher3 loads custom widgets, `ResourceBasedOverride` classes, and `AppsSearchContainerLayout.mSearchBarController` by name, debug builds can look healthy even if R8 strips something in release. Every `assembleRelease` automatically runs **`tools/verify_release_reflection.py`**, inspecting the minified release DEX directly (**32 reflective targets checked, 0 problems in v26**).
