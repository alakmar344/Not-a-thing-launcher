# Not-a-Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=d71921)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

An independent, minimalist Android home screen built for phones first and adaptive on big screens: crisp architectural hairlines, **Plus Jakarta Sans** editorial typography, smoked translucent glass, and surgical dot-matrix precision inside instrument widgets.

Under the hood it is **stock AOSP Launcher3** (`android-14.0.0_r75`) with the Not a Thing experience layered on top, so workspaces, folders, drag & drop, widget resizing, and app shortcuts follow stock Android cleanly.

**Version 26** · runs on Android 8.0 – 17 · targets Android 16 (API 36)

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawer.png" width="24%" alt="App drawer" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_customizeSheet.png" width="24%" alt="Customize" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeMono.png" width="24%" alt="Light mode" />
</p>

## What's new in v26 (Adaptive Architecture, Modern Toolchain & Studio Audio)

- **Modernized Foundation (`gradle/libs.versions.toml`):** Upgraded to Gradle `8.14.9`, AGP `8.13.2`, Kotlin `2.2.21`, Material `1.14.0`, AndroidX Core `1.16.0`, Window `1.5.1`, RecyclerView `1.4.0`, Fragment `1.9.2`, DynamicAnimation `1.1.0`, ConstraintLayout `2.2.2`, ProfileInstaller `1.4.1`, Robolectric `4.16.1`, and Paparazzi `2.0.0-alpha02` (keeping `compileSdk 35` for vendored AOSP `android-14` Launcher3 compatibility).
- **Decoupled Core Architecture (`com.nothinglauncher.core.*`):** Introduced [`LauncherStateStore`](app/src/main/java/com/nothinglauncher/core/LauncherStateStore.kt) (typed topic pub/sub + atomic `editBatch`, replacing 12 wildcard pref listeners), [`SystemEventHub`](app/src/main/java/com/nothinglauncher/core/SystemEventHub.kt) (single ref-counted event multiplexer + timezone-safe rollover keys), and [`LauncherBridge`](app/src/main/java/com/nothinglauncher/core/LauncherBridge.kt) (ref-counted media hosts, global Mindful Pause `LaunchInterceptor`, additive listener chains, reflection seams, and unified memory trim).
- **Mobile-First, Foldable & Tablet Native ([`DevicePostureManager`](app/src/main/java/com/nothinglauncher/core/DevicePostureManager.kt)):** Live Jetpack WindowManager `1.5.1` detection for cover screens, unfolded foldables (`600–720dp`), **Tabletop** & **Book** hinges, and tablets/desktops—with scroll-safe Desk HUD headers, roomy 2×2 quick toggles, reflowed Essential Space timer card, live rotation/fold handling, dynamic grid choices, and hardware keyboard shortcuts (`Ctrl+K`, `Ctrl+D`, `Ctrl+Shift+C`, `Esc`).
- **Unified Studio Audio & Haptics ([`TactileEngine`](app/src/main/java/com/nothinglauncher/core/TactileEngine.kt)):** One lightweight daemon thread synthesizing pocket relay clicks and a warm singing-bowl Focus Bell (pooled static `AudioTrack`s, zero bundled MP3s) that respects Silent/Vibrate, Ultra Eco, and Zen/Night modes—plus a **Preview Studio sound** button in Settings.
- **Visual Contrast, Localization & Release Hardening:** WCAG AA contrast tuning for light & dark `text_secondary`/`text_tertiary`, scroll-safe `CustomizeSheet` (no unnecessary `recreate()` on dot/black switch), wired **Render tier** (`Auto`/`Lite`/`Full`) selector, `hiddenIcons` backup parity, `HIDDEN_APPS` scrubbing across Media & Notification Digest, localized UI strings, updated v26 ART Baseline Profile, and expanded `verify_release_reflection.py` field checks.

Full guide: [`docs/FEATURES.md`](docs/FEATURES.md) · Direction: [`docs/ROADMAP.md`](docs/ROADMAP.md) · Launch Kit: [`docs/LAUNCH_KIT.md`](docs/LAUNCH_KIT.md).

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
run non-Paparazzi unit/Robolectric tests such as `V26ArchitectureAndAdaptiveTest`,
`V25MindfulFlowAndZeroIdleTest`, `V24AestheticPipAndLogTest`, and `VisualTierTest`).

## Docs

| | |
|---|---|
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Source layout, `core/` bridge, AOSP extension points, baseline profile, and R8 reflection contract |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Definite product direction from v26 through v29 |
| [`docs/LAUNCH_KIT.md`](docs/LAUNCH_KIT.md) | Ready-to-post Reddit drafts, 15s demo storyboard, FAQ, and comparison table |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Complete guide to Mindful Pause, Living Modes, Ultra Zero-Idle, Liquid Glass, Pip Companion, 28-day Habits, Setup Sharing, StandBy, Desk HUD & 17 widgets |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Visual golden tests (phone, foldable & tablet) and host notes |
| [`docs/RELEASING.md`](docs/RELEASING.md) | How builds are published and installed as updates; GitHub secret signing |
| [`CHANGELOG.md`](CHANGELOG.md) | Release history through v26 |
| [`NOTICE`](NOTICE) | Third-party copyrights, AOSP Apache 2.0 & font attributions, and trademark disclaimer |
| [`AGENTS.md`](AGENTS.md) | Rules for AI coding agents working in this repo |
| [`docs/archive/`](docs/archive/) | Archived documentation for v15.6, v15, v13, v12, and pre-v11.0 releases |

## Project layout

| Path | What it is |
|---|---|
| `app/` | The Not a Thing app (`com.nothinglauncher`): `core/`, theme, `-1` Essential Space, StandBy Dream, Matrix Desk HUD, 17 widgets, search, drawer, vault, QR setup sharing, settings |
| `gradle/libs.versions.toml` | Centralized Gradle Version Catalog across all modules |
| `launcher3/`, `iconloader/`, `animationlib/` | Gradle modules compiling upstream AOSP sources (`launcher3/src` holds stand-ins and `src_ui_overrides`) |
| `third_party/aosp/` | Unmodified AOSP Launcher3 + SystemUI libraries (`android-14.0.0_r75`) |
| `tools/` | Generators for Launcher3's flags and theme; R8 release-reflection verification |
| `keystore/` | Local release signing directory (git-ignored; CI loads signing key from GitHub Actions secrets) |

Fonts: Space Grotesk and Space Mono, SIL Open Font License (`licenses/`). See [`NOTICE`](NOTICE).
