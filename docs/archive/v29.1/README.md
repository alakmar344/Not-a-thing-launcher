# Not a Thing Launcher

[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Release&color=4A5E82)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)
[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![License: Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-336F50)](LICENSE)
[![Get it on Obtainium](https://img.shields.io/badge/Get%20it%20on-Obtainium-1F2430)](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.nothinglauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Falakmar344%252FNot-a-thing-launcher%2522%252C%2522author%2522%253A%2522alakmar344%2522%252C%2522name%2522%253A%2522Not%2520a%2520Thing%2520Launcher%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%252C%255C%2522filterReleaseTitlesByRegEx%255C%2522%253A%255C%2522%255C%2522%252C%255C%2522filterReleaseNotesByRegEx%255C%2522%253A%255C%2522%255C%2522%252C%255C%2522verifyLatestTag%255C%2522%253Afalse%252C%255C%2522dontSortReleasesList%255C%2522%253Afalse%252C%255C%2522useLatestAssetDateAsReleaseDate%255C%2522%253Afalse%252C%255C%2522trackOnly%255C%2522%253Afalse%252C%255C%2522versionExtractionRegEx%255C%2522%253A%255C%2522%255C%2522%252C%255C%2522matchGroupToUse%255C%2522%253A%255C%2522%255C%2522%252C%255C%2522versionDetection%255C%2522%253Atrue%252C%255C%2522releaseDateAsVersion%255C%2522%253Afalse%252C%255C%2522useVersionCodeAsOSVersion%255C%2522%253Afalse%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522app-release%255C%255C%255C%255C.apk%2524%255C%2522%252C%255C%2522invertAPKFilter%255C%2522%253Afalse%252C%255C%2522autoApkFilterByArch%255C%2522%253Atrue%252C%255C%2522appName%255C%2522%253A%255C%2522Not%2520a%2520Thing%2520Launcher%255C%2522%252C%255C%2522shizukuPretendToBeGooglePlay%255C%2522%253Afalse%252C%255C%2522exemptFromBackgroundUpdates%255C%2522%253Afalse%252C%255C%2522skipUpdateNotifications%255C%2522%253Afalse%252C%255C%2522about%255C%2522%253A%255C%2522A%2520calm%252C%2520zero-telemetry%2520Android%2520home%2520screen%2520built%2520on%2520unmodified%2520AOSP%2520Launcher3%2520%2528android-16.0.0_r4%2529.%25204.86%2520MB%252C%25200%2520fps%2520at%2520rest%252C%252017%2520native%2520widgets%252C%2520and%2520QR%2520setup%2520sharing.%255C%2522%257D%2522%257D)

**A calm, zero-telemetry Android home screen built on unmodified AOSP Launcher3 (`android-16.0.0_r4`).**

Matte Obsidian (`#07080A`) and Warm Gallery Paper (`#F4F3EE`), WCAG AA legibility, a thumb-zone bottom-anchored App Drawer with Smart Clusters, **17 native widgets**, **Mindful Pause**, a **StandBy Desk HUD**, offline **QR setup sharing**, and **0 fps at rest** — all inside a **4.86 MB** open-source APK.

- **Website & Interactive Preview:** [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app) (source in [`docs/`](docs/))
- **Scan-to-Copy Setups:** [not-a-thing-launcher-docs.vercel.app/#setups](https://not-a-thing-launcher-docs.vercel.app/#setups)
- **Current Release:** [v29.1](https://github.com/alakmar344/Not-a-thing-launcher/releases/tag/v29.1) (`versionCode 2200`) · Android 12–17 (`minSdk 31`, `targetSdk 37`) · Signed release APK

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Warm Gallery Paper Home with frameless Hero" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Matte Obsidian Home with Ink monochrome icons" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="2x2 Smart Clusters drawer mode" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_widgetsShowcase.png" width="24%" alt="Native dot-matrix widgets showcase" />
</p>

## Why Not a Thing?

- **Calm & Accessible Craft:** Matte Obsidian and Warm Gallery Paper with WCAG AA light-mode accents (`#A84742`, `#945E21`, `#336F50`, `#5A606E`), `40dp–48dp` interactive targets, RTL mirroring, and TalkBack labels across Home, Drawer, Today Space, and StandBy Desk HUD.
- **Built-in Anti-Doomscroll & Focus:** `AccessibilityService`-free **Mindful Pause** breathing gate (`3s` / `5s` / `8s`) intercepts distracting apps across Home, Drawer, Shortcuts, and Smart Folders — alongside a 28-day Habit Matrix, Focus Timer, and Living Modes (`Auto`, `Standard`, `Deep Work`, `Zen`, `Night`).
- **Private & Offline-First:** Zero analytics, zero ads, zero Play Services. Hidden Vault apps are scrubbed from Drawer, Search, Media, Digest, Dream overlays, and screen-time math, with **210,000 PBKDF2-HMAC-SHA256 iterations** on encrypted backups.
- **Portable QR Setup Sharing:** Export or scan ISO 18004 `nothing://setup` QR posters to copy any look (theme, canvas, icons, shape, accent, drawer layout) in one tap — zero personal or hidden data ever leaves your phone.
- **Unmodified AOSP Reliability:** Built directly on upstream AOSP Launcher3 (`android-16.0.0_r4`) with **251/251 passing tests across 36 suites** and **`verifyReleaseReflection` (21/21 targets, 0 problems)**.

| | Not a Thing v29.1 | Ad-Supported / Sub Launchers | Stock OEM Launchers |
| :--- | :--- | :--- | :--- |
| **Ads & telemetry** | None (0 trackers) | Ads or paid tiers | Varies by OEM |
| **Price & license** | Free, Apache-2.0 | Often freemium / subscription | Proprietary |
| **APK size** | ~4.86 MB (signed) | 15–60 MB+ | System-bundled |
| **Idle battery** | 0 fps at rest + Ultra Eco | Often polls in background | Basic |
| **Setup sharing** | Offline `nothing://setup` QR | Proprietary or none | Rare |

## Install

1. **Direct APK (Recommended):** Download **`app-release.apk`** from [Releases](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest). Every release since `v14.1` shares the same 4096-bit RSA key and updates in place.
2. **Automatic Updates via [Obtainium](https://github.com/ImranR98/Obtainium):** Tap the **Get it on Obtainium** badge above, or import [`obtainium/com.nothinglauncher.json`](obtainium/com.nothinglauncher.json).
3. **F-Droid / IzzyOnDroid:** Repository includes Fastlane metadata ([`fastlane/metadata/android/en-US/`](fastlane/metadata/android/en-US/)), F-Droid recipe ([`fdroid/com.nothinglauncher.yml`](fdroid/com.nothinglauncher.yml)), stripped `DEPENDENCY_INFO_BLOCK`, pinned `versionCode`, and v2/v3-only release signing for reproducible builds.
4. **Verify Signature (optional):**
   ```text
   SHA-256: 9F:53:42:FE:6B:3A:C5:96:18:D7:DF:13:AC:3E:14:1F:03:7A:24:DD:9F:5B:4A:F3:A2:97:19:A7:53:69:5B:97
   ```

## Build from Source

Requires **JDK 21+**, **Android SDK** (`platforms;android-37.0`, `build-tools;37.0.0`), and **Python 3**:

```bash
./gradlew recordPaparazziDebug   # regenerate screenshot goldens
./gradlew testDebugUnitTest      # 251 unit, Robolectric 4.18.1 & Paparazzi checks
./gradlew assembleDebug          # debug APK
./gradlew assembleRelease        # R8-minified APK + automatic verifyReleaseReflection
```

## Documentation

| Document | Contents |
| :--- | :--- |
| [`docs/index.html`](docs/index.html) | Interactive product website & Scan-to-Copy QR setup gallery |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | Unmodified AOSP `android-16.0.0_r4` stack, seams, core engine, off-thread I/O, security & R8 |
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | WCAG AA color tokens, Accent palettes, typography, geometry, haptics, TalkBack & RTL |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Home Hero, all 17 widgets in provider order, Drawer, Smart Clusters, Vault, Space & StandBy |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current v29.0 phone, tablet & foldable Paparazzi goldens |
| [`docs/RELEASING.md`](docs/RELEASING.md) | CI pipeline, signing identity, v29.0 release metrics & known limitations |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Toolchain, hard rules, extension recipes & commit hygiene |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward direction (`v29.1+` and `v30+`) |
| [`AGENTS.md`](AGENTS.md) | Repository rules for coding agents |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived snapshots (v8 through v29.0) |

Fonts: Plus Jakarta Sans, Space Grotesk, Space Mono ([`licenses/`](licenses/)). See [`NOTICE`](NOTICE).
