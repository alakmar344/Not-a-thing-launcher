# Not-a-Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=d71921)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

An independent, minimalist dot-matrix Android home screen built for phones first and adaptive on big screens (tablets, foldables, and docked displays): monochrome, dot-matrix, tactile — with hardware phosphor accents used where something needs your attention.

Under the hood it is **stock AOSP Launcher3** (`android-14.0.0_r75`) with the Not a Thing experience layered on top, so workspaces, folders, drag & drop, widget resizing, and app shortcuts follow stock Android cleanly.

**Version 16** · runs on Android 8.0 – 17 · targets Android 16 (API 36)

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawer.png" width="24%" alt="App drawer" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_customizeSheet.png" width="24%" alt="Customize" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeMono.png" width="24%" alt="Light mode" />
</p>

## What you get in v16

- **Live In-Place Theme Engine & Studio Polish:** Switching Hardware Accents, Night-Dim Dots, or Focus Mode inside Customize or Command Search propagates immediately across `DotGridDrawable`, `DrawerHeader` (with mode-active highlights), `HotseatSearchPill` (with live accent dot), and attached home widgets with zero launcher activity recreation. Settings selectors use native Nothing bottom sheets (`Sheets.showChoice`), and `NothingSwitch` renders an active hardware accent pinhole.
- **Upscaled Dot-Matrix Craft & Segmented `DotBarView` Telemetry:** Added [`DotBarView`](app/src/main/java/com/nothinglauncher/DotBarView.kt) segmented LED bars for Storage and RAM inside `-1` Dock Space + battery status badges, upgraded `AnalogDotClockView` with a 60-dot bezel dial & jewel hub, `DotRingGaugeView` with inner cardinal calibration pips & lead halos, `GlyphMatrixCanvasView` with a 12-dot core reactor ring, `KineticMatrixView` with Rich-tier LED glow halos, and `IconFactory` with dual-intensity `13×13` `DOTS` symbols and pooled `auxCanvas` reuse.
- **Daily Pomodoro Focus Sessions, Auto-Soundscapes & Battery Telemetry:** `FocusTimerRepository` tracks daily completed sessions & focus minutes (surfaced in Dock Space and Desk HUD) with optional `focusAutoSound` stream lifecycle, `VitalsWidget` cycles `Storage → RAM → Battery → Screen Time`, `QuickTogglesWidget` gains Obsidian/Paper/Glass surface support + 3-step ringer cycling, and Notification Digest rows display compact relative timestamps (`NOW`, `12M`, `3H`, `2D`).
- **Batch Surface Studio Presets & Expanded Dev Command Search:** Apply 1-tap surface presets (**Default**, **Studio Mix**, **All Obsidian**, **All Paper**, **All Glass**) across all 14 elements from Customize or Settings, and run radix conversions (`255 to hex`, `0xff to dec`, `10 to bin`), bill split/tip math (`split 120 by 4`, `tip 18% on 50`), calendar queries (`week`, `days until YYYY-MM-DD`), and live look/sound actions (`accent cobalt`, `bg black`, `rain`, `sessions`, `hub`) directly in Search (`/`).
- **Hardened Vault Isolation & Compact R8 Release (`3.17 MB` APK):** Biometric/`DeviceAuthGate`-locked JSON backup export/import (`not-a-thing-v16-setup.json`), optional `PBKDF2` + `AES-256-GCM` Hidden Vault encryption, `FLAG_SECURE` vault/confirm dialogs, `allowBackup="false"`, and ART Baseline Profile (`baseline-prof.txt`).

Full guide: [`docs/FEATURES.md`](docs/FEATURES.md).

## Install and update

Download **`app-release.apk`** from the newest [release](https://github.com/alakmar344/Not-a-thing-launcher/releases)
and set it as your home app (or launch **Not a Thing** from the drawer to open the guided Setup & Permissions Hub).
Every push to `main` or matching `v*` tag builds signed APKs that install over the previous build.
See [`docs/RELEASING.md`](docs/RELEASING.md) for signing and upgrade details.

> Upgrading from v14 or earlier? Uninstall once before installing v16: builds since v14.1 use the secret-managed release signing key.

## Build

Requires JDK 17 and Android SDK (`compileSdk 35`, `minSdk 26`, `targetSdk 36`).

```bash
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # R8-minified APK + verifyReleaseReflection check
./gradlew testDebugUnitTest    # unit, Robolectric, and Paparazzi golden tests
./gradlew recordPaparazziDebug # re-record screenshot goldens after a visual change
```

On Windows use `gradlew.bat`. Paparazzi screenshots run on JVM layoutlib without an emulator
(note: Windows Application Control environments that block `libicuuc_stubdata.dll` can still
run non-Paparazzi unit/Robolectric tests such as `VisualTierTest`, `LauncherRuntimeTest`,
`V13FeaturesTest`, `V14FeaturesTest`, `V14_1AuditFixesTest`, `V15FeaturesTest`,
`V15_5OptimizationTest`, `V15_6SecurityAndBundleTest`, and `V16UpscaleTest`).

## Docs

| | |
|---|---|
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Source layout, AOSP extension points, v16 subsystems, baseline profile, and R8 reflection contract |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Complete guide to v16 UI/UX upscale, telemetry, StandBy Screensaver, Kinetic Matrix, Digest, Soundscapes, Matrix Desk HUD, 13 widgets & Settings |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Visual golden tests (phone & tablet) and host notes |
| [`docs/RELEASING.md`](docs/RELEASING.md) | How builds are published and installed as updates; GitHub secret signing |
| [`CHANGELOG.md`](CHANGELOG.md) | Release history through v16 |
| [`NOTICE`](NOTICE) | Third-party copyrights, AOSP Apache 2.0 & font attributions, and trademark disclaimer |
| [`AGENTS.md`](AGENTS.md) | Rules for AI coding agents working in this repo |
| [`docs/archive/`](docs/archive/) | Archived documentation for v15.6, v15, v13, v12, and pre-v11.0 releases |

## Project layout

| Path | What it is |
|---|---|
| `app/` | The Not a Thing app (`com.nothinglauncher`): theme, `-1` Dock Space overlay, StandBy Dream, Matrix Desk HUD, 13 widgets, search, drawer, vault, settings |
| `launcher3/`, `iconloader/`, `animationlib/` | Gradle modules compiling upstream AOSP sources (`launcher3/src` holds stand-ins and `src_ui_overrides`) |
| `third_party/aosp/` | Unmodified AOSP Launcher3 + SystemUI libraries (`android-14.0.0_r75`) |
| `tools/` | Generators for Launcher3's flags and theme; R8 release-reflection verification |
| `keystore/` | Local release signing directory (git-ignored; CI loads signing key from GitHub Actions secrets) |

Fonts: Space Grotesk and Space Mono, SIL Open Font License (`licenses/`). See [`NOTICE`](NOTICE).
