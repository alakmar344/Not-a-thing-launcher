# Not a Thing Launcher

[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Release&color=C41926)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)
[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![License: Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-336F50)](LICENSE)
[![Get it on Obtainium](https://img.shields.io/badge/Get%20it%20on-Obtainium-1F2430)](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.nothinglauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Falakmar344%252FNot-a-thing-launcher%2522%252C%2522author%2522%253A%2522alakmar344%2522%252C%2522name%2522%253A%2522Not%2520a%2520Thing%2520Launcher%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522app-release%255C%255C%255C%255.apk%2524%255C%2522%252C%255C%2522versionDetection%255C%2522%253Atrue%252C%255C%2522about%255C%2522%253A%255C%2522v1.5%253A%2520One%2520live%2520NothingEnv%2520ThemeSnapshot%2520system%2520across%2520Paper%252C%2520Obsidian%252C%2520AMOLED%252C%2520Corners%252C%2520Density%252C%2520Fonts%252C%2520Accents%252C%2520Widgets%252C%2520Space%2520%2526%2520Debloater%2520on%2520unmodified%2520AOSP%2520Launcher3.%255C%2522%257D%2522%257D)

**v1.5 — One system. Everywhere.** A calm, zero-telemetry Android home screen built on unmodified AOSP Launcher3 (`android-16.0.0_r4`).

Every surface—Home, App Drawer, Search, Smart Clusters, sheets, widgets, `-1 Space`, StandBy HUD, Dream, Onboarding, Pixel Lab, and Debloater—now reads from one live **`NothingEnv` (`BootPrefs` → `ThemeSnapshot` → `NothingThemeHost`)** environment. Change **Surface** (`Paper`/`Obsidian`/`AMOLED`/`System`), **Look** (`Classic`/`Lucent`/`Adaptive`), **Frost**, **Backdrop**, **Corner Language** (`Crisp`/`Balanced`/`Soft`), **Density** (`Compact`/`Standard`/`Airy`), **Font**, or **Accent** once and watch the entire launcher transform coherently with zero restarts and zero telemetry.

- **Website & Interactive Preview:** [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app) (source in [`docs/`](docs/))
- **Current Release:** [v1.5](https://github.com/alakmar344/Not-a-thing-launcher/releases/tag/v1.5) (`versionCode 4500`) · Android 12–17 (`minSdk 31`, `targetSdk 37`) · Signed release APK
- **Upgrade Safe:** Keeps `com.nothinglauncher`, the same 4096-bit RSA signing key, and append-only widget IDs `0–19`.

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Lucent Paper Home with Geist Sans Hero" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Obsidian Home with Ink monochrome icons" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="2x2 Smart Clusters drawer mode" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_widgetsShowcase.png" width="24%" alt="Flagship dot-matrix widgets showcase" />
</p>

## What's New in v1.5

- **One Live `ThemeSnapshot` Environment:** Unified `DesignTokens` (`#F4F3EF` Paper / `#111214` Obsidian / `#000000` AMOLED / Signal Red / Cobalt / Amber / Phosphor / Mono), Android 14+ `values-v34` system token parity (319 regenerated colors), live `FontAware` propagation, and `NothingThemeHost` across every activity and overlay.
- **Corner Language, Density Mode & 6 Theme Presets:** Scale corners (`Crisp`/`Balanced`/`Soft`) and spacing (`Compact`/`Standard`/`Airy`) everywhere live—including widgets via dynamic `ViewOutlineProvider`—or apply one of 6 full-system presets directly inside Customize Sheet.
- **Shared Controls & Full-System `NT3:` QR Sharing:** Unified `NothingControls` (`headerBar`, `circularIconButton`, `SegmentedCapsuleView`, `LucentSlider`, drag-to-dismiss), Universal Spotlight 2.0 routes (`amoled`, `corner`, `density`, `font`, `hue`, `debloat`, `vault`, `backup`), and compact `NT3:` setup QR codes with full `NT2:` backward compatibility.
- **Reliability & Safety Hardening:** Room schema export (`exportSchema = true`, no destructive fallback, `@Transaction` reorder), EXIF-safe Collector with orphan cleanup, posture-aware `-1 Space` coroutine lifecycle, zero-polling `HotseatSearchPill`, non-deadlocking Shizuku `DebloatUserService` stdout drain, active Recents protection in `HardBlocklist`, and `DISABLED` state fidelity on restore.

| | Not a Thing v1.5 | Ad-Supported / Sub Launchers | Stock OEM Launchers |
| :--- | :--- | :--- | :--- |
| **Ads & telemetry** | None (0 trackers) | Ads or paid tiers | Varies by OEM |
| **Live cohesive system** | One `ThemeSnapshot` · 0 restarts | Partial skins | Fragmented settings |
| **Idle battery** | 0 fps at rest + opt-in 3h weather | Often polls in background | Basic |
| **Debloater** | Mode 1 + Shizuku `--user 0` + OEM guard | None | None |
| **Setup sharing** | Offline `NT3:`/`NT2:` `nothing://setup` QR | Proprietary or none | Rare |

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
./gradlew recordPaparazziDebug                      # regenerate screenshot goldens
./gradlew testDebugUnitTest verifyPaparazziDebug  # unit, Robolectric 4.18.1 & strict golden checks
./gradlew assembleDebug                             # debug APK
./gradlew assembleRelease                           # R8-minified APK + automatic verifyReleaseReflection
```

## Documentation

| Document | Contents |
| :--- | :--- |
| [`docs/index.html`](docs/index.html) | Interactive v1.5 product website & Scan-to-Copy QR setup gallery |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | 5-module `NothingEnv` architecture, unmodified AOSP `android-16.0.0_r4`, storage/Room schemas, Shizuku IPC & R8 |
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | `DesignTokens`, `ThemeSnapshot`, AMOLED parity, Corner Language, Density, `NothingControls` & WCAG AA ratios |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Onboarding, 6 Theme Presets, 5-group Settings, Pixel Lab, Spotlight 2.0, 13 widgets, `-1 Space` & Debloater |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current phone, tablet & foldable Paparazzi goldens |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Toolchain, hard rules, module seams & verification |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward roadmap after v1.5 |
| [`AGENTS.md`](AGENTS.md) | Repository rules for coding agents |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived snapshots (v8 through `v1.0`) |

Fonts: Geist Sans, Geist Mono, Plus Jakarta Sans, Space Grotesk, Space Mono ([`licenses/`](licenses/)). See [`NOTICE`](NOTICE).
