# Features (v1.0)

## Progressive Disclosure

1. **Calm 1-Screen First Run (`LauncherEntryActivity`):** Live mini hero preview, `Obsidian` / `Paper` / `Adaptive` look selector, `Set as Default Home`, and `Enter Home`. Preserves `nothing://setup` deep links.
2. **Strict 5-Group Main Settings (`NothingSettingsActivity`):** Instant search/filter bar at top + tablet 2-column layout with zero duplication against Pixel Lab:
   - **Appearance:** Surface, Look (`Classic` / `Lucent` / `Adaptive` + `Frost`), Backdrop, Accent (`Signal Red` default), Icon style, Icon shape, Icon pack, Wallpaper.
   - **Home & Layout:** Grid size, Hide home labels, Show search pill, Lock home layout, Allow rotation.
   - **Gestures & Drawer:** Drawer mode (`Grid` / `Clusters` / `List`), Swipe-down, Double-tap, Pinch.
   - **Tools & Privacy:** Hidden Vault (no count/subtitle leak), Instant Declutter (Mode 1), Deep Debloat (Mode 2 Shizuku), Setup Share / QR Poster, Export & Import Backup.
   - **System:** Default home, **Permissions & Capabilities** dialog (Notification Access, Accessibility Lock, Contacts, Usage Access, Weather City), Stock Launcher3 Settings, About (`v1.0`), plus **Advanced → Pixel Lab**.
3. **Pixel Lab (`PixelLabActivity`, built on shared `SettingsUi`):** Typography (`Geist` / `Plus Jakarta` / `Space Grotesk`), Custom HCT Hue & Intensity sliders with live AA readout, Wallpaper-tinted icons, Widget surfaces sheet, Folder Architect (6 layouts), Standby & Focus (Desk HUD, Dream, keep-awake, seconds, Focus Mode, auto-sound, Mindful Pause, duration, apps picker, Daily Intention, Living Mode, World Clock, Habit Title), Render Tier / Ultra Eco / Night dim, and Tactile Sound (**off by default**) + preview.

## Spotlight Search, Drawer & Folders

- **App-First Smart Promotion (`NothingSearchAlgorithm`):** Strong app matches (`score >= 75`: exact, prefix, word-prefix, initials) stay at index `0` directly above the bottom Search capsule; exact `CommandEngine` `ANSWER`/`ACTION` rows promote above weak/fuzzy apps (`score < 75`).
- **Recency Tie-Breaker:** Launching apps from Search, List, Smart Clusters, or Smart Folder updates `recentComponents` (capped at 8), applying a `+1..+8` tie-breaker boost without overriding stronger text matches.
- **Spotlight Polish:** Translucent Lucent search backdrop, Lucent command cards (`cmdChevron` hidden on `INFO` rows, Enter on `INFO` falls back to `WEB` row when available), aligned `42dp` icons, and dismissible empty-state hint chips (`2+2`, `timer 10`, `note`, `10km in mi`, `#ff525c`).
- **Clean A–Z Drawer & Folders:** `DotWaveIndexView` shows a subtle vertical dot-rhythm cue at rest for effortless A–Z discovery. Both closed (`NothingFolderIcon`) and expanded `Folder` popups apply `LucentSurfaceDrawable`, custom spacing tokens (`nt_dimens.xml`), `FontHelper`, and `FolderArchitect.backdropStyleFor()`.

## 13 Flagship Widgets (+ 7 Silent Legacy Entries)

`R.array.custom_widget_providers` stays strictly **append-only** (indices `0–19`). The 7 legacy entries (`9, 11, 15, 16, 17, 18, 19`) set `WIDGET_FEATURE_HIDE_FROM_PICKER` so existing homes upgrade seamlessly while the picker displays a curated set grouped via `app/src/main/res/xml/widget_sections.xml`:

### Essentials (9)
| Index | Class | v1.0 Highlights |
| :---: | :--- | :--- |
| `0` | `ClockWidget` | Frameless Geist Hero default, smooth `SpringMotion` hero ↔ boxed switch, discoverable `meridiem` face-picker sheet (5 faces + Frameless toggle), hero `Tactile` taps |
| `2` | `WeatherWidget` | Open-Meteo curve, opt-in `3h` refresh, **persisted detail mode** |
| `3` | `MediaWidget` | Halftone album art, transport controls, route pill |
| `4` | `QuickTogglesWidget` | Multi-tile system toggles |
| `5` | `FocusTimerWidget` | Dot-ring countdown & stopwatch (no competing ring long-press) |
| `6` | `EssentialNoteWidget` | **2000-char limit** (aligned with `CommandEngine`), cached memo reads |
| `7` | `HabitMatrixWidget` | 28-day pegboard, `SpringMotion.pulseScale` log bounce (no competing root long-press) |
| `10` | `SmartFolderWidget` | **Per-widget-ID** independent title & apps, Mindful Pause routing |
| `13` | `BentoStackWidget` | `SpringMotion` stack flips + `canScrollVertically = true` fixing Home swipe conflicts |

### Extras (4)
| Index | Class | v1.0 Highlights |
| :---: | :--- | :--- |
| `1` | `BatteryCalendarWidget` | Dot-ring battery gauge & calendar day |
| `8` | `VitalsWidget` | Storage, RAM, Battery & Screen Time (**persisted mode**) |
| `12` | `KineticMatrixWidget` | Snake & motion-gated Gravity / Life |
| `14` | `YearDotsWidget` | 365-day matrix (**persisted elapsed/remaining mode**) |

### Hidden Legacy Compatibility (7)
`CompassStepWidget` (`9`), `DeskBriefingWidget` (`11`), minimal silent `CompanionWidget` stub (`15`), `IntentionWidget` (`16`), `AwayTimeWidget` (`17`), `CollectorWidget` (`18`, tap now opens inline `CollectorSheet`), `QuickTile1x1Widget` (`19`).

## Inline `-1 Space` Collector & Core Subsystems

- **Inline Collector (`CollectorSheet` + `CollectorStore`):** Embedded directly inside `-1 Space` (phone & tablet) with zero Pixel Lab redirect. Uses Android's Photo Picker (`ACTION_PICK_IMAGES`, API 31–32 `ACTION_OPEN_DOCUMENT` fallback), offline rounded-matte cropping, optional rename, move up/down reorder, and single-item delete backed by Room + canonically path-confined `filesDir/collector/`.
- **Offline `Now Brief` (`NowBriefEngine`)**, **Hidden Vault** (biometric + PBKDF2 210k encrypted backups; `SetupCodec` ignores retired Pip/`showDrawerRecents` fields cleanly on restore), **Setup Sharing / QR Poster**, **Batch Edit**, and **Safe Debloater** (Mode 1 Instant Declutter + Mode 2 Shizuku `--user 0`).
