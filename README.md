# Not-a-Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=d71921)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

An independent, minimalist dot-matrix Android home screen built for phones first and adaptive on big screens (tablets, foldables, and docked displays): monochrome, dot-matrix, tactile — with hardware phosphor accents used where something needs your attention.

Under the hood it is **stock AOSP Launcher3** (`android-14.0.0_r75`) with the Not a Thing experience layered on top, so workspaces, folders, drag & drop, widget resizing, and app shortcuts follow stock Android cleanly.

**Version 17** · runs on Android 8.0 – 17 · targets Android 16 (API 36)

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawer.png" width="24%" alt="App drawer" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_customizeSheet.png" width="24%" alt="Customize" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeMono.png" width="24%" alt="Light mode" />
</p>

## What's new

- **Subtle Liquid Glass & Quiet Luxury Polish:** [`LiquidGlassDrawable`](app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt) brings directional `1dp` specular catchlight rims and smoked translucency to the floating Search Capsule, bottom sheets, `GLASS` widget surfaces (`SurfacePreset.LIQUID`), and optional `GLASS` circular icons alongside Wallpaper `DYNAMIC` accent extraction.
- **Decluttered Home Studio, Crisp Stencil Icons & Layout Lock:** [`CustomizeSheet`](app/src/main/java/com/nothinglauncher/home/CustomizeSheet.kt) groups customization into 4 calm sections (`Obsidian · Paper · Monolith · Liquid` look cards, `Mono · Dots · Glass · Color` icons + `Grid · Pure · Photo` canvas, inline accents, and `Share`); [`IconFactory`](app/src/main/java/com/nothinglauncher/IconFactory.kt) extracts sharp duotone stencils in `MONO`; per-app icon picking (`NothingShortcuts.CHANGE_ICON`) and `lockHomeLayout` drag protection ship out of the box.
- **Dot-Wave A–Z Drawer, Checklist `-1` Space & 2 Serene Widgets (15 Total):** Phone `-1` Space gains interactive tappable dot checklists and serene morning hierarchy; the App Drawer adds a Niagara-style right-edge [`DotWaveIndexView`](app/src/main/java/com/nothinglauncher/drawer/DotWaveIndexView.kt) A–Z thumb scrubber; and `Customize → Widgets` adds swipeable [`BentoStackWidget`](app/src/main/java/com/nothinglauncher/widgets/BentoStackWidget.kt) and 365-dot [`YearDotsWidget`](app/src/main/java/com/nothinglauncher/widgets/YearDotsWidget.kt).
- **5-Second Museum Setup Poster & `NT2:` QR Sharing (`3.08 MB` APK):** [`ShareSetupSheet`](app/src/main/java/com/nothinglauncher/share/ShareSetupSheet.kt) renders a `1080×1350` PNG home recipe poster with a pure-Kotlin dot-matrix QR (`nothing://setup?c=NT2:...`) and visual before/after import preview while keeping Hidden Vault data and private notes strictly isolated.
- **v16 Foundations:** Supersampled `3×3` `DOTS` icons, `DotBarView` telemetry, 4-pattern Matrix Desk HUD (`REACTOR` / `BREATHE` / `SPECTRUM` / `RADAR`), scientific/swatch Command Search, biometric/`DeviceAuthGate` locked Vault backups (`PBKDF2` + `AES-256-GCM`), and compiled ART Baseline Profile (`baseline-prof.txt`).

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
`V15_5OptimizationTest`, `V15_6SecurityAndBundleTest`, `V16UpscaleTest`, `V16DeepStudioTest`, and
`V17PolishAndShareTest`).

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
