# Features

Not a Thing Launcher **v16** pairs stock **AOSP Launcher3** (`android-14.0.0_r75`) with a deeply upscaled UI, UX, and telemetry surface — introducing live flicker-free theme propagation, segmented dot-matrix telemetry bars, dual-intensity dot icons, daily Pomodoro focus session tracking with auto-soundscapes, batch surface studio presets, and expanded offline developer & calendar commands across Android 8.0 – 17.

All workspace drag & drop, folder mechanics, and Android system widgets continue to work like stock Android. Historical v15.6, v15, v13, v12, and pre-v11 feature catalogs live under [`archive/`](archive/).

## v16 Upscaled UI, UX & Inner-Layer Telemetry

- **Live In-Place Theme Propagation & Studio Craft:** Switching Hardware Accents, Night-Dim Dots, or Focus Mode inside Customize or Command Search now updates Home backdrop grids, Drawer Headers, Search Pill telemetry dots, and attached widgets live without restarting `NothingLauncher`. Settings choice dialogs use native frosted Nothing bottom sheets ([`Sheets.showChoice`](../app/src/main/java/com/nothinglauncher/Sheets.kt)), and active toggles feature an accent hardware center pinhole inside `NothingSwitch`.
- **Precision Dot-Matrix Rendering & `DotBarView`:** Added a segmented hardware dot gauge ([`DotBarView`](../app/src/main/java/com/nothinglauncher/DotBarView.kt)) for `-1` Dock Space Storage & RAM bars, upgraded `AnalogDotClockView` with a 60-dot dial & cardinal jewel hub, `DotRingGaugeView` with inner cardinal pips & lead halos, `GlyphMatrixCanvasView` with a 12-dot core reactor ring, `KineticMatrixView` with Rich-tier LED glow halos, and `IconFactory` with dual-intensity `13×13` `DOTS` icons and zero-alias `auxCanvas` scratch reuse.
- **Focus Sessions, Auto-Soundscapes & Battery Telemetry:** `FocusTimerRepository` records daily completed Pomodoro sessions and focus minutes (shown live inside Dock Space and Desk HUD's Focus stage) and can automatically start/stop your chosen `FocusSoundEngine` profile (`BROWN`/`RAIN`/`40HZ`); `VitalsWidget` cycles `Storage → RAM → Battery → Screen Time` using cached `HardwareControlRepository.readBattery()`; `QuickTogglesWidget` supports 3-step ringer cycling and full surface theming; and Notification Digest rows display compact relative ages (`NOW`, `12M`, `3H`, `2D`).
- **Batch Surface Studio Presets & Dev Command Search:** Customize → *Widget surfaces* now includes 1-tap batch surface presets (**Default**, **Studio Mix**, **All Obsidian**, **All Paper**, **All Glass**) across all 14 elements (including `Hardware Toggles`), while Command Search adds radix conversions (`255 to hex`, `0xff to dec`, `10 to bin`), bill split/tip math (`split 120 by 4`, `tip 18% on 50`), calendar queries (`week`, `days until YYYY-MM-DD`), and live look/audio commands (`accent cobalt`, `bg black`, `rain`, `sessions`, `hub`).
- **Hardened Security & Locked Backups:** `DeviceAuthGate` 120s single-use action tokens, hidden-app stripping on cleartext JSON exports (`not-a-thing-v16-setup.json`), optional `PBKDF2WithHmacSHA256` + `AES-256-GCM` Hidden Vault encryption, `FLAG_SECURE` dialogs, and `allowBackup="false"`.

## Phone-First Experiences

- **Android System StandBy Screensaver (`NothingDreamService`):** Enable *StandBy Dot Clock* from Settings → **StandBy screensaver** (or Android Screen saver settings) to automatically display a low-glare OLED dot-matrix clock with per-minute burn-in pixel shift, charging battery percentage, weather/alarm/media line, Notification Digest status, and a 1-tap **DESK HUD** launch button whenever your phone is docked or charging.
- **Kinetic Matrix Widget (`KineticMatrixWidget`):** Interactive `16×10` LED dot playground right on your Home screen with three switchable modes — accelerometer tilt-driven **GRAVITY** beads + finger attract, tap-to-seed Conway's **LIFE**, and playable Dot **SNAKE** (with committed-tick anti-reversal input protection).
- **On-Device Notification Digest (`NotificationDigestRepository`):** Live inside `-1` Dock Space (`spaceDigestCard`) and StandBy Dream — groups and prioritizes active notifications on-device via AOSP `NotificationListener`, opens threads/apps in 1 tap (Android 14+ BAL-safe), clears state immediately if notification access is revoked, and shields low-priority alerts (`FOCUS SHIELD ACTIVE`) whenever Focus Mode is enabled.
- **Procedural Focus Soundscapes (`FocusSoundEngine`):** Zero-asset stereo `AudioTrack` synthesizer built into `-1` Dock Space and the Matrix Desk HUD (`NOISE: OFF` → `BROWN` → `RAIN` → `40HZ`), synced live with Desk HUD's Matrix visualizer pulses.

## Big-Screen Telemetry Studio (`w600dp`+)

- **Dual-Column Home Bento Grid:** Workspaces with 6+ columns automatically place a 2×2 studio grid (`ClockWidget` + `WeatherWidget` top, `BatteryCalendarWidget` + `DeskBriefingWidget` bottom).
- **2-Column `-1` Dock Space:** Tablet/foldable displays show the Daily Briefing + Switchboard + Vitals + Habit Matrix check-in on the left, alongside Scratchpad + Voice Memos + Focus Timer + Now Playing Media Deck on the right (`layout-w600dp/essential_space_overlay.xml`).
- **Studio Settings & Locked Backups:** Settings expands into two columns featuring an inline **5-dot Hardware Accent Swatch row**, synced Icon Aesthetic controls, a live **Studio 16** clock & seconds preview, direct launch pills for **Desk HUD** and **Widget Surfaces**, **Auto soundscape on timer**, native Nothing bottom-sheet selectors, and locked **Export JSON** / **Import JSON** flows (`not-a-thing-v16-setup.json`). Exporting and accepting backup data require [`DeviceAuthGate`](../app/src/main/java/com/nothinglauncher/security/DeviceAuthGate.kt) authentication, strip hidden apps from cleartext JSON, optionally encrypt Hidden Vault payloads with **AES-256-GCM + PBKDF2**, and confirm data before applying in `FLAG_SECURE` dialogs.
- **Multi-Column Smart Drawer & Search:** Minimal List expands to 2 columns (`w580dp`+) or 3 columns (`w900dp`+), Command Search cards flow into 2 columns (`w680dp`+), and bottom sheets center cleanly at up to `540dp`.

## 4-Stage Matrix Desk HUD

Launch from Customize, Drawer Header button, Desk Briefing widget, or a home gesture:

- **Four Interactive Stages:** Switch live (persisted across launches) between **COCKPIT** (all-up Bento telemetry), **CLOCK** (edge-to-edge StandBy clock theatre across Digital, Analog, Word, or World faces), **FOCUS** (distraction-free Pomodoro ring + Quick Toggles + Focus Note), and **MATRIX** (procedural LED visualizer `GlyphMatrixCanvasView` reactive to active playback, Focus Timer progress, and touch ripples).
- **Desk Controls & Shortcuts:** Interactive **Torch**, **Focus Mode**, **Ringer**, and 1-tap **Habit Check-in (`LOG`/`DONE`)** toggles, **AWAKE** keep-screen-on pill, optional OLED pixel shift (`deskBurnInShift`), and hardware keyboard bindings (`1–4` stage switch, `Tab`/`M` next stage, `C` clock face, `F` focus mode, `H` log habit, `Space` play/pause or timer).

## Per-Widget Surfaces, App Stack & Weather Telemetry

- **Widget Surfaces (`AccentTheme.WidgetSurface` & `SurfacePreset`):** Override any of the 14 elements (including **Hardware Toggles**) independently or apply batch presets (**Default**, **Studio Mix**, **All Obsidian**, **All Paper**, **All Glass**) between **Default**, **Obsidian Dark**, **Bone Paper**, and **Frosted Glass** from Customize → *Widget surfaces* or Settings → *Widget surfaces* (included in JSON backup exports/imports, with live widget auto-sync).
- **App Stack (`SmartFolderWidget`):** Configure 1 app for an oversized **Max Icon** card or up to 4 apps for a classic 2×2 stack (supports icon packs & cached icons).
- **Enhanced Weather (`WeatherDotsView`):** Displays wind speed (`KM/H`) and an accent-tinted 12-hour precipitation probability baseline along the bottom of the wide sparkline, aligned to the forecast location's local timezone.

## Visuals, Accents & Quality Tiers

- **5 Hardware Accent Palettes (`AccentTheme`):** **Signal Red** (`#D71921`), **Warm Amber**, **Phosphor Green**, **Cobalt Blue**, and **Pure Monochrome**.
- **Interactive Dot-Grid (`DotGridDrawable`), Icons & Physics:** Dot grid / solid / wallpaper backdrops with parallax light pool, empty-space ripples, Night-dimming, Focus Mode attenuation, Pure Monochrome / Original Colour / **13×13 Dot-Matrix Symbols** icons + ADW/Nova icon packs, `SpringAnimation` rebound + optional 4 ms mechanical click audio (cached HAL-safe static buffer), and automatic **Lite / Balanced / Full** `VisualTier` scaling (honouring system reduced-motion & Battery Saver across all animators).

## `-1` Dock Space Overlay

Swipe right from Home page 0 to reveal Daily Briefing (greeting, weather pill, alarm & calendar event), Hardware Switchboard, Scratchpad Note & local `.m4a` Voice Memos, Focus Timer / Stopwatch + **Procedural Soundscapes**, **On-Device Notification Digest**, Device Vitals, plus Tablet Habit Matrix check-in and Now Playing Media Deck (with full card-area swipe-to-dismiss and strict listener teardown on close).

## 13 Dot-Matrix Widgets

Available under *Not a Thing* in `Customize → Widgets`:

1. **Clock (`ClockWidget`)** — Digital (12/24h + seconds), `AnalogDotClockView`, editorial `WordClockFormatter`, and live-timezone World Clock (`worldClockZoneId` rendered directly on the main dot matrix with local time in the header pill).
2. **Battery & Calendar (`BatteryCalendarWidget`)** — Full-width Battery dot ring + charging bolt and Calendar card (empty alarm row auto-hidden).
3. **Weather (`WeatherWidget`)** — Live Open-Meteo conditions, 12h temperature sparkline, hourly rain baseline, & wind speed.
4. **Media Player (`MediaWidget`)** — Track/artist, transport controls, audio route, and Bayer 4×4 halftone album art.
5. **Hardware Toggles (`QuickTogglesWidget`)** — Torch, Focus Mode, Caffeine, and Ringer cycle.
6. **Focus Timer (`FocusTimerWidget`)** — `DotRingGaugeView` Pomodoro countdown (`5/10/15/25/45M`) & stopwatch.
7. **Focus Note (`EssentialNoteWidget`)** — Scratchpad synced across Home, Dock Space, and Desk HUD.
8. **Habit Matrix (`HabitMatrixWidget`)** — 7×7 dot streak grid with 1-tap check-in and editable habit title.
9. **Device Vitals (`VitalsWidget`)** — Live Storage, RAM, and optional daily screen time.
10. **Compass & Steps (`CompassStepWidget`)** — Visibility-gated azimuth dial & step counter.
11. **App Stack (`SmartFolderWidget`)** — Single oversized Max Icon tile or 2×2 quick-launch stack.
12. **Desk Briefing (`DeskBriefingWidget`)** — Greeting, weather, next calendar/alarm briefing, live Focus Timer pill, and 1-tap **ENTER DESK HUD** launch.
13. **Kinetic Matrix (`KineticMatrixWidget`)** — Live `GRAVITY` tilt beads, Conway's `LIFE`, and playable Dot `SNAKE` on Home.

## Offline Command Search, 3-Mode Smart Drawer & Hidden Vault

- **Command Search (`CommandEngine`):** Press `/` or Search on Home (or tap the drawer bar) for offline math & percentages, bill split/tip math, radix conversions (`hex`/`bin`/`oct`/`dec`), calendar week & countdowns, unit/temperature conversions, city timezones, hex/RGB color inspection, utilities (`uuid`, `pass`, `dice`, `coin`), quick actions (`timer 25m`, `note ...`, `preset ...`, `accent ...`, `bg ...`, `noise`/`rain`/`40hz`, `sessions`, `desk`, `hub`), contacts, web search, and acronym/1-typo fuzzy app matching (sequence-guarded against out-of-order async results, with Enter launch on both grid icons and list rows).
- **3-Mode Smart Drawer (`DrawerHeader` + `NothingAllAppsContainerView` + `AppCategorizer`):** Cycle **GRID → LIST → CATS** directly in the drawer header (or Settings) to switch between stock icon grid, responsive multi-column minimal list, and categorized dot-section groups with rebuilt fast-scroller indices, alongside the recent apps strip and fail-closed `FLAG_SECURE` biometric/credential [`HiddenVaultSheet`](../app/src/main/java/com/nothinglauncher/drawer/HiddenVaultSheet.kt) (`VaultAuthActivity` support across Android 8–17, with hidden apps isolated from notifications, media sessions, recents, and disabled on secondary displays).
