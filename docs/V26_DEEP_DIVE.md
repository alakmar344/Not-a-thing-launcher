# v26 Deep Dive — What's New, How It Works & What's Verified

**Release `v26`** (*Adaptive Architecture, Modern Toolchain, Foldable/Tablet Posture & Studio Audio*) is the **structural maturity release** of Not a Thing Launcher. Rather than piling on noisy widgets, v26 modernized the build toolchain, decoupled the product layer into `com.nothinglauncher.core.*`, made foldables and tablets feel native, unified synthesized audio & haptics, raised contrast to WCAG AA, and fixed a long list of subtle lifecycle and concurrency bugs.

- **Tag & Release:** [`v26`](https://github.com/alakmar344/Not-a-thing-launcher/releases/tag/v26) (`versionName "26"`, merged via [PR #57](https://github.com/alakmar344/Not-a-thing-launcher/pull/57))
- **Previous snapshot archive:** [`archive/README.v25.md`](archive/README.v25.md) · [`archive/ARCHITECTURE.v25.md`](archive/ARCHITECTURE.v25.md)
- **Full changelog:** [`../CHANGELOG.md`](../CHANGELOG.md)

---

## 1. What's New in v26 (At a Glance)

| Area | Before v26 | Now in v26 |
| :--- | :--- | :--- |
| **Build & dependencies** | Scattered hardcoded versions, Gradle `8.4`, AGP `8.2.2`, Kotlin `1.9.10` | Centralized **`gradle/libs.versions.toml`**, Gradle `8.14.9`, AGP `8.13.2`, Kotlin `2.2.21`, Material `1.14.0`, Window `1.5.1`, Core `1.16.0`, Robolectric `4.16.1`, Paparazzi `2.0.0-alpha02` |
| **Preference updates** | 12 widgets/screens used wildcard `OnSharedPreferenceChangeListener` | Typed **`LauncherStateStore`** topic pub/sub + atomic **`editBatch`** coalescing |
| **OS broadcasts** | Duplicate `BroadcastReceiver`s across widgets & stale `ThreadLocal` date formatter | Single ref-counted **`SystemEventHub`** + timezone-safe `dayKey()` |
| **Launcher3 boundary** | Scattered reflection, duplicate permission checks, Home stopping Desk media | Explicit **`LauncherBridge`** with ref-counted media hosts, global `LaunchInterceptor`, additive listener chains, reflection seams, unified `trimCaches()` |
| **Foldables & tablets** | Static width checks, crowded `600–720dp` layouts, unguarded hinges | Live **`DevicePostureManager`** (WindowManager `1.5.1`), `BOOK`/`TABLETOP` hinge spacing, scroll-safe `w600dp` layouts, live re-inflation |
| **Audio & haptics** | Separate `TactileAudio` + `PipChirpEngine`, occasional double-firing ticks | Unified **`TactileEngine`** (1 daemon thread, max 6 pooled `AudioTrack`s, etiquette matrix, 80 ms debounce) |
| **Keyboard navigation** | Desk HUD only | Global **`Ctrl+K` / `Meta+K`**, **`Ctrl+D`**, **`Ctrl+Shift+C`**, **`Esc`** |
| **Contrast & copy** | Some muted text below WCAG AA; a few hardcoded English strings | Lifted light/dark `text_secondary` / `text_tertiary` tokens to **WCAG AA**; extracted remaining strings into `nt_strings.xml` |
| **Mindful Pause coverage** | Home & Drawer icon taps only | **Global `LaunchInterceptor`** covers Notification Digest & Quick Shortcuts too |
| **Vault backup parity** | `hiddenIcons` missing from `BackupCrypto.VaultPayload` | Full `hiddenIcons` export/import parity + immediate `HIDDEN_APPS` scrubbing |

---

## 2. How Each v26 Subsystem Works

### A. Decoupled Core Layer (`app/src/main/java/com/nothinglauncher/core/`)
1. **`LauncherStateStore`** — Maps `NothingPrefs` keys to 21 typed `Topic`s (`BACKDROP`, `THEME`, `ACCENT`, `MODE`, `SURFACE`, `ICONS`, `LABELS`, `DRAWER`, `RECENTS`, `PIP`, `HABITS`, `HIDDEN_APPS`, `TIMER`, `NOTE`, `WEATHER`, `DESK`, `QUALITY`, `ECO`, `MINDFUL`, `BENTO`, `ALL`). Automatically invalidates `VisualTier` before dispatching `QUALITY`. Works in headless unit tests via `memFallback`.
2. **`SystemEventHub`** — Owns one `applicationContext` receiver per channel (**Rollover**, **Battery**, **Audio Noisy**) with `ContextCompat.RECEIVER_NOT_EXPORTED`. Registers when the first subscriber attaches and unregisters cleanly when subscriber count hits `0`.
3. **`LauncherBridge`** — Single seam isolating:
   - Ref-counted media hosts (`"home"`, `"desk"`, `"dream"`): pauses `MediaSessionRepository` only when the last host detaches (`1 → 0`).
   - Fail-open global `LaunchInterceptor` for `MindfulPauseManager`.
   - API-safe capability checks (`NotificationManagerCompat`, `unsafeCheckOpNoThrow` on API 29+, `RoleManager.ROLE_HOME`).
   - Tag-keyed additive scroll/hierarchy listener chains (`R.id.nt_bridge_scroll_chain`, `R.id.nt_bridge_hierarchy_chain`).
   - Reflection seams (`AppsSearchContainerLayout.mSearchBarController`, `AppWidgetProviderInfo.providerInfo`).
   - Two-stage memory trim (`releaseLow` vs `releaseDeep`).
4. **`DevicePostureManager`** — Observes Jetpack WindowManager `1.5.1` (`WindowInfoTracker`, `FoldingFeature`, `WindowMetricsCalculator`) and computes an `AdaptivePolicy` for `COMPACT`, `MEDIUM`, `EXPANDED`, and `LARGE` windows across `FLAT`, `TABLETOP`, and `BOOK` postures.
5. **`TactileEngine`** — Merges `TactileAudio` and `PipChirpEngine` onto a single daemon thread (`nt-tactile-engine`). Synthesizes crisp PCM clicks, chimes, chirps, and the 528Hz Focus Bell into pooled static `AudioTrack`s (max 6, freed on `trimMemory()`), gated by Silent/Vibrate, Ultra Zero-Idle, Living Mode, and active media playback.

### B. Adaptive Foldable, Cover & Tablet Layouts
- `layout-w600dp/activity_desk_hud.xml` uses a scroll-safe mode bar and roomy 2×2 quick toggles so `600–720dp` unfolded foldables never crowd.
- `layout-w600dp/essential_space_overlay.xml` switches the Focus Timer card vertically for balanced two-column Bento reading.
- `sheet_customize.xml` wraps in `NestedScrollView` with height capped by `BigScreenUi.sheetWindowMaxHeightPx()` for short landscape / cover screens.
- `DeskHudActivity` and `EssentialSpaceOverlay` re-inflate cleanly on `w600dp` transitions and apply hinge breathing room in `BOOK` / `TABLETOP` postures.

### C. Key Bug Fixes Shipped in v26
- **Concurrency & Deadlocks:** Fixed `FocusSoundEngine` and `VoiceMemoRepository` invoking listeners while holding internal locks; added `AudioFocusRequest` and headphone-unplug auto-pause via `SystemEventHub`.
- **Privacy Leaks:** Subscribed `MediaSessionRepository` and `NotificationDigestRepository` to `Topic.HIDDEN_APPS` so hiding an app immediately scrubs it.
- **Lifecycle Leaks:** Fixed `NothingSettingsActivity` and `LauncherEntryActivity` leaking mascot listeners on destroy; fixed `NothingSettingsActivity` clobbering `BLACK` backdrop and duplicating `liveClock.accentColor`.
- **Zero-Idle Regressions:** Fixed `DeskHudActivity` and `NothingDreamService` ticking 1Hz when seconds are hidden, and fixed `DeskHudActivity` ignoring `worldClockZoneId` changes within the same minute.
- **Search, Folders & Caching:** Fixed `NothingSearchAlgorithm` ignoring `customAppLabels`, `NothingFolderIcon` ignoring `boxSize` cache invalidation, `DotGridDrawable` tile cache being unused/`WeakHashMap`, `MindfulPauseManager` ignoring reduced motion/destroyed hosts, and `Tactile` double-firing within `80L` ms.
- **Settings Polish:** Wired **Render tier** (`Auto`/`Lite`/`Full`), dynamic `InvariantDeviceProfile.parseAllGridOptions()` grid selector, **Preview Studio sound**, and **Adaptive layout** readout.

---

## 3. What's Working & Verified (Evidence from v26 Release)

Everything in v26 was verified by both **PR #57 CI** (run `50795183641`) and the **`main` Release CI** (run `50796569770`, **success** in 11m10s):

1. **Automated Unit & Robolectric Suite (`testDebugUnitTest`, Robolectric `4.16.1`):**
   - [`V26ArchitectureAndAdaptiveTest`](../app/src/test/java/com/nothinglauncher/V26ArchitectureAndAdaptiveTest.kt) validates `LauncherStateStore` topic scoping, `editBatch` coalescing, `BackupCrypto` `hiddenIcons` parity, `DevicePostureManager` form factors & hinges, `SystemEventHub` timezone safety & ref-counting, `LauncherBridge` lifecycle & interception, `TactileEngine` etiquette matrix, and localized strings.
2. **Visual Regression Suite (`recordPaparazziDebug`, Paparazzi `2.0.0-alpha02`):**
   - Covers Phone (dark/light), Unfolded Foldable (`673×841dp` Desk HUD & Essential Space), Short Landscape / Cover Customize sheet, and Tablet Bento Home (dark/light).
   - Updated AA contrast snapshots committed under `app/src/test/snapshots/images/` and uploaded to the v26 release.
3. **Minified Release Build & Reflection Verification (`assembleRelease` + `verifyReleaseReflection`):**
   - Signed `app-release.apk` (`3.31 MB`) and unminified `app-debug.apk` (`10.90 MB`) built and uploaded.
   - `tools/verify_release_reflection.py` verified all **32 reflective targets** (including `AppsSearchContainerLayout.mSearchBarController`) survived R8 shrinking/obfuscation.
4. **Live Published Release:**
   - Tag `v26` marked **Latest** at https://github.com/alakmar344/Not-a-thing-launcher/releases/tag/v26.

---

## 4. Known Boundaries in v26 (Intentional)

- **`compileSdk` stays `35` while `targetSdk` is `36`:** Unmodified AOSP `android-14.0.0_r75` Launcher3 resources reference `android:attr/materialColor*`, which API 36 removed from its public attribute table. Upgrading `third_party/aosp/**` to unlock `compileSdk 36+`, AGP `9.x`, and Gradle `9.x` is planned for **v27**.
- **English UI copy only for now:** `resourceConfigurations += ['en']` strips unused AOSP locales to shrink APK size. All product strings are now extracted into `nt_strings.xml`, enabling crowd-translated packs in **v28**.
- **No automated on-device Macrobenchmark yet:** Performance is guarded by unit tests, `HomeSurfaceVisibility`, `VisualTier`, and `baseline-prof.txt`; hardware frame-time benchmarks are planned for **v27**.
