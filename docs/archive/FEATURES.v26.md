# Features — Complete v26 Product Catalog

**Not a Thing Launcher v26** pairs stock **AOSP Launcher3** (`android-14.0.0_r75`) with a decoupled core engine (`core/`), live foldable & tablet postures, synthesized Studio Audio, hardware keyboard shortcuts, Mindful Flow, Living Modes, Pip Companion, 17 custom dot-matrix widgets, scientific Command Search, on-device Notification Digest, Hidden Vault, and encrypted backups.

For deep technical specs, see [`ARCHITECTURE.md`](ARCHITECTURE.md), [`CORE_ENGINE.md`](CORE_ENGINE.md), [`ADAPTIVE_DEVICES.md`](ADAPTIVE_DEVICES.md), and [`DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md).

---

## 1. Home Screen & Customize Studio

- **Stock Launcher3 Fidelity:** Full widget resizing, folders (styled with translucent Crystal glass previews), pinned shortcuts, work profiles, drag-and-drop, and optional **Lock home layout**.
- **Hotseat Search Capsule (`HotseatSearchPill`):** Floating Liquid Glass bar under the dock—tap to launch Command Search (frame-synced focus), tap grid icon to open Drawer, long-press to unlock the **Hidden Vault**, or switch to `PILL` mode to host mini Pip.
- **4-Section Customize Studio (`CustomizeSheet`):**
  1. **Aesthetic Looks:** One-tap *Obsidian*, *Alabaster*, *Monolith*, and *Crystal*.
  2. **Icons, Shape & Canvas:** *Pure / Ink / Glass / Matrix* icons, *Squircle / Circle* geometry, and *Grid / Silk / Photo* canvas (no `recreate()` flash when switching non-wallpaper backdrops).
  3. **Accent Swatch Strip:** Live Signal Red, Warm Amber, Phosphor Green, Cobalt Blue, Pure Monochrome, and Wallpaper Dynamic (shows active Living Mode suffix when overridden).
  4. **Quick Tiles:** *Wallpaper*, *Widgets*, *Share* (`NT2:` QR poster), and *Preferences*. Scroll-safe on short landscape and split-screen displays.
- **Gestures:** Configurable Swipe Down, Double Tap, and Pinch actions (Notifications, Search, `-1` Essential Space, Desk HUD, Lock Screen via optional accessibility helper, Customize, Hidden Vault).
- **Hardware Keyboard Shortcuts:** `Ctrl+K` / `Meta+K` / `/` (Search), `Ctrl+D` (Desk HUD), `Ctrl+Shift+C` (Customize), `Esc` (dismiss active sheet/Space).

---

## 2. Smart App Drawer & Command Search

- **3 Layout Modes (`NothingAllAppsContainerView`):**
  - `GRID` — Clean alphabetical grid with Personal (`MAIN`) and Work (`WORK`) tabs.
  - `LIST` — Minimal List adapting automatically to **1 col** (phone), **2 cols** (`≥ 580dp` foldable/tablet), or **3 cols** (`≥ 900dp` ultra-wide).
  - `CATEGORIES` — Collapsible smart buckets (`AppCategorizer`) across both Personal and Work tabs.
- **Dot-Wave Scrubber (`DotWaveIndexView`):** Niagara-style right-edge A–Z thumb scrubber with floating letter badge in `DrawerHeader`.
- **Recents Strip:** Optional signature-cached quick launch pills excluding hidden packages.
- **Custom Label Search:** `NothingSearchAlgorithm` matches apps against **both** user-renamed `customAppLabels` and original system titles.

### Offline Command Search Engine (`CommandEngine`)
| Category | Examples |
| :--- | :--- |
| **Math & Finance** | `=sqrt(144)+12`, `240 + 18%`, `bill 85 4` (tip/split), `hex 255`, `bin 42`, `oct 64` |
| **Conversions** | Length, mass, temperature, speed, volume, area, energy, time, angle, data |
| **Dates & Timezones** | `week`, `days until 2026-12-31`, city timezone lookup |
| **Color Swatches** | `#C9524D`, `rgb(82,166,117)` with live circular color preview swatch |
| **Offline Utilities** | `uuid`, `pass`, `dice`, `coin` |
| **Launcher Actions** | `timer`, `stopwatch`, `note`, `preset <name>`, `desk`/`hud`, `glyph`/`matrix`, `dream`, `hub`, `habit`, `log`/`habits`/`streak`, `noise`/`brown`/`rain`/`40hz`, `sessions` |
| **Living Modes & Mindful** | `mode`, `mode auto\|day\|work\|zen\|night`, `intent <text>`, `pause`/`mindful`, `eco` |
| **Pip Interactions** | `pip`, `pip dance`, `pip flip`, `pip ping`, `pip reset` |
| **Contacts & Web** | Optional `READ_CONTACTS` match + direct browser fallback |

---

## 3. Essential Space (`-1` Panel)

- **Phone (`< 600dp`):** Calm single-column morning briefing, weather pill, calendar/alarm line, tappable dot checklists (`[ ]` / `- ` lines), quick capture + voice memo recorder, focus timer, soundscape toggle, now-playing media deck, and on-device **Notification Digest**.
- **Foldables & Tablets (`≥ 600dp`):** 2-column Bento Command Deck with Briefing + 2×2 Hardware Switchboard (Torch, Focus, Awake, Sound) + 28-day Habit pegboard on the left, and Quick Capture + Voice Memo + vertical Focus Timer card (`Sound: Off`, dot timer, roomy `Reset` / `Start`) + Media Deck + Notification Digest on the right.
- **Privacy:** Skips hardware vitals reads when hidden; immediately scrubs hidden apps from Media Deck and Notification Digest (`Topic.HIDDEN_APPS`).

---

## 4. 4-Stage Matrix Desk HUD & StandBy Dream

- **4 Persistent Stages (`DeskHudActivity`):**
  1. **Overview (`Cockpit`)** — Full clock, date, next event/alarm, battery ring, weather sparkline, 2×2 quick toggles, Focus ring, notes preview, and media deck.
  2. **Clock** — Edge-to-edge StandBy theater (Editorial, Matrix, Analog, Word, or World clock with timezone-safe updates).
  3. **Focus** — Distraction-free Pomodoro ring with `5M / 15M / 25M / 45M` presets and synced soundscape.
  4. **Ambient (`Glyph`)** — Procedural LED canvas (`REACTOR`, `BREATHE` 4-4-6 guide, `SPECTRUM` 16-bar EQ synced to `FocusSoundEngine`, `RADAR` sweep with gain pill).
- **Controls:** **Awake** keep-screen-on pill, optional OLED burn-in pixel shift, scroll-safe mode strip on `600–720dp` foldables, hinge clearance in `BOOK`/`TABLETOP` modes, and keys `1–4`, `Tab`/`M`, `C`, `F`, `H`, `Space`.
- **Android System StandBy (`NothingDreamService`):** Native `DreamService` screensaver for docked/charging devices with OLED burn-in shift, battery/alarm/weather/media/digest status, and minute-aligned wakeups when seconds are hidden.

---

## 5. Mindful Flow, Living Modes & Ultra Zero-Idle

- **Mindful App Pause (`MindfulPauseManager`):** Global interceptor (via `LauncherBridge`) guarding selected apps launched from **Home, Drawer, or Notification Digest** with a frosted 24-dot `BreathRingView` gate (`3s` / `5s` / `8s`), today's check count, Daily Intention, **`Stay focused`** impulse-saved tracker, and reduced-motion respect. Zero `AccessibilityService` or polling.
- **Living Modes (`FocusModes`):** `AUTO`, `STANDARD` (*Day*), `DEEP_WORK`, `ZEN`, and `NIGHT` with optional zero-alarm scheduling (`09:00–17:00` Work, `22:00–07:00` Night). Adjusts dot dimming, Zen label calming, whisper muting, warm accents, and extra pause seconds.
- **Ultra Zero-Idle:** Halts blinks, ripples, blur, charging pulses, and haptics/audio cues for maximum standby battery.

---

## 6. All 17 Dot-Matrix Widgets

Registered append-only in `R.array.custom_widget_providers` ([`nt_config.xml`](../app/src/main/res/values/nt_config.xml)):

| # | Widget Class | Surface Key | Highlights |
| :--- | :--- | :--- | :--- |
| 0 | `ClockWidget` | `clock` | Editorial (default), Matrix, Analog, Word, and World clock |
| 1 | `BatteryCalendarWidget` | `battery` / `calendar` | Dot-ring battery + charging bolt, calendar day, auto-hidden alarm row |
| 2 | `WeatherWidget` | `weather` | Open-Meteo conditions, 3-page tap cycle (Overview / FL+HUM+UV / 12h Peak+Rain), sparkline |
| 3 | `MediaWidget` | `media` | Vinyl cover art cache, transport controls, output route (`BT`/`HEADSET`/`SPEAKER`), Bayer halftone |
| 4 | `QuickTogglesWidget` | `toggles` | Torch, Focus Mode, Caffeine, and 3-step Ringer cycle |
| 5 | `FocusTimerWidget` | `timer` | Synced Pomodoro ring & stopwatch |
| 6 | `EssentialNoteWidget` | `note` | Always-visible scratchpad synced with Space & Desk HUD |
| 7 | `HabitMatrixWidget` | `habit` | Interactive 7×4 (28-day) pegboard, cell backfill, best streak, History sheet, rollover |
| 8 | `VitalsWidget` | `vitals` | 4-stage cycle: Storage, RAM, Battery, Screen Time |
| 9 | `CompassStepWidget` | `compass` | Single-mode FIFO-batched azimuth compass + step counter |
| 10 | `SmartFolderWidget` | `folder` | 1-app Max Icon or 4-app quick-launch stack with instant search picker |
| 11 | `DeskBriefingWidget` | `briefing` | Greeting, weather, event/alarm summary, live timer toggle, Desk HUD launch |
| 12 | `KineticMatrixWidget` | `kinetic` | `16×10` LED toy: accelerometer Gravity beads, Conway's Life, Dot Snake |
| 13 | `BentoStackWidget` | `bento` | Vertically swipeable 5-page stack (Clock / Weather / Battery / Focus / Year) |
| 14 | `YearDotsWidget` | `year_dots` | 365/366-dot year matrix with localized day / days-left toggle |
| 15 | `CompanionWidget` | `companion` | Live Pip mascot with mood cues, custom name/finish/flair, checklist/habit actions |
| 16 | `IntentionWidget` | `intention` | Daily Intention banner, active Living Mode pill, saved impulses shield, `ECO` badge |

---

## 7. Setup Hub, Preferences, Hidden Vault & Sharing

- **Setup & Permissions Hub (`LauncherEntryActivity`):** 4 starter presets (*Telemetry*, *Monolith*, *Command*, *Studio*), live mini preview, accent strip, readiness dot bar, rippled capability rows, `LauncherBridge` home/usage checks, and backup/import shortcuts.
- **Unified Preferences (`NothingSettingsActivity`):** Dynamic `InvariantDeviceProfile` grid choices, **Render tier** (`Auto`/`Lite`/`Full` under Battery & Zero-Idle), **Preview Studio sound**, **Adaptive layout** posture readout, Living Modes, Pip settings, Backup/Export, and stock Launcher3 link.
- **Hidden Vault (`HiddenVaultSheet`):** Biometric/credential protected (`DeviceAuthGate`), hides apps from Home, Drawer, Recents, Media Deck, and Notification Digest.
- **5-Second `NT2:` QR Setup Sharing:** Exports non-sensitive aesthetic setups as `1080×1350` PNG posters + `nothing://setup?c=NT2:...` URIs with before/after import preview.
- **Full Encrypted Backups (`.nothing.json`):** Gated by `DeviceAuthGate`, strips hidden traces in cleartext export, optionally encrypts Vault (`hiddenPackages`, `hiddenLabels`, and `hiddenIcons`) with AES-256-GCM.
