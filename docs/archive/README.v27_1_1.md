# Not a Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=4A5E82)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

**A calm, Warm Executive Stationery Android home screen built on unmodified AOSP Launcher3 (`android-16.0.0_r4`)** — smooth porcelain & charcoal slate surfaces, subtle dot-matrix time/telemetry, progressive customization placed cleanly at the end, zero trackers, and **0 fps at rest**.

**Version 27.1.1** · Android 8.0 – 17 (`minSdk 26`, `compileSdk 37`, `targetSdk 37`) · AGP `9.4.1` · Gradle `9.9.4`

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Light Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeColor.png" width="24%" alt="Dark Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_customizeSheet.png" width="24%" alt="Appearance Sheet" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_settings.png" width="24%" alt="Preferences" />
</p>

## Highlights in v27.1.1

- **Widget Loading Fix (`NothingWidgetHolder`):** Fixed custom widgets turning blank or displaying `"Can't load widget"` after reboot or fresh install by preventing AOSP 16's `recycleExistingView()` from discarding in-process `NothingWidget` views, preserving tags on deferred real widgets, and recovering automatically after empty `AppWidgetManager` provider windows on early boot.
- **Refined G2 Continuous Squircle Icons (`OpticalShapes`):** Replaced the boxy superellipse polyline and double-thick sticker borders with analytic G2-continuous cubic Bézier squircles, matte ceramic fills, and a single hairline rim matching Warm Executive Stationery cards across icons, folders, drawer scrubber bubbles, and share posters.
- **Startup Crash Fix (`WidgetVisibilityTracker`, v27.1):** Probes API 36.1+ `AppWidgetHostView.startVisibilityTracking()` / `stopVisibilityTracking()` directly and unregisters the tracker's listeners without reflection.
- **Upgraded Android Foundation:** Vendored AOSP refreshed to **`android-16.0.0_r4`** (`msdllib`, native `NothingIconThemeFactory` Dagger binding, Dagger `2.61` + KSP `2.3.16`); `compileSdk` and `targetSdk` **37**; Gradle `9.9.4`, AGP `9.4.1`, Robolectric `4.18.1`, Paparazzi `2.0.0-alpha05.1`.
- **Warm Executive Stationery Aesthetic:** Warm porcelain light (`#F6F5F1` / `#FFFFFF`) and deep charcoal slate dark (`#101216` / `#181B22`), muted **Slate Indigo** default accent (`#4A5E82` / `#7E96C2`), hairline-free tonal cards, floating segmented capsule controls, unified dark StandBy battery tile, and `Plus Jakarta Sans` everywhere.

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
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Android 16 `r4` stack, seams, core engine, adaptive posture, battery, privacy & R8 |
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | Warm Executive Stationery tokens, Slate Indigo accent, Silk canvas, icons & Pip |
| [`docs/FEATURES.md`](docs/FEATURES.md) | 17 widgets, Drawer, Search, Vault, `-1` Today Space, StandBy & Mindful Flow |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current v27.1.1 phone, tablet & foldable visual goldens |
| [`docs/RELEASING.md`](docs/RELEASING.md) | CI pipeline, signing, testing & known limitations |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Setup, hard rules & extension recipes |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward direction (v28+) |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived prior-version docs |

Fonts: Plus Jakarta Sans (`licenses/`). See [`NOTICE`](NOTICE).
