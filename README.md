# Not a Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=4A5E82)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

**A calm, Matte Obsidian & Warm Gallery Paper Android home screen built on unmodified AOSP Launcher3 (`android-16.0.0_r4`)** — `#07080A` obsidian & `#F4F3EE` gallery paper surfaces, subtle dot-matrix time/telemetry, progressive customization placed cleanly at the end, zero trackers, and **0 fps at rest**.
Live site: [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app)
**Version 28.5** · Android 12 – 17 (`minSdk 31`, `compileSdk 37`, `targetSdk 37`) · AGP `9.4.1` · Gradle `9.9.4`

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Light Home (Frameless Hero)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Dark Home Ink (Matte Obsidian)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerMono.png" width="24%" alt="Dark Drawer (Bottom Search)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="Dark Drawer Smart Clusters" />
</p>

## Highlights in v28.5

- **Runtime Reliability & Android 12–17 Hardening:** Raised `minSdk` to **31** (Android 12+) to eliminate API 26–30 Launcher3 crashes, gated `enable_support_for_archiving` to API 35+, added `BitmapRenderer` software fallback for `DotRenderer` (`Gralloc4` GPUs), added nullable `FirstScreenBroadcastHelperCompat`, fixed the Android 12/12L Back-button crash in `NothingLauncher.onBackPressed()`, and kept `CustomWidgetPlugin` intact under R8.
- **Live Android 12 UI & Polish Fixes:** Fixed white status bar icons over the Light Paper App Drawer, removed sharp focus rings on the Search pill and Home return icons, added a smooth bottom fade scrim under the floating Search capsule, stacked Accent rows cleanly in both Entry Hub and Appearance Sheet (zero label truncation), added top/bottom status-bar scrims in Entry Hub and Settings, aligned `StandBy & Focus`, title-cased weather conditions, and added ISO 8601 week math (`DateWeekUtils`).
- **Bottom-Anchored App Drawer & Frameless Home Hero:** Whisper grabber pill, borderless 4-icon **Frequent** row, bottom-up search (`reverseLayout = true`), `⋮` `DrawerMenuSheet` (`Grid · Smart · List`, **Hidden Vault**, **Launcher Settings**), 2×2 Smart Clusters, and calm editorial `10:09` Hero directly on Matte Obsidian (`#07080A`) or Warm Gallery Paper (`#F4F3EE`).

## Install & Build

Download **`app-release.apk`** from [Releases](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest) (all v14.1+ CI releases update in place).

Requires **JDK 21+** and Android SDK (`platforms;android-37.0`, `build-tools;37.0.0`):
```bash
./gradlew recordPaparazziDebug   # regenerate screenshot goldens
./gradlew testDebugUnitTest      # unit, Robolectric 4.18.1 & Paparazzi tests
./gradlew assembleDebug          # debug APK
./gradlew assembleRelease        # R8-minified APK + verifyReleaseReflection
```

## Documentation

| Doc | Scope |
| :--- | :--- |
| [`docs/index.html`](docs/index.html) | Zero-dependency Matte Obsidian & Warm Gallery Paper product site (GitHub Pages `/docs`) |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Android 16 `r4` stack, seams, core engine, adaptive posture, battery, privacy & R8 |
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | Matte obsidian / warm paper tokens, Slate Indigo accent, Silk canvas, icons & Pip |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Frameless Hero, 17 widgets, bottom-anchored Drawer, Smart Clusters, Vault & Mindful Flow |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current v28.5 phone, tablet & foldable visual goldens |
| [`docs/RELEASING.md`](docs/RELEASING.md) | CI pipeline, signing, testing, GitHub Pages setup & known limitations |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Setup, hard rules & extension recipes |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward direction (v28.6+) |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived prior-version docs |

Fonts: Plus Jakarta Sans (`licenses/`). See [`NOTICE`](NOTICE).
