# Architecture (V0)

Not a Thing Launcher **V0** (`com.nothinglauncher`, `versionName "0"`, `versionCode 3000`) is **stock, unmodified AOSP Launcher3 (`android-16.0.0_r4`)** wrapped in a **6-module Gradle architecture** backed by Apache-2.0 / MIT public FOSS libraries.

## Module Topology

| Module | Role | Key Classes |
| :--- | :--- | :--- |
| `:app` | Thin launcher shell, AOSP seams, home/drawer/widgets (`0–19`), Settings & Pixel Lab, backup/QR sharing | `NothingLauncher`, `HomeAppearanceController`, `HomeBarInsetsController`, `HomeShortcutController`, `HomeWidgetRecoveryController`, `BatchEditController`, `FolderArchitect`, `NothingSettingsActivity`, `PixelLabActivity`, `CustomizeSheet`, `LauncherEntryActivity` |
| `:core:design` | Pure UI/design primitives (zero `:app` deps) | `Geist` Sans/Mono fonts, `DesignTokens`, `LucentSurfaceDrawable`, `WindowBlurHelper`, `HctColorEngine`, `SpringMotion`, `SurfaceRuntime`, `PipTypes` |
| `:core:data` | Storage, networking & serialization (main-process-only DB/DataStore) | `BootPrefs`, `LauncherDataStore`, `NothingDatabase` (7 Room tables), `HttpClients` (OkHttp 4.12 HTTPS-only), `NtSerializationModels` (`kotlinx.serialization`) |
| `:feature:pip` | Isolated optional companion (`SurfaceRuntime` bridge) | `MascotView` (`com.nothinglauncher` package for XML compat), `PipInteractions` |
| `:feature:space` | Today Space, Now Brief, Away Time & Collector domain | `ChecklistLogic`, `NowBriefEngine`, `AwayTimeTracker`, `CollectorStore` |
| `:feature:debloat` | Mode 1 Instant Declutter & Mode 2 Shizuku Deep Debloater | `DeclutterAnalyzer`, `DeclutterActivity`, `DeclutterBridge`, `HardBlocklist`, `IDebloatService.aidl`, `DebloatUserService`, `CommunityCatalogRepository`, `DebloatEngine`, `DebloatActivity` |
| `:launcher3`, `:iconloader`, `:animationlib` | Unmodified AOSP `android-16.0.0_r4` + thin overrides | `NothingWidgetHolder`, `NothingIconThemeFactory`, `FirstScreenBroadcastHelperCompat`, `BitmapRenderer` |

`third_party/aosp/**` remains **100% unmodified** (`git diff third_party/aosp/` is empty).

## Frame-1 Storage & Multi-Process Contract

- **`BootPrefs` (`nt_boot_flags`, `< 1 KB` XML):** Read **once** synchronously in `NothingApplication.onCreate()` into an immutable `BootSnapshot` (zero `runBlocking`, zero frame-1 theme/layout flash). Holds ~12 boot-critical flags (`themeMode`, `lookPreset`, `frostLevelPct`, `fontFamily`, `accentHueDeg`, `accentIntensityPct`, `wallpaperTintIcons`, `clockFrameless`, `iconStyle`, `iconShape`, migration bits).
- **`LauncherDataStore` (`DataStore<Preferences> 1.2.1`):** Main-process-only with one-shot `SharedPreferencesMigration("not_a_thing")`.
- **`NothingDatabase` (`Room 2.8.5`):** Main-process-only SQLite DB (`nt_launcher_v0.db`) declaring `habit_logs`, `notes`, `checklist_items`, `voice_memos`, `away_sessions`, `collector_items`, and `debloat_journal`.
- **Shizuku `DebloatUserService` (UID=2000):** Pure **stateless** Binder IPC worker (`IDebloatService.aidl`). Validates every argument against `HardBlocklist.PACKAGE_REGEX` + `HardBlocklist.isBlocked()`, runs `ProcessBuilder` argument arrays strictly with `--user 0`, and **never** touches `SharedPreferences`, `BootPrefs`, `DataStore`, or `Room`.

## FOSS Library Stack (Maven Central / Google Maven Only)

Zero JitPack, zero Play Services, zero ads/telemetry, zero bundled GPL/AGPL data:

- `kotlinx-serialization-json:1.9.0` · `androidx.datastore:datastore-preferences:1.2.1` · `androidx.room:room-*:2.8.5` (KSP `2.3.16`)
- `com.squareup.okhttp3:okhttp:4.12.1` · `androidx.work:work-runtime-ktx:2.11.2`
- `androidx.biometric:biometric:1.4.0` · `com.google.zxing:core:3.5.4` · `net.objecthunter:exp4j:0.4.8`
- `androidx.palette:palette-ktx:1.1.0` · `androidx.dynamicanimation:dynamicanimation:1.1.0` · `com.google.android.material:material:1.14.0`
- `dev.rikka.shizuku:api` & `provider` (`13.1.5`, MIT)

## Release Hygiene & R8

- `verifyReleaseReflection` runs automatically at the end of every `assembleRelease`, verifying **24 reflective targets** (20 custom widgets in append-only `R.array.custom_widget_providers` + 4 AOSP override seams).
- Module consumer keep rules live in `core/data/consumer-rules.pro`, `feature/debloat/consumer-rules.pro`, `launcher3/consumer-rules.pro`, and `app/proguard-rules.pro`.
- `dependenciesInfo { includeInApk = false; includeInBundle = false }` strips Google's `DEPENDENCY_INFO_BLOCK` for F-Droid reproducible builds.
