# Features (v27.6)

Every feature ships offline-first on top of unmodified AOSP Launcher3 (`android-16.0.0_r4`), with zero analytics, zero ads, and zero background polling at rest.

---

## 1. Calm Home & Progressive Customization

- **Editorial Time & Telemetry:** Quiet `10:09` editorial clock (top date masthead, accent micro-dot, bold `plus_jakarta_medium` numerals, contextual next-alarm footer), matching `Battery` dot-ring dial with scaled `%` readout and `Calendar` ISO week tile (`W52`), floating `28dp` translucent dock, and Search Pill with mini Pip (`PipPresenceMode.PILL` default).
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

## 3. Redesigned App Drawer, Unified Icons, Search & Hidden Vault

- **100% Unified Icon Theming:** Active icon style (`Pure`, `Ink`, `Glass`, `Matrix`) and shape (`Squircle`, `Circle`) apply identically across Home, Dock, Folders, Drawer Grid, List, Groups, Recents, Prediction Row, and Search Results.
- **Three Modes via Segmented Control:** `Grid`, spacious `List` (accent section letter anchors, `42dp` themed icons, quiet inset dividers), and collapsible `Groups` wrapped in rounded tonal Bento category cards (`AppCategorizer` + `CategoryCardDecoration`).
- **Command Engine:** Elevated `50dp` search capsule with accent focus ring; offline fuzzy/acronym app matching, math/unit/timezone conversions, quick actions (`mode`, `intent`, `pause`, `eco`, `habits`, `streak`), and web search fallback.
- **Dot-Wave Rail:** Calm hairline-groove right-edge track with spaced rhythm markers that fans out into letters and a squircle loupe while dragged.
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
