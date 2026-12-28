# Features — Not a Thing Launcher (v29.0)

Every feature runs **offline-first** on unmodified AOSP Launcher3 (`android-16.0.0_r4`), with zero analytics, zero ads, and **0 fps at rest** across Android 12–17 (`minSdk 31`, `compileSdk 37`, `targetSdk 37`).

---

## 1. Calm Home, Dock & Progressive Customization

- **Frameless Editorial Hero (`widget_hero_glance.xml`):** Prints `Sat, Dec 26 · W52`, auto-sizing bold tabular `10:09` time (`42sp–66sp`), and one quiet inline telemetry line (`• 78% · 21° Clear`, plus alarm/timer only when active; `Charging · %` when charging) directly on the canvas with zero card fill or border. Toggle **Frameless Home Hero** off in Preferences to restore the boxed multi-face `ClockWidget`.
- **Grounded Dock + Compact Centered `Search` Pill:** One translucent `18dp` concentric Dock sits above the gesture bar with a whisper-minimal `38dp` centered `Search` pill floating `12dp` above it. Long-pressing the pill opens **Hidden Vault** with confirm haptic feedback; Pip defaults to `WIDGET_ONLY` and stays opt-in.
- **Appearance Sheet (long-press Home → Appearance):** Leads with **Theme** (`Obsidian`, `Alabaster`, pure-black `Monolith`, `Crystal`) with crisp `2.2dp` active rings and four primary actions (**Wallpaper**, **Widgets**, **Share**, **Preferences**). Detailed **Customize** controls (`Icons`: `Pure · Ink · Glass · Matrix`, `Shape`: `Squircle · Circle`, `Canvas`: `Silk · Grid · Black · Photo`, WCAG AA **Accent** swatches, and **Surfaces**) sit cleanly at the end.
- **Preferences (`NothingSettingsActivity`):** Essentials lead (`Home`, `Modes & Mindful Flow`, `StandBy & Focus`, `Battery & Zero-Idle`, `Permissions & Capabilities` incl. `Activity & Steps` and live Lock Screen Accessibility status), followed by `Customization`, `Gestures & Layout Details`, `Presets & Backup`, and `System`.
- **Keyboard Shortcuts & Predictive Back:** `Ctrl+K` / `Meta+K` (Search), `Ctrl+D` (StandBy Desk HUD), `Ctrl+Shift+C` (Appearance), `Escape` (dismiss). `LauncherEntryActivity` and `DeskHudActivity` opt into Android's predictive-back gesture (`enableOnBackInvokedCallback="true"`).

---

## 2. All 17 Native Widgets (Exact Append-Only Order)

Registered in [`app/src/main/res/values/nt_config.xml`](../app/src/main/res/values/nt_config.xml) (`R.array.custom_widget_providers`). **Index order is permanent** — never reorder or remove entries.

| # | Class | Description |
| :--- | :--- | :--- |
| 01 | `ClockWidget` | Frameless Hero default, plus boxed Editorial, Dot Matrix, Analog, Word & World faces with ISO 8601 week math |
| 02 | `BatteryCalendarWidget` | 36-dot battery dial (`--%` when unknown), precision inner ring & ISO week calendar badge |
| 03 | `WeatherWidget` | Open-Meteo (`0.01°` coarse rounding), `12h` sparkline axis, localized footers (*Feels*, *Humidity*, *UV*, *Wind*, *Rain*) & title-cased conditions |
| 04 | `MediaWidget` | Active session playback, halftone art, `40dp` controls, TalkBack labels & `TactileEngine` haptics |
| 05 | `QuickTogglesWidget` | Instant Flashlight, Focus, Awake & Sound controls |
| 06 | `FocusTimerWidget` | Minute-aligned dot ring countdown/stopwatch with `timer_ring_cd` label & session history |
| 07 | `EssentialNoteWidget` | Live scratchpad note & interactive checklist synced with Today Space |
| 08 | `HabitMatrixWidget` | `28-day` interactive pegboard, unclipped `"+ Log"` pill & tracked History dialog |
| 09 | `VitalsWidget` | Live RAM & storage telemetry with unknown/negative °C battery handling |
| 10 | `CompassStepWidget` | FIFO-batched sensor telemetry with `ACTIVITY_RECOGNITION` prompt & App Info fallback |
| 11 | `SmartFolderWidget` | Off-thread app loader/sorter, custom icon/shape parity & **Mindful Pause launch routing** |
| 12 | `DeskBriefingWidget` | Contextual morning/evening briefing card |
| 13 | `KineticMatrixWidget` | Dot-matrix Snake (tail-vacating steering fix) & Gravity / Life (motion-gated) |
| 14 | `BentoStackWidget` | Multi-page stack with weather refreshes scoped strictly to the active `WEATHER` page |
| 15 | `YearDotsWidget` | Minimal annual progress dot ledger |
| 16 | `CompanionWidget` | Opt-in Pip Companion widget (`Calm`, `Happy`, `Focus`, `Sleepy`) |
| 17 | `IntentionWidget` | Active Living Mode, Daily Intention & impulses saved |

---

## 3. Bottom-Anchored App Drawer, Smart Clusters & Search

- **Unified Icon Theming:** Active icon style (`Pure`, `Ink`, `Glass`, `Matrix`) and shape (`Squircle`, `Circle`) render identically across Home, Dock, Folders, Frequent row, Drawer Grid, List, Smart Clusters, expanded cluster sheets, and Search Results.
- **Default Vertical A–Z Grid:** Whisper grabber handle, borderless 4-icon **Frequent** row, `0.5dp` divider, generous spacing, dynamic `nothing_bg` bottom scrim, and a `48dp` trailing action button.
- **Bottom-Anchored Search + `⋮` Capsule:** Sits in the thumb zone with smooth `WindowInsetsAnimationCompat` IME lifting. Search matches grow **bottom-up** (`reverseLayout = true`) so the top match (`Open` cue) rests right above the keyboard.
- **Instant `CommandEngine`:** On-device math, percentages (`50% + 20%`), unit conversions (`12.5 km to mi`), `rgb(r, g, b)` → hex, ISO week, timer/soundscape commands, and quick `note` capture (capped safely at 2,000 characters).
- **Drawer Menu (`⋮`) & Smart Clusters:** Switches between **`Grid`**, **`Smart`** (2×2 tonal cluster cards with 3 direct-launch icons + expand quadrant opening `SmartClusterSheet`, rebuilt safely on updates), and **`List`**, plus **Hidden Vault**, **Launcher Settings**, and a quiet app count.
- **Whisper Scrubber (`DotWaveIndexView`):** Faint edge hairline at rest; cosine letter fan-out, `sp`-scaled text, G2 squircle loupe, and TalkBack letter announcements during drag.
- **Hidden Vault:** Biometric/device-credential protected hidden apps scrubbed immediately across Drawer, Search (`targetPackage`), Mindful Pause pickers, Media, Notification Digest, Dream overlays, and daily screen time.

---

## 4. `-1` Today Space, StandBy Desk HUD & Dream Mode

- **`-1` Today Space (`EssentialSpaceOverlay`):** Dual-column `w600dp` deck hosting briefing, quick toggles, live notes/checklists, path-confined async voice memos (`40dp` controls), Focus Timer, `28-day` Habits, active Media, and Notification Digest (hides cleanly when empty; displays `"Enable"` + helper text when access is missing). Screen time counts post-midnight foreground `UsageEvents`, excluding launcher & hidden apps. Calendar, memo, vitals, and battery reads execute off the main thread.
- **StandBy Desk HUD (`DeskHudActivity`) & Screensaver (`NothingDreamService`):** Unified dark cockpit with `Overview`, `Clock`, `Focus`, and `Ambient` modes, calm `Ready` caption on tall battery dials, `12h` weather sparkline, motion-gated burn-in shifting, `40dp` media controls, TalkBack labels, and adaptive foldable hinge spacing.

---

## 5. Mindful Flow, Tactile Audio & Portable Setup Sharing

- **Mindful App-Launch Pause:** Zero-`AccessibilityService` breathing gate (`3s` / `5s` / `8s`) intercepting distracting apps across Home, Drawer, Notification Digest, Shortcuts, and Smart Folders — with hidden apps excluded and tracked dialogs dismissed cleanly on rotation/theme change.
- **Living Modes & Studio Audio:** `Auto`, `Standard`, `Deep Work`, `Zen`, and `Night` with optional zero-alarm windows. `TactileEngine` synthesizes crisp clicks and a 528 Hz Focus Bell on one lazy daemon thread (single-pulse `Tactile` physics with drag-out rebound).
- **Encrypted Backup & ISO 18004 QR Posters:** Passphrase-encrypted Vault backups (`210,000` PBKDF2-HMAC-SHA256 iterations) validate package names and clear stale hidden overrides; cleartext exports omit hidden items automatically. Setup posters render, export, and save off-thread with a standard **4-module QR quiet zone** and share aesthetic preferences via validated `nothing://setup` / `NT2:` payloads.
