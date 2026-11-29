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

- **Live Home Studio & In-Place Theme Engine:** Long-press **Customize** now opens an inline Home Studio with live **Icon Aesthetic (`MONO` / `DOTS` / `COLOR`)**, **Backdrop (`DOTS` / `BLACK` / `WALL`)**, quick toggles (`Sec`, `Labels`, `Focus`), **Surfaces**, and **Hardware Accent** swatches — updating `DotGridDrawable`, `DrawerHeader`, `HotseatSearchPill`, and attached widgets live via `AccentTheme` listeners without recreating the activity (`DOTS` ↔ `BLACK`). Settings pickers use frosted `Sheets.showChoice` bottom sheets.
- **Supersampled `3×3` Icon Engine, Segmented `DotBarView` & Custom View Craft:** [`IconFactory`](app/src/main/java/com/nothinglauncher/IconFactory.kt) renders `DOTS` icons from a `39×39` supersampled box filter into 4-tier `13×13` LED dots with zero per-icon allocations; [`DotBarView`](app/src/main/java/com/nothinglauncher/DotBarView.kt) powers Dock Space Storage/RAM bars and Setup Hub's 7-dot System Readiness meter; and `DotMatrixView` corner pips, `AnalogDotClockView` 60-dot bezel, `DotRingGaugeView` + `BatteryDotsView` cardinal pips/halos, `HabitMatrixWidget` `BEST XD` records, and `NothingSwitch` pinholes complete the craft.
- **4-Pattern Matrix Desk HUD, DSP Spectral Soundscapes & Rich Weather:** [`GlyphMatrixCanvasView`](app/src/main/java/com/nothinglauncher/GlyphMatrixCanvasView.kt) switches live between **REACTOR**, **BREATHE** (4-4-6 cadence prompts), **SPECTRUM** (16-bar EQ driven by [`FocusSoundEngine`](app/src/main/java/com/nothinglauncher/FocusSoundEngine.kt) spectral bands + `LVL` gain control), and **RADAR**, while Desk HUD Focus mode adds 1-tap `5M/15M/25M/45M` presets and daily focus counters. Tapping [`WeatherWidget`](app/src/main/java/com/nothinglauncher/widgets/WeatherWidget.kt) cycles `Overview H/L + Wind → Feels Like / Humidity / UV → 12H Peak & Rain %` over bounded sparklines.
- **Scientific Command Search, Collapsible Smart Drawer & App Stack Filter:** Command Search (`/` or drawer) evaluates scientific math (`=sqrt(...)`, `cos`, `pi`, `+20%`), radix/bill/calendar queries, speed/volume/area/energy/angle units, and live circular **color swatches** on `#HEX`/`rgb(...)` results; `CATS` drawer sections collapse/expand in-place (`catChevron`), and `SmartFolderWidget` includes live app search filtering.
- **Hardened Vault Isolation & Compact R8 Release (`3.19 MB` APK):** Biometric/`DeviceAuthGate`-locked JSON backup export/import (`not-a-thing-v16-setup.json`), optional `PBKDF2` + `AES-256-GCM` Hidden Vault encryption, `FLAG_SECURE` vault/confirm dialogs, `allowBackup="false"`, and compiled ART Baseline Profile (`baseline-prof.txt`).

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
`V15_5OptimizationTest`, `V15_6SecurityAndBundleTest`, `V16UpscaleTest`, and
`V16DeepStudioTest`).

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
