# Architecture (v1.0)

Not a Thing Launcher **v1.0** (`com.nothinglauncher`, `versionName "1.0"`, `versionCode 4000`) is **stock, unmodified AOSP Launcher3 (`android-16.0.0_r4`)** wrapped in a **5-module Gradle architecture** backed by Apache-2.0 / MIT public FOSS libraries.

## Module Topology

| Module | Role | Key Classes |
| :--- | :--- | :--- |
| `:app` | Launcher shell, AOSP seams, home/drawer/search/folders, 13 flagship widgets (+ 7 silent legacy entries at indices `9, 11, 15–19`), 5-group Settings & Pixel Lab, backup/QR sharing | `NothingLauncher`, `HomeAppearanceController`, `HomeBarInsetsController`, `HomeShortcutController`, `HomeWidgetRecoveryController`, `BatchEditController`, `FolderArchitect`, `NothingSettingsActivity`, `PixelLabActivity`, `CustomizeSheet`, `LauncherEntryActivity`, `NothingSearchAlgorithm`, `CollectorSheet`, `LucentSurfaces`, `SystemEventHub` |
| `:core:design` | Pure UI/design primitives (zero `:app` deps) | `Geist` Sans/Mono fonts, `DesignTokens` (Signal Red `#C41926` / `#FF525C`), `LucentSurfaceDrawable` (single unified surface engine incl. `Adaptive` wallpaper tint & pressed hotspot), `WindowBlurHelper`, `HctColorEngine`, `SpringMotion` (`springTo`, `springFloat`, `pulseScale`, `slideInY`), `SurfaceRuntime` |
| `:core:data` | Storage, networking & serialization (main-process-only DB/DataStore) | `BootPrefs`, `LauncherDataStore` (pruned), `NothingDatabase` (7 Room tables incl. `CollectorDao` rename/reorder), `HttpClients` (OkHttp 4.12 HTTPS-only), `NtSerializationModels` (`kotlinx.serialization`) |
| `:feature:space` | `-1 Space`, Now Brief, Away Time & Collector domain | `ChecklistLogic`, `NowBriefEngine`, `AwayTimeTracker`, `CollectorStore` (import/list/rename/reorder/remove) |
| `:feature:debloat` | Mode 1 Instant Declutter & Mode 2 Shizuku Deep Debloater | `DeclutterAnalyzer`, `DeclutterActivity`, `DeclutterBridge`, `HardBlocklist`, `IDebloatService.aidl`, `DebloatUserService`, `CommunityCatalogRepository`, `DebloatEngine`, `DebloatActivity` |
| `:launcher3`, `:iconloader`, `:animationlib` | Unmodified AOSP `android-16.0.0_r4` + thin overrides | `NothingWidgetHolder`, `NothingIconThemeFactory`, `FirstScreenBroadcastHelperCompat`, `BitmapRenderer`, `NothingPluginManagerWrapper` |

`:feature:pip` and all Pip mascot overlays/audio were removed in `v1.0`. A minimal silent `CompanionWidget` stub stays at `R.array.custom_widget_providers` index `15` to keep persisted widget IDs for indices `16–19` intact on upgrade. `third_party/aosp/**` remains **100% unmodified** (`git diff main -- third_party/aosp/` is empty).

## Frame-1 Storage, Search & Motion Architecture

- **`BootPrefs` (`nt_boot_flags`, `< 1 KB` XML):** Read **once** synchronously in `NothingApplication.onCreate()` into an immutable `BootSnapshot` backing the canonical Appearance model (`Surface`, `Backdrop`, `Look`, `frostPct`, `Accent`).
- **`LauncherDataStore` (`DataStore<Preferences> 1.2.1`):** Main-process-only, non-destructive; 11 unused keys pruned in `v1.0`.
- **`NothingDatabase` (`Room 2.8.5`):** Main-process-only SQLite DB (`nt_launcher_v0.db`) declaring `habit_logs`, `notes`, `checklist_items`, `voice_memos`, `away_sessions`, `collector_items`, and `debloat_journal`.
- **Spotlight Search Pipeline:** `LauncherBridge.installSearchAlgorithm()` swaps `AllAppsSearchBarController.mSearchAlgorithm` directly; `NothingSearchAlgorithm` runs on a single-thread daemon executor with `java-string-similarity` (MIT: Damerau-Levenshtein + Jaro-Winkler), **app-first smart promotion** (`score >= 75` strong apps lead; exact `ANSWER`/`ACTION` commands promote above fuzzy apps `< 75`), a capped `+1..+8` recency tie-breaker from `recentComponents`, inline empty-state hint chips, translucent Lucent backdrop, and non-blocking Contacts lookup.
- **Unified Physics & Haptics:** Core transitions (`HomeAppearanceController` blur ramps, `EssentialSpaceOverlay` settle, `NothingSwitch`, `SettingsUi` segmented thumb & card entrance, `BentoStackWidget`, `HabitMatrixWidget`, `DotGridDrawable` ripple, `ClockWidget` hero/boxed switch) share `SpringMotion` presets (`SHEET`, `EXPRESSIVE`, `CALM`). `TactileEngine` exposes 4 haptics (`tick`, `detent`, `confirm`, `softReject`) with synthesized PCM audio **off by default** (opt-in in Pixel Lab).
- **Widget Picker Seam:** Zero AOSP edits — the 7 legacy compatibility widgets set `AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER`, while `app/src/main/res/xml/widget_sections.xml` groups the 13 flagship widgets into **Essentials (9)** and **Extras (4)**.
- **Screen-Off & Idle Power Discipline:** `WeatherRefreshWorker` is opt-in (`3h` cadence while visible listeners attach, skips non-interactive/Power Saver). `SystemEventHub.setScreenInteractive()` drops rollover and battery OS receivers while the screen is off. `EssentialNoteWidget` scans voice memos only on attach/listener events, and `AwayTimeWidget`/`CollectorWidget` cache reads in memory.
- **Shizuku `DebloatUserService` (UID=2000):** Pure **stateless** Binder IPC worker (`IDebloatService.aidl`) validating every package against `HardBlocklist.PACKAGE_REGEX` + `HardBlocklist.isBlocked()` strictly with `--user 0`.

## FOSS Library Stack (Maven Central / Google Maven Only)

Zero JitPack, zero Play Services, zero ads/telemetry, zero bundled GPL/AGPL data:

- `kotlinx-serialization-json:1.9.0` · `androidx.datastore:datastore-preferences:1.2.1` · `androidx.room:room-*:2.8.5` (KSP `2.3.16`)
- `com.squareup.okhttp3:okhttp:4.12.1` · `androidx.work:work-runtime-ktx:2.11.2`
- `androidx.biometric:biometric:1.4.0` · `com.google.zxing:core:3.5.4` · `net.objecthunter:exp4j:0.4.8` · `info.debatty:java-string-similarity:2.0.0` (MIT)
- `androidx.palette:palette-ktx:1.1.0` · `androidx.dynamicanimation:dynamicanimation:1.1.0` · `com.google.android.material:material:1.14.0`
- `dev.rikka.shizuku:api` & `provider` (`13.1.5`, MIT)

## Release Hygiene & R8

- `verifyReleaseReflection` runs automatically at the end of every `assembleRelease`, verifying all 20 custom widgets in append-only `R.array.custom_widget_providers` (incl. `CompanionWidget` stub at index `15`), AOSP override seams, and `AllAppsSearchBarController.mSearchAlgorithm` / `DebloatUserService` keep rules.
- Module consumer keep rules live in `core/data/consumer-rules.pro`, `feature/debloat/consumer-rules.pro`, `launcher3/consumer-rules.pro`, and `app/proguard-rules.pro`.
- `dependenciesInfo { includeInApk = false; includeInBundle = false }` strips Google's `DEPENDENCY_INFO_BLOCK` for F-Droid reproducible builds.
