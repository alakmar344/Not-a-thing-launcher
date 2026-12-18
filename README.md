# Not-a-Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=d71921)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

An independent, minimalist Android home screen built for phones first and adaptive on big screens: crisp architectural hairlines, **Plus Jakarta Sans** editorial typography, smoked translucent glass, and surgical dot-matrix precision inside instrument widgets.

Under the hood it is **stock AOSP Launcher3** (`android-14.0.0_r75`) with the Not a Thing experience layered on top, so workspaces, folders, drag & drop, widget resizing, and app shortcuts follow stock Android cleanly.

**Version 24** · runs on Android 8.0 – 17 · targets Android 16 (API 36)

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawer.png" width="24%" alt="App drawer" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_customizeSheet.png" width="24%" alt="Customize" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeMono.png" width="24%" alt="Light mode" />
</p>

## What's new in v24 (Elevated Craft, Cute & Useful Pip, and Multi-Day Habit Log)

- **Multi-Day Interactive Habit Matrix & Midnight Rollover ([`HabitMatrixWidget`](app/src/main/java/com/nothinglauncher/widgets/HabitMatrixWidget.kt), [`DayRolloverWatcher`](app/src/main/java/com/nothinglauncher/DayRolloverWatcher.kt), [`CommandEngine`](app/src/main/java/com/nothinglauncher/search/CommandEngine.kt)):** Direct per-dot tapping across the 28-day (`7×4`) matrix, an interactive **Habit Log** sheet (`sheet_habit_log.xml`) with streak/best/28-day stats & habit presets, automatic calendar rollover via `DayRolloverWatcher` across widgets, `-1` Space, Desk HUD & Pip stage, and drawer `"log"` / `"habits"` / `"streak"` search commands.
- **Plush, Useful Pip Companion ([`MascotView`](app/src/main/java/com/nothinglauncher/MascotView.kt), [`PipCompanionSheet`](app/src/main/java/com/nothinglauncher/PipCompanionSheet.kt), [`PipStageOverlay`](app/src/main/java/com/nothinglauncher/pip/PipStageOverlay.kt), [`CompanionWidget`](app/src/main/java/com/nothinglauncher/widgets/CompanionWidget.kt)):** Refined Pip with curved feeler antenna, plush rounded ear pods, rose-peach blush cheeks, brighter Sky Steel palette, custom name tap-to-rename, inline checklist tasks & quick task composer, customizable primary tap action (`Whisper`, `Hub`, `Focus`, `Tasks`, `Habit`), look/flair/stage-size controls, and context-aware whispers without robotic telemetry jargon.
- **Tactile Materiality & Optical Depth ([`LiquidGlassDrawable`](app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt), [`IconFactory`](app/src/main/java/com/nothinglauncher/IconFactory.kt), [`DotGridDrawable`](app/src/main/java/com/nothinglauncher/DotGridDrawable.kt)):** Upgraded 3-stop sculpted frosted glass with optical edge bevels, higher-contrast dark slate studio tokens (`nt_ported.xml`, `nt_v12.xml`), satin multi-stop Mono/Glass icon housings, sculpted Media vinyl artwork, Hotseat accent dot & Search lens balance, and `CustomizeSheet` refinement.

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
`V17PolishAndShareTest`, `V18AtelierAndIconsTest`, `V19IosPolishTest`, `V20SignatureEditorialTest`,
`V22SoftMascotTest`, `V23_5PipAliveTest`, and `V24AestheticPipAndLogTest`).

## Docs

| | |
|---|---|
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Source layout, AOSP extension points, v24 subsystems, baseline profile, and R8 reflection contract |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Complete guide to Liquid Glass craft, Pip Companion, 28-day Habits, Setup Sharing, StandBy, Desk HUD & 16 widgets |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Visual golden tests (phone & tablet) and host notes |
| [`docs/RELEASING.md`](docs/RELEASING.md) | How builds are published and installed as updates; GitHub secret signing |
| [`CHANGELOG.md`](CHANGELOG.md) | Release history through v24 |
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
