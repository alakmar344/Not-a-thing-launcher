# Architecture (v1.5)

Not a Thing Launcher **v1.5** (`com.nothinglauncher`, `versionName "1.5"`, `versionCode 4500`) is **stock, unmodified AOSP Launcher3 (`android-16.0.0_r4`)** wrapped in a **5-module Gradle architecture** united by a single live **`NothingEnv` (`BootPrefs` → `ThemeSnapshot` → `NothingThemeHost`)** design environment.

## Module Topology

| Module | Role | Key Classes |
| :--- | :--- | :--- |
| `:app` | Launcher shell, AOSP seams, home/drawer/search/folders, 13 flagship widgets (+ 7 silent legacy entries at indices `9, 11, 15–19`), 5-group Settings & Pixel Lab, backup/NT3 QR sharing | `NothingLauncher`, `NothingThemeHost`, `NothingControls`, `ThemePresets`, `HomeAppearanceController`, `HomeBarInsetsController`, `HomeShortcutController`, `HomeWidgetRecoveryController`, `BatchEditController`, `FolderArchitect`, `NothingSettingsActivity`, `PixelLabActivity`, `CustomizeSheet`, `LauncherEntryActivity`, `NothingSearchAlgorithm`, `CollectorSheet`, `LucentSurfaces`, `SystemEventHub` |
| `:core:design` | Pure UI/design primitives (zero `:app` deps) | `Geist` Sans/Mono fonts, `DesignTokens` (canonical Paper/Obsidian/AMOLED/Signal Red/Cobalt/Amber/Phosphor/Mono + concentric radii, strokes, spacing, blur & dim tokens), `ThemeSnapshot` (immutable WCAG AA env), `LucentSurfaceDrawable` v2 (live `tintProvider`/`amoledProvider` + `matchesConfig()`), `WindowBlurHelper`, `HctColorEngine`, `SpringMotion`, `SurfaceRuntime` |
| `:core:data` | Storage, networking & serialization (main-process-only DB/DataStore) | `BootPrefs` (`StateFlow<BootSnapshot>`, `CornerLanguage`, `DensityMode`, `folderLayout`, `v15Migrated`, ordinal sanitizers), `LauncherDataStore` (bidirectional `LoadState` + `hydrateBootPrefs`), `NothingDatabase` (`exportSchema = true`, exported `1.json`, `@Transaction CollectorDao.updateOrders`, no destructive fallback), `HttpClients` (OkHttp 4.12 HTTPS-only, `hasDiskCache` & `Content-Length` guards), `NtSerializationModels` |
| `:feature:space` | `-1 Space`, Now Brief, Away Time & Collector domain | `ChecklistLogic` (bare `[x]`/`[ ]` support), `NowBriefEngine` (`maxItems = 6`), `AwayTimeTracker`, `CollectorStore` (EXIF orientation rotation, orphan PNG cleanup, atomic reorder, `inSampleSize` cap) |
| `:feature:debloat` | Mode 1 Instant Declutter & Mode 2 Shizuku Deep Debloater | `DeclutterAnalyzer`, `DeclutterActivity` (inline search, `target_package` seed, confirm + undo), `DeclutterBridge`, `HardBlocklist` (`activeRecentsProvider`), `IDebloatService.aidl`, `DebloatUserService` (concurrent bounded stdout drain preventing pipe deadlock), `CommunityCatalogRepository` (UTF-8 byte length + `.tmp` cleanup), `DebloatEngine` (`DISABLED` restore fidelity), `DebloatActivity` (`RemoteException` safe, `ThemeSnapshot` + AMOLED parity) |
| `:launcher3`, `:iconloader`, `:animationlib` | Unmodified AOSP `android-16.0.0_r4` + thin overrides | `NothingWidgetHolder`, `NothingIconThemeFactory`, `FirstScreenBroadcastHelperCompat`, `BitmapRenderer`, `NothingPluginManagerWrapper` |

`third_party/aosp/**` remains **100% unmodified** (`git diff main -- third_party/aosp/` is empty).

## Unified `NothingEnv` State & Theme Pipeline

- **`BootPrefs` (`nt_boot_flags`, `< 1 KB` XML):** Synchronous frame-1 snapshot read once in `Application.onCreate()` and exposed reactively via `StateFlow<BootSnapshot>`. Fixed legacy `IconStyle` & `Background` ordinal mapping, added `CornerLanguage` (`CRISP` / `BALANCED` / `SOFT`), `DensityMode` (`COMPACT` / `STANDARD` / `AIRY`), `folderLayout`, `v15Migrated`, and `sanitize*` guards under `updateLock`.
- **`LauncherDataStore` (`DataStore<Preferences> 1.2.1`):** Main-process-only, non-destructive, bidirectional `LoadState` with `hydrateBootPrefs` and `clearAccentHue`.
- **`ThemeSnapshot` (`:core:design`) & `NothingThemeHost` (`:app`):** Single immutable WCAG AA semantic environment consumed by Home, Drawer, Search, Smart Clusters, sheets, widgets, `-1 Space`, StandBy HUD, Dream, Onboarding, Pixel Lab, and `:feature:debloat`. Changing any single axis propagates live across every attached view via `LauncherStateStore` without activity restarts.
- **`FontHelper` v2 (`FontAware`):** Widgets, clocks, gauges, and `DotWaveIndexView` implement `FontAware.onFontFamilyChanged(family: BootPrefs.FontFamily)`. `:feature:debloat` resolves app-bundled fonts via `resources.getIdentifier()` with safe fallback to `:core:design`'s Geist.
- **`NothingDatabase` (`Room 2.8.5`):** Main-process-only SQLite DB (`nt_launcher_v0.db`) with exported schema JSON (`core/data/schemas/.../1.json`), no destructive fallback, and `@Transaction` ordering in `CollectorDao`.

## Search, Motion, Widget Chrome & Lifecycle

- **Universal Spotlight 2.0 (`NothingSearchAlgorithm` + `CommandEngine`):** Swaps `AllAppsSearchBarController.mSearchAlgorithm` directly; preserves app-first promotion (`score >= 75`), merges async contacts cleanly behind `rest`, routes commands for `amoled`, `paper`, `obsidian`, `adaptive`, `frost`, `corner`, `density`, `font`, `hue`, `pixel lab`, `debloat`, `declutter`, `backup`, `vault`, `widgets`, and `theme`, uses safe append/replace for `note` and destructive confirmation for `clear note`.
- **Dynamic Widget Chrome (`NothingWidget.kt`):** Uses `@android:id/background` + dynamic `ViewOutlineProvider` so widgets opt out of AOSP's hardcoded 16dp rounding and obey live `CornerLanguage`.
- **Zero-Polling & Safe Lifecycles:** `HotseatSearchPill` listens to `StateManager.StateListener` instead of polling every 32ms; `BatteryCalendarWidget` uses `SystemEventHub.subscribeRollover`; `EssentialSpaceOverlay` uses `collectorScope` cancelled in `onActivityDestroyed()` and re-inflates cleanly across `600dp` posture changes; `Sheets.addOnDismissListener` composes multiple listeners without clobbering.
- **Setup Sharing (`SetupCodec` `NT3:`):** Bit-packed 6-byte v1.5 trailer encoding all `NothingEnv` axes (`themeMode`, `lookPreset`, `fontFamily`, `cornerLanguage`, `densityMode`, `wallpaperTintIcons`, `clockFrameless`, `frostLevelPct`, `accentHueDeg`, `accentIntensityPct`) under the 213-byte QR ceiling, with 100% backward `NT2:` decode compatibility.

## FOSS Library Stack (Maven Central / Google Maven Only)

Zero JitPack, zero Play Services, zero ads/telemetry, zero bundled GPL/AGPL data:

- `kotlinx-serialization-json:1.9.0` · `androidx.datastore:datastore-preferences:1.2.1` · `androidx.room:room-*:2.8.5` (KSP `2.3.16`)
- `com.squareup.okhttp3:okhttp:4.12.1` · `androidx.work:work-runtime-ktx:2.11.2`
- `androidx.biometric:biometric:1.4.0` · `com.google.zxing:core:3.5.4` · `net.objecthunter:exp4j:0.4.8` · `info.debatty:java-string-similarity:2.0.0` (MIT)
- `androidx.palette:palette-ktx:1.1.0` · `androidx.dynamicanimation:dynamicanimation:1.1.0` · `com.google.android.material:material:1.14.0`
- `dev.rikka.shizuku:api` & `provider` (`13.1.5`, MIT)

## Release Hygiene & R8

- `verifyReleaseReflection` runs automatically at the end of every `assembleRelease`, verifying all 20 append-only custom widgets, AOSP override seams, `AllAppsSearchBarController.mSearchAlgorithm`, `DebloatUserService`, `IDebloatService$Stub`, and `WeatherRefreshWorker.<init>`.
- CI (`.github/workflows/build.yml`) runs `./gradlew testDebugUnitTest verifyPaparazziDebug` (strict golden diff verification instead of overwriting goldens), full-mode R8 shrinking, and F-Droid `DEPENDENCY_INFO_BLOCK` checks.
