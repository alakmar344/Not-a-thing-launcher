# Not a Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=4A5E82)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

**A calm, Matte Obsidian & Warm Gallery Paper Android home screen built on unmodified AOSP Launcher3 (`android-16.0.0_r4`)** — `#07080A` obsidian & `#F4F3EE` gallery paper surfaces, subtle dot-matrix time/telemetry, progressive customization placed cleanly at the end, zero trackers, and **0 fps at rest**.
Live site: [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app)
**Version 28.6** · Android 12 – 17 (`minSdk 31`, `compileSdk 37`, `targetSdk 37`) · AGP `9.4.1` · Gradle `9.9.4`

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Light Home (Frameless Hero)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Dark Home Ink (Matte Obsidian)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerMono.png" width="24%" alt="Dark Drawer (Bottom Search)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="Dark Drawer Smart Clusters" />
</p>

## Highlights in v28.6

- **Critical Runtime & Broadcast Fixes (Zero Edits to `third_party/aosp/**`):** Added `NothingWorkspace` + `launcher.xml` overlay guarding `DisabledWallpaperManager` NPE on headless/ATD Android 12 devices, removed `RECEIVER_NOT_EXPORTED` across all 12 system-broadcast receivers (`BATTERY_CHANGED`, screen on/off, time/date rollover, audio unplug) so broadcasts are no longer silently dropped on Android 12, fixed `LiquidGlassDrawable` tiny-bound crashes, and decomposed `NothingSettingsActivity.buildUnifiedSettings()` (eliminating the live Settings ANR).
- **Correctness, Touch & Accessibility Polish:** Handled unknown battery telemetry (`-1` → `--%`) and negative °C temperatures cleanly across `HardwareControlRepository`, `VitalsWidget`, and Today Space; fixed `VoiceMemoRepository` `/data/user/0` symlink validation, `WeatherRepository` hourly rain alignment & silent London fallback, ISO 8601 week math in `CommandEngine`, `MindfulPause` retry loops, multi-touch pointer indexing in `PipStageOverlay` and `EssentialSpaceOverlay`, `KineticMatrixView` Snake tail steering & Life motion gating, `42dp` accent swatch touch targets, and TalkBack labels across StandBy Desk HUD.
- **Performance & Theme Fidelity:** True `Color.BLACK` across `Background.BLACK` surfaces, cached `syncSystemBarAppearance()` preventing 120Hz bar churn, lazy `TactileEngine` worker initialization, shortened `MascotView` ambient particle lifetimes, recycled `MediaSessionRepository` art copies, and surface-aware dot tints across inverted widgets (**241/241 tests passing**, `verifyReleaseReflection`: 21 targets, 0 problems).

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
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current v28.6 phone, tablet & foldable visual goldens |
| [`docs/RELEASING.md`](docs/RELEASING.md) | CI pipeline, signing, testing, GitHub Pages setup & known limitations |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Setup, hard rules & extension recipes |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward direction (v28.7+) |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived prior-version docs |

Fonts: Plus Jakarta Sans (`licenses/`). See [`NOTICE`](NOTICE).
