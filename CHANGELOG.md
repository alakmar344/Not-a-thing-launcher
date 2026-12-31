# Changelog

All notable changes to Not a Thing Launcher. Format loosely follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/). Dates are release dates, not commit
dates.

## [Unreleased]

## [0] — V0 Reboot: Clean Core, Geist/Lucent, 20 Widgets & Safe Debloater (2026-12-31)

### Added
- **FOSS Public Library Stack & Frame-1 Storage Split (`:core:data`, `gradle/libs.versions.toml`):** Migrated hand-rolled QR encoding to `com.google.zxing:core:3.5.4` (also fixing cracked finder-eye round-trip scannability), math parser to `net.objecthunter:exp4j:0.4.8`, HTTP to `com.squareup.okhttp3:okhttp:4.12.1` (HTTPS-only, bounded reads, redirects disabled by default), JSON/backup inspection to `kotlinx-serialization-json:1.9.0`, background weather refresh to `WorkManager 2.11.2`, and biometric auth to `androidx.biometric:biometric:1.4.0`. Added `BootPrefs` (`nt_boot_flags`, synchronous frame-1 snapshot read once in `Application.onCreate()` with zero `runBlocking`), main-process-only `LauncherDataStore` (`1.2.1`), and main-process-only Room DB (`2.8.5`, pre-declaring `habit_logs`, `notes`, `checklist_items`, `voice_memos`, `away_sessions`, `collector_items`, `debloat_journal`).
- **Modular 6-Module Architecture (`settings.gradle`, `home/*`):** Split product layers into `:core:design`, `:core:data`, `:feature:pip` (`MascotView`, `PipInteractions` via `SurfaceRuntime` bridge), `:feature:space` (`ChecklistLogic`, `NowBriefEngine`, `AwayTimeTracker`, `CollectorStore`), `:feature:debloat` (`Declutter*`, `HardBlocklist`, `DebloatUserService`, `CommunityCatalogRepository`, `DebloatEngine`, `DebloatActivity`), and slim `:app` (`NothingLauncher.kt` reduced `1,626 → 989 LOC` via `HomeAppearanceController`, `HomeBarInsetsController`, `HomeShortcutController`, `HomeWidgetRecoveryController`).
- **Lucent Paper & Obsidian Design System (`:core:design`, `res/font/`):** Bundled **Geist Sans & Geist Mono** (`SIL OFL 1.1`, `licenses/Geist-OFL.txt`) as default typography (`Plus Jakarta Sans` & `Space Grotesk` kept selectable in Pixel Lab); added `LucentSurfaceDrawable` (translucent satin fill + `0.6dp` rim + Frost/Readability slider `0%–100%`, default `70%`, zero `RenderEffect` over wallpaper), `WindowBlurHelper` (`Window.setBackgroundBlurRadius()` strictly on overlay windows/sheets with live `addCrossWindowBlurEnabledListener` and satin fallback), `HctColorEngine` (Android 17 QPR2 Hue `0°–360°` + Intensity `0%–100%`, WCAG AA `≥ 4.5:1` across all hues), `SpringMotion`, and `v3-` wallpaper-tinted icons.
- **Calm-Default UX, Pixel Lab & Mode 1 Instant Declutter:** Added instant search/filter bar in `NothingSettingsActivity`, 3-step onboarding strip in `LauncherEntryActivity`, inline Frost slider & `Pixel Lab ›` shortcut in `CustomizeSheet`, Tier-3 `PixelLabActivity`, and zero-root **Mode 1 `DeclutterActivity`** (`ListAdapter`/`DiffUtil` grouping OEM/carrier clutter, duplicate utilities, unused 30+ day apps, and Android 15+ archived apps with Calm Drawer preset).
- **Nothing OS 5 + One UI 9 + Android 17 Feature Suite:** Added offline `NowBriefEngine`, midnight/DST-safe `AwayTimeTracker`, canonically path-confined offline sticker `CollectorStore`, atomic `BatchEditController`, One UI 9.5 `FolderArchitect` (6 layouts: `Grid`, `Max XL`, `Arc`, `Radial`, `Hero`, `Stack`), `QUICK_DECLUTTER` shortcut, and **3 append-only widgets (`nt_config.xml` indices `17–19`, 20 total):** `AwayTimeWidget`, `CollectorWidget`, `QuickTile1x1Widget`.
- **Safe, Reversible Shizuku Deep Debloater (`:feature:debloat`):** Added `dev.rikka.shizuku:api` & `provider` (`13.1.5`, MIT), stateless UID=2000 AIDL `DebloatUserService` (zero storage access, `PACKAGE_REGEX` + `ProcessBuilder` array args, `--user 0` only), immutable Apache-2.0 `HardBlocklist` (AOSP + dynamic active defaults + Xiaomi/HyperOS, Samsung One UI, Vivo/OriginOS/Funtouch, ColorOS/OxygenOS/Realme UI bootloop denylist), opt-in license-clean `CommunityCatalogRepository` (runtime `uad_lists.json` fetch or SAF Canta import; zero GPL/AGPL bundled), **hard offline system-app batch lock**, Room pre-action rollback journal, Undo / Restore All, and `restore-bloat.txt` ADB recovery script export.

### Changed
- **Version & F-Droid Recipe (`app/build.gradle`, `fdroid/com.nothinglauncher.yml`, `obtainium/com.nothinglauncher.json`, `fastlane/`):** Bumped `versionName` to `"0"` (`tag: v0`) and `versionCode` to `3000` (monotonic upgrade from `2200`); updated F-Droid `UpdateCheckData` regex to `^v([0-9]+(?:\.[0-9]+){0,2})$`.
- **Docs, Website & Goldens (`docs/`, `README.md`, `NOTICE`, `app/src/test/snapshots/images/`):** Refreshed all 33 Paparazzi goldens and 15 `docs/site-assets/*.png` renders with Geist Sans; updated website, README, Fastlane, and documentation for `v0` (previous `v29.1` docs & site archived untouched in `docs/archive/v29.1/`).

### Verification
- `recordPaparazziDebug` & `testDebugUnitTest`: **274/274 tests passed across 41 suites** (0 failures, 0 errors, 0 skipped).
- `assembleRelease` & `verifyReleaseReflection`: **24 reflective targets checked, 0 problem(s).** Unsigned release APK: `6,212,103` bytes (`5.92 MB`; `classes.dex`: `4,328,652` bytes; `classes2.dex`: `1,364` bytes; `resources.arsc`: `692,788` bytes); `DEPENDENCY_INFO_BLOCK` absent (F-Droid clean).
- `third_party/aosp/**`: **0 bytes modified.**
- Note: `/dev/kvm` is unavailable in this build sandbox; runtime UI checks used Robolectric `4.18.1` and visually inspected Paparazzi goldens.

## [29.1] — F-Droid Readiness, Reproducible Builds & Launch Pack (2026-12-28)

### Added
- **F-Droid & Reproducible Build Readiness (`app/build.gradle`, `gradle/wrapper/gradle-wrapper.properties`, `fdroid/com.nothinglauncher.yml`, `licenses/PlusJakartaSans-OFL.txt`):** Pinned literal `versionCode 2200` / `versionName "29.1"`, disabled Google's encrypted `DEPENDENCY_INFO_BLOCK` (`dependenciesInfo { includeInApk = false; includeInBundle = false }`), switched release signing to v2/v3-only (`minSdk 31`, unsigned when keystore is absent), pinned Gradle `9.9.4` `distributionSha256Sum`, added verbatim `PlusJakartaSans-OFL.txt` and `NOTICE` attribution, added a CI check asserting `0x504b4453` is absent, and drafted the canonical `fdroid/com.nothinglauncher.yml` recipe with `changelogs/2200.txt`.
- **Product Website (`docs/`):** Added Open Graph / Twitter Card social preview (`site-assets/og-preview.png`, `1200×630`), `apple-touch-icon.png`, canonical URL, `JSON-LD` `SoftwareApplication` metadata, `robots.txt`, `sitemap.xml`, a **Scan-to-Copy Setup Gallery** (`#setups`) with 4 real `SetupCodec` v2 ISO 18004 QR codes (`docs/site-assets/setups/*.svg`), and a one-tap **Obtainium** auto-update bar (`obtainium/com.nothinglauncher.json`).
- **Distribution & Community Templates:** Added IzzyOnDroid/F-Droid/Play Store Fastlane metadata (`fastlane/metadata/android/en-US/` with `icon.png`, `featureGraphic.png`, phone/tablet screenshots, transparent network disclosure, and changelogs) and GitHub issue forms (`share_setup.yml`, `bug_report.yml`).

### Changed
- **GitHub Releases & CI (`.github/workflows/build.yml`):** Public GitHub Releases now attach only `app-release.apk` and `SHA256SUMS.txt` with `generate_release_notes: true`; `app-debug.apk` and Paparazzi PNGs stay in workflow artifacts.
- **README & Docs (`README.md`, `docs/RELEASING.md`):** Reframed positioning around calm zero-telemetry AOSP Launcher3 craft, added Obtainium badge, comparison table, and synced release documentation for `v29.1` (`versionCode 2200`).

## [29.0] — Security, Privacy, Reliability, WCAG AA Design System & Modern Web Docs (2026-12-28)

### Security, Privacy & Reliability (Zero Edits to `third_party/aosp/**`)
- **Hidden Vault Scrubbing Across Mindful Pause & Search (`mindful/MindfulPauseManager.kt`, `drawer/NothingSearchAlgorithm.kt`, `NothingPrefs.kt`):** Filtered `prefs.hiddenPackages` both in background loaders and on main-thread UI bind in `showAppsPickerSheet()`, added `info.targetPackage` fallback when filtering hidden search entries, and stripped stale hidden-package overrides from `customAppLabels` / `customAppIcons` when importing encrypted backups with omitted JSON maps.
- **Backup Validation & Auth Payload Cleanup (`NothingPrefs.kt`, `security/DeviceAuthGate.kt`, `search/CommandEngine.kt`):** Enforced `PACKAGE_REGEX` validation on imported `maxAppComponent` and `quickFolderApps` entries, invoked `(payload as? DisposablePayload)?.dispose()` when revoking `DeviceAuthGate` grants, and capped `CommandEngine` `note` text at 2,000 characters.
- **Mindful Pause Routing & Screen-Time Accuracy (`widgets/SmartFolderWidget.kt`, `HardwareControlRepository.kt`):** Routed `SmartFolderWidget.launchComponent()` through `LauncherBridge.maybeInterceptLaunch()`, and replaced coarse `INTERVAL_DAILY` `queryUsageStats` summing with `queryEvents(midnightMs, now)` activity-resume/pause pairing excluding the launcher itself and hidden apps.
- **Voice Memo Sandboxing & Non-Blocking Playback (`VoiceMemoRepository.kt`):** Validated `togglePlayback()` and `deleteMemo()` paths against `File(filesDir, "voice_memos").canonicalFile` and switched `MediaPlayer.prepare()` to `prepareAsync()` with an `OnPreparedListener` guard.
- **Smart Clusters Rebuild, Touch Coords & Sheet Lifecycle (`drawer/NothingAllAppsContainerView.kt`, `space/EssentialSpaceOverlay.kt`, `mindful/MindfulPauseManager.kt`, `widgets/HabitMatrixWidget.kt`, `home/NothingLauncher.kt`, `settings/NothingSettingsActivity.kt`, `DeskHudActivity.kt`):** Fixed blank Smart Clusters wipe by calling `list.updateAdapterItems()` before reading `adapterItems` when `forceRebuild == true`; fixed `onInterceptTouchEvent` `ACTION_DOWN` coordinate space (`ev.getX(0)` / `ev.getY(0)`); tracked `WeakReference<Dialog>` instances across Mindful Pause and Habit Matrix history sheets and dismissed them safely in `onDestroy()`.
- **Off-Main-Thread Performance, QR Standards & Scoped Refresh (`share/ShareSetupSheet.kt`, `share/QrMatrixEncoder.kt`, `space/EssentialSpaceOverlay.kt`, `widgets/SmartFolderWidget.kt`, `widgets/BentoStackWidget.kt`, `drawer/NothingSearchAdapterProvider.kt`):** Offloaded setup poster rendering/export/save, Today Space calendar/memo/vitals/battery reads, and Smart Folder app loading/sorting onto `Executors.MODEL_EXECUTOR` with `WeakReference` guards (disabling Share/Save until rendered); cached `BitBuffer.out.toByteArray()` (eliminating `O(n²)` copies) and expanded QR quiet zone to ISO 18004 `4` modules; scoped `BentoStackWidget` weather refreshes to the `WEATHER` page; captured `applicationContext` in `bindRowIcon()` background work.

### UI/UX, WCAG AA Design System, Accessibility & Tactile Feel
- **WCAG AA Contrast & Theme Tokens (`AccentTheme.kt`, `values/nt_ported.xml`, `values-night/nt_ported.xml`, `drawer/NothingAllAppsContainerView.kt`, `settings/NothingSettingsActivity.kt`):** Darkened light-mode accents and tertiary text (`RED` `#A84742`, `AMBER` `#945E21`, `PHOSPHOR` `#336F50`, `MONO` `#5A606E`, `text_tertiary` `#5E6472`) and lifted dark-mode `text_tertiary` (`#8991A1`) to meet WCAG AA contrast; replaced hardcoded scrim colors with `R.color.nothing_bg` (including `Background.BLACK` inside Settings) and refreshed the bottom-scrim cache key when backdrop color changes.
- **Unclipped Controls, Touch Targets & Ripples (`widget_habit_matrix.xml`, `widget_media_player.xml`, `essential_space_overlay.xml`, `activity_desk_hud.xml`, `sheet_customize.xml`, `NothingAllAppsContainerView.kt`, `SettingsUi.kt`, `ShareSetupSheet.kt`, `AccentTheme.kt`):** Fixed clipped `26dp` Habit Matrix `"+ Log"` toggle (`wrap_content`, `minWidth 36dp`, `minHeight 32dp`), bumped drawer trailing action (`48dp`), segmented rows/hero buttons/swatches (`44dp`), and media/memo buttons (`40dp`) with crisp `fg_ripple_pill` / `fg_ripple_tile` feedback; added `autoSizeTextType="uniform"` (`42sp–66sp`) on `heroClock`; raised Customize active ring to `2.2dp` and distinguished `Monolith` (`#000000`) from `Obsidian` (`#1A1E26`).
- **TalkBack, RTL Mirroring, Localization & Empty States (`NothingSwitch.kt`, `SettingsUi.kt`, `DotWaveIndexView.kt`, `EssentialSpaceOverlay.kt`, `CustomizeSheet.kt`, `WeatherDotsView.kt`, `BatteryDotsView.kt`, `user_folder_icon_normalized.xml`, `nt_strings.xml`):** Added `isSelected`/`isCheckable`/`isChecked`/`stateDescription` semantics across quick tiles, habit toggle, soundscape toggle, checklist rows, look cards, chips, and accent swatches; added missing `contentDescription` labels across Desk HUD, Essential Space, Media, Timer Ring, and Smart Clusters (`DotWaveIndexView` announces letters and scales text in `sp`); mirrored `NothingSwitch` and `SegmentedCapsuleView` in RTL plus `paddingStart`/`paddingEnd` on folders; fixed hollow Today Space Notifications card (added `Enable` pill + helper copy, hid when empty); localized weather footers, charging/rec/streak formats, and calm `Ready` caption on tall Desk HUD battery dials; fixed `setting_background_sub` (added Silk) and `setting_notification_access` icon (`ic_chevron_right`).
- **Tactile Feel, Motion & Predictive Back (`Tactile.kt`, `Sheets.kt`, `HotseatSearchPill.kt`, `MediaWidget.kt`, `DeskHudActivity.kt`, `AndroidManifest.xml`):** Added `tickOnUp`, touch-slop cancellation, and drag-out rebound to `Tactile`; added confirm/tick haptics across sheets, switches, Hidden Vault long-press, media controls, and back button (removing duplicate Settings row tick and silencing `sound_preview` tap tick); replaced deprecated IME soft-input flags with `WindowInsetsControllerCompat`; gated Desk HUD burn-in shift on `VisualTier.motionAllowed`; added `android:enableOnBackInvokedCallback="true"` on `LauncherEntryActivity` and `DeskHudActivity`.

### Product Website & Documentation (`docs/`)
- Upgraded the lightbox in `docs/index.html`, `docs/styles.css`, and `docs/app.js` to native `<dialog closedby="any">` with `<form method="dialog">` and pointer-outside fallback, added OS-synced `<meta name="color-scheme" content="light dark">` with FOUC-prevention script and `storage` listener, added `@media (prefers-reduced-motion: reduce)` handling, synced WCAG AA palette tokens, and refreshed all 15 `docs/site-assets/*.png` screenshots from Paparazzi goldens.

### Tests & Verification
- Added `V29_0CraftSecurityTest` (10 regression tests covering WCAG AA contrast, digest/memo/cluster strings, Habit Matrix unclipped toggle, Smart Clusters rebuild, Mindful Pause hidden filtering & dialog tracking, Smart Folder Mindful Pause routing, `CommandEngine` note cap, backup import package validation, QR 4-module quiet zone & `BitBuffer` caching, and TalkBack/RTL semantics). Updated `V13FeaturesTest` (light-mode `PHOSPHOR` `#336F50`) and `V16DeepStudioTest` (localized weather footer strings).
- **`recordPaparazziDebug` & `testDebugUnitTest`:** **251/251 tests passing across 36 suites** (0 failures, 0 errors, 0 skipped). Refreshed 31 Paparazzi goldens and visually inspected key phone, tablet, and foldable screens.
- **`assembleDebug`, `assembleRelease` & `verifyReleaseReflection`:** **21 reflective targets checked, 0 problem(s).** Release APK: `5,091,483` bytes (`4.86 MB`, uncompressed `classes.dex`: `3,546,476` bytes, `resources.arsc`: `681,916` bytes).
- **Android CLI (`platforms;android-37.0`, `build-tools;37.0.0`) & Modern Web Guidance** informed platform API/security checks and website upgrades. Note: `KVM` is unavailable in this sandbox, so runtime UI verification relied on Robolectric + Paparazzi goldens rather than an emulator.

## [28.6] — Full A–Z Live Audit, Crash/Broadcast Fixes & Performance Polish (2026-12-27)

### Fixed (Critical Crashes, Broadcast Drops & Live ANR — Zero Edits to `third_party/aosp/**`)
- **Headless / ATD `DisabledWallpaperManager` Startup Crash (`home/NothingWorkspace.kt`, `res/layout/launcher.xml`):** Subclassed `Workspace<PageIndicatorDots>` via a layout overlay so `setWallpaperDimension()` checks `wm.isWallpaperSupported` and wraps `WallpaperManager` calls safely, eliminating the uncaught `NullPointerException` reproduced live on Android 12 ATD (`NothingLauncher` resumed cleanly with 0 crashes in `v28.6`).
- **Android 12 System Broadcast Drops (12 sites across 10 files):** Switched system-only broadcast registrations (`ACTION_BATTERY_CHANGED`, `ACTION_SCREEN_ON`/`OFF`/`USER_PRESENT`, `ACTION_DATE`/`TIME`/`TIMEZONE_CHANGED`, `ACTION_AUDIO_BECOMING_NOISY`, alarm clock changes) from `RECEIVER_NOT_EXPORTED` to flagless `registerReceiver(receiver, filter)` in `SystemEventHub`, `HomeSurfaceVisibility`, `BatteryDotsView`, `NothingDreamService`, `PipStageOverlay`, `ClockWidget`, `VitalsWidget`, `CompanionWidget`, `QuickTogglesWidget`, and `BatteryCalendarWidget`. Verified live: `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` denials dropped to **0** across the full session.
- **Settings Launch ANR (`settings/NothingSettingsActivity.kt`):** Decomposed the monolithic `buildUnifiedSettings()` into 9 section methods (`buildHomeSection` … `buildSystemSection`) with promoted helpers; live Android 12 WaitTime improved from `11,471 ms` + ANR dialog (`v28.5`) to `9,729 ms` with **0 ANRs** (`v28.6`). (Note: ART JIT still logs `~5.9 MB` compile allocation after R8 inlining.)
- **`LiquidGlassDrawable` Tiny-Bound Crash (`LiquidGlassDrawable.kt`):** Fixed `IllegalArgumentException` empty `coerceIn` range when laying out views smaller than the sheen minimum height.
- **Sheet Lifecycle & Activity Leaks (`HiddenVaultSheet`, `ShareSetupSheet`, `PipCompanionSheet`, `NothingLauncher`, `NothingSettingsActivity`, `LauncherEntryActivity`, `DeskHudActivity`, `NothingSearchAlgorithm`):** Added `currentDialog` + `dismissActive()` cleanup across `onDestroy()`, retained `applicationContext` in `NothingSearchAlgorithm`, and dismissed redundant sheet backgrounds in `ShareSetupSheet`.

### Fixed (Correctness, Gestures, Accessibility & UI Polish)
- **Telemetry, Weather & Memos (`HardwareControlRepository`, `VitalsWidget`, `EssentialSpaceOverlay`, `WeatherRepository`, `VoiceMemoRepository`, `CompassStepWidget`):** Unknown battery reads now return `-1` (rendered as `--%` without false low-battery tint in `VitalsWidget` and Today Space), non-zero negative °C battery temperatures are preserved, `midnightCal.timeZone` resets to default, null `UsageStats` caches cleanly as `0`; `WeatherRepository` keeps hourly rain appends aligned inside valid temperature blocks and removes silent `geocode("London")` fallback; `VoiceMemoRepository` permits `/data/user/0 -> /data/data` canonical symlinks while blocking traversal; `CompassStepWidget` guards non-finite/negative baseline values.
- **Interactions & Navigation (`NothingLauncher`, `DeskHudActivity`, `PipStageOverlay`, `EssentialSpaceOverlay`, `CommandEngine`, `KineticMatrixView`, `NothingDreamService`):** Fixed `MindfulPause` bypass retry loop via `startActivitySafelyInternal(..., bypassMindful = true)`, wired `ACTIVITY_RECOGNITION` request `1324` refresh, used a one-shot `StateListener` for `executeGestureAction(SEARCH)`, fixed duplicate `clockFaceMode` `4 -> 0` cycling and `awakeBtn` state sync in `DeskHudActivity`, fixed multi-touch `ACTION_POINTER_UP` / pointer-indexed coordinates in `PipStageOverlay` and `EssentialSpaceOverlay`, wrapped Today Space Notification Digest `PendingIntent` sends in `LauncherBridge.maybeInterceptLaunch`, allowed `KineticMatrixView` Snake to steer into its vacating tail when not eating, gated `Mode.LIFE` on `isMotionAllowed`, routed `CommandEngine` `timer`/`brown`/`rain`/`40hz`/`noise off`/`week` through proper repositories and ISO 8601 `DateWeekUtils`, and added `EEE` to Dream alarm formatting.
- **Visual Craft, Copy & TalkBack (`AccentTheme`, `nt_strings.xml`, `activity_desk_hud.xml`, `WeatherDotsView`, `NothingLauncher`, `NothingAllAppsContainerView`, 10 widget classes):** Enlarged accent swatch touch targets to **`42dp`** (verified live: `110×110 px` @ `420 dpi` = `41.9dp`), added `Background.BLACK` true `Color.BLACK` across Home/Drawer/Entry/Settings, added surface-aware `AccentTheme.tintDot(dot, ctx, sc)` across inverted widgets, updated `nt_preset_command_sub` / `nt_preset_studio_sub` / `nt_setting_accent` (`"Accent color"`), raised compact `WeatherDotsView` labels by `8dp`, gated `"12h"` micro-label height, and added `contentDescription` on StandBy `deskTimerRing` and `40dp` `deskMediaPrev` / `deskMediaNext` controls.
- **Battery, Threads & Cache Hygiene (`NothingLauncher`, `TactileEngine`, `MascotView`, `MediaSessionRepository`, `NotificationDigestRepository`, `NothingPrefs`, `DotMatrixClockView`, `SetupBackupManager`, `SetupPosterRenderer`):** Cached `(lastAppliedLightBars, lastAppliedDrawerBarsActive)` in `syncSystemBarAppearance()`, deferred `nt-tactile-engine` thread creation until first use, shortened ambient `PK_NOTE`/`PK_HEART` lifetimes (`1.05→0.60s`, `0.95→0.65s`), recycled full-res `HARDWARE` album art copies, posted `editBatch` listener notifications to main looper, guarded `NotificationDigestRepository` posts with `snapshotGen`, and replaced `"28.0"` version fallbacks with `BuildConfig.VERSION_NAME`.

### Tests & Verification
- Added `V28_6AuditFixesTest` (11 regression tests covering `LiquidGlassDrawable`, Snake tail steering, unknown/negative battery telemetry, weather rain/London guards, title-cased weather `contentDescription`, ISO 8601 `week`, `CommandAdapterItem.isContentSame`, lazy `TactileEngine.trimMemory`, `dismissActive`, focus-aware `tintDot`, and zero `RECEIVER_NOT_EXPORTED` across system receivers) and updated `V15FeaturesTest` and `V16UpscaleTest` (**241/241 tests passing across 35 test suites**, 0 failures/errors/skipped).
- Refreshed 7 Paparazzi goldens (`recordPaparazziDebug`) and synced `docs/site-assets/foldable-desk.png` & `docs/site-assets/widgets-showcase.png`.
- Verified `assembleRelease` + `verifyReleaseReflection` (**21 reflective targets checked, 0 problems**). Release APK: `5,077,607` bytes (`4.84 MB`, +496 bytes vs `v28.5`), `classes.dex`: `3,534,068` bytes, `resources.arsc`: `680,700` bytes.
- Re-tested live on Android 12 ATD (`emulator-5554`): `NothingLauncher` (`39.3 MB PSS`, `210` views), `LauncherEntryActivity` (`42.3 MB PSS` combined), `NothingSettingsActivity` (`51.3 MB PSS` combined, 0 ANRs), `DeskHudActivity` (`+32/+12` CPU ticks over 8s, live title-cased `Kane, -5°, Mostly clear`, `40dp` media controls, `Focus timer control`). Note: ATD compositor outputs black screenshots so visual checks used Paparazzi goldens; Android 16 full image hit TCG watchdog timeouts without `/dev/kvm`.

## [28.5] — Runtime Audit, Android 12–17 Crash Fixes & Live UI Polish (2026-12-26)

### Fixed (Critical Crashes — Zero Edits to `third_party/aosp/**`)
- **Android 8–11 (`API 26–30`) Startup Crash (`gradle/libs.versions.toml`, `tools/verify_release_reflection.py`):** Raised `minSdk` from `26` to **`31`** (Android 12+), eliminating crashes across `DisplayController.createWindowContext`, `WidgetItem.loadDescription`, `WindowManagerProxy`, `PackageManagerHelper`, `VibratorWrapper`, and `TraceHelper` without shadowing upstream AOSP files. Removed API 30 native methods (`List/Set/Map.of/copyOf/ofEntries`, `Optional.isEmpty`, `Objects.requireNonNullElse*`) from `DISALLOWED_UNDESUGARED_METHODS`.
- **Android 12–14 (`API 31–34`) App-Info Archiving Crash (`tools/gen_launcher_flags.py`, `launcher3/src/config/java/com/android/launcher3/Flags.java`):** Moved `enable_support_for_archiving` from `ENABLED` to `RUNTIME_API_GUARDS` (`Build.VERSION.SDK_INT >= VANILLA_ICE_CREAM`), preventing `NoSuchFieldError: ActivityInfo.isArchived` / `ApplicationInfo.isArchived` and `NoSuchMethodError: SessionInfo.isUnarchival()` reproduced live on Android 12.
- **API 31–34 `FirstScreenBroadcastHelper` NPE (`launcher3/build.gradle`, `launcher3/src/overrides/java/com/android/launcher3/model/FirstScreenBroadcastHelperCompat.kt`):** Excluded upstream `FirstScreenBroadcastHelper.kt` and supplied a nullable `userKeyToSessionMap: Map<PackageUserKey, SessionInfo>?` defaulting to `emptyMap()` when archiving is disabled.
- **API 35 `DotRenderer.<init>` Hardware Bitmap NPE (`iconloader/build.gradle`, `iconloader/src/overrides/java/com/android/launcher3/icons/BitmapRenderer.java`):** Excluded only upstream `BitmapRenderer.java` and added fallback to `createSoftwareBitmap()` when `Bitmap.createBitmap(picture)` returns `null` or throws `RuntimeException` (reproduced on API 35 ATD in both release and debug APKs under `Gralloc4`).
- **Android 12/12L Back-Button Crash (`NothingLauncher`):** Found live on Android 12 — AOSP `Launcher.onBackPressed()` calls API 34+ `OnBackAnimationCallback.onBackInvoked()` unconditionally. Overrode `onBackPressed()` for `Build.VERSION.SDK_INT < UPSIDE_DOWN_CAKE` to cancel action mode/drag, dismiss floating views, or call `onStateBack()`.
- **R8 `CustomWidgetPlugin` Interface Keep Rule (`app/proguard-rules.pro`):** Added `-keep interface com.android.systemui.plugins.CustomWidgetPlugin { *; }` so R8 cannot merge/strip `CustomWidgetPlugin` away from `NothingWidget` subclasses on `minSdk 31`.

### Fixed (Live Android 12 Audit & UI/UX Polish)
- **Light Paper App Drawer Status Bar Icons (`NothingLauncher`):** Fixed white status bar icons over the bright `#F4F3EE` App Drawer (`dumpsys` revealed `mStates=[5, 10, 0, 0, 1]` from stale `ScrimView` dark color plus `AllAppsTransitionController.setProgress()` overwriting `UI_STATE_ALL_APPS` with nav-only flags). Synchronized `UI_STATE_SCRIM_VIEW` and posted `syncSystemBarAppearance()` on `onAllAppsTransition()` / `onStateSetEnd()`.
- **Search Pill, Drawer Scrim, Focus Ring & Frequent Row (`search_container_all_apps.xml`, `NothingAllAppsContainerView`, `NothingSearchAdapterProvider`, `NothingLauncher`):** Removed `textCapWords` and added `defaultFocusHighlightEnabled="false"` to eliminate the sharp grey focus rectangle behind the rounded Search pill; cleared stale touch-mode focus highlight on `Gallery` when returning Home via Back; added an API 29+ vertical `GradientDrawable` bottom fade scrim behind the floating Search capsule (hidden while searching) so scrolled List rows never peek through pill corners; fixed Frequent row height (`cellHeightPx` instead of `WRAP_CONTENT`) and `"Open"` cue placement when command cards sit at index 0; made `search_results_list_view` backdrop opaque (`0xFF07080A` / `0xFFF4F3EE`); wired `executeGestureAction(SEARCH)` to focus and open the keyboard reliably.
- **Drawer Sheet Lifecycle Across Theme Changes (`DrawerMenuSheet`, `SmartClusterSheet`, `NothingLauncher`):** Added `currentDialog` tracking + `dismissActive()` invoked in `NothingLauncher.onDestroy()` so rotating or toggling Dark/Light mode never leaves an orphaned sheet window.
- **Entry Hub, Appearance Sheet & Settings Craft (`activity_entry.xml`, `LauncherEntryActivity`, `sheet_customize.xml`, `CustomizeSheet`, `AccentTheme`, `item_sheet_tile.xml`, `ShareSetupSheet`, `NothingSettingsActivity`, `nt_strings.xml`):** Stacked `Accent` + right-aligned name above centered full-width dots in both Entry Hub and Appearance Sheet (eliminating `"Slate I..."` / `"Phosphor ..."` truncation); fixed `AccentTheme` preserving horizontal gravity; added `Q Search` cue in the preview pill, 2×2 utility row, 8th `Activity & Steps` capability row, and `0xF0` status/nav scrims in Entry Hub and Settings; switched `item_sheet_tile.xml` to rounded `bg_tile_dark`; wrapped `ShareSetupSheet` in `NestedScrollView`; reordered Settings drawer mode to `Grid · Smart · List`; renamed `"Privacy"` section to `"StandBy & Focus"`, `habit_log` to `"+ Log"`, and `nt_hero_charging_fmt` to `"Charging · %1$d%%"` (removing yellow emoji).
- **Widgets, Permissions & Digest Logic (`AndroidManifest.xml`, `CompassStepWidget`, `CustomizeSheet`, `SmartFolderWidget`, `WeatherDotsView`, `NotificationDigestRepository`, `DateWeekUtils`, `ClockWidget`, `BatteryCalendarWidget`):** Declared `ACTIVITY_RECOGNITION` with graceful prompt/App Info fallback on Steps card tap; preserved frameless clock surface & `Background.BLACK` on Theme card taps; moved `SmartFolderWidget` label caching off-thread with shape & custom-icon overrides; added `"12h"` micro-label above weather sparkline; added `NotificationDigestRepository.filterHidden()` adjusting counts beyond the top 5 packages; unified ISO 8601 week calculation in `DateWeekUtils`; title-cased weather condition text; tightened Dock glass radius (`28dp` → `18dp`) so outer square/squircle icons stay concentric.

### Tests & Verification
- Added `V28_5RuntimeAuditTest` (6 Robolectric tests covering API 34/35 archiving guard, null `FirstScreenBroadcastHelper` map, `BitmapRenderer` fallback, ISO 8601 weeks, and `NotificationDigestRepository.filterHidden`) and updated `V14FeaturesTest`, `V16DeepStudioTest`, `V19IosPolishTest`, and `ScreensTest` (**230/230 tests passing**).
- Verified `assembleRelease` + `verifyReleaseReflection` (**21 reflective targets checked, 0 problems**). Uncompressed `classes.dex` shrank from `3,602,684` → `3,526,740` bytes (-76 KB) and `resources.arsc` from `739,492` → `680,376` bytes (-59 KB); `.apk` zip is `4.9 MB` (vs `3.3 MB`) because `minSdk 31` stores `classes.dex` uncompressed for direct ART mmap.

## [28.0] — Tesler's Law Redesign: Bottom-Anchored Drawer, Smart Clusters & Frameless Home Hero (2026-12-26)

### Changed
- **Bottom-Anchored App Drawer Remake (`nt_drawer_header.xml`, `all_apps_content.xml`, `search_container_all_apps.xml`, `all_apps_rv_layout.xml`, `DrawerHeader`, `DrawerSearchBox`, `NothingAllAppsContainerView`, `DotWaveIndexView`):** Replaced the 4 stacked top chrome bars with a whisper-minimal sheet grabber handle at top, a borderless 4-icon **Frequent** row (`NothingBubbleTextView` `FLAG_THEMED`) above a `0.5dp` hairline divider, a spacious vertical A–Z grid, a whisper-faint resting right-edge scrubber hairline (letter fan-out and G2 squircle loupe appear strictly during active drag), and a single thumb-zone bottom **Search + `⋮` / `✕` capsule** with smooth `WindowInsetsAnimationCompat` IME lifting (zero edits to `third_party/aosp/**`).
- **Bottom-Up Search Results (`NothingAllAppsContainerView`, `NothingSearchAdapterProvider`, `item_drawer_search_app.xml`):** Configured `search_results_list_view` with `reverseLayout = true` above the bottom Search capsule so the best match (`Open` cue) sits directly above the thumb/keyboard while secondary matches and command cards grow upward over a calmly dimmed upper canvas.
- **Progressive Disclosure Menu & Smart Clusters (`DrawerMenuSheet`, `sheet_drawer_menu.xml`, `item_drawer_cluster_pair.xml`, `SmartClusterSheet`, `sheet_smart_cluster.xml`):** Tapping `⋮` inside the bottom Search capsule opens a calm sheet housing `Layout` (`Grid · Smart · List`), plain-text **Hidden Vault** and **Launcher Settings** rows, and a quiet `N apps` footer. Switching to **`Smart`** renders iOS App Library–style 2×2 tonal cluster cards (3 direct-launch icons + 1 mini 2×2 expand quadrant opening `SmartClusterSheet`).
- **Frameless Editorial Home Hero (`widget_hero_glance.xml`, `ClockWidget`, `NothingLauncher`, `NothingPrefs`, `NothingSettingsActivity`):** Introduced a frameless default Home Hero printing `Sat, Dec 26 · W52`, bold tabular `10:09` time, and one quiet inline telemetry line (`• 78% · 21° Clear`, plus alarm/timer only when active) directly on the canvas with zero card box or border. Removed the redundant `BatteryCalendarWidget` from `placeDefaultTiles()` on phones and tablets (boxed `ClockWidget` and `BatteryCalendarWidget` remain in the widget picker, and a **Frameless Home Hero** switch lives in Preferences).
- **Compact Centered `Search` Pill Above Grounded Dock (`nt_dimens.xml`, `search_container_hotseat.xml`, `HotseatSearchPill`, `NothingLauncher`):** Collapsed the two competing full-width bottom bars into one grounded translucent Dock plus a compact centered `Search` pill hovering `12dp` above it (via GPU `translationY` swap in `NothingLauncher`, zero AOSP edits). Defaulted `pipPresenceMode` to `WIDGET_ONLY` and hid the 9-dot button so Pip remains opt-in from Settings; long-press still opens Hidden Vault.
- **Refined Matte Obsidian & Warm Paper Palette (`values-night/nt_ported.xml`, `values/nt_ported.xml`, `values-night/nt_v12.xml`, `LiquidGlassDrawable`, `DotGridDrawable`):** Deepened dark mode to true matte obsidian (`#07080A`, crisp `#F4F3EF` ink) and light mode to warm gallery paper (`#F4F3EE`).

### Tests & Goldens
- Rewrote `ScreensTest` and updated `BigScreenScreensTest` to showcase v28.0 **Home** (frameless Hero, inverted negative space, compact `Search` pill above grounded Dock), **Drawer Grid**, **Drawer Search** (bottom-up matches above keyboard spacer), **Drawer Smart Clusters**, and **Drawer Menu** sheet (dark & light + tablet).
- Updated drawer/clock/pill assertions in `V14FeaturesTest`, `V18AtelierAndIconsTest`, `V19IosPolishTest`, `V22SoftMascotTest`, `V23_5PipAliveTest`, `V27_6DrawerAndIconsTest`, `PerfAndZeroBatteryTest`, and `LauncherE2ETest`.

## [27.6] — Uniform Drawer Icons, App Drawer Redesign & Flagship Home Widgets (2026-12-26)

### Fixed
- **App Drawer Icons Staying Color When Home Uses Ink/Glass/Matrix (`NothingBubbleTextView`, `all_apps_icon*.xml`):** AOSP 16 `BubbleTextView.shouldUseTheme()` returned `true` only for workspace, folder, and taskbar displays, leaving App Drawer grid, prediction-row, and search-result icons on unthemed full-color bitmaps. Added `NothingBubbleTextView` overriding `shouldUseTheme() = true` and overlaid `all_apps_icon.xml`, `all_apps_icon_twoline.xml`, and `all_apps_prediction_row_icon.xml` (zero edits to `third_party/aosp/**`).
- **Mixed Circle and Squircle Shapes in App Drawer (`NothingSearchAdapterProvider`, `DrawerHeader`, `IconFactory`):** Replaced raw `info.bitmap.icon` reads in List mode and Recents with `NothingIconLogic.drawableForInfo()` (`FLAG_THEMED`), added `IconFactory.unwrapSyntheticAdaptive()` so `BaseIconFactory.wrapToAdaptiveIcon()` legacy wrappers render cleanly without white borders or double-shrinking, added optical rims to `renderFallback()`, and bumped the theme cache key prefix to `v2-` so in-place upgrades rebuild stale cached drawer icons automatically.
- **Duplicate Weekday Label on Calendar Widget (`BatteryCalendarWidget`):** Replaced the redundant `"Fri"` pill next to `"Friday"` with an ISO week indicator (`W52`).

### Changed
- **Complete App Drawer Redesign (`nt_drawer_header.xml`, `DrawerHeader`, `DrawerSearchBox`, `item_drawer_*.xml`, `NothingAllAppsContainerView`, `DotWaveIndexView`):** Added a subtle modal sheet grabber cue, bold `Apps` masthead with tabular count badge, paired `38dp` optical-disc `Vault` and `Preferences` buttons, a visible 3-way segmented mode bar (`Grid · List · Groups`), an elevated `50dp` search capsule with leading `ic_search_sm` glyph and accent focus ring, uniform themed Recents slots inside a calm shelf, spacious `60dp` List rows with accent section anchors and quiet inset dividers, rounded tonal Bento category card wells (`CategoryCardDecoration`), vertical fading scroll edges, balanced mode-specific gutters, and a quiet vertical hairline groove for `DotWaveIndexView` at rest.
- **Flagship Default Widgets & Surface Depth (`nt_ported.xml`, `values-night/nt_v12.xml`, `bg_tile_dark.xml`, `EditorialClockView`, `ClockWidget`, `BatteryDotsView`, `WeatherDotsView`, `widget_*.xml`, `search_container_hotseat.xml`):** Refined light porcelain (`#F3F2ED` canvas / `#FFFFFF` cards) and dark slate (`#0D0F13` canvas / `#171B23` cards) contrast with harmonized `26dp` tile and `28dp` dock radii; upgraded `ClockWidget` with a top editorial date masthead, accent micro-dot, bolder `plus_jakarta_medium` numerals, and contextual next-alarm footer; upgraded `BatteryCalendarWidget` with a matching `Battery` eyebrow header, precision inner ring, fuller 36-dot dial, and scaled `%` suffix; and aligned padding/type weights across Media, Weather, Focus Timer, Habit Grid, and Hotseat Search Pill.
- **Verification & Goldens (`V27_6DrawerAndIconsTest`, `V14FeaturesTest`, `V27IconThemeFactoryTest`, `ScreensTest`):** Added targeted regression tests for drawer `FLAG_THEMED` parity, synthetic legacy wrapper unwrapping, List/Recents themed drawable resolution, segmented mode switching, and widget eyebrow/week-badge contracts; added `drawerMono` and `drawerGroups` Paparazzi snapshots and regenerated goldens.

## [27.5] — Deep Bug Hunt, Security Hardening, UI/UX Elevation & Product Website (2026-12-25)

### Security & Privacy
- **Cleartext & Backup Hardening (`AndroidManifest.xml`, `nt_backup_rules.xml`, `nt_data_extraction_rules.xml`):** Enforced `android:usesCleartextTraffic="false"` and tightened Auto Backup / cloud-transfer exclusion rules so sensitive local preferences are never extracted.
- **Stronger Vault Encryption & Safe Auth (`BackupCrypto`, `VaultAuthActivity`, `DeviceAuthGate`):** Raised encrypted Vault backup KDF to **210,000 PBKDF2-HMAC-SHA256 iterations**, added strict base64/payload validation, zeroized plaintext buffers after encrypt/decrypt, and removed `android:noHistory="true"` from `VaultAuthActivity` so biometric prompts complete reliably without self-dismissing.
- **Hidden App Isolation & Location Privacy (`NothingPrefs`, `NothingDreamService`, `MediaSessionRepository`, `NotificationDigestRepository`, `WeatherRepository`):** Added `NothingPrefs.isSafeJsonDepth` depth validation, stripped `hiddenPackages` from `mindfulPackages` on both read and write (and purged persisted `K_MINDFUL_PACKAGES` when hiding apps), tightened hidden-app scrubbing across exports, Dream lock-screen overlays, media, and notifications, and rounded coarse weather coordinates to a `0.01°` (`~1.1 km`) grid before querying Open-Meteo.
- **Deep-Link, Accessibility & Release Checks (`SetupCodec`, `NothingLockAccessibilityService`, `tools/verify_release_reflection.py`):** Restricted `SetupCodec.extractCode()` strictly to `NT2:` codes and `nothing://setup` URIs (no arbitrary paths/hosts) with bounded deflate/inflate guards; replaced substring accessibility checks with exact `ComponentName` matching; hardened `verify_release_reflection.py` with DEX magic/bounds checks and `ACC_PUBLIC` constructor verification.

### Stability, Performance & Reliability
- **Infinite Bottom-Sheet Layout Oscillation (`Sheets`):** Fixed a critical `setLayout(maxH)` ↔ `setLayout(WRAP_CONTENT)` oscillation loop when tall sheets exceeded `sheetWindowMaxHeightPx` by tracking `clampedForMaxH` so clamped sheets remain capped until window bounds actually change (rotation / split-screen resize).
- **Transactional Preference Batches (`NothingPrefs`):** Made `editBatch` rollback cleanly on thrown exceptions instead of leaving partial in-memory/disk mutations behind, and moved `habitBestStreak` maintenance into the `habitDates` setter instead of mutating prefs during widget `bind()`.
- **Software Bitmap Safety (`IconFactory`, `MediaArtHalftone`):** Safely copied `HARDWARE` bitmaps to software `ARGB_8888` before pixel manipulation/halftone rendering to prevent runtime crashes.
- **Off-Main-Thread Queries (`DeskBriefingWidget`, `EssentialNoteWidget`, `NothingSettingsActivity`, `IconPackManager`):** Moved calendar queries, voice-memo listing, and installed icon-pack enumeration off the UI thread with safe cache keys.
- **Zero-Idle Lifecycle & Listener Discipline:** Replaced infinite charging `ValueAnimator` loops in `BatteryDotsView` with visibility-gated `postDelayed` ticks; gated `BentoStackWidget`, `ClockWidget`, `FocusTimerWidget`, `CompanionWidget`, `DeskBriefingWidget`, `QuickTogglesWidget`, `VitalsWidget`, `IntentionWidget`, `BatteryCalendarWidget`, `KineticMatrixView`, `AnalogDotClockView`, `SecondsTickerView`, `DotMatrixClockView`, `EditorialClockView`, `GlyphMatrixCanvasView`, and `MediaDotsView` strictly on `HomeSurfaceVisibility`, `motionAllowed`, `Eco`, and `appCtx` receiver lifetimes; stopped Snake ticker on Game Over; added `isFinite()` guards to `DotRingGaugeView` and `DotBarView`; moved `VitalsWidget` cycle click handling onto its returned `LifecycleFrameLayout` wrapper; enforced Focus Mode / quiet Living Mode whisper muting unconditionally in `PipStageOverlay.showWhisper()`; fixed `CompassStepWidget` `ACTIVITY_RECOGNITION` check, persistent daily step baseline, `remapCoordinateSystem`, and `registerListener` return handling; added `canEmitCue()` attach/shown gating in `MascotView` and fixed `TactileEngine` LRU eviction.
- **Crash & Resource Fixes:** Qualified `java.util.TimeZone` and updated `EssentialNoteWidget` / `HotseatSearchPill` / `NothingAllAppsContainerView` / `bg_card_liquid_fixed.xml` color tokens; added missing `noteWidgetTitle` ID; made `Sheets.applySheetSurface` always replace null backgrounds; avoided stale `Dialog` leaks via `trackDialog(...)` in `NothingSettingsActivity`.

### UI, UX & Widget Craft
- **Gesture & Interactive Widget Polish (`NothingWidget`, `BentoStackWidget`, `QuickTogglesWidget`, `KineticMatrixWidget`):** Added `open val autoPressTiles = true` and disabled conflicting parent press-scaling on interactive widgets so swipes, toggles, and Snake controls respond cleanly; upgraded `BentoStackWidget` with all 5 clock modes, indicator reuse, midnight rollover, weather refresh, and focus/minute tickers; fixed `MediaWidget` prior aura unwrapping, luminance-derived glow alpha, and initial `apply()` on inflation.
- **Surface, Theme & Settings Alignment (`CustomizeSheet`, `sheet_customize.xml`, `NothingSettingsActivity`, `AccentTheme`, `LiquidGlassDrawable`):** Fixed `Silk` canvas availability and background chip wiring, aligned icon style order (`Pure · Ink · Glass · Matrix`) across Appearance and Preferences, propagated `isSelected` to accent swatch touch-target parents, ensured `LiquidGlassDrawable` renders `accentStrokeColor` in the squircle branch, refreshed live mindful/posture/Lock Screen Accessibility status rows, added dynamic `grids.size > 1` guard, and updated fallback version label to `"27.5"`.
- **Large Screens, Accessibility & Copy (`layout-w600dp/essential_space_overlay.xml`, `widget_calendar.xml`, `sheet_mindful_pause.xml`, `sheet_habit_log.xml`, `preview_widget_*.xml`, `nt_strings.xml`, `ScreensTest`):** Added `spaceChecklistContainer` and `spaceTimerCard` parity to `w600dp` Today Space; centered tablet calendar dots; wrapped Mindful Pause and Habit Log sheets in `NestedScrollView`; restored foldable weather sparklines (`!compact || height >= 160dp`) and compact battery legibility; updated all 15 widget preview vectors from `#D71921` to warm terracotta `#B8534E`; fixed literal `100%%` whisper copy, positional format specifiers, missing `media_play_cd`/`media_pause_cd` descriptions, and the `customizeSheet` golden's Share icon (`ic_share`).

### Added
- **Warm Executive Stationery Product Website (`docs/`):** Added zero-dependency launch site (`docs/index.html`, `docs/styles.css`, `docs/app.js`, `docs/.nojekyll`, `docs/site-assets/*.png`) with inline SVG favicon, Porcelain/Charcoal Slate toggle, live accent swatches (`aria-pressed` synced), interactive `10:09` phone mockup + Pip mood cycling, Mindful Pause breathing demo (disabled `"Pausing…"` state), Command Search sandbox (matching `CommandEngine` percent semantics), real v27.5 Paparazzi screenshot gallery with lightbox, audit trust ledger, comparison table, FAQ, and signing certificate SHA-256 verification.
- **v27.5 Regression Suite (`V27_5AuditFixesTest`):** Added targeted Robolectric tests covering manifest flags, JSON depth guard, `hiddenPackages`/`mindfulPackages` isolation, `editBatch` rollback, `SetupCodec` URI/prefix validation, `BackupCrypto` KDF & malformed payloads, `OpticalShapes`, `DotGridDrawable`, `LiquidGlassDrawable`, `Sheets`, `NothingLockAccessibilityService`, `autoPressTiles`, `TactileEngine` LRU, gauge/bar `isFinite()`, `w600dp` Today Space IDs, and `CommandEngine` (211 total tests passing).
- **Docs & Archive:** Archived `v27.1.1` snapshots under `docs/archive/`, updated `README.md` and active docs (`ARCHITECTURE`, `DESIGN_SYSTEM`, `FEATURES`, `SCREENSHOTS`, `RELEASING` with GitHub Pages `/docs` steps, `ROADMAP`).

## [27.1.1] — Widget Loading Fix & G2 Continuous Squircle Craft (2026-12-22)

### Fixed
- **Custom Widgets Showing `"Can't load widget"` or Blank After Reboot / Fresh Install (`NothingWidgetHolder`):** AOSP 16's `Launcher.bindInflatedItems()` unconditionally passes every non-pending `LauncherAppWidgetHostView` through `LauncherWidgetHolder.attachViewToHostAndGetAttachedView()` → `recycleExistingView()`. Because Not a Thing's 17 custom in-process widgets use `appWidgetId == INVALID_APPWIDGET_ID (-1)` and `initialLayout == 0`, recycling replaced live widgets with either a blank `PendingAppWidgetHostView` (before `startListening()` finished on cold boot) or `AppWidgetHost.createView(-1, ...)` (`"Can't load widget"` error view). Bound `NothingWidgetHolder` via Dagger `WidgetModule` (`launcher3/src/overrides/java/com/android/launcher3/widget/NothingWidgetHolder.java`) to return custom widgets untouched, dropped the duplicate attach call in `NothingLauncher.bindInflatedItems()`, and preserved `tag`/focus state plus a one-shot attach guard on deferred real system widgets so `PendingAppWidgetHostView.reInflate()` never aborts silently on `tag == null`.
- **Cold-Boot / First-Install Empty Provider Race (`NothingPluginManagerWrapper`):** Retained registered `CustomWidgetPlugin` listeners and tracked connected class names so plugins automatically connect without duplicates once `AppWidgetManager.getInstalledProvidersForProfile()` stops returning empty (triggered on `onStart()`, `refreshAndBindWidgetsForPackageUser()`, `placeDefaultTiles()`, and empty custom host views). `placeDefaultTiles()` now also rejects blank placeholder infos before setting `defaultTilesPlaced = true`.
- **Stale `recreate()` Guard (`NothingLauncher`):** Re-checks whether `background` or `VisualTier` still differs inside `pendingRecreate` so toggling a preference back before the next frame never forces a needless Activity recreate.

### Changed
- **Premium G2-Continuous Squircle & Matte Ceramic Icon Housing (`OpticalShapes`, `IconFactory`):** Replaced the boxy 72-segment `n = 3.5` superellipse `lineTo` polyline and stacked double borders (`RIM_COLOR_*` + loud diagonal white gradient) with a shared zero-allocation analytic G2-continuous squircle path (exact symmetric cubic Bézier shoulders + circular arc, `cornerRatio = 0.24`, `smoothing = 0.62`), Warm Executive Stationery satin ceramic fills (`#20242D→#171A22` dark, `#FFFFFF→#F5F3EE` light), subtle top sheen, and one whisper-thin hairline rim across `Ink`, `Pure`, `Glass`, and `Matrix` styles.
- **Unified Squircle Geometry Across UI:** Reused `OpticalShapes.buildSquirclePath()` in `LiquidGlassDrawable` (wired into `NothingFolderIcon`), `DotWaveIndexView`, and `SetupPosterRenderer` so folder wells, drawer scrubber bubbles, and share posters match app icons seamlessly.
- **Release Check & Regression Tests:** Extended `tools/verify_release_reflection.py` to assert `NothingWidgetHolder` survives R8, added `V27_1_1WidgetAndSquircleTest` (covering custom widget survival before/after `startListening()`, deferred real widget tag preservation, empty-provider recovery, and real-Skia squircle pixel rendering), and refreshed Paparazzi goldens.

## [27.1] — Startup Crash Fix & API 36.1 Compatibility (2026-12-22)

### Fixed
- **Release Crash Shortly After Launch (`WidgetVisibilityTracker`):** In `v27`, R8 inlined `WidgetVisibilityTracker.destroy()` into `Launcher.onDestroy()`, removing `destroy()` from `classes.dex`. Because `NothingLauncher.disableWidgetVisibilityTrackerPreApi36()` called `tracker.javaClass.getMethod("destroy")` inside a silent `catch (ReflectiveOperationException)` and gated only on `SDK_INT >= 36`, `mWidgetVisibilityTracker` stayed active on every Android 8–15 release install and on Android 16.0 (before QPR2). As soon as a state transition, page switch, widget bind, or floating view update fired, `WidgetVisibilityTracker.updateVisibility()` called `AppWidgetHostView.startVisibilityTracking()` / `stopVisibilityTracking()` (introduced in **API 36.1 / Android 16 QPR2**) and threw `NoSuchMethodError`. Replaced it with `disableWidgetVisibilityTrackerIfUnsupported()`, which probes those two public methods directly on `AppWidgetHostView` and unregisters the tracker directly from `workspace` and `stateManager` without relying on reflective `destroy()`.

### Added
- **Regression Test (`V27_1CrashFixTest`):** Verifies on Robolectric API 34 (with `NothingIconThemeFactory` enabled) that `mWidgetVisibilityTracker` is unregistered from `workspace` and `stateManager` and nulled without invoking `destroy()`, survives drag-layer/state transitions with a tagged widget host view, and restores cleanly before `Launcher.onDestroy()`.

### Changed
- **Documentation & Archive:** Archived the `v27` snapshots (`README.v27.md`, `ARCHITECTURE.v27.md`, `DESIGN_SYSTEM.v27.md`, `FEATURES.v27.md`, `RELEASING.v27.md`, `SCREENSHOTS.v27.md`) under `docs/archive/`, updated `docs/archive/README.md`, bumped active docs to `v27.1`, and aligned `README.md` and `docs/CONTRIBUTING.md` with the JDK 21 CI baseline.

## [27] — Android 16 Launcher3, API 37 & Warm Executive Stationery

### Added
- **Native AOSP 16 `IconThemeFactory` Dagger Binding:** Added `NothingIconThemeBridge` / `NothingIconThemeFactory` bound via `@IntoMap @StringKey("nothing")` in `launcher3/src/overrides/java/com/android/launcher3/dagger/Modules.kt` so `IconFactory` styles (`Ink`, `Glass`, `Matrix`, `Pure`), icon packs, and per-app overrides render natively through AOSP 16's `ThemeManager` pipeline with PNG SQLite cache persistence and fail-closed error handling (covered by `V27IconThemeFactoryTest`).

### Fixed
- **v27 Release CI Failure (`:app:verifyReleaseReflection`):** Removed the stale pre-Android-16 `R.string.launcher_activity_logic_class` entry from `nt_config.xml` and `keep.xml` (plus obsolete `ResourceBasedOverride` and `NothingIconLogic(Context)` rules from `app/proguard-rules.pro`), since AOSP 16 removed `ResourceBasedOverride` and turned `LauncherActivityCachingLogic` into a Kotlin `object`.
- **Visible CI Verification Logs:** Replaced `ProcessBuilder.inheritIO()` in `app/build.gradle`'s `verifyReleaseReflection` task with `redirectErrorStream(true)` piped through Gradle's logger so Python diagnostics are never silently swallowed in GitHub Actions logs; also bounded `findPython` with a timeout and validated merged `values.xml` existence.
- **Off-State Toggle Legibility (`NothingSwitch`):** Stopped multiplying `hairline_strong` down to `16%`/`23%` opacity on off-state switch tracks so toggles stay clearly legible on light porcelain and dark charcoal cards, and cached thumb shadow setup in `refreshAccent()` to keep spring animations allocation-free.
- **Appearance Theme Card Contrast (`CustomizeSheet`):** Raised unselected theme preview card borders from `0.5dp` `hairline_glass` to `0.75dp` `hairline_strong` so `Alabaster` remains clearly framed on light sheets and `Obsidian`/`Monolith` stay distinct on dark sheets.

### Changed
- **JDK 21 CI & Paparazzi `2.0.0-alpha05.1`:** Advanced `.github/workflows/build.yml` from JDK 17 to JDK 21, upgraded Paparazzi from `2.0.0-alpha02` to `2.0.0-alpha05.1` (matching AGP `9.4.1`'s built-in Kotlin `2.2` metadata limit of `2.3.0`; `2.0.0-alpha06` requires `2.4.0`), and removed both `android.newDsl=false` and the temporary `PaparazziTestReporter` HTML no-op proxy.
- **Hardened Release Reflection Verification (`tools/verify_release_reflection.py`):** Explicitly flags stale pre-Android-16 `*_class` override resources when `ResourceBasedOverride` is absent, verifies `R.array.custom_widget_providers` is present, non-empty, and duplicate-free, verifies `NothingPluginManagerWrapper` survives R8, and verifies `Launcher.mWidgetVisibilityTracker` alongside `AppsSearchContainerLayout.mSearchBarController`.
- **Isolated Custom Widget Loading (`NothingPluginManagerWrapper`):** Guarded per-widget instantiation and `onPluginConnected` callbacks against `RuntimeException` and skipped blank entries so one faulty widget cannot disrupt the remaining widgets or home startup.
- **Android 16 Deprecation Cleanup:** Migrated `NothingApplication` and `NothingIconLogic` from deprecated `ThemeManager.isMonoThemeEnabled` to `ThemePreference` and removed the redundant null check in `NothingLauncher.onKeyUp`.

### Added (Initial v27)
- **AOSP Android 16 (`android-16.0.0_r4`) & API 37 Foundation:** Refreshed vendored `third_party/aosp/launcher3` (`bbd0e27be08c...`) and `third_party/aosp/systemui` (`ca0ae237ed2d...`, adding `msdllib`) to the latest tag with standalone non-Quickstep `Launcher3` (Android 17 `r2` removed `src_no_quickstep` and merged Quickstep/Compose). Raised `compileSdk` and `targetSdk` to **37**, Gradle `8.14.9 → 9.9.4`, AGP `8.13.2 → 9.4.1` (built-in Kotlin), KSP `2.3.16`, Dagger `2.61`, Guava `31.1-android`, Coroutines `1.11.0`, AndroidX Core `1.20.0`, Lifecycle `2.11.1`, Graphics Shapes `1.1.0`, Protobuf `3.25.9` (`0.10.1` plugin), and Robolectric `4.18.1`.
- **In-Process Dagger `PluginManagerWrapper` Seam:** Added `NothingPluginManagerWrapper` bound via `PluginManagerWrapperModule` in `launcher3/src/overrides/java/com/android/launcher3/dagger/Modules.kt`, plus `app/src/main/res/raw/keep.xml` protecting `custom_widget_providers` under R8 resource shrinking (zero edits to `third_party/aosp/**`).
- **Streamlined Documentation:** Consolidated 20 overlapping guides down to 7 crisp current v27 docs (`ARCHITECTURE`, `DESIGN_SYSTEM`, `FEATURES`, `SCREENSHOTS`, `RELEASING`, `CONTRIBUTING`, `ROADMAP`), archived v26 snapshots under `docs/archive/`, and deleted redundant docs.

### Changed
- **Warm Executive Stationery Redesign:** Switched light mode to warm porcelain (`#F6F5F1` / `#FFFFFF`), dark mode to deep charcoal slate (`#101216` / `#181B22`), and default accent to muted **Slate Indigo** (`#4A5E82` light / `#7E96C2` dark) across tokens, regenerated `res-launcher3-theme/` (`175` colors, `51` files), `tools/gen_nothing_theme.py`, drawables (hairline-free tonal cards, floating segmented capsule controls), `LiquidGlassDrawable` (satin vertical elevation), `DotGridDrawable`, widgets, and `values-v33/nt_themes.xml` (replaced last `space_grotesk` reference with `plus_jakarta`).
- **Calm Defaults & Progressive Customization:** Defaulted backdrop to smooth **Silk** (`Background.SILK`), accent to **Slate Indigo** (`COBALT`), and Pip presence to **`PILL`** (mini Pip inside the Search Pill, eliminating workspace `"Info"` label overlap) while preserving all backup enum ordinals. Decluttered `nt_drawer_header.xml` and `DotWaveIndexView`; reorganized **Appearance** (`sheet_customize.xml`) so themes and primary actions lead with **Customize** at the end; reorganized **Preferences** (`NothingSettingsActivity`) so essentials lead with **Customization** at the end.
- **Unified StandBy Battery Card:** Switched `deskBatteryCard` (`activity_desk_hud.xml`, `layout-w600dp/activity_desk_hud.xml`) and `widget_battery.xml` to unified `bg_tile_dark` and updated `BatteryDotsView` default paints to `dot_on`/`dot_off`/`accent_brand`.
- **Android 16 API Migrations:** Adapted `NotificationDigestRepository` onto `NotificationRepository.updateStream`, `NothingSearchAlgorithm` onto `ModelUpdateTask`, `NothingIconLogic`/`NothingApplication` onto `ThemeManager`, `NothingAllAppsContainerView`/`DrawerHeader`/`NothingSearchAdapterProvider` onto un-parameterized AOSP 16 adapter/store APIs and `BitmapInfo.isLowRes`, `HotseatSearchPill` onto `deviceProperties`/`mWorkspaceProfile`, `NothingFolderIcon` onto `PreviewBackground(ctx)`, `NothingShortcuts` onto `dismissTaskMenuView()`, `NothingLauncher` onto `getSupportedShortcuts(itemInfo)` and nullable `window?.`, and `NothingSettingsActivity` onto `LauncherPrefs.GRID_NAME` / `setCurrentGrid(name)`.
- **Build & Test Tooling:** Added `android.newDsl=false` in `gradle.properties` and a `PaparazziTestReporter` Gradle 9 HTML no-op proxy in `app/build.gradle` so JDK 17 CI keeps `paparazzi 2.0.0-alpha02`; enabled `enable_support_for_archiving` in `tools/gen_launcher_flags.py` / `Flags.java` to prevent an AOSP 16 `LoaderTask` non-null crash in `FirstScreenBroadcastHelper`; switched `verifyReleaseReflection` from removed `project.exec` to `ProcessBuilder`; updated `LauncherRuntimeTest` / `V23_5PipAliveTest` shadows for Robolectric `registerPackageInstallerSessionCallback` and `DevicePolicyManager.getManagedSubscriptionsPolicy()`.

## [26] — Adaptive Architecture, Modern Toolchain, Foldable/Tablet Posture & Studio Audio

### Added
- **Centralized Gradle Version Catalog (`gradle/libs.versions.toml`):** Upgraded Gradle `8.4 → 8.14.9`, AGP `8.2.2 → 8.13.2`, Kotlin `1.9.10 → 2.2.21` (migrated to `compilerOptions`), `com.google.protobuf` plugin `0.9.4 → 0.9.6`, AndroidX Core `1.16.0`, Annotation `1.9.1`, RecyclerView `1.4.0`, DynamicAnimation `1.1.0`, Fragment `1.9.2`, Window `1.5.1`, ConstraintLayout `2.2.2`, Material `1.14.0`, ProfileInstaller `1.4.1`, Paparazzi `2.0.0-alpha02` (JDK 17 / Gradle 8.14.2; fixes Gradle 8.13+ `TestFailure` reporting crash `#1861`), Robolectric `4.16.1`, and `androidx.test:core-ktx:1.7.0` (`compileSdk` remains `35` for unmodified AOSP `android-14` Launcher3 compatibility).
- **Decoupled Core Layer (`com.nothinglauncher.core.*`):**
  - [`LauncherStateStore`](app/src/main/java/com/nothinglauncher/core/LauncherStateStore.kt): Typed topic pub/sub (`BACKDROP`, `THEME`, `ACCENT`, `MODE`, `SURFACE`, `ICONS`, `LABELS`, `DRAWER`, `RECENTS`, `PIP`, `HABITS`, `HIDDEN_APPS`, `TIMER`, `NOTE`, `WEATHER`, `DESK`, `QUALITY`, `ECO`, `MINDFUL`, `BENTO`, `ALL`), atomic `editBatch`, and automatic `VisualTier.invalidate()`.
  - [`SystemEventHub`](app/src/main/java/com/nothinglauncher/core/SystemEventHub.kt): Single process-wide ref-counted receiver multiplexer for date/time/timezone rollover, battery state, and audio-noisy unplug events, plus timezone-safe `dayKey()` / `dayKeyDaysAgo()`.
  - [`LauncherBridge`](app/src/main/java/com/nothinglauncher/core/LauncherBridge.kt): Explicit seam isolating ref-counted media hosts (`"home"`, `"desk"`, `"dream"`), global `LaunchInterceptor`, shared capability checks (`hasNotificationAccess`, `hasUsageAccess`, `isDefaultHome`, `promptDefaultHome`), additive view listener chains, reflection seams, and unified `trimCaches()`.
  - [`DevicePostureManager`](app/src/main/java/com/nothinglauncher/core/DevicePostureManager.kt): Live Jetpack WindowManager `1.5.1` (`WindowInfoTracker`, `FoldingFeature`, `WindowMetricsCalculator`) posture classifier and `AdaptivePolicy` for phones, short-landscape/split-screen, foldables (`FLAT`/`TABLETOP`/`BOOK`), and tablets/desktops.
  - [`TactileEngine`](app/src/main/java/com/nothinglauncher/core/TactileEngine.kt): Unified zero-asset audio & haptics synthesizer merging `TactileAudio` and `PipChirpEngine` onto one daemon thread with pooled static `AudioTrack`s (max 6), `trimMemory()`, and ringer/focus/eco etiquette gating.
- **Hardware Keyboard Shortcuts & Live Adaptive UI:** Added `Ctrl+K`/`Meta+K` (Command Search), `Ctrl+D` (Desk HUD), `Ctrl+Shift+C` (Customize Studio), and `Escape` dismissal in [`NothingLauncher`](app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt); live `w600dp` re-inflation and `BOOK`/`TABLETOP` hinge breathing room in [`DeskHudActivity`](app/src/main/java/com/nothinglauncher/DeskHudActivity.kt) and [`EssentialSpaceOverlay`](app/src/main/java/com/nothinglauncher/space/EssentialSpaceOverlay.kt).
- **Direction & Launch Kit:** Added [`docs/ROADMAP.md`](docs/ROADMAP.md) (v26–v29 product direction) and [`docs/LAUNCH_KIT.md`](docs/LAUNCH_KIT.md) (community drafts, 15s demo storyboard, FAQ, and comparison table).
- **Expanded Verification:** Added [`V26ArchitectureAndAdaptiveTest`](app/src/test/java/com/nothinglauncher/V26ArchitectureAndAdaptiveTest.kt), expanded [`BigScreenScreensTest`](app/src/test/java/com/nothinglauncher/BigScreenScreensTest.kt) with foldable unfolded, foldable cover/short-landscape, and light-mode tablet Bento snapshots, updated [`baseline-prof.txt`](app/src/main/baseline-prof.txt) to v26, and extended [`verify_release_reflection.py`](tools/verify_release_reflection.py) to verify `AppsSearchContainerLayout.mSearchBarController` survival post-R8.

### Changed
- Migrated all 12 wildcard `OnSharedPreferenceChangeListener` sites (`DrawerHeader`, `WeatherWidget`, `EssentialNoteWidget`, `QuickTogglesWidget`, `KineticMatrixWidget`, `YearDotsWidget`, `VitalsWidget`, `HabitMatrixWidget`, `DeskBriefingWidget`, `SmartFolderWidget`, `PipCompanionSheet`, `BatteryCalendarWidget`) to scoped `LauncherStateStore` subscriptions.
- Reflowed `layout-w600dp/activity_desk_hud.xml` (scroll-safe mode bar, roomy 2×2 quick toggles) and `layout-w600dp/essential_space_overlay.xml` (vertical Focus Timer card) so `600–720dp` unfolded foldables never crowd; wrapped `sheet_customize.xml` in `NestedScrollView` and capped dynamic sheet height via `BigScreenUi.sheetWindowMaxHeightPx()`.
- Lifted light and dark `text_secondary` / `text_tertiary` tokens in `nt_ported.xml` to satisfy WCAG AA contrast across paper and obsidian surfaces.
- Wired **Render tier** (`Auto`/`Lite`/`Full` under Battery & Zero-Idle), dynamic `InvariantDeviceProfile.parseAllGridOptions()` grid selector, **Preview Studio sound** action, and **Adaptive layout** readout in [`NothingSettingsActivity`](app/src/main/java/com/nothinglauncher/settings/NothingSettingsActivity.kt).
- Extracted remaining hardcoded English strings (`Alarm %s`, year dots progress, Space vitals, Customize `"Icons"`, Pip whispers) into `nt_strings.xml`.

### Fixed
- Fixed global `LaunchInterceptor` so Mindful Pause protects launches from Notification Digest and Quick Shortcuts, not only Home/Drawer icon taps.
- Fixed ref-counted `MediaSessionRepository` host lifecycle so `NothingLauncher.onStop()` never disconnects active `DeskHudActivity` or `NothingDreamService` sessions.
- Fixed `FocusSoundEngine` listener-notification deadlock inside `stateLock`, added `AudioFocusRequest` + headphone-unplug auto-pause via `SystemEventHub`, and fixed `VoiceMemoRepository` lock-held listener notification.
- Fixed `MediaSessionRepository` and `NotificationDigestRepository` not immediately scrubbing apps when hidden (`Topic.HIDDEN_APPS` subscription).
- Fixed `BackupCrypto.VaultPayload` missing `hiddenIcons` parity during encrypted backup/restore and replaced hardcoded `"v13_habit_dates"` in `PipStageOverlay` with `NothingPrefs.K_HABIT_DATES`.
- Fixed `NothingSettingsActivity` clobbering `BLACK` backdrop to `DotGridDrawable.forTier()`, leaking `settingsMascot`/`studioMascot` listeners on destroy, and duplicating `liveClock.accentColor`.
- Fixed `LauncherEntryActivity` missing `onDestroy()` mascot unregister and deprecated `checkOpNoThrow` usage stats check.
- Fixed `DeskHudActivity` ignoring `worldClockZoneId` changes within the same minute, ticking 1Hz when seconds are hidden, and referencing a mismatched container ID during hinge spacing.
- Fixed `CustomizeSheet.showStyle()` forcing `recreate()` on non-wallpaper switches and omitting launcher blur tracking.
- Fixed `HotseatSearchPill` magic `40L` ms search-focus delay, `NothingSearchAlgorithm` ignoring `customAppLabels`, `NothingFolderIcon` ignoring `boxSize` cache invalidation, `DotGridDrawable` tile cache being unused/`WeakHashMap`, `MindfulPauseManager` ignoring reduced motion and destroyed hosts, `WeatherRepository` non-volatile `lastAttempt`, and `DrawerHeader` dead `activityInfo` variable.
- Fixed `Tactile` double-firing ticks on press-up + `onClick` within `80L` ms and `NothingDreamService` ticking 1Hz when seconds are hidden.

## [25] — Mindful Flow, Living Modes & True Zero-Idle Battery Engine

### Added
- **Zero-Battery Mindful App-Launch Pause ([`MindfulPauseManager`](app/src/main/java/com/nothinglauncher/mindful/MindfulPauseManager.kt), [`BreathRingView`](app/src/main/java/com/nothinglauncher/mindful/BreathRingView.kt), [`sheet_mindful_pause.xml`](app/src/main/res/layout/sheet_mindful_pause.xml)):**
  - Intercepts user-selected distracting apps directly inside `NothingLauncher.startActivitySafely()` (zero `AccessibilityService`, zero `UsageStats` polling, 0% background battery) with a frosted Liquid Glass 24-dot breathing gate (`3s` / `5s` / `8s`, extra pause in `Deep Work` / `Night`).
  - Displays today's open counter, active Living Mode badge, your Daily Intention, **`Stay focused`** primary action (incrementing daily & total **impulses saved**), and one-shot delayed launch bypass preserving full Launcher3 animations.
  - Added long-press shortcut (`NothingShortcuts.TOGGLE_MINDFUL`) to add/remove any app in 1 tap plus an async installed-apps picker with a 1-tap **Add social apps** helper.
- **Context-Adaptive Living Modes & 17th Widget ([`FocusModes`](app/src/main/java/com/nothinglauncher/mindful/FocusModes.kt), [`IntentionWidget`](app/src/main/java/com/nothinglauncher/widgets/IntentionWidget.kt), [`widget_intention.xml`](app/src/main/res/layout/widget_intention.xml)):**
  - Added **Auto**, **Standard**, **Deep Work**, **Zen**, and **Night** modes with optional zero-alarm time-window scheduling (`09:00–17:00` Deep Work, `22:00–07:00` Night) evaluated cleanly on `onResume()` and rollover.
  - Modes adapt dot-grid dimming, Zen label calming (without overwriting saved label preferences), Pip whisper muting, subtle non-destructive warm Amber/Phosphor accents (keeping Monochrome strict), and extra Mindful Pause seconds.
  - Appended **`IntentionWidget`** (`"intention"` as the 18th key in `AccentTheme.WIDGET_SURFACE_KEYS`) showing active Mode, Daily Intention, saved impulses, and `ECO` badge; added `chipMode` in `CustomizeSheet`, Mode tap shortcut in `PipCompanionSheet`, and **Modes & Mindful Flow** + **Battery & Zero-Idle** sections in `NothingSettingsActivity`.
  - Added `mode`, `mode work|zen|night|standard|auto`, `intent <text>`, `pause`/`mindful`, and `eco` commands in [`CommandEngine`](app/src/main/java/com/nothinglauncher/search/CommandEngine.kt).
  - Persisted all v25 preferences across JSON export/import backup with regex package validation and added [`V25MindfulFlowAndZeroIdleTest`](app/src/test/java/com/nothinglauncher/V25MindfulFlowAndZeroIdleTest.kt).

### Fixed
- **True Zero-Idle Battery Drain Overhaul:**
  - **Eliminated perpetual Pip 22–31 fps idle loops ([`MascotView`](app/src/main/java/com/nothinglauncher/MascotView.kt)):** Removed `needsGentleIdleLoop()` and pulled `FOCUS`, `CHARGING`, `SLEEPY` (doze!), `THINKING`, `LOVE`, `PROUD`, and `SMART` out of `needsContinuousLoop()` so resting/dozing Pip sits at **0 fps**; relaxed blink interval from `4.2s` to `12s` (disabled in Ultra Zero-Idle), capped `JAMMING` at `10 fps`, and enforced visibility & `alpha > 0.01f` inside `frameRunnable`.
  - **Defaulted clocks to minute-aligned wakeups ([`NothingPrefs`](app/src/main/java/com/nothinglauncher/NothingPrefs.kt), [`NothingDreamService`](app/src/main/java/com/nothinglauncher/NothingDreamService.kt), [`DeskHudActivity`](app/src/main/java/com/nothinglauncher/DeskHudActivity.kt)):** Defaulted `showSeconds` to `false` (**60× fewer wakeups per hour**: 1/min instead of 60/min), switched `NothingDreamService` to 60s alignment when seconds are off, and switched `DeskHudActivity` from hardcoded `500 ms` polling to `FocusTimerRepository.nextTickDelayMs()`.
  - **Instant screen-off shutdown & Ultra Zero-Idle ([`HomeSurfaceVisibility`](app/src/main/java/com/nothinglauncher/perf/HomeSurfaceVisibility.kt), [`VisualTier`](app/src/main/java/com/nothinglauncher/perf/VisualTier.kt)):** Registered a lazy dynamic `ACTION_SCREEN_OFF`/`ACTION_SCREEN_ON` receiver so live views/sensors stop immediately on screen off; added **Ultra Zero-Idle** toggle suppressing blinks, ripples, blur, and charging pulses across `VisualTier.motionAllowed()`.
  - **Stopped hidden equalizer, sensor & IPC waste ([`MediaDotsView`](app/src/main/java/com/nothinglauncher/MediaDotsView.kt), [`CompassStepWidget`](app/src/main/java/com/nothinglauncher/widgets/CompassStepWidget.kt), [`KineticMatrixView`](app/src/main/java/com/nothinglauncher/KineticMatrixView.kt), [`BatteryDotsView`](app/src/main/java/com/nothinglauncher/BatteryDotsView.kt), [`NotificationDigestRepository`](app/src/main/java/com/nothinglauncher/NotificationDigestRepository.kt), [`WeatherRepository`](app/src/main/java/com/nothinglauncher/WeatherRepository.kt), [`PipStageOverlay`](app/src/main/java/com/nothinglauncher/pip/PipStageOverlay.kt)):** Gated `MediaDotsView` on `HomeSurfaceVisibility.isActive()`, relaxed visualizer/pulse intervals, split `CompassStepWidget` to register only the active mode's sensor with FIFO batching, batched `KineticMatrixView` accelerometer + unregistered on sleep in Ultra Eco, raised notification debounce (`200 ms → 900 ms`), lengthened offline weather retry backoff (`60s → 5m`), and detached Pip whisper listeners whenever whispers are muted by Focus/Living Modes.
  - **Eliminated main-thread fsync stalls, bitmap churn & nested drawable leaks ([`NothingPrefs`](app/src/main/java/com/nothinglauncher/NothingPrefs.kt), [`MediaWidget`](app/src/main/java/com/nothinglauncher/widgets/MediaWidget.kt), widgets):** Switched `NothingPrefs.put()` from synchronous `commit()` to non-blocking `apply()`, cached `MediaWidget`'s vinyl cover bitmap, fixed recursive `LayerDrawable` wrapping on repeated media updates, filtered widget `SharedPreferences` listeners to relevant keys so app launches no longer re-bind every widget, and fixed `paddingBottom` clipping typo in [`EditorialClockView`](app/src/main/java/com/nothinglauncher/EditorialClockView.kt).

## [24] — Elevated Studio Aesthetics, Cute & Useful Pip & Multi-Day Habit Log

### Added
- **28-Day Interactive Habit Matrix & History Sheet ([`HabitMatrixWidget`](app/src/main/java/com/nothinglauncher/widgets/HabitMatrixWidget.kt), [`sheet_habit_log.xml`](app/src/main/res/layout/sheet_habit_log.xml), [`DayRolloverWatcher`](app/src/main/java/com/nothinglauncher/DayRolloverWatcher.kt)):**
  - Tapping any cell in the 7×4 (`28-day`) Home widget or `-1` Today Space pegboard now directly backfills or toggles that exact calendar date, with streak & connected-day highlighting plus an unlogged-today halo ring.
  - Added the interactive Habit History bottom sheet (`showHistorySheet()`) displaying live streak, all-time best streak (`BEST`), 28-day completion ratio, habit preset chips (`FOCUS`, `READ`, `MOVE`, `JOURNAL`, `MEDITATE`, `WATER`), rename action, and a tappable 4×7 calendar grid; accessible from streak pills or long-pressing Home/Space/Desk HUD/Companion habit controls.
  - Added [`DayRolloverWatcher`](app/src/main/java/com/nothinglauncher/DayRolloverWatcher.kt) listening to `ACTION_DATE_CHANGED`, `ACTION_TIME_CHANGED`, and `ACTION_TIMEZONE_CHANGED` while visible (`HomeSurfaceVisibility`) so Habit Matrix, Companion, `-1` Space, Desk HUD, and Pip Stage update automatically across midnight transitions.
  - Added `"log"`, `"habits"`, and `"streak"` command matches in [`CommandEngine`](app/src/main/java/com/nothinglauncher/search/CommandEngine.kt) alongside quick Focus/Habit check-ins (keeping `log(...)` scientific math untouched).
- **Cute, Expressive & Practical Pip Companion ([`MascotView`](app/src/main/java/com/nothinglauncher/MascotView.kt), [`PipCompanionSheet`](app/src/main/java/com/nothinglauncher/PipCompanionSheet.kt), [`PipStageOverlay`](app/src/main/java/com/nothinglauncher/pip/PipStageOverlay.kt), [`CompanionWidget`](app/src/main/java/com/nothinglauncher/widgets/CompanionWidget.kt)):**
  - Reshaped Pip into a warmer pocket companion with a quadratic spring-curved antenna feeler whip, rounded plush ear pods, gentle rose-peach blush cheeks (preserved even under Monochrome accent), brighter Sky Steel (`#A2C2D6`–`#4F6F84`) finish, and glossy eyes with dual catchlights while removing the robotic chin intercom speaker dots.
  - Overhauled [`PipCompanionSheet`](app/src/main/java/com/nothinglauncher/PipCompanionSheet.kt) (`sheet_pip_companion.xml`) with tap-to-rename (`pipName`), live inline `EssentialChecklist` tasks + quick `+ Add task` button, contextual primary quick-action button, 28-day Habit **History** button, Finish (`Steel` / `Ivory` / `Blush` / `Sage` / `Night`) / Flair / Stage Size (`Compact` / `Standard` / `Hero`) / Tap Action (`Whisper` / `Hub` / `Focus` / `Tasks` / `Habit`) pickers, and mood pinning (`pipPinnedMood`), while adding missing `HELPING` and `EXCITED` labels and removing `"Nominal"` jargon and the `"Sound: Sound: Off"` double prefix.
  - Updated [`PipStageOverlay`](app/src/main/java/com/nothinglauncher/pip/PipStageOverlay.kt) and [`CompanionWidget`](app/src/main/java/com/nothinglauncher/widgets/CompanionWidget.kt) to honor custom `pipName`, `pipFinish`, `pipFlair`, `pipStageSize`, `pipTapAction`, inline task progression (`COMPLETE_TASK`), and midnight rollover.

### Changed
- **Launcher Visual Depth, Contrast & Surface Polish ([`LiquidGlassDrawable`](app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt), [`DotGridDrawable`](app/src/main/java/com/nothinglauncher/DotGridDrawable.kt), [`IconFactory`](app/src/main/java/com/nothinglauncher/IconFactory.kt), [`AccentTheme`](app/src/main/java/com/nothinglauncher/AccentTheme.kt), [`MediaWidget`](app/src/main/java/com/nothinglauncher/widgets/MediaWidget.kt), [`HotseatSearchPill`](app/src/main/java/com/nothinglauncher/home/HotseatSearchPill.kt), [`NothingFolderIcon`](app/src/main/java/com/nothinglauncher/home/NothingFolderIcon.kt), [`CustomizeSheet`](app/src/main/java/com/nothinglauncher/home/CustomizeSheet.kt)):**
  - Elevated dark slate studio surface tokens (`nt_ported.xml`, `nt_v12.xml` — distinct `#343846` `dot_off`, `#171921` card obsidian, `#252936` raised surface, `#D6222632` dock glass, `#28FFFFFF` Fresnel hairlines) and dark card drawables (`bg_card.xml`, `bg_tile_dark.xml`, `bg_pill_outline.xml`, `bg_tile_active.xml`, `bg_card_obsidian_fixed.xml`, `bg_card_monolith_fixed.xml`).
  - Upgraded `LiquidGlassDrawable` to 3-stop sculpted gradients with luminous top/diagonal catchlight sheen and crisp `0.75–0.85dp` optical bevel strokes; softened `DotGridDrawable` vignette and added subtle studio radial glow in `SILK` backdrop mode; upgraded `IconFactory` `MONO`/`GLASS` housings to satin multi-stop shading with optical rim highlights; refined `MediaWidget` vinyl cover art, `EditorialClockView`, `BatteryDotsView`, `HotseatSearchPill`, `NothingFolderIcon`, `DotWaveIndexView`, `KineticMatrixView`, and `CustomizeSheet`.

### Fixed
- Stabilized `NothingPrefs.get(context)` per-`Application` cache (`WeakHashMap`) so background threads holding an older context in Robolectric tests or lifecycle transitions cannot evict the active `Application` context's in-memory preference snapshot (`V17PolishAndShareTest` & `V24AestheticPipAndLogTest`).
- **Pip Home Dragging, Visibility & Preference Persistence ([`PipStageOverlay`](app/src/main/java/com/nothinglauncher/pip/PipStageOverlay.kt), [`NothingLauncher`](app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt), [`MascotView`](app/src/main/java/com/nothinglauncher/MascotView.kt), [`NothingPrefs`](app/src/main/java/com/nothinglauncher/NothingPrefs.kt)):**
  - Guarded Launcher3's `DragLayer` touch controllers (`HomeGestureController` and swipe controllers) against touches originating on `PipStageOverlay`, added `requestDisallowInterceptTouchEvent(true)`, tightened drag start slop, eliminated false-positive rub-to-pet interception at drag start, and narrowed the dock magnetic snap zone so Pip reliably drags onto custom Home perches and edge peeks.
  - Scaled `pipStageMascot` to `68dp` sitting crisply atop the Dock horizon (`defaultDockTop - pipH - 2dp`) and increased Mineral Steel-Teal chassis (`#9AB4C6`–`#4A6273`), bezel rim, visor edge, and antenna beacon contrast so Pip stands out clearly across Dark and Light surfaces.
  - Switched `NothingPrefs.put()` to synchronous `commit()`, added `minimumVisibleChange` & detach snap fixes to `NothingSwitch` / `SegmentedCapsuleView`, synced Pip controls & stage state across `onResume`, gated periodic blinks/ambient loops on `pipAmbientEnabled`, dismissed active whispers when `pipWhispersEnabled` is turned off, and honored `showMascot` in `CompanionWidget`.
- **Pip drag-to-reposition could silently drop mid-gesture ([`PipStageOverlay`](app/src/main/java/com/nothinglauncher/pip/PipStageOverlay.kt)):** the mascot's touch listener never called `requestDisallowInterceptTouchEvent`, so Launcher3's `BaseDragLayer` could re-poll and hand `ACTION_MOVE` to one of its own `TouchController`s (e.g. the all-apps swipe or an overview/quickstep gesture) partway through a drag, cutting it off with an `ACTION_CANCEL` before the drag-start slop was reached. Pip now claims the gesture on `ACTION_DOWN` and releases it on `ACTION_UP`/`ACTION_CANCEL`, matching the pattern already used by `BentoStackWidget`, `DotWaveIndexView`, and `KineticMatrixView`.

## [23.5] — Pip Alive: Home Stage, Contextual Whispers & Articulated Physics

### Added
- **In-World Home Stage & Edge Peek ([`PipStageOverlay`](app/src/main/java/com/nothinglauncher/pip/PipStageOverlay.kt), [`pip_stage_overlay.xml`](app/src/main/res/layout/pip_stage_overlay.xml)):**
  - Mounted a dedicated, touch-pass-through floating & dock-perched stage directly inside Launcher3's `DragLayer` (above workspace/hotseat and strictly below drawer, overview, scrim, and folders), elevating Pip on Home from a clipped `28dp` search bar icon to a hero `54dp` Mineral Steel-Teal figure with a dynamic grounded contact shadow.
  - Added grab-and-carry drag physics with velocity projection & magnetic snapping across Dock anchors (`DOCK_LEFT`, `DOCK_CENTER`, `DOCK_RIGHT`), custom workspace perches, and left/right screen-edge bezel peeks (`EDGE_PEEK_LEFT` / `EDGE_PEEK_RIGHT`, tap to pop back out).
  - Added a transient frosted Liquid Glass **Whisper Bubble** (`pipWhisperCard`) with inline 1-tap actions (`Log`, `Pause`, `Hub`) so casual single-taps play in place first, double-taps burst `LOVE` hearts, forehead strokes purr, antenna pokes ping hardware/inbox state, and long-press opens [`PipCompanionSheet`](app/src/main/java/com/nothinglauncher/PipCompanionSheet.kt).
- **Articulated Physics Rig, Zero-Alloc Particles & Optional Chirps ([`MascotView`](app/src/main/java/com/nothinglauncher/MascotView.kt), [`PipChirpEngine`](app/src/main/java/com/nothinglauncher/PipChirpEngine.kt)):**
  - Added secondary spring-damped antenna whip physics, independent left/right ear-nub mood perks & idle wiggles, volume-preserving squash-and-stretch hops, retractable carry feet when lifted, an 8-slot zero-allocation primitive particle pool (hearts, musical notes, sparks, confetti, sleep dots, `?`, antenna sonar pings), screen-space gaze tracking (`lookAtScreenPoint()`), autonomous `HomeSurfaceVisibility`-gated idle glances/stretches/cozy doze, and playful `reactFlip()` / `reactDance()` / `reactAntennaPoke()` tricks.
  - Added opt-in (`pipSoundChirps`, disabled by default) HAL-safe hardware piezo chirps in [`PipChirpEngine`](app/src/main/java/com/nothinglauncher/PipChirpEngine.kt) respecting Quiet Focus Mode, silent ringer, and active media playback.
- **Natural Launcher Environment & Drawer Integrations ([`NothingLauncher`](app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt), [`NothingAllAppsContainerView`](app/src/main/java/com/nothinglauncher/drawer/NothingAllAppsContainerView.kt), [`CommandEngine`](app/src/main/java/com/nothinglauncher/search/CommandEngine.kt), [`NothingSettingsActivity`](app/src/main/java/com/nothinglauncher/settings/NothingSettingsActivity.kt)):**
  - Wired drag-and-drop tracking via `LauncherDragController.handleMoveEvent` & `DragListener` (follows dragged icons live, trembles near `drop_target_bar`, celebrates neat drops), return-home greetings after >=90 s away, empty-canvas ripple chasing, workspace swipe momentum & page snap settling, Folder/popup peeks, app launch salutes, live charger/battery/media/notification/Focus/habit whispers, unclipped `34dp` Drawer header with live A–Z `drawerScrubBadge`, Customize Studio live shape-flip & swatch celebrations, and `pip dance` / `pip flip` / `pip ping` / `pip reset` Command Search actions.
  - Added **Companion (Pip)** controls in Settings (**Home presence** `STAGE` / `PILL` / `WIDGET_ONLY`, **In-world whispers**, **Ambient idle life**, **Hardware chirps**, and **Reset Pip perch** with JSON backup round-trip) alongside [`V23_5PipAliveTest`](app/src/test/java/com/nothinglauncher/V23_5PipAliveTest.kt).

### Changed
- When **Home presence** is set to `STAGE` (default), [`HotseatSearchPill`](app/src/main/java/com/nothinglauncher/home/HotseatSearchPill.kt) restores its clean search lens (`ic_search`) to avoid duplicate bottom Pip clutter while retaining `pillMascot` in `PILL` mode.

## [23] — Pip Redesign, Micro-Interactions & Companion Hub

### Added
- **Pip Companion Redesign, 30+ Micro-Interactions & Interactive Hub ([`MascotView`](app/src/main/java/com/nothinglauncher/MascotView.kt), [`PipCompanionSheet`](app/src/main/java/com/nothinglauncher/PipCompanionSheet.kt), [`PipInteractions`](app/src/main/java/com/nothinglauncher/PipInteractions.kt)):**
  - Redesigned Pip using Nano Banana ([`pip_concept_sheet.jpg`](docs/assets/pip_concept_sheet.jpg)) as a cute-and-smart pocket hardware companion with a distinct Mineral Steel-Teal chassis (`#6B8495`–`#334553`), brushed titanium side ear-nubs, connected precision antenna LED beacon, recessed Obsidian OLED visor, micro-speaker chin grille, and luminous warm-ivory sparkle eyes — contrasting cleanly against both Obsidian and Alabaster cards without drifting from the launcher's hardware aesthetic. Updated `ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`, `preview_widget_companion.xml`, and `SetupPosterRenderer` to match.
  - Added 6 new expressions (`SMART`, `THINKING`, `PROUD`, `LOVE`, `DIZZY`, `STARTLED` — 14 total moods), 12 transient micro-interactions, touch squish & finger/hover gaze tracking, rub-to-pet bliss, fast-fling dizzy spin, multi-tap combos, and launcher-wide reactive hooks (workspace/drawer/space/settings/hub/vault scrolling, A–Z `DotWaveIndexView` scrubbing, search typing & smart `CommandEngine` matches, app launch winks, checklist/habit/timer celebrations, and torch beacon flares).
  - Improved Pip usability across the app: tapping Pip across surfaces (or running `pip` in Command Search) opens [`PipCompanionSheet`](app/src/main/java/com/nothinglauncher/PipCompanionSheet.kt) with 1-tap Focus Timer, Quiet Focus, Soundscape, Habit Check-in, Quick Note, Desk HUD, Vault, expression previews, and prefilled Command Search tips; [`CompanionWidget`](app/src/main/java/com/nothinglauncher/widgets/CompanionWidget.kt) adds a live contextual 1-tap quick-action pill (`companionActionPill`) and live interaction whispers.

## [22] — Softened Materiality & Pip Companion

### Added
- **Pip Companion Mascot ([`MascotView`](app/src/main/java/com/nothinglauncher/MascotView.kt)) & 16th Widget ([`CompanionWidget`](app/src/main/java/com/nothinglauncher/widgets/CompanionWidget.kt)):**
  - Created an original zero-allocation, `HomeSurfaceVisibility`- and `VisualTier`-gated superellipse mascot ("Pip") with 8 animated moods (`CALM`, `HAPPY`, `CURIOUS`, `FOCUS`, `SLEEPY`, `JAMMING`, `CHARGING`, `GUARDIAN`), dark/light/paper surface adaptation, icon-geometry sync (`Squircle`/`Circle`), spring tap bounce (`reactTap()`), and gaze direction (`lookX`/`lookY`).
  - Integrated Pip across 11 launcher surfaces (Home `HotseatSearchPill`, `DrawerHeader`, `CustomizeSheet` live studio mirroring, `-1` Today Space morning briefing, `HiddenVaultSheet` guardian, `NothingSettingsActivity` header & tablet hero card, `LauncherEntryActivity` setup hub, `DeskHudActivity`, `NothingDreamService`, `DeskBriefingWidget`, `SetupPosterRenderer`, and adaptive launcher icon vectors `ic_launcher_*`), controlled globally via **Preferences → Mascot companion** (`showMascot`, persisted in JSON backups and `NT2:` setup links).
  - Registered `CompanionWidget` in `R.array.custom_widget_providers` and added `"companion"` across `AccentTheme.WIDGET_SURFACE_KEYS` (17 keys), `ScreensTest.widgetsShowcase`, `baseline-prof.txt`, and [`V22SoftMascotTest`](app/src/test/java/com/nothinglauncher/V22SoftMascotTest.kt).

### Changed
- **Global Palette, Glass, Icon Geometry & Typography Softening:**
  - Replaced pure `#000000`/`#FFFFFF` extremes and harsh red/active-pill inversions with warm cream paper (`#F3F1EC`/`#F8F7F3`), dusk slate (`#0F1014`/`#20222A`), soft tonal active pills (`#E5E2D9` light / `#323541` dark), muted hardware accents (`#C9524D` Crimson, `#D6914C` Amber, `#52A675` Phosphor, `#5E84C2` Cobalt, `#929399` Graphite), and gentler wallpaper accent HSV clamping (`0.26–0.56` saturation, `0.56–0.84` value).
  - Relaxed `IconFactory.SQUIRCLE_EXP` and `DotWaveIndexView` loupe geometry (`4.5 → 3.5`), toned down `LiquidGlassDrawable` and XML card rim strokes to `0.6–0.7dp` with diffused top catchlights, stepped heavy `bold`/`semibold` weights down to `plus_jakarta` / `plus_jakarta_medium` with relaxed editorial clock tracking (`-0.025`), and refined dot-matrix radii, grid contrast, and switch shadows across widgets and overlays.
- **Test Updates:** Updated widget array and surface key assertions in `V13FeaturesTest` (`16` custom widgets) and `V16UpscaleTest` (`17` surface keys).

## [21] — Zero-Idle Engine, Fast App Loading & Dock Precision

### Added
- **Home Surface Visibility Coordinator ([`HomeSurfaceVisibility`](app/src/main/java/com/nothinglauncher/perf/HomeSurfaceVisibility.kt), [`NothingLauncher`](app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt), [`NothingWidget`](app/src/main/java/com/nothinglauncher/widgets/NothingWidget.kt)):** Tracks host foreground lifecycle (`setStarted`), Drawer/`-1` Space occlusion (`setWorkspaceVisible`), active Workspace page (`setActivePage`), and interactive screen state (`PowerManager.isInteractive`) per `decorView`, automatically pausing live clocks, `KineticMatrixView`, `BatteryDotsView`, receivers, and `NothingWidget.LifecycleFrameLayout` tick loops whenever home surfaces are occluded, off-page, or asleep.
- **ART Baseline Profile & ProfileInstaller (`androidx.profileinstaller:1.3.1`, [`baseline-prof.txt`](app/src/main/baseline-prof.txt)):** Added expanded `HSPL` rules covering cold startup, workspace/hotseat measure & layout, optical blur, dock glass, drawer scrolling, search scoring, and `IconFactory` paths alongside AOT profile installation on Android 8–17.
- **Verification ([`DockAndBugFixesTest`](app/src/test/java/com/nothinglauncher/DockAndBugFixesTest.kt), [`PerfAndZeroBatteryTest`](app/src/test/java/com/nothinglauncher/PerfAndZeroBatteryTest.kt), [`LauncherRuntimeTest`](app/src/test/java/com/nothinglauncher/LauncherRuntimeTest.kt)):** Added unit and Robolectric regression tests covering dock label exclusion, search pill insets/drawable reuse, optical blur clearing, folder accept-scale drawing, drawer span caching, `HomeSurfaceVisibility` gating, `KineticMatrixView` equilibrium sleep & wake, `ClockWidget` minute-only `showSeconds` suppression, `LiquidGlassDrawable` shader/surface reuse, `IconFactory` scratch pooling, and `AppCategorizer` main-thread fast-path categorization.

### Changed
- **Zero-Idle Battery & Physics Sleep ([`ClockWidget`](app/src/main/java/com/nothinglauncher/widgets/ClockWidget.kt), [`EditorialClockView`](app/src/main/java/com/nothinglauncher/EditorialClockView.kt), [`DotMatrixClockView`](app/src/main/java/com/nothinglauncher/DotMatrixClockView.kt), [`AnalogDotClockView`](app/src/main/java/com/nothinglauncher/AnalogDotClockView.kt), [`SecondsTickerView`](app/src/main/java/com/nothinglauncher/SecondsTickerView.kt), [`KineticMatrixView`](app/src/main/java/com/nothinglauncher/KineticMatrixView.kt), [`FocusTimerRepository`](app/src/main/java/com/nothinglauncher/FocusTimerRepository.kt), [`FocusTimerWidget`](app/src/main/java/com/nothinglauncher/widgets/FocusTimerWidget.kt), [`BatteryDotsView`](app/src/main/java/com/nothinglauncher/BatteryDotsView.kt), [`BatteryCalendarWidget`](app/src/main/java/com/nothinglauncher/widgets/BatteryCalendarWidget.kt), [`YearDotsWidget`](app/src/main/java/com/nothinglauncher/widgets/YearDotsWidget.kt)):**
  - Propagated `prefs.showSeconds` to clock faces so minute-only configurations schedule minute-aligned wakeups (`60s`) without 1 Hz colon/second invalidations, and aligned Focus Timer updates to exact second transitions via `FocusTimerRepository.nextTickDelayMs()`.
  - Added resting contact normal damping, floor micro-bounce cutoffs, and equilibrium sleep (`gravitySleeping`, waking on touch or significant accelerometer deltas) in `KineticMatrixView`, tiered accelerometer sampling (`SENSOR_DELAY_UI` on `RICH`, `SENSOR_DELAY_NORMAL` otherwise), gated battery and date/timezone receivers strictly to active foreground visibility, and throttled `BatteryDotsView` charging pulse repaints to 20 fps.
- **Startup, Drawer & Render Path Performance ([`NothingPrefs`](app/src/main/java/com/nothinglauncher/NothingPrefs.kt), [`IconFactory`](app/src/main/java/com/nothinglauncher/IconFactory.kt), [`LiquidGlassDrawable`](app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt), [`AccentTheme`](app/src/main/java/com/nothinglauncher/AccentTheme.kt), [`DrawerHeader`](app/src/main/java/com/nothinglauncher/drawer/DrawerHeader.kt), [`AppCategorizer`](app/src/main/java/com/nothinglauncher/drawer/AppCategorizer.kt), [`NothingAllAppsContainerView`](app/src/main/java/com/nothinglauncher/drawer/NothingAllAppsContainerView.kt), [`SmartFolderWidget`](app/src/main/java/com/nothinglauncher/widgets/SmartFolderWidget.kt), [`VisualTier`](app/src/main/java/com/nothinglauncher/perf/VisualTier.kt)):**
  - Added read-through `ConcurrentHashMap` caching and non-blocking writes in `NothingPrefs` and daemonized `VisualTier` exit-info probing.
  - Pooled `stencilOutAlpha`, `stencilRawContrast`, and `dotCellR/G/B` arrays in `IconFactory.ThreadScratch` with tighter `/32` and `/64` (`LITE`) `iconCache` heap budgets.
  - Cached press hotspot `RadialGradient` shaders on `LiquidGlassDrawable` via `Matrix` translation and reused matching `LiquidGlassDrawable` backgrounds across `AccentTheme.applyWidgetSurface()` and `DrawerHeader.bindModeChip()`.
  - Moved `DrawerHeader` recents, `SmartFolderWidget`, and `AppCategorizer` off synchronous main-thread Binder IPC onto in-memory `AllAppsStore` + `MODEL_EXECUTOR` background loading, and tuned `NothingAllAppsContainerView` `RecyclerView` caches (`setHasFixedSize(true)`, `setItemViewCacheSize(16)`).

### Fixed
- **Dock & Optical Depth Precision ([`NothingLauncher`](app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt), [`HotseatSearchPill`](app/src/main/java/com/nothinglauncher/home/HotseatSearchPill.kt), [`NothingFolderIcon`](app/src/main/java/com/nothinglauncher/home/NothingFolderIcon.kt)):**
  - Kept dock icons and dock folders permanently label-free (`setTextVisibility(false)`) even when home screen labels are enabled, preventing text clipping against the dock capsule, and aligned non-scalable phone search pill width with `DeviceProfile.getHotseatLayoutPadding()`.
  - Enforced `showSearchPill = false` across AOSP `Hotseat.setInsets()` resets, deferred search keyboard focus until `ALL_APPS` becomes visible (`ALL_APPS_GONE_VISIBILITY`), reused cached `LiquidGlassDrawable` instances on pill/dock refreshes, and kept `applyDockGlass()` synchronized dynamically via an additive dock layout listener.
  - Updated `updateOpticalDepth()` to fade `hotseat` cleanly to `0f` (instead of pinning `0.15f`) and clear `RenderEffect` shaders when completely covered by Drawer or `-1` Space, while stepping blur transitions to reduce shader churn.
  - Scaled `NothingFolderIcon.GlassPreviewBackground` dynamically with AOSP `PreviewBackground` drag-accept/hover animations.
- **Drawer Scroll, Search Offloading, Battery LUT & Media Lifecycle ([`NothingAllAppsContainerView`](app/src/main/java/com/nothinglauncher/drawer/NothingAllAppsContainerView.kt), [`NothingSearchAdapterProvider`](app/src/main/java/com/nothinglauncher/drawer/NothingSearchAdapterProvider.kt), [`BatteryDotsView`](app/src/main/java/com/nothinglauncher/BatteryDotsView.kt), [`MediaSessionRepository`](app/src/main/java/com/nothinglauncher/MediaSessionRepository.kt)):**
  - Enabled `isSpanIndexCacheEnabled` and `isSpanGroupIndexCacheEnabled` on the drawer `SpanSizeLookup` wrapper and coalesced `categorySyncObserver` callbacks.
  - Checked `!info.bitmap.isNullOrLowRes()` in search list rows and moved cache-miss icon rendering onto `MODEL_EXECUTOR` instead of the UI thread.
  - Replaced per-frame 36-dot trig/resource string lookups in `BatteryDotsView.onDraw()` with precomputed `COS_36`/`SIN_36` tables and cached status strings, and added `MediaSessionRepository.pause()`/`resume()` tied to `NothingLauncher.onStart()`/`onStop()`.

## [20] — Signature Editorial & Precision Line

### Added
- **Plus Jakarta Sans Typographic Architecture (`plus_jakarta_*.ttf`, [`plus_jakarta.xml`](app/src/main/res/font/plus_jakarta.xml)):** Bundled static Light, Regular, Medium, SemiBold, and Bold weights with tabular numerals across Home, Widgets, Drawer, Customize Studio, Today, StandBy, and Settings (`Space Mono` and chunky bitmap UI headers replaced across chrome).
- **Hairline Frosted Home Folders ([`NothingFolderIcon`](app/src/main/java/com/nothinglauncher/home/NothingFolderIcon.kt), [`folder_icon.xml`](app/src/main/res/layout/folder_icon.xml)):** Styled workspace folders via Launcher3's `folder_icon.xml` extension point to render translucent frosted Squircle/Circle wells framed by crisp `0.85dp` architectural hairline rims.
- **Edit-Mode Workspace Scale & Idle Vinyl Media Sleeve ([`NothingLauncher`](app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt), [`MediaWidget`](app/src/main/java/com/nothinglauncher/widgets/MediaWidget.kt)):** Opening Customize Studio smoothly scales workspace and dock to `0.94x` beneath blurred sheets; [`MediaWidget`](app/src/main/java/com/nothinglauncher/widgets/MediaWidget.kt) now keeps a sculpted vinyl cover sleeve visible when no active track artwork is playing and replaces stacked dot equalizers in [`MediaDotsView`](app/src/main/java/com/nothinglauncher/MediaDotsView.kt) with fluid rounded waveform pills.
- **Verification:** Added [`V20SignatureEditorialTest`](app/src/test/java/com/nothinglauncher/V20SignatureEditorialTest.kt) covering font loading, Alabaster card contrast, `NothingFolderIcon`, idle vinyl cover art, `WeatherDotsView`, and clean Settings/Today layouts.

### Changed
- **Surgical Dot-Matrix Boundaries & Architectural Hairlines:** Reserved tactile dot-matrix geometry strictly inside suitable instrument widgets (reintroducing a 36-dot dial gauge around clean tabular `%` in [`BatteryDotsView`](app/src/main/java/com/nothinglauncher/BatteryDotsView.kt), preserving dot-matrix numerals in [`BatteryCalendarWidget`](app/src/main/java/com/nothinglauncher/widgets/BatteryCalendarWidget.kt) beside a sleek weekday pill, micro-dot sky glyphs + Light temperature & shaded Bezier area curves in [`WeatherDotsView`](app/src/main/java/com/nothinglauncher/WeatherDotsView.kt), and tabular readout inside [`DotRingGaugeView`](app/src/main/java/com/nothinglauncher/DotRingGaugeView.kt)) while sharpening [`LiquidGlassDrawable`](app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt) and XML cards to crisp `0.75–0.85dp` hairlines and whisper-quiet backdrop calibration ([`DotGridDrawable`](app/src/main/java/com/nothinglauncher/DotGridDrawable.kt)).
- **Relic, Red-Dot & Filler Purge + Organized Controls:** Stripped decorative red-dot prefixes across widgets, settings sections, search bar, drawer categories, Today, and StandBy; replaced Nothing-clone terminology (`"Dock Space"`, `"Matrix Desk HUD"`, `"STUDIO 19"`, `"StandBy Dot Clock"`, `DotMatrixView` sheet/tablet headers) and multi-line explanatory filler subtitles across [`NothingSettingsActivity`](app/src/main/java/com/nothinglauncher/settings/NothingSettingsActivity.kt) and [`EssentialSpaceOverlay`](app/src/main/java/com/nothinglauncher/space/EssentialSpaceOverlay.kt); removed diagnostic hardware `Visual quality` UI controls and `-1` Today `Vitals` clutter.

### Fixed
- **Dark-Mode Alabaster Card & Sheet Bleed-Through ([`bg_tile_light.xml`](app/src/main/res/drawable/bg_tile_light.xml), [`LiquidGlassDrawable`](app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt), [`Sheets`](app/src/main/java/com/nothinglauncher/Sheets.kt)):** Restored `@color/paper` fill on `bg_tile_light.xml` so the **Alabaster** card in [`CustomizeSheet`](app/src/main/java/com/nothinglauncher/home/CustomizeSheet.kt) renders crisp ivory with high-contrast dark ink instead of dark mud, and raised frosted sheet opacity paired with `40dp` `FLAG_BLUR_BEHIND` so home icons never bleed through sheet typography.

## [19] — iOS-Grade Craft: Continuous Optical Blur, Floating Glass Dock & Editorial Purity

### Added
- **Frame-Coupled `RenderEffect` Optical Depth & Crystal Folders ([`NothingLauncher`](app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt), [`EssentialSpaceOverlay`](app/src/main/java/com/nothinglauncher/space/EssentialSpaceOverlay.kt), [`round_rect_folder.xml`](app/src/main/res/drawable/round_rect_folder.xml)):**
  - Overrode `onAllAppsTransition(progress)` (60/120 Hz) alongside `-1` Today Space drag progress, `CustomizeSheet` display, and `Folder`/`PopupContainerWithArrow` opens to apply tier-gated `API 31+ RenderEffect.createBlurEffect()` across `workspace` & `hotseat` with depth scaling.
  - Added `LiquidGlassDrawable.Style.DOCK` (`forDock()`), `getOutline(Outline)`, and press hotspot luminescence (`setHotspot` / `onStateChange`) backing a floating frosted glass dock capsule (`applyDockGlass()`) and `32dp` translucent squircle Folder popups.
- **Spring-Physics Switchgear & Cohesive Album-Art Media ([`NothingSwitch`](app/src/main/java/com/nothinglauncher/NothingSwitch.kt), [`SettingsUi`](app/src/main/java/com/nothinglauncher/SettingsUi.kt), [`MediaSessionRepository`](app/src/main/java/com/nothinglauncher/MediaSessionRepository.kt), [`MediaWidget`](app/src/main/java/com/nothinglauncher/widgets/MediaWidget.kt)):**
  - Replaced linear switches & static choice outlines with `SpringAnimation`-driven `50×28dp` capsule toggles, gliding segmented controls in `SettingsUi.choiceRow()`, and Sentence Case options.
  - Added downscaled `96×96` `artBitmap` + vibrant dominant `artAccentColor` extraction in [`MediaSessionRepository`](app/src/main/java/com/nothinglauncher/MediaSessionRepository.kt), rendering `52dp` squircle album art (`mediaCoverArt`) + subtle ambient color wash on `MediaWidget`.
- **Verification:** Added [`V19IosPolishTest`](app/src/test/java/com/nothinglauncher/V19IosPolishTest.kt) (`106/106` passing locally across all 13 non-Paparazzi suites) plus `ScreensTest` dock glass & `DotWaveIndexView` squircle loupe coverage.

### Changed
- **Visual Noise & Wireframe Purge Across Widgets, Drawer, `-1` Space & Preferences:** Replaced heavy `1dp` outlines with borderless `surface_frosted` planes (`LiquidGlassDrawable`, `bg_card`, `bg_pill`), converted `Text.Label` to calm `Space Grotesk Medium` (`11.5sp`, `textAllCaps=false`), removed the `LOCAL TIME` eyebrow, `liveDot`, and 60-dot seconds ruler from Editorial `ClockWidget` (`mode == 0`), harmonized `BatteryCalendarWidget` onto cohesive frosted glass (`defaultLight = false`), swapped `"DONE"`/`"LOG"` pills for compact `✓`/`+` toggles in `HabitMatrixWidget` (eliminating `"Deep w..."` truncation), upgraded `DotWaveIndexView` loupe to match `SQUIRCLE_EXP = 4.5f`, auto-hid empty `Notification Digest` cards in `EssentialSpaceOverlay`, removed leading zeros on `drawerCount`, and modernized `activity_settings.xml` (`Preferences`).

## [18] — Atelier Edition: Signature Overhaul, Optical Icon Engine & Liquid Crystal

### Added
- **Optical Icon Engine & Squircle Geometry ([`IconFactory`](app/src/main/java/com/nothinglauncher/IconFactory.kt), [`NothingIconLogic`](app/src/main/java/com/nothinglauncher/icons/NothingIconLogic.kt), [`NothingPrefs`](app/src/main/java/com/nothinglauncher/NothingPrefs.kt)):**
  - Rewrote adaptive/legacy icon pipeline around a precomputed 72-point superellipse contour (`IconShape.SQUIRCLE` default, with `IconShape.CIRCLE` toggle across Customize Studio, Settings, `SetupCodec`, and JSON backup `"version": 18`).
  - Removed Launcher3's `IconNormalizer` double-shrink path in `NothingIconLogic` so icons render crisp at 1:1 resolution and respect `IconStyle` even when Android `THEMED_ICONS` is off.
  - Upgraded `computeDuotoneStencilPixels()` and `computeDotTiersFromPixels()` with tight opaque bounding-box perimeter sampling, 3D redmean chromatic distance + neighbor edge contrast, and opaque-card detection (`isLegacyCardOpaque`) for `IconStyle.COLOR` ("Pure"), `MONO` ("Ink"), `GLASS`, and `DOTS` ("Matrix").
- **Editorial Typographic Clock & Ambient `SILK` Canvas ([`EditorialClockView`](app/src/main/java/com/nothinglauncher/EditorialClockView.kt), [`ClockWidget`](app/src/main/java/com/nothinglauncher/widgets/ClockWidget.kt), [`DotGridDrawable`](app/src/main/java/com/nothinglauncher/DotGridDrawable.kt)):**
  - Added [`EditorialClockView`](app/src/main/java/com/nothinglauncher/EditorialClockView.kt) as `clockFaceMode == 0` default (`0 -> 4 (LED Matrix) -> 1 (Analog) -> 2 (Word) -> 3 (World)`), paired with [`DeskHudActivity`](app/src/main/java/com/nothinglauncher/DeskHudActivity.kt), [`NothingDreamService`](app/src/main/java/com/nothinglauncher/NothingDreamService.kt), and [`BentoStackWidget`](app/src/main/java/com/nothinglauncher/widgets/BentoStackWidget.kt).
  - Added `Background.SILK` graded canvas and `AccentTheme` Noir Obsidian (`#060608`) / Warm Alabaster (`#F5F4F0`) tokens.
- **Verification:** Added [`V18AtelierAndIconsTest`](app/src/test/java/com/nothinglauncher/V18AtelierAndIconsTest.kt) (`101/101` passing locally across all 12 non-Paparazzi suites) and updated `ScreensTest` coverage for `EditorialClockView`, `DotWaveIndexView`, and `CustomizeSheet`.

### Changed
- **Eliminated Stock `AlertDialog` Seams & Corner Sheen Protrusion ([`LiquidGlassDrawable`](app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt), [`Sheets`](app/src/main/java/com/nothinglauncher/Sheets.kt), [`NothingShortcuts`](app/src/main/java/com/nothinglauncher/home/NothingShortcuts.kt), [`SetupBackupManager`](app/src/main/java/com/nothinglauncher/SetupBackupManager.kt)):** Replaced remaining system dialogs (Rename App, Accessibility Lock, Backup Export/Import confirmations) with edge-to-edge open-bottom `LiquidGlassDrawable` sheets, clipped `sheenRect` strictly inside `shapePath`, and added selection accent rim strokes.
- **Home, Drawer, `-1` Space & Studio Polish ([`CustomizeSheet`](app/src/main/java/com/nothinglauncher/home/CustomizeSheet.kt), [`LauncherEntryActivity`](app/src/main/java/com/nothinglauncher/LauncherEntryActivity.kt), [`NothingAllAppsContainerView`](app/src/main/java/com/nothinglauncher/drawer/NothingAllAppsContainerView.kt), [`BatteryDotsView`](app/src/main/java/com/nothinglauncher/BatteryDotsView.kt), [`WeatherDotsView`](app/src/main/java/com/nothinglauncher/WeatherDotsView.kt), [`HabitMatrixWidget`](app/src/main/java/com/nothinglauncher/widgets/HabitMatrixWidget.kt)):** Fixed `DotWaveIndexView` layout params (`RelativeLayout.ALIGN_PARENT_END`) while hiding stock fast scroller overlap, rendered 4 real `IconFactory` preview icons in `LauncherEntryActivity`, gave `BatteryDotsView` a 260° sweep arc + `WeatherDotsView` right-axis clearance + clean Cubic Bezier sparkline, softened `HabitMatrixWidget` headers (`5d`), and refreshed Drawer headers/rows + `-1` Space timer/checklist cards.

## [17] — Quiet Luxury, Subtle Liquid Glass & Portable Setup Sharing

### Added
- **Quiet Luxury & Subtle Liquid Glass Engine ([`LiquidGlassDrawable`](app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt), [`AccentTheme`](app/src/main/java/com/nothinglauncher/AccentTheme.kt), [`HotseatSearchPill`](app/src/main/java/com/nothinglauncher/home/HotseatSearchPill.kt), [`Sheets`](app/src/main/java/com/nothinglauncher/Sheets.kt)):**
  - Added allocation-free [`LiquidGlassDrawable`](app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt) (`Card`, `Pill`, `Sheet`, `Icon` variants) combining smoked translucency, soft top catchlight sheen, and a directional `1dp` specular rim stroke across Android 8–17 (coordinating with API 31+ `FLAG_BLUR_BEHIND` backdrop blur on `Sheets`).
  - Added `SurfacePreset.LIQUID` and `AccentTheme.Palette.DYNAMIC` (extracting wallpaper vibrant hue via `WallpaperManager.getWallpaperColors` on API 27+ with Signal Red fallback).
- **Decluttered 4-Section Home Studio & `"Choose your look"` Hub ([`CustomizeSheet`](app/src/main/java/com/nothinglauncher/home/CustomizeSheet.kt), [`LauncherEntryActivity`](app/src/main/java/com/nothinglauncher/LauncherEntryActivity.kt)):**
  - Redesigned Customize into 4 clean sections: visual Look cards (`Obsidian`, `Paper`, `Monolith`, `Liquid`), crisp `Icons` (`Mono`, `Dots`, `Glass`, `Color`) + `Canvas` (`Grid`, `Pure`, `Photo`) strips, inline Accent swatch strip, and `Wallpaper · Widgets · Share · Settings` tiles — removing `launcher.recreate()` flashes on surface edits via `AccentTheme.notifyThemeChanged()`.
  - Rebuilt `LauncherEntryActivity` around a live Home preview card, look presets, `nothing://setup` deep-link handling, and high-contrast capability badges (`pill_active_text`), alongside adding missing `ACCESS_COARSE_LOCATION` + `LocationManager`/`Geocoder` resolution in [`WeatherRepository`](app/src/main/java/com/nothinglauncher/WeatherRepository.kt).
- **Duotone Stencil & Glass Icon Engine, Per-App Picker & Home Layout Lock ([`IconFactory`](app/src/main/java/com/nothinglauncher/IconFactory.kt), [`NothingShortcuts`](app/src/main/java/com/nothinglauncher/home/NothingShortcuts.kt), [`NothingLauncher`](app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt), [`NothingPrefs`](app/src/main/java/com/nothinglauncher/NothingPrefs.kt)):**
  - Replaced flat washed-out grey fallback in `MONO` with reusable per-thread contrast-polarity duotone stencil extraction (`computeDuotoneStencilPixels()`), added `IconStyle.GLASS`, added **Change icon** long-press shortcut + sheet browsing built-in symbols & active icon packs (`customAppIcons`), and added `lockHomeLayout` drag protection in `NothingLauncher.initDragController()`.
- **Calm `-1` Morning Space Checklists, Dot-Wave A–Z Drawer & 2 Serene Widgets ([`EssentialSpaceOverlay`](app/src/main/java/com/nothinglauncher/space/EssentialSpaceOverlay.kt), [`DotWaveIndexView`](app/src/main/java/com/nothinglauncher/drawer/DotWaveIndexView.kt), [`BentoStackWidget`](app/src/main/java/com/nothinglauncher/widgets/BentoStackWidget.kt), [`YearDotsWidget`](app/src/main/java/com/nothinglauncher/widgets/YearDotsWidget.kt)):**
  - Calmed phone `-1` Space (`essential_space_overlay.xml`) with interactive dot-checklist lines (`toggleChecklistLine()`) and clean greeting/focus/digest typography; simplified drawer header/rows and added right-edge `DotWaveIndexView` A–Z thumb wave in `List` & `Grid` modes.
  - Appended `BentoStackWidget` (`#13`, swipeable 5-card Clock/Weather/Battery/Focus/Year stack) and `YearDotsWidget` (`#14`, 365/366-dot year matrix) to `R.array.custom_widget_providers` (`nt_config.xml`) and `WIDGET_SURFACE_KEYS` (`16` keys).
- **Museum Setup Poster, Zero-Bloat `NT2:` QR Sharing & Deep-Link Preview ([`QrMatrixEncoder`](app/src/main/java/com/nothinglauncher/share/QrMatrixEncoder.kt), [`SetupCodec`](app/src/main/java/com/nothinglauncher/share/SetupCodec.kt), [`SetupPosterRenderer`](app/src/main/java/com/nothinglauncher/share/SetupPosterRenderer.kt), [`ShareSetupSheet`](app/src/main/java/com/nothinglauncher/share/ShareSetupSheet.kt), [`SetupBackupManager`](app/src/main/java/com/nothinglauncher/SetupBackupManager.kt)):**
  - Added pure-Kotlin QR encoder (Byte mode, ECC-M Versions 1–10) + Deflate `NT2:` aesthetic codec (`nothing://setup?c=...`) + `1080×1350` PNG poster generator with `FileProvider` sharing and before/after visual import preview — strictly aesthetic-only with zero Hidden Vault or private-note leakage.
- **Verification & Artifacts:** Added [`V17PolishAndShareTest`](app/src/test/java/com/nothinglauncher/V17PolishAndShareTest.kt) (94/94 passing across all 11 non-Paparazzi suites) and measured release artifacts (`app-release.apk` `3,233,702` B, `classes.dex` `3,231,032` B + `classes2.dex` `1,336` B, `resources.arsc` `823,056` B).

### Changed
- Softened `CommandEngine` UI badges via `displayBadge()` and added `today + Xd` date-offset queries plus instant `AccentTheme.notifyThemeChanged()` updates on theme commands.
- Updated `ScreensTest.customizeSheet()` and `ScreensTest.settings()` to exercise the decluttered sheet swatches and 4 icon styles.

## [16] — UI, UX & Inner-Layer Telemetry Studio

### Added
- **Live Interactive Home Studio ([`CustomizeSheet`](app/src/main/java/com/nothinglauncher/home/CustomizeSheet.kt), `sheet_customize.xml`, [`NothingLauncher`](app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt)):**
  - Transformed long-press Customize into an instant Home Studio with inline segmented strips for **Icon Aesthetic (`MONO` · `DOTS` · `COLOR` via `NothingIconLogic.applyStyle()`)** and **Backdrop (`DOTS` · `BLACK` · `WALL`)**, live home toggles (`Sec`, `Labels`, `Focus`), direct **Surfaces Studio** entry, and in-place `DOTS` ↔ `BLACK` backdrop switching (`refreshBackdropPublic()`) alongside `AccentTheme` change listeners.
- **Supersampled `3×3` Icon Engine ([`IconFactory`](app/src/main/java/com/nothinglauncher/IconFactory.kt)) & DSP Soundscape Telemetry ([`FocusSoundEngine`](app/src/main/java/com/nothinglauncher/FocusSoundEngine.kt)):**
  - Replaced single-pixel `13×13` dot sampling in `renderDotGlyph()` with a **3× supersampled `39×39` (`DOT_HI`) thread-local `dotProbe` + 3×3 box filter** (`computeDotTiersFromPixels()`) outputting 4-tier LED luminosity (`0..3`) with automatic transparent-silhouette fallback and zero per-icon allocations.
  - Added thread-safe master gain control (`setMasterGain()`, `cycleGain()` cycling `0.35 / 0.70 / 1.00`, persisted in `soundscapeGain`) and real-time 3-band spectral telemetry (`bandLow`, `bandMid`, `bandHigh`) post-`fillBuffer()` (preserving exact `fillBuffer` == `synthesizeSample` bit-parity across both audio and headless JVM environments).
- **4-Pattern Matrix Desk Studio & Focus Preset Bar ([`GlyphMatrixCanvasView`](app/src/main/java/com/nothinglauncher/GlyphMatrixCanvasView.kt), [`DeskHudActivity`](app/src/main/java/com/nothinglauncher/DeskHudActivity.kt), [`FocusTimerRepository`](app/src/main/java/com/nothinglauncher/FocusTimerRepository.kt)):**
  - Added 4 allocation-free procedural visualizer patterns (`REACTOR`, `BREATHE` 4-4-6 physiological coherence cadence with live `INHALE SLOWLY` / `HOLD STEADY` / `EXHALE SLOWLY` cues, `SPECTRUM` 16-column audio-reactive EQ driven by `FocusSoundEngine` spectral bands, and `RADAR` sweep beam with precomputed `latticeAngle` decay), persisted in `deskGlyphPattern`, plus `LVL X%` gain pill (`deskGlyphGainPill`) and 1-tap `5M / 15M / 25M / 45M` Pomodoro preset bar (`deskFocusPresetRow`, `FocusTimerRepository.setPresetMinutes()`) in Focus stage across phone and tablet layouts.
- **Rich Weather Telemetry & Custom Dot View Polish ([`WeatherRepository`](app/src/main/java/com/nothinglauncher/WeatherRepository.kt), [`WeatherDotsView`](app/src/main/java/com/nothinglauncher/WeatherDotsView.kt), [`WeatherWidget`](app/src/main/java/com/nothinglauncher/widgets/WeatherWidget.kt), [`DotMatrixView`](app/src/main/java/com/nothinglauncher/DotMatrixView.kt), [`BatteryDotsView`](app/src/main/java/com/nothinglauncher/BatteryDotsView.kt), [`HabitMatrixWidget`](app/src/main/java/com/nothinglauncher/widgets/HabitMatrixWidget.kt)):**
  - Extended `Weather` (`feelsLike`, `humidity`, `uvIndex`) with Open-Meteo `current=` fetch and backward-compatible JSON cache serialization/parsing; tapping `WeatherWidget` cycles `cycleDetailMode()` (`Overview H/L + Wind` → `Feels / Humidity / UV` → `12H Peak + Rain %`); upgraded `drawSparkline()` with min/max temp bounds, current-hour accent halo, and richer solar/moon/thunder/rain dot glyphs.
  - Added PCB corner registration pips + `animateText()` on `DotMatrixView`, inner cardinal dial pips + charging halo on `BatteryDotsView`, and persisted `habitBestStreak` (`XD · BEST XD`) + completion halo/micro-bounce on `HabitMatrixWidget`/`HabitPegboardView`.
- **Smart Search Color Swatches, Collapsible Drawer Buckets, Setup Readiness Meter & App Stack Filter ([`CommandEngine`](app/src/main/java/com/nothinglauncher/search/CommandEngine.kt), [`NothingSearchAdapterProvider`](app/src/main/java/com/nothinglauncher/drawer/NothingSearchAdapterProvider.kt), [`NothingAllAppsContainerView`](app/src/main/java/com/nothinglauncher/drawer/NothingAllAppsContainerView.kt), [`LauncherEntryActivity`](app/src/main/java/com/nothinglauncher/LauncherEntryActivity.kt), [`SmartFolderWidget`](app/src/main/java/com/nothinglauncher/widgets/SmartFolderWidget.kt)):**
  - Upgraded `CommandEngine` with leading `=` math expressions, scientific `ExprParser` functions (`sqrt`, `abs`, `sin`, `cos`, `tan`, `log`, `ln`, `floor`, `ceil`, `pi`, `e`), relative `+X%`/`-X%` arithmetic, Speed/Volume/Area/Energy/Time/Angle conversions, `evalColorInt()` live color swatches (`cmdColorSwatch` in `item_search_command.xml`), and quick commands (`habit`, `cockpit`, `glyph`/`matrix`, `dream`, `clear note`).
  - Added tap-to-collapse/expand category headers (`toggleCategory()`, `catChevron`) in Smart Drawer `CATS` mode, live **System Readiness** `DotBarView` (`7` capability dots) + inline accent swatches + preset signature indicators in Setup Hub, and instant filter search (`nt_folder_search_hint`) inside App Stack picker.
- **Allocation-Free Segmented Dot Telemetry (`DotBarView`), Daily Focus Stats, Batch Surface Presets & Native Sheets:** Added [`DotBarView`](app/src/main/java/com/nothinglauncher/DotBarView.kt) Storage/RAM bars and chronological relative Digest timestamps in Dock Space, daily Pomodoro session counters + `focusAutoSound`, 5 batch surface presets across all 14 elements (`"toggles"` included), `VitalsWidget` 4-step battery telemetry + 3-step ringer cycle, and [`Sheets.showChoice`](app/src/main/java/com/nothinglauncher/Sheets.kt).
- **Tests & Docs:** Added [`V16UpscaleTest`](app/src/test/java/com/nothinglauncher/V16UpscaleTest.kt) (7 tests) and [`V16DeepStudioTest`](app/src/test/java/com/nothinglauncher/V16DeepStudioTest.kt) (10 tests — 87/87 non-Paparazzi Robolectric/unit tests passing across all 10 suites), archived v15.6 docs, expanded [`baseline-prof.txt`](app/src/main/baseline-prof.txt) (`4,237` B -> `assets/dexopt/baseline.prof` `2,172` B), and measured release artifacts (`app-release.apk` `3,187,025` B, `classes.dex` `3,167,844` B + `classes2.dex` `1,336` B, `resources.arsc` `817,560` B).

### Changed
- **Version 16 Studio Identity & Live Propagation:** Set `versionName` `"16"`, setup schema v16 (`not-a-thing-v16-setup.json`), **STUDIO 16**, **NOT A THING 16**, **Telemetry v16**, and unified in-place theme/backdrop listeners across Home, Customize Studio, Drawer, Settings, and Desk HUD (`NothingPrefs` fields: `deskGlyphPattern`, `soundscapeGain`, `habitBestStreak`, `focusAutoSound`, `focusSessions*`).

## [15.6] — Security Hardening, Encrypted Backup Locks & App Bundle Size Reduction

### Security
- **Locked Backup Export & Accepting/Importing Data ([`DeviceAuthGate`](app/src/main/java/com/nothinglauncher/security/DeviceAuthGate.kt), [`BackupCrypto`](app/src/main/java/com/nothinglauncher/security/BackupCrypto.kt), [`SetupBackupManager`](app/src/main/java/com/nothinglauncher/SetupBackupManager.kt)):**
  - **Authentication Gate & Single-Use Grants:** Launching either **Export JSON** or **Import JSON** now authenticates first via `DeviceAuthGate` (BiometricPrompt on API 29+ with confirm-credential fallback on OEM errors, or `VaultAuthActivity` on API 26–28) and mints a single-use, time-bounded action token (`120 s` TTL). Forged, replayed, or unauthenticated `onActivityResult` callbacks fail closed without exporting or altering data.
  - **Hidden Apps Stripped from Cleartext Export:** Standard JSON exports (`NothingPrefs.exportToJson()`) completely strip `hiddenPackages`, custom labels for hidden apps, hidden `maxAppComponent`, and hidden `quickFolderApps` entries. Including Hidden Vault in an export requires choosing **Encrypted backup** and setting a 6+ char passphrase derived with `PBKDF2WithHmacSHA256` (`120,000` iterations, 16-byte salt) and encrypted with `AES-256-GCM`.
  - **Accepting-Data Confirmation & Atomic Verification:** `SetupBackupManager` inspects backups safely via a bounded `512 KB` stream reader and presents a `FLAG_SECURE` confirmation dialog summarizing schema version and Hidden Vault impact (plus passphrase decryption prompt if `"encryptedVault"` is present) before applying anything. `NothingPrefs.importBackup()` decrypts and validates schema (`version` `1..1000`) atomically before mutating any pref, ignores untrusted cleartext `hiddenPackages` so imports cannot wipe/unhide the vault, and preserves existing hidden apps & labels untouched.
- **Hidden Vault Bypass & Leak Closure:**
  - Removed AOSP `SecondaryDisplayLauncher` (which used stock `ActivityAllAppsContainerView` and exposed hidden apps on secondary displays) and unused `TestInformationProvider` from `AndroidManifest.xml`.
  - Disabled Android Auto Backup & device transfer (`android:allowBackup="false"`, `nt_backup_rules.xml`, `nt_data_extraction_rules.xml` excluding all `sharedpref`, `database`, and `file` domains) and upgraded `READ_SETTINGS`/`WRITE_SETTINGS` permissions from deprecated `signatureOrSystem` to `signature`.
  - Enabled `FLAG_SECURE` on `HiddenVaultSheet`, `VaultAuthActivity`, and Backup Export/Import dialogs; masked exact hidden-app count in `NothingSettingsActivity`; automatically purged hidden packages from `recentComponents`, `quickFolderApps`, and `maxAppComponent` on hide and ignored launches in `NothingPrefs.recordAppLaunch()`.
  - Filtered hidden packages out of `NotificationDigestRepository.summarize()` and `MediaSessionRepository` (home card, `-1` Space, widgets, and Dream StandBy).
- **Crypto, Input & Media Hardening:**
  - Replaced `kotlin.random.Random` with `java.security.SecureRandom` for `CommandEngine` password/RNG utilities, guaranteed all character classes in generated passwords, marked copied passwords with `ClipDescription.EXTRA_IS_SENSITIVE` (API 33+), and masked clipboard toast text.
  - Fixed `VaultAuthActivity` rotation/config-change duplicate credential launches (`savedInstanceState` + manifest `configChanges`), added `XmlPullParser` DOCTYPE suppression and entry caps (`8,192`) in `IconPackManager`, and synchronized `VoiceMemoRepository` recorder/player lifecycles with `MediaRecorder` leak cleanup and `voice_memos/` path validation on delete.
- **Tests:** Updated [`V13FeaturesTest`](app/src/test/java/com/nothinglauncher/V13FeaturesTest.kt), [`V14_1AuditFixesTest`](app/src/test/java/com/nothinglauncher/V14_1AuditFixesTest.kt), [`V15FeaturesTest`](app/src/test/java/com/nothinglauncher/V15FeaturesTest.kt), and added [`V15_6SecurityAndBundleTest`](app/src/test/java/com/nothinglauncher/V15_6SecurityAndBundleTest.kt).

### Changed
- **App Bundle & APK Size Reduction:**
  - Replaced broad `-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }` with `-keepclassmembers` on surviving classes only, enabled `android.r8.optimizedResourceShrinking=true`, removed unused `androidx.cardview` dependency, switched `androidx.slice:slice-view` to `androidx.slice:slice-core`, added `resourceConfigurations += ['en']` matching the English-only app string table, and excluded root `kotlin/*.kotlin_builtins` + `META-INF/*.version` metadata in `app/build.gradle`.
  - **Measured release reduction (v15.5 → v15.6):** `app-release.apk` `5,014,407` B → `3,159,669` B (**-1.85 MB / -37.0%**; `resources.arsc` `2,469.6 KB` → `794.6 KB`, DEX methods `22,384` → `19,137`); `app-release.aab` `5,519,641` B → `4,735,571` B (**-784 KB / -14.2%** total bundle; `base/resources.pb` `762.6 KB` → `241.9 KB` compressed, `-68.3%`).
- **Version 15.6 Identity:** Bumped `versionName` to `"15.6"`, backup filename to `not-a-thing-v15.6-setup.json`, **STUDIO 15.6**, `NOT A THING 15.6`, and `Telemetry v15.6`.

## [15.5] — Deep Performance, Allocation, Memory, IPC & Binary Size Overhaul

### Added
- **ART Baseline Profile (`app/src/main/baseline-prof.txt`):** Added targeted startup (`NothingApplication`, `NothingLauncher`, `NothingPrefs`, `DotMatrix*`, `IconFactory`, Launcher3 core `Launcher`/`Workspace`/`CellLayout`/`LoaderTask`) and hot `onDraw`/`onMeasure` rules so ART compiles launch, draw, overlay, and scroll paths AOT across Android devices (`assets/dexopt/baseline.prof` `2,028` B -> `2,160` B; `baseline.profm` `215` B -> `275` B).
- **Tests:** Added [`V15_5OptimizationTest.kt`](app/src/test/java/com/nothinglauncher/V15_5OptimizationTest.kt) (8 tests) verifying `NothingPrefs` cached collection hits/invalidations, `WeatherRepository.cached()` parsed snapshot reuse, bit-for-bit parity of zero-allocation `FocusSoundEngine.fillBuffer()` vs `synthesizeSample()`, all `CommandEngine.scoreApp()` fuzzy/acronym tiers, `IconFactory` cache hits + `TRIM_MEMORY_RUNNING_LOW` eviction, precomputed custom view rendering (`GRAVITY`/`LIFE`/`SNAKE`, `AnalogDotClockView`, `DotRingGaugeView`, `BatteryDotsView`, `WeatherDotsView`, `MediaDotsView`, `SecondsTickerView`, `HabitPegboardView`, `GlyphMatrixCanvasView`), and `HardwareControlRepository.readVitals()` TTL caching.
- **v15 Docs Archive:** Preserved v15 release notes, architecture, and feature catalog under [`docs/archive/`](docs/archive/README.md) (`RELEASE_V15.md`, `ARCHITECTURE.v15.md`, `FEATURES.v15.md`).

### Changed
- **Version 15.5 Identity:** Bumped `versionName` to `"15.5"` (`app/build.gradle`), setup backup filename (`not-a-thing-v15.5-setup.json`), Setup Hub (`NOT A THING 15.5`), Preset label (`Telemetry v15.5`), and Settings **Studio 15.5** hero (`NothingSettingsActivity`, updated `V15FeaturesTest`).
- **In-Memory Caching Across Prefs & Repositories:**
  - `NothingPrefs`: Added `ParsedCache` snapshots for `habitDates`, `hiddenPackages`, `customAppLabels`, `recentComponents`, `quickFolderApps`, and `allWidgetSurfaces()` so repeated UI binds/draws do zero repeat JSON parsing; optimized `recordAppLaunch()` to short-circuit when already at index 0.
  - `WeatherRepository`: Cached parsed `Weather` snapshot by raw JSON string so repeat widget/overlay/Dream binds avoid `JSONObject` allocation.
  - `HardwareControlRepository`: Added context-scoped monotonic TTL caching (`5s` vitals, `45s` `UsageStatsManager` screen time, `30s` calendar events) and synchronized midnight `Calendar` reuse.
  - `NotificationDigestRepository`: Hoisted precompiled `WHITESPACE_RE` and added bounded per-package app-label caching with `trimCaches()`.
- **Icon Pipeline & Memory Coordination (`IconFactory`, `IconPackManager`, `NothingApplication`):**
  - Eliminated per-icon temporary `Bitmap`, `Paint`, `Path`, `IntArray`, and `ColorMatrix` allocations via `ThreadLocal<ThreadScratch>` buffers, shared immutable `ColorFilter` singletons, and precomputed 13×13 `DOT_MASK_13`.
  - Added `IconFactory.configureForTier()` (`maxMemory / 20` on `LITE` vs `maxMemory / 12` elsewhere), tiered `trimMemory(level)`, and `IconFactory.getCached()` fast-paths used by `NothingSearchAdapterProvider` and `DrawerHeader` before triggering `IconPackManager` / `PackageManager` IPC.
  - Replaced `XmlPullParserFactory.newInstance()` with `android.util.Xml.newPullParser()` and cached pack `Resources` in `IconPackManager`; expanded `NothingApplication.onTrimMemory()` to evict `AppCategorizer`, `IconPackManager`, `NotificationDigestRepository`, and `HardwareControlRepository` caches under pressure.
- **Zero-Allocation Custom Views, Physics & Audio (`onDraw` & DSP):**
  - Precomputed trigonometry lookup tables and view-dimension geometry caches in `AnalogDotClockView`, `DotRingGaugeView` (plus cached `breakText` subtitle), `BatteryDotsView`, `WeatherDotsView` (plus cached `breakText` fits & allocation-free 12h sparkline), `MediaDotsView` (plus LCG step), `GlyphMatrixCanvasView` (eliminating per-frame lattice `hypot` & ring `Math.toRadians` calls), `HabitPegboardView` (28-day cached boolean mask), `DotMatrixView` (flat `BooleanArray` accent mask & single-line fast path), `DotMatrixClockView` & `SecondsTickerView` (reused `Calendar`), `DotGridDrawable` (quantized ripple updates + shared tile `Paint`), `KineticMatrixView` (`snakeDrawFlags` `ByteArray(160)` eliminating 160 `Pair` allocations/frame, cached display rotation, squared-distance collision cull before `sqrt`, unrolled toroidal Life neighbor count).
  - Replaced per-sample `Pair<Float, Float>` boxing in `FocusSoundEngine` streaming loop with inline primitive `fillBuffer()`.
- **UI Smoothness, Search & Touch Paths:**
  - `NothingLauncher`: Reused `IntArray(2)`/`Rect` in `HomeGestureController.hitContains()` and cached `DrawerHeader`/`HotseatSearchPill` lookups.
  - `EssentialSpaceOverlay`: Halted background dynamic counter tickers when neither timer nor recording is active, enabled temporary `LAYER_TYPE_HARDWARE` during open/close slide/settle transitions, and fingerprinted Notification Digest snapshots before rebuilding views.
  - `NothingAllAppsContainerView` & `NothingSearchAdapterProvider` & `DrawerHeader`: Cached ViewHolder references via `R.id.nt_view_holder_tag`, reused click listeners, enabled `isSpanGroupIndexCacheEnabled` with proper invalidation, replaced `distinctBy`/`groupBy` `Pair` churn with `ComponentKey`/`EnumMap`, and cached `DrawerHeader` visible count & recents signature.
  - `CommandEngine` & `NothingSearchAlgorithm`: Replaced thread-unsafe `DecimalFormat` with `ThreadLocal`, cached timezone lookup map & `SimpleDateFormat`, moved unit conversion tables to static maps, rewrote `scoreApp()` as zero-allocation character scanning, and used bounded top-K insertion in `NothingSearchAlgorithm`.
  - Cached reflection `Field` lookups in `NothingWidget` and `DrawerSearchBox`, and cached `SimpleDateFormat`/`Calendar` + view refs + timer signature checks in `DeskHudActivity` and `NothingDreamService`.
- **Release R8, Resource Shrinking & Packaging (`app/build.gradle`, `app/proguard-rules.pro`):**
  - Enabled `shrinkResources true` and obfuscated internal `com.nothinglauncher.**` helpers while preserving every `NothingWidget`, `NothingIconLogic`, `ResourceBasedOverride`, and `AppsSearchContainerLayout.mSearchBarController` contract; stripped release `Log.v`/`d`/`i` calls and excluded non-runtime `.proto`, `kotlin_builtins`, `DebugProbesKt.bin`, and `kotlin-tooling-metadata.json` metadata.
  - Measured release output vs v15: `app-release.apk` reduced `5,099,967` B -> `5,014,407` B (`-85,560` B), `com` DEX payload reduced `1,412,066` B -> `1,314,016` B (`-98,050` B), raw `res/` reduced `1,594,107` B -> `1,529,928` B; all 13 custom widgets (`CustomWidgetPlugin` supertype + `(Context)` constructor), `NothingIconLogic` (`ResourceBasedOverride`), `mSearchBarController`, and 0 undesugared methods verified on shipped DEX via `dexdump`.

## [15] — Work-Tab Isolation, Live Cross-Surface Sync, World Clock & Studio UX Polish

### Added
- **Hardware Accent Swatch Strip (`AccentTheme.populateSwatchStrip`, `CustomizeSheet`, `SettingsUi.accentSwatchRow`):** Replaced the modal Accent dialog in Settings and added an inline 5-dot hardware phosphor swatch strip directly inside the Home long-press `CustomizeSheet`, supporting instant live Home preview and in-place Settings section-dot re-tinting without Activity recreate flicker.
- **Setup Hub Backup Symmetry & Backdrop (`LauncherEntryActivity`):** Added explicit **Import JSON** action alongside Export JSON, active-preset auto-detection on launch/resume, light/dark status-bar & navigation-bar contrast (`Theme.NothingLauncher.Entry`), and live `DotGridDrawable` backdrop.
- **Self-Explainable Vault & Structured Desk Note:** Added 1-tap **UNHIDE** pills and renamed-app custom labels to `HiddenVaultSheet`, structured Focus Note header cards (`deskNoteDot` + `EDIT` affordance) in `DeskHudActivity` phone/tablet layouts, crisp hairline borders on `bg_search_pill`, pill count badges + hairline rules on drawer category headers (`item_drawer_category`), pill A–Z tags in minimal list rows (`item_drawer_list_app`), cardinal bezel ticks on `GlyphMatrixCanvasView`, and refined peak/sparkline spacing across `MediaDotsView` and `WeatherDotsView`.
- **Tests:** Added [`V15FeaturesTest.kt`](app/src/test/java/com/nothinglauncher/V15FeaturesTest.kt) covering Work-profile vs Search adapter role detection, World Clock `DotMatrixClockView` timezone rendering, 3-digit >99m focus timers, `FocusTimerWidget` visibility pausing, `SmartFolderWidget` Vault filtering, `LauncherEntryActivity` day/night theme attributes, `CustomizeSheet` inline swatch bar, `NothingPrefs` v15 round-trip & soundscape bounds, and live `NothingLauncher` preference listeners.

### Changed
- Bumped `versionName` to `"15"` (`app/build.gradle`), export version/filename (`not-a-thing-v15-setup.json`), Setup Hub hero (`NOT A THING 15`), and Settings **Studio 15** live preview card.
- Consolidated shared visibility-gated widget hosting into `NothingWidget.LifecycleFrameLayout` (reused by `FocusTimerWidget` and `CompassStepWidget`).
- Updated `FocusSoundEngine` to modern API 26+ `AudioTrack.Builder()` with explicit `STATE_INITIALIZED` verification.

### Fixed
- **Work-Profile Drawer Misclassification & Hidden Filtering (`NothingAllAppsContainerView`, `NothingSearchAdapterProvider`, `DrawerHeader`):** Fixed `createAdapter()` mistakenly flagging the Work-profile adapter (`MAIN` vs `WORK` vs `SEARCH`) as a Search adapter, extended `applyHiddenFilter()` and `CATEGORIES` grouping to Work apps, resolved active `AllAppsRecyclerView.apps` safely during `onBindView`, applied `customAppLabels` and `IconPackManager` icons in Minimal List rows, and scoped `IconFactory` cache keys to icon style, pack, and night mode across Drawer List, Recent Apps (`DrawerHeader`), and `SmartFolderWidget`.
- **World Clock Display (`DotMatrixClockView`, `ClockWidget`, `DeskHudActivity`, `NothingDreamService`):** Added `timeZone` support to `DotMatrixClockView` so World Clock mode (`clockFaceMode == 3`) displays actual remote city time and date in the main dot-matrix clock with local time shown in the corner header pill; also gated `ClockWidget.word.glow` and `NothingDreamService` `glow` strictly on `VisualTier.effects().dotGlow`, and cached `ACTION_BATTERY_CHANGED` broadcasts in `NothingDreamService`.
- **Live Cross-Surface Sync & Background Power (`NothingLauncher`, `EssentialSpaceOverlay`, Widgets):** Added `OnSharedPreferenceChangeListener` in `NothingLauncher`, `WeatherWidget`, `MediaWidget`, `BatteryCalendarWidget`, `CompassStepWidget`, `FocusTimerWidget`, and `SmartFolderWidget` so toggling Focus Mode, Caffeine, Accent Palette, Hide Labels, Search Pill, Drawer Mode, or Widget Surfaces updates immediately across Home and Drawer; refreshed full overlay UI + `DotGridDrawable` on `-1` Dock Space Focus toggles and respected `Background.BLACK`; fixed `NothingSettingsActivity` icon-style highlight syncing via `NothingIconLogic.currentStyle()`; filtered Vault-hidden apps from `SmartFolderWidget` default resolution and picker; lifted the 99-minute display cap in `FocusTimerRepository`; added user toast feedback in `CommandEngine` (`focus`, `caffeine`) and `Intents.expandNotifications()`; and guarded `NothingLauncher.HomeGestureController` against active drags and double-tap event pass-through.
- **Kinetic Matrix Widget All 3 Modes (`KineticMatrixView`, `KineticMatrixWidget`, `VisualTier`):** Fixed all three modes (`GRAVITY`, `LIFE`, `SNAKE`) losing touches to the launcher widget host or freezing under Battery Saver / Reduced Motion: walked host ancestors with `requestDisallowInterceptTouchEvent(true)` + `cancelLongPress()`, declared `canScrollVertically`/`canScrollHorizontally` so downward drags aren't stolen as workspace gestures, decoupled active widget simulation from `ValueAnimator` motion scaling while keeping unit-test determinism via `VisualTier.isTestOverrideActive()`, added full-grid touch attract + drag impulse + rotation-remapped accelerometer + ambient sway in `GRAVITY`, added drag-painting + composition pause + stagnation/oscillator auto-reseed in `LIFE`, and added aspect-normalized edge taps + swipe steering + Game Over dim/accent visual & restart prompt in `SNAKE`.

## [14.1] — Security Hardening, Key Rotation, Brand Cleanup & Deep Bug Fixes

### Security
- **Release Signing Key Rotation & Secret Storage:** Generated a fresh 4096-bit RSA release keystore (`notathing-release`, SHA-256 `9F:53:42:FE:6B:3A:C5:96:18:D7:DF:13:AC:3E:14:1F:03:7A:24:DD:9F:5B:4A:F3:A2:97:19:A7:53:69:5B:97`) protected by a 256-bit SHA-256 hashed CSPRNG password, stored all signing credentials in GitHub Actions secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`), removed `keystore/stable-signing.p12` and all hardcoded keystore passwords from git (`app/build.gradle`, `.gitignore`), and updated [`.github/workflows/build.yml`](.github/workflows/build.yml) accordingly.
- **Hidden Vault Fail-Closed Authentication (`HiddenVaultSheet`, `VaultAuthActivity`):** Closed auth bypasses in `NothingSettingsActivity` and `DrawerHeader` (`showVaultDialog` restricted internal; every caller routes through `openWithAuth`), fixed Android 10 `BiometricPrompt` credential fallback, added dedicated non-exported `VaultAuthActivity` device-credential confirmation for Android 8–9 (`API 26–28`), and enforced fail-closed denial whenever `KeyguardManager.isDeviceSecure` is true.
- **ContentProvider & Input/IO Hardening:** Restricted `GridCustomizationsProvider` (`launcher3/AndroidManifest.xml`) with signature/system `READ_SETTINGS`/`WRITE_SETTINGS` permissions; bounded `SetupBackupManager.readBackupFromUri` (512 KB cap), `NothingPrefs.importFromJson` (length, regex, timezone ID, and range validation), and `WeatherRepository.getJson` (HTTPS-only, redirects disabled, 1 MB stream cap); synchronized `NotificationDigestRepository` and cleared cached entries/PendingIntents immediately when Notification Access is revoked.
- Added Android 14+ background activity start opt-in `ActivityOptions` when launching `NotificationDigestRepository` `PendingIntent`s from `EssentialSpaceOverlay`.

### Changed
- **Trademark Cleanup & Legal Attribution:** Scrubbed third-party brand/product wordmarks (`Signal Red`, `Pure Monochrome`, `StandBy Dot Clock`, `DOT AUDIO SYSTEM`, `MONOLITH AUDIO`, `Matrix Desk HUD`, `MATRIX`, `Dock Space`, `Focus Note`, `App Stack`, `Notification Digest`), replaced the adaptive launcher dot-`N` mark (`ic_launcher_foreground.xml`, `ic_launcher_monochrome.xml`) with a neutral 7×7 dot-matrix chamfered reticle + Signal Red core beacon, and added root [`NOTICE`](NOTICE) documenting AOSP Apache 2.0, Space Grotesk/Space Mono SIL OFL licenses, and non-affiliation.
- Bumped `versionName` to `"14.1"` (`app/build.gradle`, Setup Hub, Settings Studio hero).

### Fixed
- **Android 8–13 Runtime Compatibility (`#37`, Vivo Y15 / API 30 `LoaderTask` crash):** Enabled core library desugaring (`coreLibraryDesugaringEnabled = true` with `com.android.tools:desugar_jdk_libs:2.1.5`) across `:app` and `:launcher3`, rewriting Java 16 `Stream.toList()` and post-API-26 standard library calls in vendored AOSP Launcher3 (`LoaderTask.loadWorkspaceImpl()`, `LauncherModel`, `ReorderAlgorithm`, `WidgetsModel`, etc.) without editing `third_party/aosp/**`, and extended `tools/verify_release_reflection.py` to fail any release build with undesugared `Stream.toList()` / `List|Set|Map.of|copyOf` references.
- **Audio & Hardware Stability:** Guarded `FocusSoundEngine` with atomic session tokens and error-checked `AudioTrack.write` loops to stop dual-thread leaks on rapid OFF/ON toggles; padded and reused a single serialized static `AudioTrack` on a background thread in `TactileAudio` to eliminate per-tap allocations and main-thread HAL failures; bound `HardwareControlRepository.registerTorchCallback` to the main `Looper` `Handler` to prevent cross-thread View exceptions.
- **HUD, StandBy Dream & `-1` Dock Space Lifecycle:** Eliminated per-second/500ms Binder IPC and JSON parsing in `DeskHudActivity` and `NothingDreamService` by caching minute-scoped calendar/alarm lookups and listening to battery/alarm broadcasts; replaced brittle `sec == 0` burn-in shift triggers with `lastShiftMinute`; wired `MediaSessionRepository.start()` in `NothingDreamService`; properly detached all `EssentialSpaceOverlay` listeners in `applyProgress(0f)` and `onActivityPaused()` (restoring zero-idle `WeatherRepository` privacy); replaced root `NestedScrollView` touch listener with a container `onInterceptTouchEvent` swipe host so horizontal closing drags work anywhere over cards; mounted `EssentialSpaceOverlay` inside `LauncherRootView` (`Insettable` sibling above `DragLayer`) so AOSP `DragLayer.onOverlayScrollChanged` no longer fades/slides the `-1` overlay off-screen to a black backdrop; added user feedback & App Info fallback on permanent `RECORD_AUDIO` denial.
- **Weather, Search & Smart Drawer:** Fixed `WeatherRepository.runFetch` queue lock race and aligned 12-hour forecast slice index to Open-Meteo `current.time` location timezone; added monotonic query sequence tokens in `NothingSearchAlgorithm`; restricted search highlight tracking in `NothingSearchAdapterProvider` to active search queries, fixed `VIEW_TYPE_LIST_APP` Enter-key launches, and eliminated `componentName!!` NPE; cached `AppCategorizer.bucketFor` per package; fixed Categories mode column math (`numShownAllAppsColumns`), `fastScrollerSections` rebuilding, and `isSpanIndexCacheEnabled = true` in `NothingAllAppsContainerView`.
- **Widgets, Views & Light-Mode Contrast:** Prevented 180-degree self-collision on rapid double-taps in `KineticMatrixView` (`committedSnakeDirX/Y`); gated `BatteryDotsView`, `MediaDotsView`, and `DotGridDrawable` ripples on `VisualTier.motionAllowed`, fixed `DotRingGaugeView` `litCount == 0` lead dot, switched paint SP text sizing to `TypedValue.applyDimension`, and cleared `DotGridDrawable` ripple shaders/animators when invisible; added `cacheKey`, icon pack resolution, in-place picker row updates, and live preference listeners in `SmartFolderWidget`, `HabitMatrixWidget`, `VitalsWidget`, `DeskBriefingWidget`, and `KineticMatrixWidget`; fixed Light-mode active tile contrast via `bg_tile_active` (`QuickTogglesWidget`, `DeskHudActivity`, `EssentialSpaceOverlay`, `LauncherEntryActivity`, `SmartFolderWidget`); fixed `sheet_vault.xml` scroll height cap, `dialog_edit_note.xml` multiline sizing/`Sheets` input type, and dead `"NEAR"` branch in `WordClockFormatter`.
- Added [`V14_1AuditFixesTest.kt`](app/src/test/java/com/nothinglauncher/V14_1AuditFixesTest.kt) covering Vault fail-closed auth policies, Snake committed-direction anti-reversal, SoundEngine rapid toggle safety, Prefs import bounds/timezone validation, Weather location-timezone alignment, Search cancellation/sequence filtering, and WordClock output.

## [14] — Phone-First Interactive Experience, Glyph Desk HUD & Big-Screen Studio

### Added
- **Archive:** Preserved v13 documentation under `docs/archive/` (`ARCHITECTURE.v13.md`, `FEATURES.v13.md`, `RELEASE_V13.md`).
- **Android System StandBy Screensaver (`NothingDreamService`):** Registered interactive system `DreamService` (`res/xml/nothing_dream_info.xml`, `dream_nothing_standby.xml`, accessible via **StandBy screensaver** in Settings) turning any charging/docked phone into an OLED clock console with pixel shift, battery %, weather/media/alarm line, Notification Digest status, and 1-tap `DeskHudActivity` launch.
- **13th Widget — Kinetic Matrix (`KineticMatrixWidget`, `KineticMatrixView`):** Interactive `16×10` LED dot playground switching between accelerometer tilt-driven `GRAVITY` beads + touch attract, tap-to-seed Conway's `LIFE`, and playable home-screen Dot `SNAKE` (`kineticMode` pref + per-widget surface theming).
- **On-Device Essential Notification Digest (`NotificationDigestRepository`):** Offline priority-grouped active notification summary inside `-1` Essential Space (`spaceDigestCard`) and `NothingDreamService`, powered by AOSP `NotificationListener` with automatic Focus Shield suppression (`FOCUS SHIELD ACTIVE`).
- **Procedural Focus Soundscapes (`FocusSoundEngine`):** Zero-asset stereo PCM `AudioTrack` synthesis (`BROWN`, `RAIN`, `40HZ`) toggleable from `-1` Essential Space (`spaceSoundscapeBtn`) and Desk HUD (`deskSoundscapeBtn`), synced with `GlyphMatrixCanvasView.isAudioActive` and persisted via `soundscapePreset`.
- **Big-Screen Telemetry Studio (`BigScreenUi` & `w600dp`+ layouts):** Responsive breakpoints (`w600dp` / `w680dp` / `w900dp`), dual-column `placeDefaultTiles()` Bento layout on 6+ column workspaces, centered tablet bottom sheets (`540dp` max width), 2-column presets grid in `LauncherEntryActivity` with active preset highlight, multi-column drawer list (`1/2/3` columns), and 2-column Command Search cards.
- **4-Stage Glyph Desk HUD (`DeskHudActivity`, `GlyphMatrixCanvasView`):** Added a 4-stage mode switcher bar (**COCKPIT**, **CLOCK** StandBy theatre, **FOCUS** Zen Pomodoro studio, and **GLYPH** procedural LED matrix canvas reactive to audio/soundscape playback, Focus Timer progress, and touch ripples), 1-tap Habit check-in toggle (`deskHabitBtn`), hardware keyboard navigation (`1–4`, `Tab`/`M`, `C`, `F`, `H`, `Space`), persisted `deskMode` preference, and `@style/Theme.NothingLauncher.Desk`.
- **12th Widget — Desk Briefing (`DeskBriefingWidget`):** Greeting, cached weather, calendar/alarm briefing, interactive Focus Timer pill, and 1-tap **ENTER DESK HUD** button (`widget_desk_briefing.xml`).
- **2-Column Bento Essential Space & Settings Studio:** Extended `layout-w600dp/essential_space_overlay.xml` + `EssentialSpaceOverlay` with live Habit Matrix check-in pegboard (`HabitPegboardView`) and Now Playing Media Deck (`MediaArtDotsView`, `MediaDotsView`, transport buttons); upgraded `NothingSettingsActivity` Studio 14 card with a live preview `DotMatrixClockView` + `SecondsTickerView` and **Widget surfaces** action.
- **Per-Widget Surfaces & Essential Stack Max Icon:** Added per-widget surface finishes (**Default**, **Obsidian Dark**, **Bone Paper**, **Frosted Glass** via `AccentTheme.WidgetSurface` + `CustomizeSheet.showWidgetSurfacesSheet` + `.nothing.json` export/import) and 1-app Max Icon mode inside `SmartFolderWidget`.
- **Smart Drawer Categories & Hardware Keyboard Search:** Added **GRID ↔ LIST ↔ CATS** (`DrawerLayoutMode.CATEGORIES` + `AppCategorizer`), `/` / Search key shortcut on Home (`NothingLauncher.onKeyUp`), plus CommandEngine hex color inspection and quick utilities (`uuid`, `dice`, `coin`, palette).
- **Weather Telemetry & Tests:** Added hourly rain probability baseline and wind speed (`KM/H`) to `WeatherDotsView`, added [`V14FeaturesTest.kt`](app/src/test/java/com/nothinglauncher/V14FeaturesTest.kt) (covering Desk HUD, `GlyphMatrixCanvasView`, `WeatherDotsView`, Big-Screen Studio, API 30 Issue `#32` `Scrim` fix, `KineticMatrixView`/`KineticMatrixWidget`, `NotificationDigestRepository`, `FocusSoundEngine`, and `NothingDreamService`) and [`BigScreenScreensTest.kt`](app/src/test/java/com/nothinglauncher/BigScreenScreensTest.kt) (`PIXEL_C` tablet Paparazzi targets), expanded [`ScreensTest.kt`](app/src/test/java/com/nothinglauncher/ScreensTest.kt) with `widgetsShowcase` (including `KineticMatrixWidget`) and `deskHudGlyph`, and updated `V13FeaturesTest` to cover all 13 custom widgets.

### Changed
- Bumped `versionName` to `"14"` in `app/build.gradle`.
- Updated `docs/ARCHITECTURE.md`, `docs/FEATURES.md`, `docs/SCREENSHOTS.md`, and `README.md` for v14.

### Fixed
- **Android 8–11 (`API 26–30`) Boot Crash (Issue #32):** Added concrete base `values/nt_colors.xml` and `color/*.xml` overrides for `wallpaper_popup_scrim`, `work_turn_on_stroke`, `arrow_tip_view_bg`, `arrow_tip_view_content`, `button_bg`, and `button_text` (via `tools/gen_nothing_theme.py`), preventing `Resources$NotFoundException: type #0x2 is not valid` in `Scrim` on Android 11 devices such as Vivo Y15 without touching vendored AOSP sources.
- **Paparazzi & Layout Fixes:** Fixed dim/unlit clock colons (`previewTime`/`previewSecond` in `ScreensTest`), bottom clipping of `clockDate` on 2-row clock tiles (`widget_clock.xml` `match_parent`), orphan calendar alarm icon visibility (`widget_calendar.xml`), light-mode Battery border visibility (`bg_tile_light.xml`) and right-edge alignment across Battery/Calendar tiles (`FrameLayout` replacing `SquareFrameLayout` in `widget_battery.xml` and `widget_calendar.xml`), Settings vertical rhythm so `Visual quality` fits unclipped (`activity_settings.xml`, `item_setting_section.xml`, `item_setting_row.xml`), and Drawer header sizing/spacing (`nt_drawer_header.xml`, `ScreensTest.drawer()`).
- Fixed a boot crash (`IllegalArgumentException: The observer is null`) in `NothingAllAppsContainerView` by attaching `categorySyncObserver` after `super.<init>()` in `onFinishInflate()` / `rebindAdapters()`.
- Fixed `DeskHudActivity` theme inheritance (`Theme.NothingLauncher.Desk` extending AppCompat-based `Theme.NothingLauncher`) and `LauncherEntryActivity` subtitle color token (`R.color.ink_secondary`).

## [13] — Essential Space, Command Search, and 11 interactive elements

### Added
- **Archive:** Preserved historical v12 documentation under `docs/archive/` (`ARCHITECTURE.v12.md`, `FEATURES.v12.md`, `RELEASE_V12.md`).
- **In-process Essential Space (`-1` overlay):** Swipe right from Home page 0 to reveal [`EssentialSpaceOverlay`](app/src/main/java/com/nothinglauncher/space/EssentialSpaceOverlay.kt) via Launcher3's `LauncherOverlayManager`: time-aware greeting, Weather + Calendar/Alarm briefing, Hardware Switchboard (Torch, Focus Mode, Caffeine, Ringer), Scratchpad Note, instant Voice Memos, Focus Timer/Stopwatch ticker, and Storage/RAM/Screen-Time Vitals.
- **7 new in-process home elements (11 total):** `QuickTogglesWidget`, `FocusTimerWidget`, `EssentialNoteWidget`, `HabitMatrixWidget`, `VitalsWidget`, `CompassStepWidget`, and `SmartFolderWidget`, plus Android S+ widget picker previews (`preview_widget_*.xml`) and descriptions across all 11 widgets.
- **Offline Command Search & Smart Drawer:** `CommandEngine` (math & percentage calculator, unit/temperature converter, `time <city>` lookup, device toggles, optional contacts search, web search, acronym & 1-typo fuzzy app matcher), `NothingSearchAlgorithm` + `NothingSearchAdapterProvider` Command Cards, `DrawerHeader` with Grid/List switcher and recent apps strip, and biometric `HiddenVaultSheet`.
- **Personalization, Physics & Gestures:** 5 hardware accent palettes (`RED`, `AMBER`, `PHOSPHOR`, `COBALT`, `MONO` via `AccentTheme`), `IconStyle.DOTS` (13×13 dot-glyph icon rendering) + third-party ADW/Nova `IconPackManager`, per-app custom labels (`NothingShortcuts.RENAME_APP`) & Hide in Vault shortcut (`NothingShortcuts.HIDE_IN_VAULT`), SpringAnimation tile physics (`Tactile`) with optional synthesized click audio (`TactileAudio`), interactive backdrop parallax/tap-ripples/night-dimming (`DotGridDrawable`), label-free home & hotseat pill toggles, and Swipe-Down / Double-Tap / Pinch home gestures with optional `NothingLockAccessibilityService`.
- **Setup Hub, Curated Presets & Backup:** `LauncherEntryActivity` onboarding & permission hub, 4 one-tap starter presets (`Telemetry v13`, `Monolith Minimal`, `Command & Focus`, `Studio Media`), and SAF `.nothing.json` export/import in `SetupBackupManager`.
- **Tests:** Added [`V13FeaturesTest.kt`](app/src/test/java/com/nothinglauncher/V13FeaturesTest.kt) covering offline math/conversions/fuzzy search, Word Clock, Bayer halftone, Focus Timer/Stopwatch, AccentTheme, JSON export/import & presets, `DOTS` icon rendering, all 11 widget providers, and Settings/Entry inflation.

### Changed
- **Upgraded Core 4 widgets:** `ClockWidget` now cycles Digital, Analog Dot-Matrix, Editorial Word Clock, and World Clock faces without clipping the date on 2-row grids; `BatteryCalendarWidget` gains charging-bolt indicator and hides empty alarm rows cleanly; `WeatherWidget` gains compact vs wide 12-hour temperature sparkline + wind speed; `MediaWidget` adds background 10×10 Bayer 4×4 halftone album art (`MediaArtHalftone`) and active audio route indicator.
- **Settings & Customize Sheet:** Expanded `NothingSettingsActivity` with Personality & Physics, Gestures & Home Cleanliness, Essential Space & Privacy, and Presets/Backup sections; added quick chips for Essential Space, Presets, and Hidden Vault to `CustomizeSheet`.
- Bumped `versionName` to `"13"` in `app/build.gradle`.

### Fixed
- Fixed light-mode contrast on active dialog/media pills (`dialog_edit_note.xml`, `dialog_confirm.xml`, `widget_media_player.xml`) using `@color/pill_active_text`.
- Fixed clock date clipping on 2-row cells in `widget_clock.xml` and orphan alarm icon visibility in `widget_calendar.xml`.

## [12] — Fits the phone, and a bit more character

### Added
- **Visual quality that fits the phone** (Settings → Look → Visual quality: Auto / Lite / Full).
  Auto reads RAM and CPU cores and shows what it found. 3–4 GB phones (including 3.5 GB) get
  **Lite**: flat dot grid, no LED glow, no power-on sweep or entrance motion, a calmer media
  visualiser, and the charging pulse redrawn ~8×/s instead of every frame. 6 GB phones get
  **Balanced**. 8 GB+ phones get **Full**: everything, plus the backdrop light pool and blurred
  sheets.
- **Backdrop light pool** (Full): dots near the top of the screen glow brighter and slightly
  larger, like an LED panel lit from above.
- **LED clock power-on**: back on home after 5+ minutes, a red scan line sweeps across the clock
  and lights the digits behind it (Balanced and Full).
- **Tactile tiles**: element tiles and Customize sheet tiles sink a little under the finger and
  spring back with a light haptic tick. Settings toggles and choices tick too.
- **Frosted sheets** on Android 12+ (Full, where the device allows blur).
- Settings cards slide in one after another (Balanced and Full).
- New screenshots: `homeLite` (Lite tier) and `clockPowerOn` (the sweep, frozen mid-way).

### Changed
- Element tiles have a faint top-down sheen instead of a flat fill.
- Decorative motion stops while Battery Saver is on or system animations are off, on every
  tier.
- **Android 17 memory limits.** Android 17 caps each app's memory relative to the device's RAM.
  When home goes to the background the Not a Thing layer drops its own caches and closes the
  widget picker (its previews are the largest bitmaps held for it). On Android 11+, if the system
  ever closed home to free memory (the low-memory killer or Android 17's `MemoryLimiter`), Auto
  quality switches to Lite and says so in settings.
- Version is now **12**, published as release **v12** (the workflow names releases after
  `versionName`).

### Fixed
- Possible crash registering the Not a Thing widgets on Android 8.0/8.1: a widget field that
  only exists from Android 9 was written unconditionally (found by lint's API check).
- Settings switches were invisible when on in light mode (a white pill on a white card, so only
  a lone dot showed). The "on" track now uses the active colour: black on light, white on dark.
- The weather tile's crescent moon is now a real cut-out shape instead of a disc painted in the
  tile colour, so it stays correct on the new tile sheen.

### Docs
- `RELEASING.md`: removed the "release titled v10.0" limitation (the live workflow already names
  releases after `versionName`) and documented how release names are derived.

Not measured: memory and frame timings on real 3.5 GB / 8 GB devices, and behaviour on an
Android 17 device or emulator. None were available. Unit, Robolectric and screenshot tests run
on the JVM.

## [11.2] — Android 16 target, reliability fixes and a cleaned-up repo

### Changed
- **Targets Android 16 (API 36)**, the level Google Play requires since August 2026. Builds and
  passes every test at it, and was checked against each Android 16 targeting change: predictive back
  (Launcher3 already handles it), mandatory edge-to-edge, and large screens ignoring orientation
  locks (home was already resizeable). `compileSdk` stays 35 because the vendored Launcher3
  resources use `android:attr/materialColor*`, which the API 36 SDK no longer has.
- The settings screen uses predictive back on Android 14 and 15 too, matching Android 16+.
- Smoother, cheaper home screen, with pixel-identical output (screenshot goldens unchanged):
  - the media tile no longer redraws on every playback-position update (about once a second);
  - the battery ring redraws only when the level or charging state changes;
  - the LED clock rebuilds its digits once a minute instead of every second;
  - icon rendering reads pixels in one bulk call instead of 2,304 calls per app.
  Not profiled on a device.
- Measured the 11.1 R8 keep-rule change on a real release build: APK 5,205,285 → 4,790,157 bytes
  (−8.0%), `classes.dex` −29.4%, dex methods 31,835 → 25,361.

### Fixed
- **No more network traffic without a weather widget.** Home looked up the device's location from
  its public IP and fetched a forecast about every half hour, even with no weather widget on
  any screen. It now only does so while one is shown.
- **Weather no longer falls back to London** when ipapi.co rate-limits the network (HTTP 429,
  common on mobile carriers). ipwho.is is tried first.
- **Release builds of 11.1 had no Not a Thing widgets** (clock, battery & date, weather, media
  were missing from the picker and from first run). R8 stripped them because Launcher3 loads
  them by name; a precise keep rule fixes it, and every release build is now checked for it
  automatically (see Added).
- The default clock and battery & date tiles could be skipped for good on first run if Launcher3
  hadn't registered the widgets yet. Placement is now retried.
- The battery & date tile could show yesterday's date after the clock was set back or the phone
  came out of deep sleep. It now refreshes whenever home is shown.
- Settings rows ran under the navigation bar and camera cutout in landscape.
- The Customize sheet could leak its window when the system switched dark mode (or font/display
  size) while it was open.
- A possible crash from the weather thread and the UI writing the same settings map at once.
- The weather service User-Agent reported version 10.1 instead of the real version.

### Removed
- **`ci/`** (staged workflow copies, a workflow-sync bot and a script to re-sign old releases).
  None of it ever ran, and it hid fixes where nobody would apply them. How releases actually
  work, plus the one optional manual workflow tweak, is now in
  [`docs/RELEASING.md`](docs/RELEASING.md).
- 9,073 Gradle build-output files that were committed by mistake, so a local build no longer
  dirties the working tree.

### Added
- `docs/RELEASING.md`: how every push to `main` becomes an installable update, signing, and
  publishing a numbered version.
- `tools/verify_release_reflection.py`, run at the end of every `assembleRelease` (so CI runs
  it too). It inspects the real release dex and fails the build if R8 removed anything Launcher3
  creates by name: widgets, `*_class` overrides and `Overrides.getObject` fallbacks, 18 targets.

### Security
- `protobuf-javalite`/`protoc` 3.25.3 → 3.25.9, fixing
  [CVE-2024-7254](https://github.com/advisories/GHSA-735f-pc8j-v9w8) (CVSS 7.5): a crafted
  message could crash the launcher with a `StackOverflowError`. Stayed on 3.25.x to keep the
  generated code compatible with Launcher3's protos.

## [11.1] — Release build optimization and Android 15 compatibility

### Changed
- `targetSdk` raised from 34 to 35 (Android 15), matching `compileSdk`, so the shipped APK is no
  longer two platform releases behind the compiler and stays eligible for Play Store submission.
  Android 15 enforces edge-to-edge for apps targeting SDK 35, which Launcher3's own theme already
  draws for (translucent status/nav bars — see `third_party/aosp/launcher3/res/values/styles.xml`),
  so this is a compatibility bump rather than a layout change.
- Fixed a ProGuard/R8 rule bug in `app/proguard-rules.pro` that was silently defeating most of
  R8's work on release builds: it added a second, unscoped `-keep class com.nothinglauncher.** {
  *; }` / `-keep class com.android.launcher3.** { *; }` on top of Launcher3's own
  `-keep,allowshrinking,allowoptimization` rule (applied automatically via the `:launcher3`
  module's `consumerProguardFiles`). A plain `-keep` is strictly stronger and wins, so neither
  package was actually being shrunk, inlined, or dead-code-eliminated — R8 was only trimming
  third-party libraries. The app's own rules now use the same `allowshrinking,allowoptimization`
  scoping AOSP uses for Launcher3: class *names* stay intact (`ResourceBasedOverride`/
  `CustomWidgetPlugin` still resolve implementations by name from resources/XML), but R8 can once
  again strip unused methods/fields and optimize the method bodies of effectively the whole app,
  which is where almost all code lives — smaller, faster-loading release APK for the same
  behaviour.
- `android.enableR8.fullMode=true` set explicitly in `gradle.properties` (already AGP 8's default,
  but now can't silently regress to the slower/less-aggressive legacy R8 mode on a future AGP
  bump) and `org.gradle.parallel`/`org.gradle.caching` enabled for faster local/CI builds
  (build-time only — no effect on the shipped APK).
- Resource shrinking (`shrinkResources`) was evaluated and deliberately left off: Launcher3
  resolves several resources dynamically via `Resources.getIdentifier` (grid-size preview
  thumbnails in `GridCustomizationsProvider`, OEM `Partner` overlays, `DeviceProfile` grid
  option names), which the default resource shrinker cannot see are in use and would strip,
  breaking the grid picker. Enabling it needs explicit `tools:keep` rules first; left as a
  follow-up rather than shipping something unverified.

### Fixed
- Kotlin compile error in `NothingPrefs.addListener`/`removeListener` (missing `?.` safe calls
  on a nullable `SharedPreferences`) that broke `compileDebugKotlin` and failed every CI run at
  the Paparazzi screenshot test step.
- Widget picker missing on devices with no other widget provider installed — ship a real
  "Date & time" `AppWidgetProvider` so Launcher3's `CustomWidgetManager` always has at least one
  provider to register the in-process Not a Thing widgets against.
- Weather never loading (missing `INTERNET`/`ACCESS_NETWORK_STATE` permissions).
- Home tiles inheriting another app's configure activity and size limits from the cloned
  provider info, which could crash adding a widget ("Bad widget id").
- First run leaving a resize frame open around the default tiles.
- Media and weather widgets not refreshing on returning to home; the seconds-ticker setting only
  applying after a restart.
- Battery/date tiles cropping on wide cells.
- Rotation switch defaulting to the tablet value on phone grids; grid row showing on tablet
  grids.
- "Advanced home settings" row added so Launcher3's stock settings (e.g. notification dots) are
  reachable again now that Not a Thing's settings screen claims `APPLICATION_PREFERENCES`.
- Home rebuilding (closing the drawer/folders) on a new wallpaper even when the wallpaper isn't
  the active backdrop.

### Added
- End-to-end Robolectric test (`LauncherRuntimeTest`) that boots the real launcher on the JVM
  and drives home, first-run tiles, drawer + search, the customize sheet, the widget picker,
  pause/resume and both settings screens, printing the full logcat — this is what surfaced most
  of the fixes above.

## [11.0] — Rebuild on stock AOSP Launcher3

This release replaced the entire pre-11.0 codebase (a from-scratch Kotlin home screen) with
**stock AOSP Launcher3** (`android-14.0.0_r75`, vendored under `third_party/aosp/`) plus a thin
Not a Thing design layer on top. Home screen, app drawer, folders, widgets, drag & drop, app
shortcuts and settings now all behave exactly like stock Android, because they *are* stock
Android.

### Changed
- Fixed monochrome + Nothing-red palette replacing Launcher3's Material-You colours, generated
  by `tools/gen_nothing_theme.py` into `app/src/main/res-launcher3-theme`.
- App icons rendered as the Not a Thing glyph-in-a-disc (mono) or artwork-in-a-circle (colour)
  via `NothingIconLogic`, hooking into Launcher3's own icon pipeline.
- Not a Thing's Customize sheet (Wallpaper & style, Widgets, Settings) replaces Launcher3's
  stock long-press menu.
- The v10-era bespoke dot-matrix elements (LED clock, battery/calendar, weather, media) were
  rebuilt as Launcher3 in-process `CustomWidgetPlugin` widgets, so they live in the stock widget
  picker and are added/moved/resized like any Android widget, instead of being hardcoded into a
  custom grid.
- Not a Thing's own settings screen now reads/writes grid size, icon style and rotation directly
  through Launcher3's `LauncherPrefs`/`InvariantDeviceProfile`, instead of a separate schema.

### Removed
- The bespoke `CellLayout` grid, drag controller, folders/Max-Icons implementation, and the
  larger elements suite (compass, pedometer, stopwatch, screen time, storage/RAM, world clock,
  voice recorder, quick toggles, quick note) from the pre-11.0 codebase. None of this is
  reimplemented on top of Launcher3 yet; see the [pre-11.0 docs](docs/archive/) for what existed.

Historical detail: see `docs/archive/` for the pre-11.0 architecture/feature docs, and the
pre-11.0 release notes below.

## [10.1] — App icon, painless updates & polish

- Added a real app icon (`LauncherEntryActivity` trampoline) with first-run welcome tour and
  "Set as default home" shortcuts — previously the launcher had no icon and no way to enable it
  short of the system's Default apps settings.
- Every build signed with one permanent key and a monotonically increasing `versionCode`, so
  releases install over the previous version instead of requiring an uninstall.
- Shortcut icons switched to a white-on-black glyph so they stay legible on light shortcut
  menus.

## [10.0] — General availability: zero-idle battery & cold start

- `CompassRepository`/`StepRepository` fully unregister sensor listeners on `onStop`, screen
  off, or losing foreground — previously they stayed registered indefinitely.
- Compass polling additionally throttled while the drawer is being dragged and on workspace
  pages without a compass element.
- All animated dot views gated behind `onVisibilityAggregated`/`isShown`, stopping tickers and
  animators while off-screen.
- In-memory `LruCache<String, Bitmap>(300)` for rendered icons, removing synchronous canvas work
  from cold start and drawer scrolling.
- Added `border_subtle`/`surface_dark` night-mode tokens; data schema bumped to `v3` with a
  non-destructive migration.

## [9.0] — Native launcher rebuild & unified grid

- Replaced segmented view stacks with a single `CellLayout` 2D grid that freely interleaves
  apps, folders, Max Icons, bespoke elements and third-party widgets.
- Added Nothing-style folders (1×1 disc with mini previews, 2×2 enlarged tiles) and 2×2 "Max
  Icon" tiles.
- Fixed first-run onboarding (previously present but never actually launched).
- Media controller became a real `MediaSessionManager`-backed player; double-tap-to-sleep now
  uses the accessibility global action instead of a no-op broadcast.
- Added folder rename, element/widget reordering, granular permission rows (notification access,
  usage access, accessibility, motion, microphone), and per-user weather/step personalisation.
- `versionCode 11`; stable project signing key introduced so future versions install in place.

## Earlier releases (v2–v8)

Incremental features and fixes on the original from-scratch Kotlin launcher: multi-page
workspace, dot page indicator, LED clock, battery ring, weather tile, quick toggles, pedometer,
compass, screen time, storage meter, world clock, OLED dark/light themes, monochrome icon
engine, double-tap-to-sleep, drawer search ranking and the A–Z scrubber. See `docs/archive/` and
the `v2`…`v8` git tags for details; none of this code survived the v11.0 Launcher3 rebuild.
