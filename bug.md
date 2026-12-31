# V0 Bug Audit (`bug.md`)

Audit & resolution log for **Not a Thing Launcher V0** (`com.nothinglauncher`, `versionName "0"`, `versionCode 3000`, branched on `fix/v0-bug-audit` from `main` @ `a02861e`).

> **Resolution complete on branch `fix/v0-bug-audit`.** All critical, high, medium, docs, metadata, and visual bugs are fixed and verified locally; minor remaining non-blocking notes (`BUG-029` `:feature:debloat` Kotlin literals, `BUG-030` shared `Activity` `onActivityResult` contract, `BUG-031` informational lint warnings, and hardware-only runtime testing) are called out explicitly below.

---

## 1. Verification Summary

| Check | Result |
| --- | --- |
| Kotlin compile (all 6 modules) | **Pass** — `:core:design`, `:core:data`, `:feature:pip`, `:feature:space`, `:feature:debloat`, `:app` |
| `recordPaparazziDebug` & `testDebugUnitTest` | **Pass** — **41 suites, 280 tests, 0 failures, 0 errors, 0 skipped** (incl. new regression tests in `V0Phase1`, `V0Phase3`, `V0Phase4`, `V0Phase5`, `V0Phase6`) |
| Android Lint (`lintDebug`, all 6 modules) | **0 errors across all 6 modules** (down from 50): `:core:data` (`0` err, `0` warn), `:core:design` (`0` err, `1` warn), `:feature:pip` (`0` err, `8` warn), `:feature:space` (`0` err, `2` warn), `:feature:debloat` (`0` err, `28` warn), `:app` (`0` err, `714` warn) |
| `assembleDebug` & `assembleRelease` | **Pass** — unsigned R8 release APK: `6,398,143` B (`6.10 MiB`; `classes.dex`: `4,507,208` B; `classes2.dex`: `1,364` B; `resources.arsc`: `697,408` B) |
| `verifyReleaseReflection` | **Pass** — **24 reflective targets checked, 0 problem(s)** |
| Release binary checks (`dexdump` / `aapt2`) | `DEPENDENCY_INFO_BLOCK` (`0x504b4453`): **absent** · `InputStream.readNBytes`: **`0`** · `DebloatUserService`: **`37`** · `USE_FINGERPRINT`: **removed** · `READ_EXTERNAL_STORAGE`: **`maxSdkVersion='32'`** |
| `third_party/aosp/**` | **0 bytes modified** |
| Goldens & Website Assets | Refreshed & visually inspected (`customizeSheet` dark/light, `settings-dark`, `widgetsShowcase` dark/light, `shortLandscapeCustomize`, `tabletEssentialSpace`, `foldableUnfoldedDeskHud`, `og-preview.png`); 15 renders copied to `docs/site-assets/` |

### What could NOT run live in this VM
- **Live emulator / physical device (`android emulator`, `android run`, `android layout`, `adb logcat`):** Blocked — `/dev/kvm` does not exist, `/proc/cpuinfo` exposes `0` `vmx`/`svm` flags, no `emulator` binary or system images are installed, and `android auth status` is `Not logged in`.
- Live runtime verification of gesture animations, `Window.setBackgroundBlurRadius()` OEM fallbacks, Shizuku UID=2000 IPC binding, `FolderArchitect` drag/expand behavior, `BatchEditController` home interactions, and `logcat` ANR/crash capture still requires a physical Android 12–17 device.

---

## 2. Critical Bugs — All Fixed

| ID | Issue | Status | Resolution & Evidence |
| --- | --- | --- | --- |
| `BUG-001` | `LauncherDataStore` destructive `SharedPreferencesMigration` | **Fixed** | Removed `SharedPreferencesMigration(context, "not_a_thing")` from `LauncherDataStore.kt`; comment-stripped invariant asserted in `V0Phase1LibraryMigrationTest`. |
| `BUG-002` | `NoSuchMethodError` on API 31–32 (`InputStream.readNBytes`) | **Fixed** | Replaced with bounded `ByteArrayOutputStream` loop in `CommunityCatalogRepository.kt`; `dexdump` confirms **`0`** `readNBytes` calls in release `classes.dex`. |
| `BUG-003` | `HardBlocklist.DynamicProtectedState` never populated | **Fixed** | Added `resolveProtectedState()` in `DebloatActivity.kt` (SMS, Dialer, IME, WebView, Emergency, installed `CATEGORY_HOME` launchers) and passed it to reload & execution. |
| `BUG-004` | Missing Shizuku permission/binder listeners | **Fixed** | Registered `OnRequestPermissionResultListener`, `OnBinderReceivedListenerSticky`, and `OnBinderDeadListener` in `DebloatActivity.onCreate()` with cleanup in `onDestroy()`. |

---

## 3. High Severity Bugs — All Fixed

| ID | Issue | Status | Resolution & Evidence |
| --- | --- | --- | --- |
| `BUG-005` | `WindowBlurHelper` listener leak on 10+ sheets | **Fixed** | Removed redundant `applySheetSurface` call and released `blurHandle` via `decorView.addOnAttachStateChangeListener` (`onViewDetachedFromWindow`) in `Sheets.kt`. |
| `BUG-006` | `AwayTimeTracker` counted future hours until midnight | **Fixed** | Added `clipEndMs` (passed `nowMs` for today) and sorted `events` once in `loadLast7Days()`; regression test in `V0Phase5FeaturesTest`. |
| `BUG-007` | `AwayTimeWidget` ran `UsageEvents` on main thread | **Fixed** | Moved `loadLast7Days` to attach-scoped `Dispatchers.IO` coroutine with `bindJob?.cancel()`; guarded `getSystemService` inside `try/catch Throwable` for restricted ROMs/layoutlib. |
| `BUG-008` | `CollectorStore.importFromUri()` lacked `inSampleSize` | **Fixed** | Added two-pass `inJustDecodeBounds` + power-of-two `inSampleSize` targeting `MAX_DIMENSION_PX = 512`. |
| `BUG-009` | `DeclutterAnalyzer.queryLastUsedMap()` overwrote newer buckets | **Fixed** | Max-aggregated `INTERVAL_MONTHLY` buckets per package instead of `.associate` overwrite. |
| `BUG-010` | Missing Canta `"removal"` defaulted to `RECOMMENDED` | **Fixed** | Defaulted missing `"removal"` to `"Uncataloged"` in `CommunityCatalogRepository.kt`; regression test in `V0Phase6DebloatSafetyTest`. |
| `BUG-011` | `HttpClients.getUtf8Bounded()` allowed HTTPS→HTTP redirects | **Fixed** | Kept `.followSslRedirects(false)` even when `followHttpsRedirects = true`; source invariant asserted in `V0Phase1LibraryMigrationTest`. |
| `BUG-012` | Light/Dark mismatch in `DebloatActivity` & `DeclutterActivity` | **Fixed** | Applied `delegate.localNightMode` from `BootPrefs.snapshot.themeMode` and `Geist` font styling in both activities. |
| `BUG-013` | Live V0 controls failed to propagate | **Fixed** | Added `BootPrefs` live listener in `NothingLauncher.kt`, `(frostPct, lookPreset)` cache keys in `HomeAppearanceController`, `LiquidGlassDrawable` (initialized from `BootPrefs.snapshot` so `matchesConfig()` works pre-layout), and `NothingFolderIcon`, accent RGB hex on `-wt` icon cache key in `NothingIconLogic` (tested in `V0Phase3DesignSystemTest`), and recursive font reapply in `PixelLabActivity`. |

---

## 4. Medium Severity Bugs — All Fixed

| ID | Issue | Status | Resolution & Evidence |
| --- | --- | --- | --- |
| `BUG-014` | `DebloatActivity.onDestroy()` unconditional/mismatched unbind | **Fixed** | Tracked `isServiceBound`, reused `buildServiceArgs()`, and avoided `remove = true` when `isChangingConfigurations`. |
| `BUG-015` | `UNSAFE` packages showed `"Unlock & Disable"` dialog | **Fixed** | Short-circuited `RemovalTier.UNSAFE` in `DebloatActivity` with a non-bypassable warning dialog. |
| `BUG-016` | Incomplete Debloat state & $O(n^2)$ batch validation | **Fixed** | Precomputed `validateBatch()` once outside loop, added `previousStateProvider`, reloaded rows after disable/restore, added disabled badge, single-app Enable, `Mode: Disable` / `Mode: Uninstall -k` toggle, and `ListAdapter`/`DiffUtil`. |
| `BUG-017` | Sync catalog load on main thread & non-atomic cache write | **Fixed** | Loaded cached catalog asynchronously on `Dispatchers.IO` and wrote via `.tmp` + atomic `renameTo()`. |
| `BUG-018` | False-positive duplicate utility substrings | **Fixed** | Switched `DeclutterAnalyzer` to word/dot-boundary regexes + `voicemail` exclusion; regression test in `V0Phase4UxAndDeclutterTest`. |
| `BUG-019` | Stale hidden counter & silent intent failures in `DeclutterActivity` | **Fixed** | Added `updateSummary()`, converted `targets` to `Set`, and added fallback Toasts on unresolved Settings intents. |
| `BUG-020` | `HardBlocklist` gaps & unbounded `Process.waitFor()` | **Fixed** | Added `com.android.bluetooth`, `com.android.se`, `com.google.android.gms`, `com.google.android.gsf`, `com.android.vending`, and 8 OEM launchers (`V0Phase6DebloatSafetyTest`); added 15s timeout + `destroyForcibly()` in `DebloatUserService`. |
| `BUG-021` | `BootPrefs.update()` invoked `transform()` three times | **Fixed** | Invoked `transform(prev)` once under `synchronized(updateLock)` + listener set; regression test in `V0Phase1LibraryMigrationTest`. |
| `BUG-022` | `LucentSurfaceDrawable` rounded bottom rim when `topOnlyCorners = true` | **Fixed** | Built and stroked open top-rounded `topRimPath`; Canvas spy regression test in `V0Phase3DesignSystemTest`. |
| `BUG-023` | `NothingIconLogic.applyWallpaperTint()` washed out glyphs | **Fixed** | Replaced uniform `SRC_ATOP` wash with luminance-preserving `ColorMatrix` tint. |
| `BUG-024` | `NothingSettingsActivity` search orphaned headers | **Fixed** | Paired `(header, card)` filtering with clear `×` button, `IME_ACTION_SEARCH`, and `nt_settings_no_matches` empty view. |
| `BUG-025` | `CollectorWidget` coroutine race & reflection | **Fixed** | Cancelled prior `bindJob` before rebinding, wrapped full `collectorDao().getAll()` query in `runCatching`, and switched to direct `PixelLabActivity::class.java` intent. |
| `BUG-026` | `QuickTile1x1Widget` silent lock, stale awake & cleanup | **Fixed** | Added `TORCH` (`HardwareControlRepository.toggleTorch`/`torchOn`), DND toggle when policy access granted, `AccentTheme.notifyThemeChanged()` on `AWAKE`, `LOCK` fallback Toast/Settings intent, direct Activity intents, and `removeState()` invoked from `NothingLauncher.removeItem()`. |
| `BUG-027` | 50 Lint errors across 3 modules | **Fixed** | Declared `PACKAGE_USAGE_STATS` in `:feature:space` and `:feature:debloat` manifests, fixed `readNBytes`, migrated all `44× android:tint` → `app:tint` across 15 layouts, marked `nt_pip_whisper_charged` `formatted="false"`, suppressed `GestureBackNavigation` on API 31–32 fallback, and suppressed `Range` false positive (`AUDIO_SESSION_ID_GENERATE == 0`) in `FocusSoundEngine`. Result: **0 lint errors across all 6 modules**. |

---

## 5. Incomplete / Unwired V0 Features (`GAP-001`–`GAP-006`)

| ID | Feature / Symbol | Status | Resolution |
| --- | --- | --- | --- |
| `GAP-001` | `LauncherDataStore` | **Fixed** | Safe without destructive migration (`BUG-001`) and wired from `CustomizeSheet` Frost slider and `PixelLabActivity` setters. |
| `GAP-002` | `NowBriefEngine` | **Fixed** | Wired `NowBriefEngine.compose(...)` into `EssentialSpaceOverlay.bindBriefing()` using checklist progress, `NotificationDigestRepository.current(launcher).priorityCount`, `FocusTimerRepository.snapshot(launcher)`, weather, daily intention, and calendar event. |
| `GAP-003` | `BatchEditController` | **Fixed** | Wired `BATCH_SELECT` shortcut in `NothingShortcuts` + `NothingLauncher.getSupportedShortcuts()`, plus selection action sheet (`Group into folder`, `Move to next page`, `Remove selected` with confirmation, `Clear selection`) guarded to `WorkspaceItemInfo` for folders and cleaned up on Escape/back/destroy. |
| `GAP-004` | `CollectorStore.importFromUri()` / `removeItem()` | **Fixed** | Wired `PickVisualMedia` sticker import and Clear shelf button into `PixelLabActivity`. |
| `GAP-005` | `FolderArchitect` | **Fixed** | Rewrote `NothingFolderIcon.dispatchDraw()` to position real `getPreviewItemsOnPage(0)` icons using all 6 `FolderArchitect` layouts with cached `(night, shape, boxSize, frostPct, lookPreset)` and zero per-frame `Paint` allocation. |
| `GAP-006` | Calm Onboarding / 5-Group Settings / Pip Default | **Fixed** | Made 3-step onboarding strip clickable & stateful in `LauncherEntryActivity`; flipped `NothingPrefs.showMascot` (and `SetupCodec` default + optional XML `MascotView` default visibility) to `false` (verified in `V22SoftMascotTest` and refreshed goldens); paired searchable Settings with `Clean & Debloat` and `Pixel Lab` footer while preserving all existing controls. |

---

## 6. Low Severity / Hygiene

- **`BUG-028` (Manifest, Permissions & R8):** **Fixed** — Capped `READ_EXTERNAL_STORAGE` to `maxSdkVersion="32"`, removed deprecated `USE_FINGERPRINT`, localized `PixelLabActivity` manifest label (`@string/nt_pixel_lab_title`), and added explicit `-keep` rules for `DebloatUserService` + `IDebloatService$Stub` in `app/proguard-rules.pro` (`37` references verified in `classes.dex`).
- **`BUG-029` (Hardcoded UI Strings):** **Partial** — Localized all `:app` V0 strings (`CustomizeSheet`, `PixelLabActivity` 14 strings, `LauncherEntryActivity`, `NothingSettingsActivity`, `AwayTimeWidget`, `CollectorWidget`, `QuickTile1x1Widget` CD, batch-edit strings, manifest label) in `nt_strings.xml`; `:feature:debloat` developer/power-user Kotlin string literals remain in English (no XML `HardcodedText` lint errors).
- **`BUG-030` (Deprecated Activity/Back APIs):** **Documented** — `NothingLauncher.onBackPressed()` runs only on API 31–32 (`@SuppressLint("GestureBackNavigation")`; API 34+ uses `OnBackInvokedCallback` → `onStateBack()`). `PixelLabActivity`/`NothingSettingsActivity` retain `@Deprecated onActivityResult()` because `SetupBackupManager` is shared across `Activity` subclasses.
- **`BUG-031` (Lint Warnings):** **Fixed key items / Documented** — Resolved `CutPasteId` (`EssentialSpaceOverlay`), `SwitchIntDef` (`AppCategorizer`), `VisibleForTests` (`YearDotsWidget` / `NothingFolderIcon`), `ClickableViewAccessibility` (`MascotView`, `DotWaveIndexView`, `EssentialSpaceOverlay`, `PipStageOverlay`), and `NotifyDataSetChanged` (`NothingAllAppsContainerView`); verified `NotificationDigestRepository.attachedContext` stores `applicationContext`. Remaining informational warnings are non-errors (`0` errors across all 6 modules).
- **`BUG-032` (`HctColorEngine` KDoc):** **Fixed** — Updated KDoc to accurately describe HSL + WCAG AA contrast clamping rather than CAM16/HCT.
- **`BUG-033` (Minor UI, Migration & Cleanup):** **Fixed** — Wrapped `DebloatActivity`/`DeclutterActivity` action bars in `HorizontalScrollView`; fixed ordinal `Int` migration + `v13_accent_palette` mapping in `BootPrefs.migrateFromLegacyIfNeeded()` (`hideHomeLabels`/`showMascot` stay intact in `NothingPrefs` now that `BUG-001` is fixed); made `FLAG_ACTIVITY_NEW_TASK` conditional in `NothingApplication.openDeepDebloat`; removed redundant `rendered != null` in `SmartFolderWidget`, unused `cardBg` in `PixelLabActivity`, and per-frame `Paint` allocation in `NothingFolderIcon`.

---

## 7. Docs, Screenshots & Release Metadata Drift — All Fixed

| ID | Issue | Status | Resolution & Evidence |
| --- | --- | --- | --- |
| `BUG-034` | `fdroid/com.nothinglauncher.yml` placeholder SHA | **Fixed** | Replaced placeholder with tag `v0` commit `a02861ea98a3f04eb86ea5dda32e8a9b00e37b6c`. |
| `BUG-035` | Stale `docs/site-assets/og-preview.png` | **Fixed** | Regenerated `1200×630` image with bundled `Geist`/`Geist Mono`, fresh renders, `V0`, `6.10 MB APK`, and `20 native widgets` (visually inspected). |
| `BUG-036` | Website loaded `Plus Jakarta Sans` / `JetBrains Mono` | **Fixed** | Updated `docs/index.html` Google Fonts `<link>` and `docs/styles.css` `--font-mono` to `Geist` + `Geist Mono`. |
| `BUG-037` | Stale Paparazzi goldens & website captions | **Fixed** | Moved Frost slider + `Pixel Lab ›` into `sheet_customize.xml` with vertical fading-edge scroll hint; updated `ScreensTest` (`customizeSheet`, `settings`, `widgetsShowcase` with `AwayTime`, `Collector`, `QuickTile1x1`) and `BigScreenScreensTest`; defaulted optional `MascotView`s to `gone`; re-recorded & visually inspected all goldens; copied 15 renders to `docs/site-assets/`; synced `README.md`, `docs/index.html`, and `CHANGELOG.md`. |
