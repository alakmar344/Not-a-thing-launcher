# Features (v29.0)

Every feature ships offline-first on top of unmodified AOSP Launcher3 (`android-16.0.0_r4`), with zero analytics, zero ads, and zero background polling at rest (Android 12–17, `minSdk 31`).

---

## 1. Calm Home & Progressive Customization

- **Frameless Editorial Hero (`widget_hero_glance.xml`):** Bare typography printed directly on matte obsidian (`#07080A`) or warm gallery paper (`#F4F3EE`) — `Sat, Dec 26 · W52`, bold tabular `10:09` numerals, and a quiet inline telemetry line (`• 78% · 21° Clear`, plus alarm/timer only when active; `Charging · %` when charging) with zero card box or duplicate date. Optional **Frameless Home Hero** switch in Preferences restores the boxed multi-face `ClockWidget`, and `BatteryCalendarWidget` remains available in the widget picker.
- **Compact Centered `Search` Pill Above Grounded Dock:** Collapses competing full-width bottom bars into one grounded `18dp` concentric translucent Dock plus one whisper-minimal `38dp` centered `Search` pill hovering `12dp` above it (long-press opens Hidden Vault; Pip mascot defaults to `WIDGET_ONLY` and remains opt-in from Settings).
- **Appearance Sheet (long-press Home → Appearance):** Leads with **Theme** (`Obsidian`, `Alabaster`, `Monolith`, `Crystal`) and four primary rounded-rect actions (**Wallpaper**, **Widgets**, **Share**, **Preferences**); places detailed **Customize** controls (`Icons`: `Pure · Ink · Glass · Matrix`, `Shape`, `Canvas`: `Silk · Grid · Black · Photo`, stacked `Accent` row defaulting to `Slate Indigo`, and `Surfaces`) neatly at the end.
- **Preferences (`NothingSettingsActivity`):** Essentials lead (`Home`, `Modes & Mindful Flow`, `StandBy & Focus`, `Battery & Zero-Idle`, `Permissions & Capabilities` including `Activity & Steps` and live Lock Screen Accessibility status), followed at the end by `Customization`, `Gestures & Layout Details` (including `Frameless Home Hero`), `Presets & Backup`, and `System`.
- **Keyboard Shortcuts:** `Ctrl+K`/`Meta+K` (Search), `Ctrl+D` (StandBy Desk HUD), `Ctrl+Shift+C` (Appearance), `Escape` (dismiss).

---

## 2. 17 Dot-Matrix & Editorial Widgets

Registered in `R.array.custom_widget_providers` (`nt_config.xml`, **append-only** so persisted IDs never shift):

- **Time & Environment:** Clock (Frameless Hero default / boxed Editorial / Dot Matrix / Analog / Word / World, ISO 8601 `DateWeekUtils` weeks), Battery & Calendar, Weather (Open-Meteo, manual/coarse location, `12h` sparkline axis label, title-cased conditions), Year Dots.
- **Focus & Mindful Flow:** Focus Timer, Essential Note / Checklist, Habit Matrix (`28-day` interactive pegboard + History sheet + `+ Log`), Intention (Living Mode + saved impulses).
- **System & Companion:** Vitals (RAM/storage), Compass & Steps (`ACTIVITY_RECOGNITION` prompt/App Info fallback, FIFO batched, active mode only), Media (active session + halftone art), Quick Toggles, Smart Folder (off-thread label cache + shape/custom-icon parity), Desk Briefing, Kinetic Matrix (Snake / Gravity), Bento Stack, Pip Companion.

---

## 3. Bottom-Anchored App Drawer, Smart Clusters, Search & Hidden Vault

- **100% Unified Icon Theming:** Active icon style (`Pure`, `Ink`, `Glass`, `Matrix`) and shape (`Squircle`, `Circle`) apply identically across Home, Dock, Folders, Frequent row, Drawer Grid, List, Smart Clusters, expanded cluster sheets, and Search Results.
- **Default Vertical A–Z Grid:** Whisper-minimal top grabber handle, borderless 4-icon **Frequent** row (`NothingBubbleTextView` `FLAG_THEMED`) above a `0.5dp` hairline divider, and spacious vertical A–Z grid with zero stacked header bars.
- **Bottom-Anchored Search + `⋮` Overflow Capsule:** Lives in the thumb zone with smooth `WindowInsetsAnimationCompat` IME lifting. Search results stack **bottom-up** (`reverseLayout = true`) so the best match (`Open` cue) sits directly above the thumb/keyboard while secondary matches and command cards grow upward.
- **Progressive Disclosure Menu (`DrawerMenuSheet`):** Tapping `⋮` switches between **`Grid`** (default), **`Smart`** (iOS App Library–style 2×2 tonal cluster cards with 3 direct-launch icons + mini expand quadrant opening `SmartClusterSheet`), and **`List`** (spacious alphabetical rows), alongside labeled **Hidden Vault**, **Launcher Settings**, and a quiet `N apps` footer.
- **Whisper Scrubber (`DotWaveIndexView`):** Faint vertical edge hairline at rest (hidden in `Smart` and search states); cosine letter fan-out and G2 squircle loupe appear strictly during active drag.
- **Hidden Vault:** Biometric/device-credential protected hidden apps; hidden packages are immediately scrubbed from Drawer, Search, Media, and Notification Digest (`Topic.HIDDEN_APPS`).

---

## 4. `-1` Today Space, StandBy Desk HUD & Dream Mode

- **`-1` Today Space (`EssentialSpaceOverlay`):** Morning/evening briefing, quick toggles, live notes/checklist, voice memos, Focus Timer, `28-day` Habit pegboard, active media, and notification digest (powered by Android 16's `NotificationRepository`).
- **StandBy Desk HUD (`DeskHudActivity`) & Screensaver (`NothingDreamService`):** Full-screen unified dark slate cockpit with `Overview`, `Clock`, `Focus`, and `Ambient` tabs, minute-aligned wakeups when seconds are hidden, and adaptive `w600dp` two-column/foldable hinge spacing.

---

## 5. Mindful Flow, Living Modes & Backup

- **Mindful App-Launch Pause:** Zero-`AccessibilityService` breathing gate (`3s` / `5s` / `8s`) intercepting distracting apps inside `LauncherBridge` across Home, Drawer, Digest, and Shortcuts.
- **Living Modes:** `Auto`, `Standard`, `Deep Work`, `Zen`, and `Night` with optional zero-alarm time windows.
- **Studio Audio & Haptics (`TactileEngine`):** Zero-asset synthesized clicks and 528 Hz Focus Bell on one pooled daemon thread, muted respectfully on Silent/Vibrate, Ultra Eco, and Zen/Night.
- **Encrypted Backup & QR Sharing (`SetupBackupManager`):** Passphrase-encrypted vault payload (`hiddenPackages`, `hiddenIcons`, custom labels), cleartext export strips hidden items automatically.
