# Features (v27.5)

Every feature ships offline-first on top of unmodified AOSP Launcher3 (`android-16.0.0_r4`), with zero analytics, zero ads, and zero background polling at rest.

---

## 1. Calm Home & Progressive Customization

- **Editorial Time & Telemetry:** Quiet `10:09` editorial clock, subtle dot-matrix battery dial and calendar signature, floating translucent dock, and Search Pill with mini Pip (`PipPresenceMode.PILL` default).
- **Appearance Sheet (long-press Home → Appearance):** Leads with **Theme** (`Obsidian`, `Alabaster`, `Monolith`, `Crystal`) and four primary actions (**Wallpaper**, **Widgets**, **Share**, **Preferences**); places detailed **Customize** controls (`Icons`: `Pure · Ink · Glass · Matrix`, `Shape`, `Canvas`: `Silk · Grid · Black · Photo`, `Accent` defaulting to `Slate Indigo`, and `Surfaces`) neatly at the end.
- **Preferences (`NothingSettingsActivity`):** Essentials lead (`Home`, `Modes & Mindful Flow`, `StandBy / Privacy`, `Battery & Zero-Idle`, `Permissions & Capabilities` including live Lock Screen Accessibility status), followed at the end by `Customization` (matching icon style order + async icon pack loading), `Gestures & Layout Details`, `Presets & Backup`, and `System`.
- **Keyboard Shortcuts:** `Ctrl+K`/`Meta+K` (Search), `Ctrl+D` (StandBy Desk HUD), `Ctrl+Shift+C` (Appearance), `Escape` (dismiss).

---

## 2. 17 Dot-Matrix & Editorial Widgets

Registered in `R.array.custom_widget_providers` (`nt_config.xml`, **append-only** so persisted IDs never shift):

- **Time & Environment:** Clock (Editorial / Dot Matrix / Analog / Word), Battery & Calendar, Weather (Open-Meteo, manual/coarse location), Year Dots.
- **Focus & Mindful Flow:** Focus Timer, Essential Note / Checklist, Habit Matrix (`28-day` interactive pegboard + History sheet), Intention (Living Mode + saved impulses).
- **System & Companion:** Vitals (RAM/storage), Compass & Steps (FIFO batched, active mode only), Media (active session + halftone art), Quick Toggles, Smart Folder, Desk Briefing, Kinetic Matrix (Snake / Gravity), Bento Stack, Pip Companion.

---

## 3. App Drawer, Search & Hidden Vault

- **Three Modes:** `Grid`, spacious `List` (with letter cue), and collapsible `Categories` (`AppCategorizer`).
- **Command Engine:** Offline fuzzy/acronym app matching, math/unit/timezone conversions, quick actions (`mode`, `intent`, `pause`, `eco`, `habits`, `streak`), and web search fallback.
- **Dot-Wave Rail:** Calm resting dots on the right edge that expand into a thumb scrubber while dragged.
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
