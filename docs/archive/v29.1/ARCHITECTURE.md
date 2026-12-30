# Architecture — AOSP 16 Launcher3 & Core Engine (v29.0)

**Not a Thing Launcher v29.0** layers a Matte Obsidian & Warm Gallery Paper design system, a **frameless Home Hero**, a **bottom-anchored App Drawer** with bottom-up search and 2×2 Smart Clusters, **17 native widgets**, unified Home + Drawer icon theming, `-1` Today Space, StandBy Desk HUD, and Mindful Flow on top of **unmodified AOSP Launcher3 (`android-16.0.0_r4`)**.

---

## 1. Module & Toolchain Stack

Verified directly against [`gradle/libs.versions.toml`](../gradle/libs.versions.toml), [`gradle/wrapper/gradle-wrapper.properties`](../gradle/wrapper/gradle-wrapper.properties), and [`third_party/aosp/README.md`](../third_party/aosp/README.md):

| Layer | Version / Target |
| :--- | :--- |
| Vendored AOSP | `android-16.0.0_r4` (`Launcher3` `bbd0e27be08c…`, `systemui` `ca0ae237ed2d…`) — latest tag shipping standalone `src_no_quickstep` (`android-17.0.0_r2` removed non-Quickstep `Launcher3`) |
| Android SDK | `minSdk 31` (Android 12+), `compileSdk 37` (Android 17), `targetSdk 37` |
| Build | JDK `21`, Gradle `9.9.4`, AGP `9.4.1` (built-in Kotlin `2.2`, metadata up to `2.3.0`), KSP `2.3.16`, protobuf `3.25.9` (`0.10.1` plugin, CVE-2024-7254 patched) |
| Core Libraries | Dagger `2.61`, Guava `31.1-android` (tests `31.1-jre`), Coroutines `1.11.0`, AndroidX Core `1.20.0`, Lifecycle `2.11.1`, Window `1.5.1`, RecyclerView `1.4.0`, Graphics Shapes `1.1.0`, ProfileInstaller `1.4.1`, Material `1.14.0`, `desugar_jdk_libs 2.1.5` |
| Testing | JUnit `4.13.2`, Robolectric `4.18.1`, AndroidX Test Core `1.7.0`, Paparazzi `2.0.0-alpha05.1` (**251 tests / 36 suites**) |

### Gradle Modules
- **`:iconloader`** — AOSP `systemui/iconloaderlib` + shared platform flag stand-ins (`launcher3/src/config/java`) + `iconloader/src/overrides/java/com/android/launcher3/icons/BitmapRenderer.java` (software bitmap fallback for `Gralloc4`-less GPUs).
- **`:animationlib`** — AOSP `systemui/animationlib` interpolators and spring physics.
- **`:launcher3`** — Unmodified AOSP Launcher3 sources plus derivative extension seam **`launcher3/src/overrides/java`**:
  - `NothingPluginManagerWrapper` (`PluginManagerWrapperModule`)
  - `NothingWidgetHolder` (`WidgetModule`)
  - `NothingIconThemeFactory` / `NothingIconThemeBridge` (`AppModule`)
  - `FirstScreenBroadcastHelperCompat` (nullable `userKeyToSessionMap` on API 31–34)
- **`:app`** — Product code (`com.nothinglauncher.*`), generated theme overlays (`app/src/main/res-launcher3-theme/` via `tools/gen_nothing_theme.py`), `app/src/main/res/raw/keep.xml`, and English-only `resourceConfigurations += ['en']` stripping 84 unused AOSP/Material locale tables.

---

## 2. Zero-Modification AOSP 16 Seams

`third_party/aosp/**` stays 100% unmodified. Every behavior change crosses an explicit seam:

- **Custom Widgets (`CustomWidgetPlugin`):** `NothingPluginManagerWrapper` resolves `R.array.custom_widget_providers` dynamically via `getIdentifier` (protected by `app/src/main/res/raw/keep.xml` and `-keep interface com.android.systemui.plugins.CustomWidgetPlugin { *; }` in `app/proguard-rules.pro`) and retains listeners so widgets attach cleanly once `AppWidgetManager.getInstalledProvidersForProfile()` populates after boot.
- **Widget Host Preservation (`NothingWidgetHolder`):** Overrides `recycleExistingView()` so custom widgets (`appWidgetId == INVALID_APPWIDGET_ID`, `initialLayout == 0`) remain attached rather than degrading into blank `PendingAppWidgetHostView` placeholders; preserves `tag`/focus state for real system widgets.
- **Notification Digest:** [`NotificationDigestRepository`](../app/src/main/java/com/nothinglauncher/NotificationDigestRepository.kt) observes AOSP 16's `NotificationRepository.updateStream` without running a duplicate `NotificationListenerService`. `filterHidden()` removes hidden Vault packages from both visible rows and counts beyond the top 5, guarded by `snapshotGen`.
- **Search & Model Updates:** [`NothingSearchAlgorithm`](../app/src/main/java/com/nothinglauncher/drawer/NothingSearchAlgorithm.kt) submits `LauncherModel.ModelUpdateTask` lambdas directly, retains `applicationContext`, and checks `targetPackage` as a fallback when scrubbing `hiddenPackages`. [`NothingAllAppsContainerView`](../app/src/main/java/com/nothinglauncher/drawer/NothingAllAppsContainerView.kt) calls `list.updateAdapterItems()` before reading `adapterItems` during Smart Clusters rebuilds so background refreshes never blank the cluster grid.
- **Unified Icons & Drawer Theming:** [`NothingIconThemeBridge`](../launcher3/src/overrides/java/com/android/launcher3/graphics/NothingIconThemeBridge.kt) registers `NothingIconThemeFactory` under `@IntoMap @StringKey("nothing")`. [`NothingIconLogic`](../app/src/main/java/com/nothinglauncher/icons/NothingIconLogic.kt) feeds `IconFactory` (`Pure`, `Ink`, `Glass`, `Matrix`), icon packs, and per-app overrides into AOSP 16's `ThemeManager` cache (`v2-` prefix + `unwrapSyntheticAdaptive()`). [`NothingBubbleTextView`](../app/src/main/java/com/nothinglauncher/icons/NothingBubbleTextView.kt) overlays `all_apps_icon*.xml` and `all_apps_prediction_row_icon.xml` to force `shouldUseTheme() = true`.
- **Runtime API Compatibility (API 31–37):**
  - `WidgetVisibilityTracker`: [`NothingLauncher`](../app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt) probes API 36.1+ `startVisibilityTracking()` / `stopVisibilityTracking()`, disables the tracker when absent, and restores it prior to `super.onDestroy()`.
  - Back handling: `NothingLauncher.onBackPressed()` guards API 31–32 from calling API 34+ `OnBackAnimationCallback.onBackInvoked()`; `LauncherEntryActivity` and `DeskHudActivity` opt into `android:enableOnBackInvokedCallback="true"`.
  - Headless / ATD wallpaper guard: [`NothingWorkspace`](../app/src/main/java/com/nothinglauncher/home/NothingWorkspace.kt) (via `res/layout/launcher.xml`) checks `wm.isWallpaperSupported` before calling `WallpaperManager`.
  - Platform flag stubs: generated offline in `launcher3/src/config/java` by `tools/gen_launcher_flags.py` (`enable_support_for_archiving` runtime-guarded to `Build.VERSION.SDK_INT >= VANILLA_ICE_CREAM`).

---

## 3. Core Layer & Threading (`com.nothinglauncher.core.*`)

- **`LauncherStateStore`:** Scoped topic pub/sub with **21 `Topic` channels**: `BACKDROP`, `THEME`, `ACCENT`, `MODE`, `SURFACE`, `ICONS`, `LABELS`, `DRAWER`, `RECENTS`, `PIP`, `HABITS`, `HIDDEN_APPS`, `TIMER`, `NOTE`, `WEATHER`, `DESK`, `QUALITY`, `ECO`, `MINDFUL`, `BENTO`, and `ALL`. Supports transactional `editBatch` rollback (listener notifications posted to main looper) and automatic `VisualTier.invalidate()`.
- **`SystemEventHub`:** Single ref-counted process multiplexer for battery, screen on/off, date/time/timezone, alarm, and audio-unplug events. All system-only receivers register without `RECEIVER_NOT_EXPORTED` so Android 12+ delivers system broadcasts cleanly.
- **`LauncherBridge`:** Ref-counted media hosts (`"home"`, `"desk"`, `"dream"`), global `LaunchInterceptor` (Mindful Pause — used across Home, Drawer, Notification Digest, Shortcuts, and **`SmartFolderWidget`**), and unified `trimCaches()`.
- **`DevicePostureManager`:** Live Jetpack WindowManager `1.5.1` classifier (`PHONE`, `SHORT_LANDSCAPE`, `FOLDABLE_BOOK`, `TABLETOP`, `FLAT`, `TABLET_DESKTOP`) driving `w600dp` layouts and hinge breathing room.
- **`TactileEngine` & `Tactile`:** Zero-asset synthesized clicks and 528 Hz Focus Bell on one lazily created daemon thread (muted on Silent/Vibrate, Ultra Eco, and Zen/Night). `Tactile` handles `tickOnUp`, `ViewConfiguration.scaledTouchSlop` cancellation, and drag-out rebound.
- **Off-Main-Thread I/O:** [`ShareSetupSheet`](../app/src/main/java/com/nothinglauncher/share/ShareSetupSheet.kt) (poster render/export/save, Share/Save disabled until ready), [`EssentialSpaceOverlay`](../app/src/main/java/com/nothinglauncher/space/EssentialSpaceOverlay.kt) (calendar, memos, vitals, battery), [`SmartFolderWidget`](../app/src/main/java/com/nothinglauncher/widgets/SmartFolderWidget.kt) (`LauncherApps.getActivityList` + sort), and [`NothingSearchAdapterProvider`](../app/src/main/java/com/nothinglauncher/drawer/NothingSearchAdapterProvider.kt) (`applicationContext`-safe icon binding) all run on `Executors.MODEL_EXECUTOR` with `WeakReference` UI liveness checks.

---

## 4. Battery, Privacy, Security & R8 Verification

- **0 fps at rest:** Minute-aligned clocks (`showSeconds = false`), resting/dozing Pip at 0 fps, instant pause via `HomeSurfaceVisibility`, FIFO-batched sensors (`CompassStepWidget`, `KineticMatrixView`), `900 ms` digest debounce, cached `syncSystemBarAppearance()`, page-scoped `BentoStackWidget` weather refreshes, and `DotGridDrawable` tile cap (16 tiles max).
- **Privacy & Security Controls:**
  - Zero analytics, trackers, or ads; `android:usesCleartextTraffic="false"`; hardened `nt_backup_rules.xml` & `nt_data_extraction_rules.xml`.
  - Hidden Vault apps are scrubbed immediately across Drawer, Search (`targetPackage`), Mindful Pause pickers (both loader and main thread), Media, Notification Digest, Dream overlays, and daily screen time (`UsageEvents` pairing `ACTIVITY_RESUMED` with `ACTIVITY_PAUSED`/`STOPPED`, excluding launcher & hidden apps).
  - Encrypted Vault backups use **210,000 PBKDF2-HMAC-SHA256 iterations**, strict JSON-depth/size/base64 checks, `PACKAGE_REGEX` validation on `maxAppComponent`/`quickFolderApps`, stale hidden override stripping when JSON maps are omitted, and zeroized plaintext buffers. Cleartext exports omit hidden apps automatically.
  - `DeviceAuthGate.revokeActionGrant()` disposes `DisposablePayload` grants immediately; `VoiceMemoRepository` confines playback/deletion to `filesDir/voice_memos` canonical paths and uses `prepareAsync()`; `CommandEngine` caps `note` text at 2,000 characters; `QrMatrixEncoder` caches `BitBuffer` bytes (`O(n²)` fix) and outputs an ISO 18004 4-module quiet zone; weather rounds coordinates to `0.01°` (`~1.1 km`).
  - Dialog lifecycle hygiene: Mindful Pause, Habit Matrix history, Drawer Menu, Smart Cluster, Hidden Vault, Share, and Pip sheets track active dialogs and dismiss cleanly in `onDestroy()`.
- **R8 & Reflection Safety:** Full-mode R8 + `optimizedResourceShrinking=true`. `tools/verify_release_reflection.py` runs automatically at the end of every `assembleRelease`, confirming all **17 custom widgets**, `NothingPluginManagerWrapper`, `NothingWidgetHolder`, reflective fields, `CustomWidgetPlugin` keep rules, DEX magic/bounds, `ACC_PUBLIC` constructors, and undesugared APIs (**21/21 targets, 0 problems**).
