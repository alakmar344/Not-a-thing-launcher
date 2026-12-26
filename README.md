# Not a Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=4A5E82)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

**A calm, Matte Obsidian & Warm Gallery Paper Android home screen built on unmodified AOSP Launcher3 (`android-16.0.0_r4`)** — `#07080A` obsidian & `#F4F3EE` gallery paper surfaces, subtle dot-matrix time/telemetry, progressive customization placed cleanly at the end, zero trackers, and **0 fps at rest**.
Live site: [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app)
**Version 28.0** · Android 8.0 – 17 (`minSdk 26`, `compileSdk 37`, `targetSdk 37`) · AGP `9.4.1` · Gradle `9.9.4`

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Light Home (Frameless Hero)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Dark Home Ink (Matte Obsidian)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerMono.png" width="24%" alt="Dark Drawer (Bottom Search)" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="Dark Drawer Smart Clusters" />
</p>

## Highlights in v28.0

- **Bottom-Anchored App Drawer (Tesler's Law):** Replaced four stacked top chrome bars with a whisper grabber pill, a borderless 4-icon **Frequent** row (`NothingBubbleTextView` `FLAG_THEMED`) above a `0.5dp` hairline divider, a spacious vertical A–Z grid, a faint resting edge hairline scrubber (loupe & wave appear strictly while dragging), and a thumb-zone bottom **Search + `⋮` / `✕` capsule** with smooth IME lifting.
- **Bottom-Up Search & Progressive Disclosure:** Search results stack bottom-up (`reverseLayout = true`) so the best match (`Open` cue) rests right above the thumb and keyboard. Tapping **`⋮`** opens [`DrawerMenuSheet`](app/src/main/java/com/nothinglauncher/drawer/DrawerMenuSheet.kt) for `Grid · Smart · List`, labeled **Hidden Vault**, **Launcher Settings**, and a quiet `N apps` footer; **`Smart`** renders iOS App Library–style 2×2 cluster cards with [`SmartClusterSheet`](app/src/main/java/com/nothinglauncher/drawer/SmartClusterSheet.kt).
- **Frameless Home Hero & Compact `Search` Pill:** Bare editorial typography (`Sat, Dec 26 · W52`, bold tabular `10:09`, and quiet inline `• 78% · 21° Clear` telemetry) prints directly on matte obsidian (`#07080A`) or warm gallery paper (`#F4F3EE`) with zero card box or duplicate date, paired with generous top negative space and a compact centered `Search` pill hovering `12dp` above the grounded translucent Dock (Pip and boxed widgets remain opt-in).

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
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current v28.0 phone, tablet & foldable visual goldens |
| [`docs/RELEASING.md`](docs/RELEASING.md) | CI pipeline, signing, testing, GitHub Pages setup & known limitations |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Setup, hard rules & extension recipes |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward direction (v28.1+) |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived prior-version docs |

Fonts: Plus Jakarta Sans (`licenses/`). See [`NOTICE`](NOTICE).
