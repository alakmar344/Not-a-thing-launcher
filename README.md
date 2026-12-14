# Not-a-Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=d71921)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

An independent, minimalist Android home screen built for phones first and adaptive on big screens: crisp architectural hairlines, **Plus Jakarta Sans** editorial typography, smoked translucent glass, and surgical dot-matrix precision inside instrument widgets.

Under the hood it is **stock AOSP Launcher3** (`android-14.0.0_r75`) with the Not a Thing experience layered on top, so workspaces, folders, drag & drop, widget resizing, and app shortcuts follow stock Android cleanly.

**Version 20** · runs on Android 8.0 – 17 · targets Android 16 (API 36)

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawer.png" width="24%" alt="App drawer" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_customizeSheet.png" width="24%" alt="Customize" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeMono.png" width="24%" alt="Light mode" />
</p>

## What's new in v20 (Signature Editorial & Precision Line)

- **Plus Jakarta Sans Typography & Hairline Craft ([`LiquidGlassDrawable`](app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt), [`NothingFolderIcon`](app/src/main/java/com/nothinglauncher/home/NothingFolderIcon.kt)):** Bundled `Plus Jakarta Sans` Light–Bold weights with tabular numerals across every surface, crisp `0.75–0.85dp` hairline strokes, frosted Squircle/Circle Home folders via `folder_icon.xml`, and `0.94x` edit-mode workspace depth in [`NothingLauncher`](app/src/main/java/com/nothinglauncher/home/NothingLauncher.kt).
- **Surgical Dot-Matrix Inside Widgets Only ([`BatteryDotsView`](app/src/main/java/com/nothinglauncher/BatteryDotsView.kt), [`WeatherDotsView`](app/src/main/java/com/nothinglauncher/WeatherDotsView.kt), [`MediaWidget`](app/src/main/java/com/nothinglauncher/widgets/MediaWidget.kt)):** Preserved high-precision dot dials and numerals inside suited widgets (36-dot battery dial around crisp `%`, Calendar dot-matrix day numeral + weekday pill, micro-dot weather art + Light temperature + shaded Bezier forecast curve, sculpted idle vinyl cover art + fluid waveform pills) while stripping Nothing-era copycat headers, red-dot section prefixes, and filler copy.
- **Decluttered Preferences & Calm Today Space ([`NothingSettingsActivity`](app/src/main/java/com/nothinglauncher/settings/NothingSettingsActivity.kt), [`EssentialSpaceOverlay`](app/src/main/java/com/nothinglauncher/space/EssentialSpaceOverlay.kt), [`bg_tile_light.xml`](app/src/main/res/drawable/bg_tile_light.xml)):** Concise single-line Settings cards without hardware diagnostics or verbose subtitles, Today view without `-1` RAM/Storage bars, opaque-ivory Alabaster card fix, and `40dp` blurred frosted sheets ([`Sheets`](app/src/main/java/com/nothinglauncher/Sheets.kt)).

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
`V15_5OptimizationTest`, `V15_6SecurityAndBundleTest`, `V16UpscaleTest`, `V16DeepStudioTest`, `V17PolishAndShareTest`, `V18AtelierAndIconsTest`, and
`V19IosPolishTest`).

## Docs

| | |
|---|---|
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Source layout, AOSP extension points, v16 subsystems, baseline profile, and R8 reflection contract |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Complete guide to Liquid Glass polish, Setup Sharing, StandBy Screensaver, Desk HUD, 15 widgets & Settings |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Visual golden tests (phone & tablet) and host notes |
| [`docs/RELEASING.md`](docs/RELEASING.md) | How builds are published and installed as updates; GitHub secret signing |
| [`CHANGELOG.md`](CHANGELOG.md) | Release history through v16 |
| [`NOTICE`](NOTICE) | Third-party copyrights, AOSP Apache 2.0 & font attributions, and trademark disclaimer |
| [`AGENTS.md`](AGENTS.md) | Rules for AI coding agents working in this repo |
| [`docs/archive/`](docs/archive/) | Archived documentation for v15.6, v15, v13, v12, and pre-v11.0 releases |

## Project layout

| Path | What it is |
|---|---|
| `app/` | The Not a Thing app (`com.nothinglauncher`): theme, `-1` Morning Space, StandBy Dream, Matrix Desk HUD, 15 widgets, search, drawer, vault, QR setup sharing, settings |
| `launcher3/`, `iconloader/`, `animationlib/` | Gradle modules compiling upstream AOSP sources (`launcher3/src` holds stand-ins and `src_ui_overrides`) |
| `third_party/aosp/` | Unmodified AOSP Launcher3 + SystemUI libraries (`android-14.0.0_r75`) |
| `tools/` | Generators for Launcher3's flags and theme; R8 release-reflection verification |
| `keystore/` | Local release signing directory (git-ignored; CI loads signing key from GitHub Actions secrets) |

Fonts: Space Grotesk and Space Mono, SIL Open Font License (`licenses/`). See [`NOTICE`](NOTICE).
