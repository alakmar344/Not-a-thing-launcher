# Not-a-Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=d71921)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

An independent, minimalist Android home screen built for phones first and adaptive on big screens: crisp architectural hairlines, **Plus Jakarta Sans** editorial typography, smoked translucent glass, and surgical dot-matrix precision inside instrument widgets.

Under the hood it is **stock AOSP Launcher3** (`android-14.0.0_r75`) with the Not a Thing experience layered on top, so workspaces, folders, drag & drop, widget resizing, and app shortcuts follow stock Android cleanly.

**Version 25** · runs on Android 8.0 – 17 · targets Android 16 (API 36)

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawer.png" width="24%" alt="App drawer" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_customizeSheet.png" width="24%" alt="Customize" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeMono.png" width="24%" alt="Light mode" />
</p>

## What's new in v25 (Mindful Flow, Living Modes & True Zero-Idle Battery Engine)

- **Zero-Battery Mindful App-Launch Pause ([`MindfulPauseManager`](app/src/main/java/com/nothinglauncher/mindful/MindfulPauseManager.kt), [`BreathRingView`](app/src/main/java/com/nothinglauncher/mindful/BreathRingView.kt), `sheet_mindful_pause.xml`):** Intercepts distracting apps directly inside `NothingLauncher.startActivitySafely()` (no `AccessibilityService`, no `UsageStats` polling, 0% background battery) with a frosted 24-dot breathing gate, daily open counter, Daily Intention reminder, **`Stay focused`** impulse-saved counter, and one-shot delayed launch bypass. Add any app in 1 tap from its long-press menu (`Mindful pause`) or the async picker in Settings.
- **Context-Adaptive Living Modes & Daily Intention Widget ([`FocusModes`](app/src/main/java/com/nothinglauncher/mindful/FocusModes.kt), [`IntentionWidget`](app/src/main/java/com/nothinglauncher/widgets/IntentionWidget.kt)):** Switch between **Auto**, **Standard**, **Deep Work**, **Zen**, and **Night** (manual or opt-in zero-alarm time schedule) to adapt dot dimming, labels, whispers, accent warmth, and extra pause seconds. Adds the 17th home widget (**Daily Intention**) plus `mode`, `intent`, `pause`, and `eco` Command Search actions.
- **True Zero-Idle Battery Overhaul ([`MascotView`](app/src/main/java/com/nothinglauncher/MascotView.kt), [`HomeSurfaceVisibility`](app/src/main/java/com/nothinglauncher/perf/HomeSurfaceVisibility.kt), [`VisualTier`](app/src/main/java/com/nothinglauncher/perf/VisualTier.kt), [`NothingPrefs`](app/src/main/java/com/nothinglauncher/NothingPrefs.kt)):** Eliminated perpetual 22–31 fps Pip breathing & doze loops (resting Pip is now **0 fps**), defaulted clocks to minute-aligned wakeups (**60× fewer wakeups/hour**), added process-wide `ACTION_SCREEN_OFF` shutdown, gated `MediaDotsView` on occlusion/page visibility, switched `NothingPrefs` writes to non-blocking `apply()`, cached `MediaWidget` vinyl cover art & fixed nested `LayerDrawable` overdraw, split `CompassStepWidget` sensors with FIFO batching, throttled charging pulses, coalesced notification bursts (`900 ms`), lengthened weather retry backoff (`5 min`), filtered widget pref listeners, and added **Ultra Zero-Idle** mode.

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
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Source layout, AOSP extension points, v25 Mindful Flow & Zero-Idle subsystems, baseline profile, and R8 reflection contract |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Complete guide to Mindful Pause, Living Modes, Ultra Zero-Idle, Liquid Glass, Pip Companion, 28-day Habits, Setup Sharing, StandBy, Desk HUD & 17 widgets |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Visual golden tests (phone & tablet) and host notes |
| [`docs/RELEASING.md`](docs/RELEASING.md) | How builds are published and installed as updates; GitHub secret signing |
| [`CHANGELOG.md`](CHANGELOG.md) | Release history through v25 |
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
