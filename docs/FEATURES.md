# Features (v2.1)

## Cohesive First Run, Theme Presets & Settings

1. **Calm First Run (`LauncherEntryActivity`):** Scrollable 2×2 surface chooser (**Obsidian**, **Paper**, **AMOLED**, **Adaptive**), `v2.1` header, `Set as Default Home` (with `ActivityNotFoundException` guard), and `Enter Home`. Supports `hub` mode and `nothing://setup` deep links.
2. **Customize Sheet (`CustomizeSheet` + `ThemePresets`):** 6 one-tap full-system presets (`Obsidian Signal`, `Paper Studio`, `AMOLED Stealth`, `Adaptive Glass`, `Mono Ink`, `Amber Warm`), inline **Corner Language** (`Crisp` / `Balanced` / `Soft`) and **Density Mode** (`Compact` / `Standard` / `Airy`) `SegmentedCapsuleView`s, inline **Wallpaper Picker**, `LucentSlider` Frost control, and `44dp` high-contrast chips.
3. **Strict 5-Group Main Settings (`NothingSettingsActivity`):** Instant search/filter bar + tablet 2-column layout with zero duplicate `statusRefreshers`, clean HCT hue subtitle preservation, `NT3:` sharing copy, and `BuildConfig.VERSION_NAME` fallback.
4. **Pixel Lab (`PixelLabActivity`):** Live `NothingThemeHost` + `LucentSlider` controls for Typography (`Geist` / true `Plus Jakarta Sans` / `Space Grotesk`), Custom HCT Hue & Intensity, Wallpaper-tinted icons, Folder Architect (6 layouts), StandBy & Focus, Render Tier, Ultra Eco, Night dim, **Visual Blur** & **Animation Blur** toggles, and opt-in Tactile Sound.

## v2.1 Home, Folder, Glass & Drawer Additions

- **Manual In-Drawer Folders UI (`DrawerFoldersSheet` + `DrawerFolderStore` + `DrawerMenuSheet`):** Open **Drawer Folders** from the drawer overflow menu (`⋮`) to create, rename, edit app checklists, tap to open via `SmartClusterSheet`, and delete custom folders. Saved manual folders pin ahead of auto Smart Clusters and deduplicate claimed apps out of auto buckets.
- **Live AGSL SDF Glass & Blur Split (`LucentGlassShader`, `LucentSurfaceDrawable`, `HomeAppearanceController`):** API 33+ rounded-box SDF optical bevels render live across cards, pills, docks, sheets, and clusters (auto-disabled on AMOLED, Classic, Lite, and Ultra Eco). Separate Pixel Lab toggles split **Visual Blur** (settled backdrop) from **Animation Blur** (live drag/spring swipes).
- **Predictive Back Scrub (`NothingLauncher`, `EssentialSpaceOverlay`, `BatchEditBar`):** API 34+ `getOnBackAnimationCallback()` scrubs `-1 Space` closed 1:1 with finger progress and nudges/fades `BatchEditBar` while preserving AOSP priority order for action mode, drags, and open floating views.
- **Real AOSP Physics & Seams (`33` tracked patches vs. `v1.5`):** Real velocity-handoff `SpringAnimation` (`mProgressSpring`) in `AllAppsTransitionController`, damped `DragView` velocity tilt (`±6.5°`), `SpringRelativeLayout` rubber-band spring overscroll, `PageIndicatorDots` spring glide, `ArrowPopup` `0.5dp` hairline dividers + expressive scale curve, live `RoundedCornerEnforcement` corner scaling, and `DotRenderer.sHighContrastBorder`.
- **Folder Cover Mode (`FolderCoverStore` + `NothingFolderIcon` + `NothingShortcuts`):** Toggle **Cover mode** per home folder from the long-press shortcut menu. Tapping launches the folder's lead app directly; swiping up opens the single-layer frosted glass folder.
- **Persistent Batch-Edit Glass Bar (`BatchEditBar`):** Multi-select displays a floating frosted glass bottom action bar (`count` · `Group` · `Move` · `Remove` · `✕`) built on `LucentSurfaces.forPill()` with `SpringMotion.slideInY` entry and safe folder-before-detach grouping.
- **Unified Icon Theming & Single-Card Popups:** `BubbleTextView.sThemeAllDisplays = true` extends themed icons uniformly across Home, Drawer, Search, and Predictions; `ArrowPopup.sUseUnifiedGlassCard = true` renders shortcut menus as one frosted glass card with unified typography.
- **Native AOSP 16 Flags:** Enabled `enable_launcher_icon_shapes`, `enable_expressive_folder_expansion`, `msdl_feedback`, `use_system_radius_for_app_widgets`, `home_screen_edit_improvements`, `enable_focus_outline`, `enable_qsb_on_hotseat`, `clear_scrim_on_reset`, `use_new_icon_for_archived_apps`, `restore_archived_app_icons_from_db`, and `enable_launcher_visual_refresh`. (`all_apps_blur` stays `false` to prevent double-blurring.)

## Universal Spotlight 2.0, Drawer & Folders

- **App-First Smart Promotion (`NothingSearchAlgorithm` + `CommandEngine`):** Direct `setSearchAlgorithm()` seam (no reflection); strong app matches (`score >= 75`) stay above commands; async contacts merge cleanly; input caps (`128` math / `96` fuzzy) + single query normalization + length-delta prefilter keep typing fast and DoS-safe.
- **Smooth Bottom-Anchored Drawer (`NothingAllAppsContainerView` + `DrawerSearchBox`):** Native `isCustomBottomSearchLayout()` / `mUseCustomLayout` AOSP seams stop `onMeasure()` layout fighting; IME keyboard lift animates via GPU `translationY` with cached scrim drawable and end-of-animation padding updates; dynamic nav bar polarity tracks theme smoothly via `AllAppsTransitionController.setDynamicNavScrimFlag()`; `Tactile.press` listeners hoisted out of cluster binds.

## 13 Curated Flagship Widgets (+ 7 Silent Legacy Entries)

All widgets inherit dynamic `CornerLanguage` rounding via `NothingWidget.kt`'s `ViewOutlineProvider` (`@android:id/background`) and live `FontAware` typography. `R.array.custom_widget_providers` stays strictly **append-only** (indices `0–19`):

- **Essentials (9):** `ClockWidget` (`0`), `WeatherWidget` (`2`), `MediaWidget` (`3`), `QuickTogglesWidget` (`4`), `FocusTimerWidget` (`5`), `EssentialNoteWidget` (`6`), `HabitMatrixWidget` (`7`), `SmartFolderWidget` (`10`), `BentoStackWidget` (`13`).
- **Extras (4):** `BatteryCalendarWidget` (`1`, safe `try/catch` registration), `VitalsWidget` (`8`), `KineticMatrixWidget` (`12`), `YearDotsWidget` (`14`).
- **Hidden Legacy Compatibility (7):** `CompassStepWidget` (`9`), `DeskBriefingWidget` (`11`), silent `CompanionWidget` stub (`15`), `IntentionWidget` (`16`), `AwayTimeWidget` (`17`), `CollectorWidget` (`18`), `QuickTile1x1Widget` (`19`).

## Lazy `-1 Space`, Collector, StandBy HUD, Dream & Sharing

- **Inline Collector (`CollectorSheet` + `CollectorStore`):** EXIF orientation rotation, DB-before-PNG deletion, orphan cleanup, atomic Room `updateOrders`, `inSampleSize` decoding, discarded thumbnail bitmap recycling, and alive-Activity guards before rename dialogs.
- **Lazy Posture-Aware `-1 Space` (`EssentialSpaceOverlay`):** Defers XML inflation until first gesture/`openOverlay()`, uses weak-target `renderDeck()` eliminating strong detached view captures, cancels `collectorScope` in `onActivityDestroyed()`, supports API 34+ predictive back scrub, `geist_mono_regular` typography parity, `NowBriefEngine(maxItems = 6)`, and bare `[x]`/`[ ]` checklist parsing.
- **Setup Sharing (`SetupCodec` `NT3:`):** Bit-packed 6-byte trailer encoding the full `NothingEnv` state with 100% backward `NT2:` decoding; EOF-safe stream reads in `SetupBackupManager` (`n < 0`).

## Instant Declutter & Safe Deep Debloater (`:feature:debloat`)

- **Mode 1 (`DeclutterActivity`):** ThemeSnapshot + AMOLED + fixed `"plus_jakarta"` app font fallback, `L/T/R/B` edge insets, inline search, confirm + Undo.
- **Mode 2 (`DebloatActivity` + `DebloatEngine` + `DebloatUserService`):** Concurrent stdout drain prevents 64KB pipe deadlock; `HardBlocklist` protects the active Quickstep/Recents provider (`config_recentsComponentName`); `@Volatile` binder fields; verified ADB export write before success toast; `MATCH_DISABLED_COMPONENTS | MATCH_UNINSTALLED_PACKAGES`; rolls back definite pre-execution IPC failures (`ERR:INVALID_PACKAGE`, `ERR:HARD_BLOCKED`, `ERR:NO_SHIZUKU`, `ERR:REMOTE_DEAD`, `ERR:IPC:`) while keeping `ERR:TIMEOUT` active for safety; overflow-safe `Long` UTF-8 catalog limit check.

