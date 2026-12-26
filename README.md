# Not a Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=4A5E82)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

**A calm, Warm Executive Stationery Android home screen built on unmodified AOSP Launcher3 (`android-16.0.0_r4`)** — smooth porcelain & charcoal slate surfaces, subtle dot-matrix time/telemetry, progressive customization placed cleanly at the end, zero trackers, and **0 fps at rest**.
*(https://not-a-thing-launcher-docs.vercel.app)
**Version 27.6** · Android 8.0 – 17 (`minSdk 26`, `compileSdk 37`, `targetSdk 37`) · AGP `9.4.1` · Gradle `9.9.4`

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Light Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Dark Home Ink" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerMono.png" width="24%" alt="Dark Drawer Ink" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="Dark Drawer Groups" />
</p>

## Highlights in v27.6

- **Uniform Icons Across Home & App Drawer:** Added [`NothingBubbleTextView`](app/src/main/java/com/nothinglauncher/icons/NothingBubbleTextView.kt) overriding `shouldUseTheme() = true` across `all_apps_icon.xml`, `all_apps_icon_twoline.xml`, and `all_apps_prediction_row_icon.xml`; switched List rows and Recents slots to `NothingIconLogic.drawableForInfo()` (`FLAG_THEMED`); added `IconFactory.unwrapSyntheticAdaptive()` so legacy icons no longer show double-shrunk logos or white slabs; and bumped the theme cache key (`v2-`) so in-place upgrades rebuild stale cached drawer icons automatically.
- **Complete App Drawer Redesign:** Rebuilt the masthead with a subtle sheet grabber handle, bold `Apps` title, tabular count badge, paired `38dp` optical-disc `Vault`/`Preferences` buttons, a visible 3-way segmented mode bar (`Grid · List · Groups`), an elevated `50dp` search capsule with leading magnifying glass and accent focus ring, uniform themed Recents slots, spacious `60dp` List rows with accent section anchors and quiet inset dividers, rounded tonal Bento category cards (`CategoryCardDecoration`), vertical fading scroll edges, and a calm hairline-groove right-edge `DotWaveIndexView`.
- **Flagship Home Widgets & Surface Elevation:** Deepened dark slate (`#0D0F13` canvas / `#171B23` cards) and warmed light porcelain (`#F3F2ED` canvas / `#FFFFFF` cards) with harmonized `26dp` tile / `28dp` dock radii; redesigned `ClockWidget` with an editorial top date masthead, accent indicator dot, and bold `plus_jakarta_medium` numerals (plus contextual next-alarm cue); added a matching `Battery` eyebrow header, inner precision ring, and watchOS-style scaled `%` readout to `BatteryDotsView`; replaced the duplicate `Fri`/`Friday` label on `widget_calendar.xml` with an ISO week badge (`W52`); and polished `WeatherDotsView`, `widget_media_player.xml`, `widget_timer.xml`, `widget_habit_matrix.xml`, and `search_container_hotseat.xml`.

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
| [`docs/index.html`](docs/index.html) | Zero-dependency Warm Executive Stationery product site (GitHub Pages `/docs`) |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Android 16 `r4` stack, seams, core engine, adaptive posture, battery, privacy & R8 |
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | Warm Executive Stationery tokens, Slate Indigo accent, Silk canvas, icons & Pip |
| [`docs/FEATURES.md`](docs/FEATURES.md) | 17 widgets, Drawer, Search, Vault, `-1` Today Space, StandBy & Mindful Flow |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current v27.6 phone, tablet & foldable visual goldens |
| [`docs/RELEASING.md`](docs/RELEASING.md) | CI pipeline, signing, testing, GitHub Pages setup & known limitations |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Setup, hard rules & extension recipes |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward direction (v28+) |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived prior-version docs |

Fonts: Plus Jakarta Sans (`licenses/`). See [`NOTICE`](NOTICE).
