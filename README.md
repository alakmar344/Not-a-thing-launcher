# Not a Thing Launcher

[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Release&color=C41926)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)
[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![License: Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-336F50)](LICENSE)
[![Get it on Obtainium](https://img.shields.io/badge/Get%20it%20on-Obtainium-1F2430)](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.nothinglauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Falakmar344%252FNot-a-thing-launcher%2522%252C%2522author%2522%253A%2522alakmar344%2522%252C%2522name%2522%253A%2522Not%2520a%2520Thing%2520Launcher%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522app-release%255C%255C%255C%255C.apk%2524%255C%2522%252C%255C%2522versionDetection%255C%2522%253Atrue%252C%255C%2522about%255C%2522%253A%255C%2522v1.0%253A%2520Signal%2520Red%2520%252B%2520Geist%2520%252B%2520Lucent%252C%252013%2520curated%2520widgets%252C%2520inline%2520Collector%252C%2520Pixel%2520Lab%252C%2520and%2520safe%2520Debloater%2520on%2520unmodified%2520AOSP%2520Launcher3.%255C%2522%257D%2522%257D)

**v1.0 — Minimize noise. Amplify what feels like home.** A calm, zero-telemetry Android home screen built on unmodified AOSP Launcher3 (`android-16.0.0_r4`).

**Signal Red** (`#C41926` light / `#FF525C` dark), **Geist Sans & Geist Mono**, unified **Lucent Paper & Obsidian** surfaces (`LucentSurfaceDrawable` + Frost slider + honest Android 12+ window blur on overlays), calm **1-screen onboarding**, strict **5-group Settings**, **smart app-first search** (`java-string-similarity`, MIT), **Lucent expanded folders**, **SpringMotion** physics with silent tactile defaults, **13 curated widgets** (+ 7 silent legacy IDs `0–19`), inline **-1 Space Collector**, **Mode 1 Instant Declutter**, **Shizuku Deep Debloater**, **Hidden Vault**, and **QR setup sharing** — **0 fps at rest**.

- **Website & Interactive Preview:** [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app) (source in [`docs/`](docs/))
- **Current Release:** [v1.0](https://github.com/alakmar344/Not-a-thing-launcher/releases/tag/v1.0) (`versionCode 4000`) · Android 12–17 (`minSdk 31`, `targetSdk 37`) · Signed release APK
- **Upgrade Safe:** Keeps `com.nothinglauncher`, the same 4096-bit RSA signing key, and append-only widget IDs `0–19` (silent `CompanionWidget` stub kept at index `15`).

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Lucent Paper Home with Geist Sans Hero" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Obsidian Home with Ink monochrome icons" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="2x2 Smart Clusters drawer mode" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_widgetsShowcase.png" width="24%" alt="Flagship dot-matrix widgets showcase" />
</p>

## Why Not a Thing v1.0?

- **One Cohesive Visual Identity:** Signal Red (`#C41926` / `#FF525C`), Geist Sans/Mono routed through `FontHelper` everywhere, and a single unified `LucentSurfaceDrawable` driven by Surface (`System`/`Paper`/`Obsidian`/`AMOLED`), Backdrop (`Wallpaper`/`Solid`/`Dots`), Look (`Classic`/`Lucent`/`Adaptive`), Frost, and 1 accent (presets clear custom HCT hue).
- **App-First Smart Search & Quiet Drawer:** `NothingSearchAlgorithm` keeps strong app matches (`score >= 75`) above commands, promotes exact answers/actions over weak fuzzy guesses, adds a capped recency tie-breaker, floats on a translucent Lucent backdrop with dismissible empty-state hint chips, and pairs with `DotWaveIndexView` and Lucent expanded folders.
- **Calm First, Power-User Last:** 1-screen onboarding (`Obsidian` / `Paper` / `Adaptive` + `Set as Default Home` + `Enter Home`) and a strict 5-group main Settings (`Appearance`, `Home & Layout`, `Gestures & Drawer`, `Tools & Privacy`, `System` + `Advanced → Pixel Lab`). StandBy HUD, Mindful Pause, alternate fonts, HCT Hue, and opt-in click audio live strictly in Pixel Lab.
- **Curated 13 Widgets & Inline Collector:** `widget_sections.xml` organizes **Essentials** (9) and **Extras** (4) natively, while 7 legacy widgets remain registered with `WIDGET_FEATURE_HIDE_FROM_PICKER` for upgrade safety. `-1 Space` embeds an inline `CollectorSheet` for offline stickers backed by Room.
- **Safe, Reversible Debloater:** **Mode 1 Instant Declutter** (zero root, zero Shizuku) tidies OEM/carrier clutter, duplicate utilities, unused 30+ day apps, and Android 15+ archived apps. **Mode 2 Deep Debloat** (optional Shizuku `--user 0`) enforces an immutable Apache-2.0 **AOSP + OEM bootloop denylist**, **hard-locks system-app batch actions offline**, writes pre-action Room rollback rows, and exports `restore-bloat.txt`.
- **Silent, Private & Verified:** Zero telemetry, zero ads, zero Play Services, synthesized click audio **OFF** by default, **266 passing tests**, **`verifyReleaseReflection` (24/24 targets, 0 problems)**, and stripped `DEPENDENCY_INFO_BLOCK` for F-Droid reproducible builds.

| | Not a Thing v1.0 | Ad-Supported / Sub Launchers | Stock OEM Launchers |
| :--- | :--- | :--- | :--- |
| **Ads & telemetry** | None (0 trackers) | Ads or paid tiers | Varies by OEM |
| **Price & license** | Free, Apache-2.0 | Often freemium / subscription | Proprietary |
| **APK size** | 6.10 MiB (R8 release) | 15–60 MB+ | System-bundled |
| **Idle battery** | 0 fps at rest + opt-in 3h weather | Often polls in background | Basic |
| **Debloater** | Mode 1 + Shizuku `--user 0` + OEM guard | None | None |
| **Setup sharing** | Offline `nothing://setup` QR | Proprietary or none | Rare |

## Install

1. **Direct APK (Recommended):** Download **`app-release.apk`** from [Releases](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest). Every release since `v14.1` shares the same 4096-bit RSA key and updates in place.
2. **Automatic Updates via [Obtainium](https://github.com/ImranR98/Obtainium):** Tap the **Get it on Obtainium** badge above, or import [`obtainium/com.nothinglauncher.json`](obtainium/com.nothinglauncher.json).
3. **F-Droid / IzzyOnDroid:** Fastlane metadata ([`fastlane/metadata/android/en-US/`](fastlane/metadata/android/en-US/)), F-Droid recipe ([`fdroid/com.nothinglauncher.yml`](fdroid/com.nothinglauncher.yml)), stripped `DEPENDENCY_INFO_BLOCK`, and v2/v3-only release signing.
4. **Verify Signature (optional):**
   ```text
   SHA-256: 9F:53:42:FE:6B:3A:C5:96:18:D7:DF:13:AC:3E:14:1F:03:7A:24:DD:9F:5B:4A:F3:A2:97:19:A7:53:69:5B:97
   ```

## Build from Source

Requires **JDK 21+**, **Android SDK** (`platforms;android-37.0`, `build-tools;37.0.0`), and **Python 3**:

```bash
./gradlew recordPaparazziDebug   # regenerate screenshot goldens
./gradlew testDebugUnitTest      # 266 unit, Robolectric 4.18.1 & Paparazzi checks
./gradlew assembleDebug          # debug APK
./gradlew assembleRelease        # R8-minified APK + automatic verifyReleaseReflection
```

## Documentation

| Document | Contents |
| :--- | :--- |
| [`docs/index.html`](docs/index.html) | Interactive v1.0 product website & Scan-to-Copy QR setup gallery |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | 5-module product architecture, unmodified AOSP `android-16.0.0_r4`, FOSS stack, `BootPrefs`/`DataStore`/`Room`, Shizuku IPC & R8 |
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | Signal Red, Geist Sans/Mono, unified `LucentSurfaceDrawable`, honest blur contract, `SpringMotion` & WCAG AA tokens |
| [`docs/FEATURES.md`](docs/FEATURES.md) | 1-screen onboarding, 13 curated widgets (+ 7 silent legacy), smart search, inline `-1 Space` Collector, 5-group Settings, Pixel Lab & Debloater |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current phone, tablet & foldable Paparazzi goldens |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Toolchain, hard rules, module seams & commit hygiene |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward roadmap after v1.0 |
| [`AGENTS.md`](AGENTS.md) | Repository rules for coding agents |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived snapshots (v8 through v29.1) |

Fonts: Geist Sans, Geist Mono, Plus Jakarta Sans, Space Grotesk, Space Mono ([`licenses/`](licenses/)). See [`NOTICE`](NOTICE).
