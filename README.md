# Not a Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=c9524d)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

**A calm, hardware-inspired Android home screen built on unmodified AOSP Launcher3**—mobile-first, native on foldables and tablets, synthesized pocket audio, zero trackers, and **0 fps at rest**.

**Version 26** · Android 8.0 – 17 (`minSdk 26`, `targetSdk 36`, `compileSdk 35`) · **3.2 MB** R8-minified APK

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Dark Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_FoldableScreensTest_foldableUnfoldedDeskHud.png" width="24%" alt="Foldable Unfolded Desk HUD" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_BigScreenLightScreensTest_tabletBentoHomeLight.png" width="24%" alt="Light Tablet Bento" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeMono.png" width="24%" alt="Light Home" />
</p>

## Why v26 Is the Biggest Update Yet

- **Modernized Foundation (`gradle/libs.versions.toml`):** Gradle `8.14.9`, AGP `8.13.2`, Kotlin `2.2.21`, Material `1.14.0`, AndroidX Core `1.16.0`, Window `1.5.1`, RecyclerView `1.4.0`, Fragment `1.9.2`, DynamicAnimation `1.1.0`, ConstraintLayout `2.2.2`, ProfileInstaller `1.4.1`, Robolectric `4.16.1`, and Paparazzi `2.0.0-alpha02`.
- **Decoupled Core Architecture (`com.nothinglauncher.core.*`):** Typed [`LauncherStateStore`](docs/CORE_ENGINE.md#1-launcherstatestore) (replacing 12 wildcard pref listeners), single ref-counted [`SystemEventHub`](docs/CORE_ENGINE.md#2-systemeventhub), explicit [`LauncherBridge`](docs/CORE_ENGINE.md#3-launcherbridge) (ref-counted media hosts, global Mindful Pause interception, reflection seams, unified memory trim), and atomic `editBatch` writes.
- **Phones, Foldables & Tablets Native:** Live Jetpack WindowManager `1.5.1` [`DevicePostureManager`](docs/ADAPTIVE_DEVICES.md) with `BOOK`/`TABLETOP` hinge clearance, scroll-safe Desk HUD headers & 2×2 quick toggles, vertical Space timer card, dynamic `InvariantDeviceProfile` grids, and hardware keyboard shortcuts (`Ctrl+K`, `Ctrl+D`, `Ctrl+Shift+C`, `Esc`).
- **Studio Audio & Haptics Etiquette:** Unified zero-asset [`TactileEngine`](docs/AUDIO_AND_HAPTICS.md) synthesizing relay clicks and a 528 Hz singing-bowl Focus Bell on one pooled daemon thread—muted respectfully on Silent/Vibrate, Ultra Eco, and Zen/Night modes, with a live preview row in Settings.
- **Visual Craft, Privacy & Release Hardening:** WCAG AA contrast tuning on light & dark palettes, scroll-safe `CustomizeSheet`, **Render tier** selector, `HIDDEN_APPS` scrubbing across Media & Notification Digest, `hiddenIcons` encrypted backup parity, extracted UI strings, updated v26 ART Baseline Profile, and **`verifyReleaseReflection` (32 targets, 0 problems)**.

## Install & Quick Start

1. Download **`app-release.apk`** from the latest [GitHub Release](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest).
2. Install and set **Not a Thing** as your default Home app (or open **Not a Thing** in your drawer for the guided Setup & Permissions Hub).
3. All v14.1+ CI releases update cleanly in place (see [`docs/RELEASING.md`](docs/RELEASING.md)).

## Build & Verify

Requires JDK 17+ and Android SDK (`compileSdk 35`, `minSdk 26`, `targetSdk 36`).

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk (11 MB)
./gradlew assembleRelease      # R8-minified APK (3.2 MB) + verifyReleaseReflection
./gradlew testDebugUnitTest    # unit, Robolectric 4.16.1 & Paparazzi golden diffs
./gradlew recordPaparazziDebug # re-record screenshot goldens after UI changes
```

## Documentation Suite (`docs/INDEX.md`)

Start at **[`docs/INDEX.md`](docs/INDEX.md)** for role-based reading paths across all **14 v26 guides**:

| Area | Docs |
| :--- | :--- |
| **Product & Design** | [`PRODUCT_VISION.md`](docs/PRODUCT_VISION.md) · [`DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) · [`AUDIO_AND_HAPTICS.md`](docs/AUDIO_AND_HAPTICS.md) · [`FEATURES.md`](docs/FEATURES.md) · [`SCREENSHOTS.md`](docs/SCREENSHOTS.md) |
| **Engineering** | [`ARCHITECTURE.md`](docs/ARCHITECTURE.md) · [`CORE_ENGINE.md`](docs/CORE_ENGINE.md) · [`ADAPTIVE_DEVICES.md`](docs/ADAPTIVE_DEVICES.md) · [`PRIVACY_AND_SECURITY.md`](docs/PRIVACY_AND_SECURITY.md) · [`PERFORMANCE_AND_BATTERY.md`](docs/PERFORMANCE_AND_BATTERY.md) |
| **Process & Growth** | [`TESTING_AND_RELEASE.md`](docs/TESTING_AND_RELEASE.md) · [`CONTRIBUTING.md`](docs/CONTRIBUTING.md) · [`RELEASING.md`](docs/RELEASING.md) · [`ROADMAP.md`](docs/ROADMAP.md) · [`LAUNCH_KIT.md`](docs/LAUNCH_KIT.md) |
| **History** | [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) (preserved through v25) · [`NOTICE`](NOTICE) |

## Repository Layout

| Path | Description |
| :--- | :--- |
| `app/` | Product code (`com.nothinglauncher`: `core/`, theme, `-1` Essential Space, Desk HUD, StandBy Dream, 17 widgets, search, drawer, vault, QR setup sharing, settings) |
| `gradle/libs.versions.toml` | Centralized Gradle Version Catalog across all modules |
| `launcher3/`, `iconloader/`, `animationlib/` | Gradle wrappers compiling upstream AOSP sources (`src_ui_overrides` & config stand-ins) |
| `third_party/aosp/` | Unmodified AOSP Launcher3 + SystemUI (`android-14.0.0_r75`) |
| `tools/` | Flag/theme generators and `verify_release_reflection.py` |
| `docs/` | Brand-new v26 documentation library + `archive/` historical record |

Fonts: Plus Jakarta Sans, Space Grotesk, and Space Mono (`licenses/`). See [`NOTICE`](NOTICE).
