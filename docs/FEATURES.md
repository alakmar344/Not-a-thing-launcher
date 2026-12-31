# Features (V0)

## Progressive Disclosure ("Free Windows, Not Linux")

1. **First Run (`LauncherEntryActivity`):** Calm 3-step strip (`1 · Look · 2 · Frost & Hue · 3 · Set Home`) with zero permission spam.
2. **Everyday Settings (`NothingSettingsActivity`):** Instant **search/filter bar** at top + clean sections including **Clean & Debloat** (`Instant Declutter`, `Deep Debloat (Shizuku)`).
3. **Pixel Lab (`PixelLabActivity`, under Advanced):** Look preset (`Classic` / `Lucent` / `Adaptive`), Frost/Readability slider (`0%–100%`), font picker (`Geist` / `Plus Jakarta` / `Space Grotesk`), HCT Hue (`0°–360°`) & Intensity (`0%–100%`) sliders with live AA contrast readout, wallpaper-tinted `v3-` icons, **One UI 9.5 Folder Architect** layout selector, optional Pip companion toggle, backup/QR Studio, and stock Launcher3 settings.

## All 20 Native Custom Widgets (`R.array.custom_widget_providers`, Append-Only)

Indices `0–16` are permanently preserved for seamless `v29.1 → v0` upgrades; `17–19` are appended in V0:

| Index | Class | Highlights |
| :---: | :--- | :--- |
| `0` | `ClockWidget` | Frameless editorial Hero (`autoSize`, date, ISO week, tabular time, battery/weather) or boxed dot-matrix faces |
| `1` | `BatteryCalendarWidget` | Dot-ring battery gauge & calendar day |
| `2` | `WeatherWidget` | OkHttp + `kotlinx.serialization` Open-Meteo curve, `WorkManager` refresh, offline cache |
| `3` | `MediaWidget` | Halftone album art & media transport |
| `4` | `QuickTogglesWidget` | Multi-tile system toggles |
| `5` | `FocusTimerWidget` | Dot-ring countdown & focus sessions |
| `6` | `EssentialNoteWidget` | Local note / checklist pin |
| `7` | `HabitMatrixWidget` | 28-day dot-matrix streak tracker |
| `8` | `VitalsWidget` | Storage, memory & battery telemetry |
| `9` | `CompassStepWidget` | Heading dial & step counter |
| `10` | `SmartFolderWidget` | Multi-app smart card routed through Mindful Pause |
| `11` | `DeskBriefingWidget` | StandBy briefing header |
| `12` | `KineticMatrixWidget` | Interactive dot-matrix art & Snake |
| `13` | `BentoStackWidget` | Swipeable stacked card widget |
| `14` | `YearDotsWidget` | 365-day year progress matrix |
| `15` | `CompanionWidget` | Optional Pip pocket companion (`:feature:pip`) |
| `16` | `IntentionWidget` | Daily Intention, Living Mode & impulse-saved pill |
| **`17`** | **`AwayTimeWidget`** | Nothing OS 5 **Away Time** screen-free streak, longest break & 7-day dots (`UsageEvents`, DST/midnight-safe) |
| **`18`** | **`CollectorWidget`** | Nothing OS 5 **Collector** offline sticker shelf (`PickVisualMedia`, canonical `filesDir/collector/` storage, Room) |
| **`19`** | **`QuickTile1x1Widget`** | Wallpaper-tinted 1×1 tile (Wi-Fi, Bluetooth, DND, Awake, Lock, Clean, Settings; long-press cycles) |

## New V0 Core Capabilities

- **Offline `Now Brief` (`NowBriefEngine`):** Calm 100% local daily deck (next event, weather/rain delta, priority digest, Focus Timer, Away Time streak, checklist progress).
- **Home Screen Batch Editing (`BatchEditController`):** Multi-select atomic plans for move-to-page, group-into-folder, and remove.
- **One UI 9.5 Folder Architect (`FolderArchitect` + `NothingFolderIcon`):** 6 layouts — `Grid`, `Max XL`, `Arc`, `Radial`, `Hero`, `Stack`.
- **Safe, Reversible Debloater (`:feature:debloat`):**
  - **Mode 1 Instant Declutter (`DeclutterActivity`):** Zero setup, zero root, zero Shizuku. Categorizes OEM/carrier clutter, duplicate utilities, unused 30+ day apps, and Android 15+ archived apps with Hide/Unhide, App Info, and **Calm Drawer Preset**.
  - **Mode 2 Deep Debloat (`DebloatActivity`):** Optional Shizuku `--user 0`, immutable Apache-2.0 **AOSP + OEM bootloop denylist** (Xiaomi/HyperOS, Samsung One UI, Vivo/OriginOS/Funtouch, ColorOS/OxygenOS/Realme UI), opt-in runtime `uad_lists.json` fetch or SAF Canta JSON import (zero GPL/AGPL bundled), **hard offline system-app batch lock**, Room pre-action rollback ledger, Undo / Restore All, and `restore-bloat.txt` ADB script export.
- **Upgraded Shortcuts (`NothingShortcuts`):** `Pause Point` (`TOGGLE_MINDFUL`), `Change Icon`, `Rename App`, `Hide in Vault`, and `Clean / Declutter` (`QUICK_DECLUTTER`).
