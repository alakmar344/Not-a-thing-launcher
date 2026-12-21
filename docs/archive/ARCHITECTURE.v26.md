# Architecture — Not a Thing Launcher v26

Not a Thing Launcher (`com.nothinglauncher`) is a **decoupled design, telemetry, posture, audio, and mindful-flow product layer built on unmodified AOSP Launcher3 (`android-14.0.0_r75`)**.

Upstream Launcher3 handles the hard home-screen invariants—SQLite workspace persistence, drag & drop, folders, widget hosting, work profiles, and accessibility traversal—while v26 routes all product capabilities through a clean, explicit core layer under `app/src/main/java/com/nothinglauncher/core/`.

---

## 1. High-Level Layered Architecture

```mermaid
flowchart TD
    subgraph UI["Presentation & Surfaces (app/src/main/java/com/nothinglauncher)"]
        HL["NothingLauncher (Home + Keyboard Shortcuts)"]
        DR["App Drawer + Command Search"]
        SP["EssentialSpaceOverlay (-1 Bento Deck)"]
        DH["DeskHudActivity (4-Stage Cockpit)"]
        DM["NothingDreamService (System StandBy)"]
        ST["NothingSettingsActivity + LauncherEntryActivity"]
        SH["CustomizeSheet + PipCompanionSheet + MindfulPauseManager"]
        WG["17 NothingWidget Elements"]
    end

    subgraph CORE["v26 Core Architecture Layer (com.nothinglauncher.core.*)"]
        LSS["LauncherStateStore (Typed Topic Pub/Sub + Batching)"]
        SEH["SystemEventHub (Ref-Counted OS Broadcast Mux)"]
        LB["LauncherBridge (Media Hosts, LaunchInterceptor, Reflection Seams)"]
        DPM["DevicePostureManager (WindowManager 1.5.1 + AdaptivePolicy)"]
        TE["TactileEngine (Pooled Single-Thread Audio & Haptics)"]
    end

    subgraph REPO["Domain State & On-Device Repositories"]
        NP["NothingPrefs + ParsedCache + editBatch"]
        BC["BackupCrypto + DeviceAuthGate + SetupBackupManager"]
        MR["MediaSessionRepository + NotificationDigestRepository"]
        WR["WeatherRepository + HardwareControlRepository"]
        FR["FocusTimerRepository + FocusSoundEngine + VoiceMemoRepository"]
        PF["VisualTier + HomeSurfaceVisibility + DayRolloverWatcher"]
    end

    subgraph BASE["Unmodified AOSP Base (third_party/aosp/** + :launcher3)"]
        L3[":launcher3 (Launcher, Workspace, AllApps, Model, Loader)"]
        IC[":iconloader"]
        AN[":animationlib"]
    end

    UI --> CORE
    UI --> REPO
    CORE --> REPO
    CORE --> L3
    HL -- "subclasses" --> L3
    WG -- "CustomWidgetPlugin" --> L3
    L3 --> IC
    L3 --> AN
```

---

## 2. Repository & Gradle Module Topology

Centralized in [`gradle/libs.versions.toml`](../gradle/libs.versions.toml):

| Path | Gradle Module | Responsibility |
| :--- | :--- | :--- |
| `gradle/libs.versions.toml` | — | Single source of truth for SDK pins, AGP, Kotlin, AndroidX, Material, testing plugins |
| `app/` | `:app` | Product code (`com.nothinglauncher`), resources, `res-launcher3-theme` overrides, tests, Paparazzi goldens, `baseline-prof.txt` |
| `launcher3/` | `:launcher3` | Compiles unmodified `third_party/aosp/launcher3` + `src/overrides/java` (`src_ui_overrides`) + generated `Flags.java` (`src/config/java`) |
| `iconloader/` | `:iconloader` | Compiles upstream AOSP IconLoaderLib |
| `animationlib/` | `:animationlib` | Compiles upstream AOSP animation helpers |
| `third_party/aosp/` | — | **Unmodified** AOSP `android-14.0.0_r75` sources (hard rule: never edit directly) |
| `tools/` | — | `gen_launcher_flags.py`, `gen_nothing_theme.py`, `verify_release_reflection.py` |

### Why `compileSdk` Is `35` While `targetSdk` Is `36`
- `targetSdk = 36` opts into Android 16 behavior and runtime guarantees.
- `compileSdk = 35` is pinned because unmodified AOSP `android-14.0.0_r75` Launcher3 XML references `android:attr/materialColor*`, removed from SDK 36's public resource table.
- Moving `third_party/aosp/**` to Android 16/17 (unlocking `compileSdk 36+`, AGP `9.x`, Gradle `9.x`, Core `1.17+`, and Paparazzi `2.x` JDK 21 releases) is the centerpiece of **v27** ([`ROADMAP.md`](ROADMAP.md)).

### Toolchain Matrix (v26)
| Tool / Library | Version | Note |
| :--- | :--- | :--- |
| Gradle Wrapper | `8.14.9` | Paired with AGP `8.13.2` |
| Android Gradle Plugin | `8.13.2` | Latest `8.x` line for JDK 17 CI |
| Kotlin | `2.2.21` | Uses modern `compilerOptions` DSL |
| Protobuf Plugin / Runtime | `0.9.6` / `3.25.9` | CVE-2024-7254 patched, ABI-compatible with AOSP `LauncherAtom` |
| `androidx.core` / `core-ktx` | `1.16.0` | Max compatible with `compileSdk 35` |
| `androidx.window` | `1.5.1` | Powers `DevicePostureManager` (`FoldingFeature`, `WindowMetricsCalculator`) |
| `com.google.android.material` | `1.14.0` | Pulls `core:1.16.0` |
| `androidx.recyclerview` | `1.4.0` | Smooth drawer scrolling |
| `androidx.fragment:fragment-ktx` | `1.9.2` | Settings & dialogs |
| `androidx.dynamicanimation` | `1.1.0` | Spring animations |
| `androidx.constraintlayout` | `2.2.2` | Responsive containers |
| `androidx.profileinstaller` | `1.4.1` | Installs `baseline-prof.txt` AOT profiles on API 26–36 |
| `app.cash.paparazzi` | `2.0.0-alpha02` | JDK 17 / Gradle `8.14.2`; fixes `#1861` `TestFailure` crash on Gradle `8.13+` |
| `org.robolectric` / `test:core-ktx` | `4.16.1` / `1.7.0` | JVM unit + UI lifecycle testing |
| `desugar_jdk_libs` | `2.1.5` | Backports Java 17/Stream/Time APIs down to `minSdk 26` |

---

## 3. How the Product Layer Attaches to Launcher3

| Extension Seam | Implementation | Purpose |
| :--- | :--- | :--- |
| `Launcher` subclass | [`NothingLauncher`](../app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt) | Optical `RenderEffect` blur (`updateOpticalDepth`), dock glass, `PipStageOverlay` inside `DragLayer`, gestures, keyboard shortcuts (`Ctrl+K`/`Ctrl+D`/`Ctrl+Shift+C`/`Esc`), live `DevicePostureManager` observation, `onConfigurationChanged` updates |
| `LauncherOverlayManager` | [`EssentialSpaceOverlay`](../app/src/main/java/com/nothinglauncher/space/EssentialSpaceOverlay.kt) | In-process `-1` Today Space with live `w600dp` re-inflation, `BOOK` hinge spacing, checklist, timer, soundscape, media deck, and on-device digest |
| `AllAppsContainerView` override | [`NothingAllAppsContainerView`](../app/src/main/java/com/nothinglauncher/drawer/NothingAllAppsContainerView.kt) | Dynamic 1/2/3-column `LIST` mode, collapsible `CATEGORIES` (`MAIN` & `WORK`), right-edge `DotWaveIndexView`, detach-safe observer cleanup |
| Search controller seam | [`DrawerSearchBox`](../app/src/main/java/com/nothinglauncher/drawer/DrawerSearchBox.kt) via `LauncherBridge.installSearchAlgorithm()` | Swaps in [`NothingSearchAlgorithm`](../app/src/main/java/com/nothinglauncher/drawer/NothingSearchAlgorithm.kt) (matching both original titles & `customAppLabels`) + [`NothingSearchAdapterProvider`](../app/src/main/java/com/nothinglauncher/drawer/NothingSearchAdapterProvider.kt) |
| `ResourceBasedOverride` (`launcher_activity_logic_class`) | [`NothingIconLogic`](../app/src/main/java/com/nothinglauncher/icons/NothingIconLogic.kt) | Intercepts Home & Drawer icon rendering (`Pure` / `Ink` / `Glass` / `Matrix`), `Squircle` / `Circle` geometry, icon packs, custom icons & labels |
| `SettingsActivity` replacement | [`NothingSettingsActivity`](../app/src/main/java/com/nothinglauncher/settings/NothingSettingsActivity.kt) | Unified 1-column (phone) / 2-column Bento studio (tablet/foldable) preferences replacing `APPLICATION_PREFERENCES` |
| Resource overlay (`res.srcDirs`) | `app/src/main/res-launcher3-theme` | Generated by `tools/gen_nothing_theme.py`; replaces Material You tokens + adds pre-API-31 fallback colors |
| `CustomWidgetPlugin` (`R.array.custom_widget_providers`) | All 17 [`NothingWidget`](../app/src/main/java/com/nothinglauncher/widgets/NothingWidget.kt) subclasses | Append-only registry in [`nt_config.xml`](../app/src/main/res/values/nt_config.xml) |
| `src_ui_overrides` | `launcher3/src/overrides/java/.../PluginManagerWrapper.java` | Wires `CustomWidgetPlugin` providers into Launcher3's plugin loader |

---

## 4. Threading & Concurrency Model

| Thread / Executor | Owner | Workload |
| :--- | :--- | :--- |
| Main UI Thread | Android | Layout, Canvas draws, `LauncherStateStore` dispatch, zero blocking disk fsync (`apply()` only) |
| `MODEL_EXECUTOR` | Launcher3 | App loading, icon rendering off-thread (`NothingSearchAdapterProvider`), async app picker query (`MindfulPauseManager`) |
| `nt-tactile-engine` | [`TactileEngine`](../app/src/main/java/com/nothinglauncher/core/TactileEngine.kt) | Single daemon thread synthesizing PCM cues and playing pooled static `AudioTrack`s (max 6) |
| `FocusSoundEngine` worker | [`FocusSoundEngine`](../app/src/main/java/com/nothinglauncher/FocusSoundEngine.kt) | On-demand stereo DSP streaming thread (exits immediately on pause/stop/unplug/focus-loss); notifies listeners outside `stateLock` |
| `nt-media-halftone` | [`MediaSessionRepository`](../app/src/main/java/com/nothinglauncher/MediaSessionRepository.kt) | Single daemon thread quantizing album art to Bayer halftone dots + dominant vibrant color |
| Weather worker | [`WeatherRepository`](../app/src/main/java/com/nothinglauncher/WeatherRepository.kt) | On-demand HTTPS fetch with `@Volatile lastAttemptMs` and 5-minute offline backoff |

**Locking discipline fixed in v26:**
- Neither `FocusSoundEngine` nor `VoiceMemoRepository` invokes external callbacks while holding internal locks, preventing deadlocks when listeners read state or update UI.
- `MediaSessionRepository` isolates mutable artwork/session fields behind `stateLock` and `@Volatile` visibility.

---

## 5. Lifecycle, Memory Trim & Reflection Contract

1. **Ref-counted media hosts:** `NothingLauncher` (`"home"`), `DeskHudActivity` (`"desk"`), and `NothingDreamService` (`"dream"`) register through `LauncherBridge.attachMediaHost` / `detachMediaHost`. Stopping Home while launching Desk HUD never disconnects playback state.
2. **Global cache trimming:** `NothingApplication.onTrimMemory(level)` calls `LauncherBridge.trimCaches(level, releaseLow, releaseDeep)`:
   - *Low trim:* `DotFont`, `DotGridDrawable.clearTileCache()`, `IconFactory.trimMemory()`, `TactileEngine.trimMemory()` (releases pooled `AudioTrack`s).
   - *Deep trim:* `AppCategorizer`, `IconPackManager`, `NotificationDigestRepository`, `HardwareControlRepository`, `MediaSessionRepository`.
3. **R8 Reflection Contract:** Every class loaded dynamically via `R.array.custom_widget_providers`, `ResourceBasedOverride` `*_class` strings, and `AppsSearchContainerLayout.mSearchBarController` is kept via ProGuard/R8 rules and **verified directly against the minified release DEX** by [`tools/verify_release_reflection.py`](../tools/verify_release_reflection.py) at the end of every `assembleRelease` (**32 reflective targets checked, 0 problems** in v26).

---

## 6. Further Deep Dives

- Core layer internals: [`CORE_ENGINE.md`](CORE_ENGINE.md)
- Foldables, tablets & hinges: [`ADAPTIVE_DEVICES.md`](ADAPTIVE_DEVICES.md)
- Audio & haptics synthesis: [`AUDIO_AND_HAPTICS.md`](AUDIO_AND_HAPTICS.md)
- Visual design tokens: [`DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md)
- Privacy, encryption & permissions: [`PRIVACY_AND_SECURITY.md`](PRIVACY_AND_SECURITY.md)
- Zero-idle performance & APK metrics: [`PERFORMANCE_AND_BATTERY.md`](PERFORMANCE_AND_BATTERY.md)
