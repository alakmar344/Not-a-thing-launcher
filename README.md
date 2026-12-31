# Not a Thing Launcher

[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Release&color=4A5E82)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)
[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![License: Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-336F50)](LICENSE)
[![Get it on Obtainium](https://img.shields.io/badge/Get%20it%20on-Obtainium-1F2430)](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.nothinglauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Falakmar344%252FNot-a-thing-launcher%2522%252C%2522author%2522%253A%2522alakmar344%2522%252C%2522name%2522%253A%2522Not%2520a%2520Thing%2520Launcher%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522app-release%255C%255C%255C%255C.apk%2524%255C%2522%252C%255C%2522versionDetection%255C%2522%253Atrue%252C%255C%2522about%255C%2522%253A%255C%2522V0%2520reboot%253A%2520Geist%2520%252B%2520Lucent%252C%252020%2520widgets%252C%2520Pixel%2520Lab%252C%2520and%2520safe%2520Debloater%2520on%2520unmodified%2520AOSP%2520Launcher3.%255C%2522%257D%2522%257D)

**v0.1 — A calm, zero-telemetry Android home screen combining the best of Nothing OS 5, One UI 9, and Android 17 on unmodified AOSP Launcher3 (`android-16.0.0_r4`).**

Geist Sans & Geist Mono, **Lucent Paper & Obsidian** translucent surfaces with a Frost/Readability slider, **honest Android 12+ window blur on overlays**, custom **HCT Hue & Intensity** accents, **instant fuzzy search** (`java-string-similarity`, MIT), a **clean A–Z drawer**, **20 native widgets**, offline **Now Brief**, **Away Time**, **Collector**, **One UI 9.5 Folder Architect** (6 layouts), **Pixel Lab**, **Mode 1 Instant Declutter**, and a **hardened Shizuku Deep Debloater** — **0 fps at rest** with opt-in 3-hour weather refresh and screen-off receiver gating.

- **Website & Interactive Preview:** [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app) (source in [`docs/`](docs/))
- **Current Release:** [v0.1](https://github.com/alakmar344/Not-a-thing-launcher/releases/tag/v0.1) (`versionCode 3010`) · Android 12–17 (`minSdk 31`, `targetSdk 37`) · Signed release APK
- **Upgrade Safe:** Keeps `com.nothinglauncher`, the same 4096-bit RSA signing key, and append-only widget IDs `0–19`.

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Lucent Paper Home with Geist Sans Hero" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Obsidian Home with Ink monochrome icons" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="2x2 Smart Clusters drawer mode" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_widgetsShowcase.png" width="24%" alt="Native dot-matrix widgets showcase" />
</p>

## Why Not a Thing v0.1?

- **Fast, Forgiving Fuzzy Search & Clean Drawer:** Single-`TextWatcher` search running off `MODEL_EXECUTOR` with `info.debatty:java-string-similarity` (MIT: Damerau-Levenshtein + Jaro-Winkler), diacritic folding, non-blocking Contacts, and a calm empty state. The App Drawer opens directly to a jitter-free A–Z grid with no recently opened apps row.
- **Calm Idle Battery:** Opt-in `3h` weather polling (only when visible weather widgets are attached, skipping screen-off & Power Saver), screen-off receiver gating in `SystemEventHub`, interactivity-first `HomeSurfaceVisibility`, static dot-matrix clock colons by default, sleeping `KineticMatrixView` accelerometer, and cached `AwayTime`/`Collector` reads.
- **Clean First, Pixel-by-Pixel Last ("Free Windows" UX):** Calm defaults lead (`Geist Sans`, `Lucent` at 70% Frost floor, 5-group Settings with instant search), while deep customization (`Pixel Lab`: fonts, HCT Hue `0°–360°` & Intensity, wallpaper-tinted `v3-` icons, 6 Folder Architect layouts, optional Pip companion) sits neatly under Advanced.
- **Built on FOSS Public Libraries:** Replaces fragile hand-rolled code with `kotlinx.serialization`, `DataStore` (+ synchronous `BootPrefs`), `Room`, `OkHttp 4.12`, `WorkManager`, `androidx.biometric`, `ZXing Core`, `exp4j`, `java-string-similarity`, `Palette`, `DynamicAnimation`, Material Components `1.14.0`, and optional MIT `Shizuku 13.1.5`.
- **Honest Android 12+ Blur:** Live `Window.setBackgroundBlurRadius()` strictly on full overlay windows/sheets (reacting live to `isCrossWindowBlurEnabled` with satin fallback). Dock, Search pill & widgets over live wallpapers use crisp translucent satin + `0.6dp` optical rim + WCAG AA contrast floor.
- **Safe, Reversible Debloater:** **Mode 1 Instant Declutter** (zero root, zero Shizuku) tidies OEM/carrier clutter, duplicate utilities, unused 30+ day apps, and Android 15+ archived apps. **Mode 2 Deep Debloat** (optional Shizuku `--user 0`) enforces an immutable Apache-2.0 **AOSP + OEM bootloop denylist**, **hard-locks system-app batch actions offline**, writes pre-action Room rollback rows, and exports `restore-bloat.txt`.
- **Private & Verified:** Zero telemetry, zero ads, zero Play Services, **288 passing tests**, **`verifyReleaseReflection` (24/24 targets, 0 problems)**, and stripped `DEPENDENCY_INFO_BLOCK` for F-Droid reproducible builds.

| | Not a Thing v0.1 | Ad-Supported / Sub Launchers | Stock OEM Launchers |
| :--- | :--- | :--- | :--- |
| **Ads & telemetry** | None (0 trackers) | Ads or paid tiers | Varies by OEM |
| **Price & license** | Free, Apache-2.0 | Often freemium / subscription | Proprietary |
| **APK size** | 6.11 MiB (R8 release) | 15–60 MB+ | System-bundled |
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
./gradlew testDebugUnitTest      # 288 unit, Robolectric 4.18.1 & Paparazzi checks
./gradlew assembleDebug          # debug APK
./gradlew assembleRelease        # R8-minified APK + automatic verifyReleaseReflection
```

## Documentation

| Document | Contents |
| :--- | :--- |
| [`docs/index.html`](docs/index.html) | Interactive v0.1 product website & Scan-to-Copy QR setup gallery |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | 6-module architecture, unmodified AOSP `android-16.0.0_r4`, FOSS stack, `BootPrefs`/`DataStore`/`Room`, Shizuku IPC & R8 |
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | Geist Sans/Mono, Lucent Paper & Obsidian, honest blur contract, HCT Hue/Intensity & WCAG AA tokens |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Home Hero, all 20 widgets (`0–19`), fuzzy search, clean A–Z drawer, Now Brief, Away Time, Collector, Folder Architect, Pixel Lab & Debloater |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current phone, tablet & foldable Paparazzi goldens |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Toolchain, hard rules, module seams & commit hygiene |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward roadmap (`v0.x` polish & community feedback) |
| [`AGENTS.md`](AGENTS.md) | Repository rules for coding agents |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived snapshots (v8 through v29.1) |

Fonts: Geist Sans, Geist Mono, Plus Jakarta Sans, Space Grotesk, Space Mono ([`licenses/`](licenses/)). See [`NOTICE`](NOTICE).
