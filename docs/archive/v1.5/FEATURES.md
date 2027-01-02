# Features (v1.5)

## Cohesive First Run, Theme Presets & Settings

1. **Calm First Run (`LauncherEntryActivity`):** Scrollable 2×2 surface chooser (**Obsidian**, **Paper**, **AMOLED**, **Adaptive**), `v1.5` header, `Set as Default Home`, and `Enter Home`. Supports `hub` mode with a close button (`48dp` `circularIconButton`) and non-destructive theme preview, plus `nothing://setup` deep links.
2. **Customize Sheet (`CustomizeSheet` + `ThemePresets`):** Live **6 one-tap full-system presets** (`Obsidian Signal`, `Paper Studio`, `AMOLED Stealth`, `Adaptive Glass`, `Mono Ink`, `Amber Warm`), inline **Corner Language** (`Crisp` / `Balanced` / `Soft`) and **Density Mode** (`Compact` / `Standard` / `Airy`) `SegmentedCapsuleView`s, inline **Wallpaper Picker**, `LucentSlider` Frost control, and `44dp` high-contrast chips.
3. **Strict 5-Group Main Settings (`NothingSettingsActivity`):** Instant search/filter bar + tablet 2-column layout with zero duplication against Pixel Lab:
   - **Appearance**, **Home & Layout**, **Gestures & Drawer**, **Tools & Privacy** (Hidden Vault with empty subtitle, Instant Declutter, Deep Debloat, Setup Share / QR Poster, Export & Import Backup), and **System** (`Permissions & Capabilities` dialog, Stock Launcher3 Settings, About `v1.5`, **Advanced → Pixel Lab**).
4. **Pixel Lab (`PixelLabActivity`):** Rebuilt on `NothingThemeHost`, `NothingControls.headerBar`, `LucentSlider`, and live `LauncherStateStore` subscription with `highlight_section` deep-link scroll, Typography (`Geist` / `Plus Jakarta` / `Space Grotesk`), Custom HCT Hue & Intensity sliders (`clearAccentHue` fix), Wallpaper-tinted icons, Folder Architect (6 layouts), StandBy & Focus, Render Tier (`Active tier:` live subtitle), Ultra Eco, Night dim, and opt-in Tactile Sound.

## Universal Spotlight 2.0, Drawer & Folders

- **App-First Smart Promotion (`NothingSearchAlgorithm`):** Strong app matches (`score >= 75`) stay above commands; async contacts merge stably behind `rest`; deduplicated row icon binding reuses `SmartClusterSheet.bindThemedIcon`; strict `position == 0` `"Open"` cue.
- **Universal Spotlight 2.0 (`CommandEngine`):** Instant routes for `amoled`, `paper`, `obsidian`, `adaptive`, `frost`, `corner`, `density`, `font`, `hue`, `pixel lab`, `debloat`, `declutter`, `backup`, `vault`, `widgets`, and `theme`, plus safe append/replace choice for `note`, destructive confirmation dialog for `clear note`, and canonical vocabulary (`Dots` / `Solid` / `Backdrop` / `Lucent`).
- **Drawer & Smart Clusters:** `DrawerMenuSheet` uses shared `SegmentedCapsuleView` and non-clobbering dismiss listeners; `NothingAllAppsContainerView` reacts live to `SURFACE`/`BACKDROP`/`FONT`/`CORNER`/`DENSITY` with AMOLED scrim, `48dp` hint-dismiss button, and full `lastClusterSignature` hashing; `SmartClusterSheet` adapts 5/4 columns and adds long-press Hide in Vault / Mindful pause / App info; `DotWaveIndexView` offers a `48dp` accessible edge strip with live `FontAware` & `ThemeSnapshot` loupe colors; `NothingFolderIcon` clips previews cleanly inside the squircle well.

## 13 Curated Flagship Widgets (+ 7 Silent Legacy Entries)

All widgets inherit dynamic `CornerLanguage` rounding via `NothingWidget.kt`'s `ViewOutlineProvider` (`@android:id/background`) and live `FontAware` typography. `R.array.custom_widget_providers` stays strictly **append-only** (indices `0–19`):

- **Essentials (9):** `ClockWidget` (`0`), `WeatherWidget` (`2`), `MediaWidget` (`3`), `QuickTogglesWidget` (`4`), `FocusTimerWidget` (`5`), `EssentialNoteWidget` (`6`), `HabitMatrixWidget` (`7`), `SmartFolderWidget` (`10`, dynamic secondary icon tint), `BentoStackWidget` (`13`).
- **Extras (4):** `BatteryCalendarWidget` (`1`, `SystemEventHub.subscribeRollover`, `FONT`/`CORNER` topics), `VitalsWidget` (`8`), `KineticMatrixWidget` (`12`), `YearDotsWidget` (`14`).
- **Hidden Legacy Compatibility (7):** `CompassStepWidget` (`9`, persisted `step_mode` + localized strings), `DeskBriefingWidget` (`11`), silent `CompanionWidget` stub (`15`), `IntentionWidget` (`16`), `AwayTimeWidget` (`17`), `CollectorWidget` (`18`, routed through `CollectorStore.listItems(ctx)` + `maxDimPx = 256` + `cacheGeneration`), `QuickTile1x1Widget` (`19`).
- All 15 `preview_widget_*.xml` drawables match canonical Signal Red `#FF525C`.

## `-1 Space`, Collector, StandBy HUD, Dream & Sharing

- **Inline Collector (`CollectorSheet` + `CollectorStore`):** EXIF orientation rotation, orphan PNG deletion on DB insert failure, atomic Room `updateOrders` transaction, `inSampleSize` decoding, single-dialog guard, `snap.destructive` Delete tint, and `dismissActive()`.
- **Posture-Aware `-1 Space` (`EssentialSpaceOverlay`):** Coroutine `collectorScope` cancelled in `onActivityDestroyed()`, true `600dp` re-inflation on posture transitions, `NowBriefEngine(maxItems = 6)`, and bare `[x]`/`[ ]` checklist parsing.
- **StandBy HUD & Dream:** Share `DeskHudActivity.nextClockFaceMode()`, AMOLED backdrop parity, Eco/motion-gated burn-in shift, and localized battery/media strings.
- **Setup Sharing (`SetupCodec` `NT3:`):** Bit-packed 6-byte v1.5 trailer encoding the full `NothingEnv` state with 100% backward `NT2:` decoding; `SetupPosterRenderer` honors `ThemeSnapshot`, AMOLED, custom HCT hue, and `FontHelper`; `ShareSetupSheet` adds a loading spinner and `48dp` paste button.

## Instant Declutter & Safe Deep Debloater (`:feature:debloat`)

- **Mode 1 (`DeclutterActivity`):** Matches `ThemeSnapshot` + AMOLED + app font fallback, `L/T/R/B` edge insets, inline search seeded from `target_package` shortcut extra, confirmation dialog, and `Snackbar` Undo on Calm Drawer preset.
- **Mode 2 (`DebloatActivity` + `DebloatEngine` + `DebloatUserService`):** Concurrent stdout drain prevents 64KB pipe deadlock before 15s timeout; `HardBlocklist` protects the active Recents/Quickstep provider; `DebloatEngine` honors `previousState == "DISABLED"` on restore and only rolls back pre-exec blocked/invalid rows; `CommunityCatalogRepository` checks UTF-8 byte length and cleans `.tmp` cache files; `DebloatActivity` wraps IPC calls for `RemoteException` safety with `48dp` nav buttons.
