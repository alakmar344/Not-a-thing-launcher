# Not a Thing Launcher

[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Release&color=C41926)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)
[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![License: Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-336F50)](LICENSE)
[![Get it on Obtainium](https://img.shields.io/badge/Get%20it%20on-Obtainium-1F2430)](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.nothinglauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Falakmar344%252FNot-a-thing-launcher%2522%252C%2522author%2522%253A%2522alakmar344%2522%252C%2522name%2522%253A%2522Not%2520a%2520Thing%2520Launcher%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522app-release%255C%255C%255C%255.apk%2524%255C%2522%252C%255C%2522versionDetection%255C%2522%253Atrue%252C%255C%2522about%255C%2522%253A%255C%2522v2.0%253A%2520Documented%2520base%2520AOSP%2520Launcher3%2520customizations%252C%2520Lucent%2520Glass%25202.0%252C%2520M3%2520Expressive%2520springs%252C%2520Folder%2520Cover%2520Mode%252C%2520Batch-Edit%2520bar%252C%2520faster%2520cold-start%2520%2526%2520swipes%252C%2520and%2520hardened%2520security.%255C%2522%257D%2522%257D)

**v2.0 — Faster. Glassier. Yours.** A calm, zero-telemetry Android home screen combining **25 minimal, documented base AOSP Launcher3 (`android-16.0.0_r4`) customizations** ([`third_party/aosp/PATCHES.md`](third_party/aosp/PATCHES.md)) with our 5-module **`NothingEnv`** design and product layer.

- **Website & Interactive Preview:** [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app) (source in [`docs/`](docs/))
- **Current Release:** [v2.0](https://github.com/alakmar344/Not-a-thing-launcher/releases/tag/v2.0) (`versionCode 5000`) · Android 12–17 (`minSdk 31`, `targetSdk 37`) · Signed release APK (`6.27 MiB` / `6.57 MB`)
- **Upgrade Safe:** Keeps `com.nothinglauncher`, the same 4096-bit RSA signing key, and append-only widget IDs `0–19`.

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Lucent Paper Home with Geist Sans Hero" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Obsidian Home with Ink monochrome icons" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="2x2 Smart Clusters drawer mode" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_widgetsShowcase.png" width="24%" alt="Flagship dot-matrix widgets showcase" />
</p>

## What's New in v2.0

- **Customized Base AOSP Seams (`PATCHES.md`, 25 files):** Eliminated fragile search/widget reflection, `Folder` double-background draw, stacked opaque popup pills, hardcoded `google-sans-flex` popup fonts, and per-`onMeasure()` bottom-search layout fighting. Extended icon theming across Home, Drawer, Search, and Predictions (`BubbleTextView.sThemeAllDisplays`), enabled AOSP 16 expressive spring folders + MSDL haptics, and switched `AllAppsTransitionController` to an analytical damped-spring curve (`ζ=0.88`, `ω=19.5`).
- **Lucent Glass 2.0 & M3 Expressive Motion:** Directional **Contour Glow** optical rims, deterministic anti-banding micro-grain dither, reusable API 33+ AGSL `RuntimeShader` helper (`LucentGlassShader`), 4dp blur quantization with AMOLED blur bypass, zero `RenderEffect` on home dock/widgets, and new `SPATIAL_*`/`EFFECT_CRISP_*` spring tokens.
- **Folder Cover Mode, Batch-Edit Glass Bar & `DrawerFolderStore`:** Per-folder Cover Mode (tap launches lead item, swipe up opens the frosted folder), a floating frosted bottom action bar during multi-select (`BatchEditBar`), and a lightweight JSON store (`DrawerFolderStore`) ready for manual in-drawer folders alongside Smart Clusters.
- **Speed, Reliability & Security Hardening:** Cached `PowerManager.isPowerSaveMode` and `ThemeSnapshot`, stopped swipe-start widget wake storms, animated drawer IME lift via GPU `translationY`, fixed `baseline-prof.txt` descriptors and `plus_jakarta.xml` weights (and removed unused `space_mono*` assets), locked `LauncherProvider` to signature-level `READ_SETTINGS`/`WRITE_SETTINGS`, removed 4 unused privileged permissions and dead backup flags, hardened `DebloatActivity`/`DebloatEngine`/`VaultAuthActivity`/`BootPrefs`/`WeatherRepository`/`CollectorSheet`/`EssentialSpaceOverlay`, and enforced `verify_aosp_patches.py --manifest` plus tag-only release publishing in CI.

| | Not a Thing v2.0 | Ad-Supported / Sub Launchers | Stock OEM Launchers |
| :--- | :--- | :--- | :--- |
| **Ads & telemetry** | None (0 trackers) | Ads or paid tiers | Varies by OEM |
| **Base AOSP seams** | 25 tracked patches (`PATCHES.md`) | Proprietary forks | Locked vendor code |
| **Glass & motion** | Lucent Glass 2.0 + M3 springs | Heavy/unbounded blur | Varies by OEM |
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
python3 tools/verify_aosp_patches.py                # verify PATCHES.md tracks every AOSP edit
./gradlew recordPaparazziDebug                      # regenerate screenshot goldens
./gradlew testDebugUnitTest verifyPaparazziDebug  # unit, Robolectric 4.18.1 & strict golden checks
./gradlew assembleDebug                             # debug APK
./gradlew assembleRelease                           # R8-minified APK + automatic verifyReleaseReflection
```

## Documentation

| Document | Contents |
| :--- | :--- |
| [`docs/index.html`](docs/index.html) | Interactive v2.0 product website & Scan-to-Copy QR setup gallery |
| [`third_party/aosp/PATCHES.md`](third_party/aosp/PATCHES.md) | Ledger of all 25 documented base AOSP `android-16.0.0_r4` patches |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | 5-module `NothingEnv` + customized AOSP architecture, storage/Room, Shizuku IPC & R8 |
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | Lucent Glass 2.0, `DesignTokens`, `ThemeSnapshot`, M3 Expressive springs & WCAG AA ratios |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Folder Cover Mode, Batch-Edit bar, 6 Presets, 5-group Settings, Pixel Lab, Spotlight 2.0, 13 widgets, `-1 Space` & Debloater |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current phone, tablet & foldable Paparazzi goldens |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Toolchain, hard rules, AOSP patch ledger policy & verification |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward roadmap after v2.0 |
| [`AGENTS.md`](AGENTS.md) | Repository rules for coding agents |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived snapshots (v8 through `v1.5`) |

Fonts: Geist Sans, Geist Mono, Plus Jakarta Sans, Space Grotesk ([`licenses/`](licenses/)). See [`NOTICE`](NOTICE).
