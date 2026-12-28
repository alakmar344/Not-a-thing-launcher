# Not a Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=4A5E82)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

**A calm, Matte Obsidian & Warm Gallery Paper Android home screen built on unmodified AOSP Launcher3 (`android-16.0.0_r4`)** — `#07080A` obsidian & `#F4F3EE` gallery paper surfaces, subtle dot-matrix time/telemetry, progressive customization placed cleanly at the end, zero trackers, and **0 fps at rest**.
Live site: [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app)
**Version 29.0** · Android 12 – 17 (`minSdk 31`, `compileSdk 37`, `targetSdk 37`) · AGP `9.4.1` · Gradle `9.9.4`

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Light Home (Frameless Hero)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Dark Home Ink (Matte Obsidian)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerMono.png" width="24%" alt="Dark Drawer (Bottom Search)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="Dark Drawer Smart Clusters" />
</p>

## Highlights in v29.0

- **Security, Privacy & Reliability (Zero Edits to `third_party/aosp/**`):** Filtered Hidden Vault apps out of Mindful Pause pickers and `NothingSearchAlgorithm` fallbacks, routed `SmartFolderWidget` launches through Mindful Pause, validated `maxAppComponent`/`quickFolderApps` packages and stale hidden overrides during backup import, sandboxed `VoiceMemoRepository` paths with `prepareAsync()`, replaced daily usage summing with foreground-event screen time (excluding hidden apps & self), capped `CommandEngine` notes, disposed `DeviceAuthGate` payloads on revoke, fixed Smart Clusters blank-rebuild state, offloaded poster rendering/export/save, memo/calendar/vitals reads, and Smart Folder sorting off the main thread, and fixed `QrMatrixEncoder` ISO 18004 4-module quiet zone & `O(n²)` buffer copies.
- **WCAG AA Design System, Accessibility & Tactile Feel:** Raised light-mode accent and tertiary text tokens to WCAG AA (`#A84742`, `#945E21`, `#336F50`, `#5A606E`, `#5E6472`) and dark tertiary text (`#8991A1`), bumped interactive touch targets up to `44dp–48dp` with crisp ripples and unclipped Habit Matrix `"+ Log"` buttons, added TalkBack selection/check states and missing content descriptions across StandBy Desk HUD, Essential Space, Media, Smart Clusters, and Accent swatches, mirrored `NothingSwitch` and `SegmentedCapsuleView` for RTL, refined `Tactile` touch-slop/drag-out rebound and confirm haptics, enabled Android predictive-back opt-in, and replaced remaining hardcoded scrims/strings with theme tokens and localized resources.
- **Modern Web Docs & Test Coverage:** Upgraded the product website lightbox to native `<dialog closedby="any">` with OS-synced `color-scheme`, FOUC prevention, and reduced-motion polish, and added `V29_0CraftSecurityTest` (**251/251 tests passing across 36 suites**, `verifyReleaseReflection`: 21 targets, 0 problems).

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
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | Matte obsidian / warm paper WCAG AA tokens, Slate Indigo accent, Silk canvas, icons & Pip |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Frameless Hero, 17 widgets, bottom-anchored Drawer, Smart Clusters, Vault & Mindful Flow |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current v29.0 phone, tablet & foldable visual goldens |
| [`docs/RELEASING.md`](docs/RELEASING.md) | CI pipeline, signing, testing, GitHub Pages setup & known limitations |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Setup, hard rules & extension recipes |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward direction (v29.1+) |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived prior-version docs |

Fonts: Plus Jakarta Sans (`licenses/`). See [`NOTICE`](NOTICE).
