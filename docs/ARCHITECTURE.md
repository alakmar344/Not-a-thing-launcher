# Architecture (v0.1)

Not a Thing Launcher **v0.1** (`com.nothinglauncher`, `versionName "0.1"`, `versionCode 3010`) is **stock, unmodified AOSP Launcher3 (`android-16.0.0_r4`)** wrapped in a **6-module Gradle architecture** backed by Apache-2.0 / MIT public FOSS libraries.

## Module Topology

| Module | Role | Key Classes |
| :--- | :--- | :--- |
| `:app` | Thin launcher shell, AOSP seams, home/drawer/widgets (`0–19`), Settings & Pixel Lab, backup/QR sharing | `NothingLauncher`, `HomeAppearanceController`, `HomeBarInsetsController`, `HomeShortcutController`, `HomeWidgetRecoveryController`, `BatchEditController`, `FolderArchitect`, `NothingSettingsActivity`, `PixelLabActivity`, `CustomizeSheet`, `LauncherEntryActivity`, `NothingSearchAlgorithm`, `SystemEventHub` |
| `:core:design` | Pure UI/design primitives (zero `:app` deps) | `Geist` Sans/Mono fonts, `DesignTokens`, `LucentSurfaceDrawable`, `WindowBlurHelper`, `HctColorEngine`, `SpringMotion`, `SurfaceRuntime`, `PipTypes` |
| `:core:data` | Storage, networking & serialization (main-process-only DB/DataStore) | `BootPrefs`, `LauncherDataStore`, `NothingDatabase` (7 Room tables), `HttpClients` (OkHttp 4.12 HTTPS-only), `NtSerializationModels` (`kotlinx.serialization`) |
| `:feature:pip` | Isolated optional companion (`SurfaceRuntime` bridge) | `MascotView` (`com.nothinglauncher` package for XML compat), `PipInteractions` |
| `:feature:space` | Today Space, Now Brief, Away Time & Collector domain | `ChecklistLogic`, `NowBriefEngine`, `AwayTimeTracker`, `CollectorStore` |
| `:feature:debloat` | Mode 1 Instant Declutter & Mode 2 Shizuku Deep Debloater | `DeclutterAnalyzer`, `DeclutterActivity`, `DeclutterBridge`, `HardBlocklist`, `IDebloatService.aidl`, `DebloatUserService`, `CommunityCatalogRepository`, `DebloatEngine`, `DebloatActivity` |
| `:launcher3`, `:iconloader`, `:animationlib` | Unmodified AOSP `android-16.0.0_r4` + thin overrides | `NothingWidgetHolder`, `NothingIconThemeFactory`, `FirstScreenBroadcastHelperCompat`, `BitmapRenderer` |

`third_party/aosp/**` remains **100% unmodified** (`git diff third_party/aosp/` is empty).

## Frame-1 Storage, Search & Idle Battery Architecture

- **`BootPrefs` (`nt_boot_flags`, `< 1 KB` XML):** Read **once** synchronously in `NothingApplication.onCreate()` into an immutable `BootSnapshot` (zero `runBlocking`, zero frame-1 theme/layout flash).
- **`LauncherDataStore` (`DataStore<Preferences> 1.2.1`):** Main-process-only (non-destructive; never clears legacy `NothingPrefs`).
- **`NothingDatabase` (`Room 2.8.5`):** Main-process-only SQLite DB (`nt_launcher_v0.db`) declaring `habit_logs`, `notes`, `checklist_items`, `voice_memos`, `away_sessions`, `collector_items`, and `debloat_journal`.
- **Dedicated Search Pipeline:** `LauncherBridge.installSearchAlgorithm()` swaps `AllAppsSearchBarController.mSearchAlgorithm` directly (avoiding duplicate `TextWatcher` registration); `NothingSearchAlgorithm` runs on a single-thread daemon executor reading `appsStore.apps` snapshots with `java-string-similarity` (MIT: Damerau-Levenshtein + Jaro-Winkler) and merges optional Contacts asynchronously.
- **Screen-Off & Idle Power Discipline:** `WeatherRefreshWorker` is opt-in (`3h` cadence, only scheduled while visible listeners attach, skips non-interactive/Power Saver). `SystemEventHub.setScreenInteractive()` drops rollover and battery OS receivers while the screen is off. `HomeSurfaceVisibility` checks interactivity before returning `true` for unregistered views, `DotMatrixClockView` defaults to static colons (`blinkColon = false`), `KineticMatrixView` unregisters its accelerometer whenever `gravitySleeping` is true, and `AwayTimeWidget` (`5m`) / `CollectorWidget` (`60s`) cache reads in memory.
- **Shizuku `DebloatUserService` (UID=2000):** Pure **stateless** Binder IPC worker (`IDebloatService.aidl`). Validates every argument against `HardBlocklist.PACKAGE_REGEX` + `HardBlocklist.isBlocked()`, runs `ProcessBuilder` argument arrays strictly with `--user 0`, and **never** touches `SharedPreferences`, `BootPrefs`, `DataStore`, or `Room`.

## FOSS Library Stack (Maven Central / Google Maven Only)

Zero JitPack, zero Play Services, zero ads/telemetry, zero bundled GPL/AGPL data:

- `kotlinx-serialization-json:1.9.0` · `androidx.datastore:datastore-preferences:1.2.1` · `androidx.room:room-*:2.8.5` (KSP `2.3.16`)
- `com.squareup.okhttp3:okhttp:4.12.1` · `androidx.work:work-runtime-ktx:2.11.2`
- `androidx.biometric:biometric:1.4.0` · `com.google.zxing:core:3.5.4` · `net.objecthunter:exp4j:0.4.8` · `info.debatty:java-string-similarity:2.0.0` (MIT)
- `androidx.palette:palette-ktx:1.1.0` · `androidx.dynamicanimation:dynamicanimation:1.1.0` · `com.google.android.material:material:1.14.0`
- `dev.rikka.shizuku:api` & `provider` (`13.1.5`, MIT)

## Release Hygiene & R8

- `verifyReleaseReflection` runs automatically at the end of every `assembleRelease`, verifying custom widgets in append-only `R.array.custom_widget_providers`, AOSP override seams, and `AllAppsSearchBarController.mSearchAlgorithm` / `DebloatUserService` keep rules.
- Module consumer keep rules live in `core/data/consumer-rules.pro`, `feature/debloat/consumer-rules.pro`, `launcher3/consumer-rules.pro`, and `app/proguard-rules.pro`.
- `dependenciesInfo { includeInApk = false; includeInBundle = false }` strips Google's `DEPENDENCY_INFO_BLOCK` for F-Droid reproducible builds.
