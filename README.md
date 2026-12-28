# Not a Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=4A5E82)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

A calm, zero-telemetry Android home screen built on **unmodified AOSP Launcher3 (`android-16.0.0_r4`)** — Matte Obsidian (`#07080A`) and Warm Gallery Paper (`#F4F3EE`), WCAG AA legibility, a frameless Home Hero, a thumb-zone bottom-anchored App Drawer with Smart Clusters, 17 native widgets, and **0 fps at rest**.

- **Current Release:** [v29.0](https://github.com/alakmar344/Not-a-thing-launcher/releases/tag/v29.0) · Android 12–17 (`minSdk 31`, `compileSdk 37`, `targetSdk 37`) · `JDK 21` · `AGP 9.4.1` · `Gradle 9.9.4`
- **Product Website:** [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app) (source in [`docs/`](docs/))
- **Signed Release APK:** `app-release.apk` (`4.86 MB` / `5,095,575` bytes) — installs directly over any GitHub Release since `v14.1`

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Warm Gallery Paper Home with frameless Hero" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Matte Obsidian Home with Ink monochrome icons" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerMono.png" width="24%" alt="Bottom-anchored App Drawer grid" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="2x2 Smart Clusters drawer mode" />
</p>

## What Defines v29.0

- **Calm & Accessible Design System:** Matte Obsidian and Warm Gallery Paper paired with WCAG AA light-mode accents (`#A84742`, `#945E21`, `#336F50`, `#5A606E`) and tertiary text (`#5E6472` light / `#8991A1` dark), `40dp–48dp` interactive targets, crisp ripples, RTL mirroring, and TalkBack state/label coverage across Home, Drawer, Today Space, and StandBy Desk HUD.
- **Privacy & Security Hardening:** Hidden Vault apps are scrubbed from Drawer, Search (`targetPackage`), Mindful Pause pickers, Media, Notification Digest, Dream overlays, and daily foreground-event screen time. Smart Folder launches obey Mindful Pause, voice memos are path-confined with async playback, backup imports validate package names and clear stale hidden overrides, and encrypted Vault backups use **210,000 PBKDF2-HMAC-SHA256 iterations**.
- **Speed, Reliability & Verification:** Heavy poster, Smart Folder, calendar, memo, and vitals work runs off the main thread; QR sharing follows ISO 18004 (4-module quiet zone) with cached bit buffers; Smart Clusters rebuild reliably; predictive back is enabled on Entry Hub and StandBy Desk HUD. Verified by **251/251 tests across 36 suites** and **`verifyReleaseReflection` (21/21 targets, 0 problems)**.

## Quick Start

Install the signed **`app-release.apk`** from [Releases](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest), or build locally with **JDK 21+**, **Android SDK** (`platforms;android-37.0`, `build-tools;37.0.0`), and **Python 3**:

```bash
./gradlew recordPaparazziDebug   # regenerate screenshot goldens
./gradlew testDebugUnitTest      # 251 unit, Robolectric 4.18.1 & Paparazzi checks
./gradlew assembleDebug          # debug APK
./gradlew assembleRelease        # R8-minified APK + automatic verifyReleaseReflection
```

## Documentation

| Document | Contents |
| :--- | :--- |
| [`docs/index.html`](docs/index.html) | Interactive Matte Obsidian & Warm Gallery Paper product website |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Unmodified AOSP `android-16.0.0_r4` stack, seams, core engine, off-thread I/O, security & R8 |
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | WCAG AA color tokens, Accent palettes, typography, geometry, haptics, TalkBack & RTL |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Home Hero, all 17 widgets in provider order, Drawer, Smart Clusters, Vault, Space & StandBy |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current v29.0 phone, tablet & foldable Paparazzi goldens |
| [`docs/RELEASING.md`](docs/RELEASING.md) | CI pipeline, signing identity, v29.0 release metrics & known limitations |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Toolchain, hard rules, extension recipes & commit hygiene |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward direction (`v29.1+` and `v30+`) |
| [`AGENTS.md`](AGENTS.md) | Repository rules for coding agents |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived snapshots (v8 through v29.0) |

Fonts: Plus Jakarta Sans (`licenses/`). See [`NOTICE`](NOTICE).
