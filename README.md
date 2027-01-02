# Not a Thing Launcher

[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Release&color=C41926)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)
[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![License: Apache-2.0](https://img.shields.io/badge/License-Apache--2.0-336F50)](LICENSE)
[![Get it on Obtainium](https://img.shields.io/badge/Get%20it%20on-Obtainium-1F2430)](https://apps.obtainium.imranr.dev/redirect?r=obtainium%3A%2F%2Fapp%2F%257B%2522id%2522%253A%2522com.nothinglauncher%2522%252C%2522url%2522%253A%2522https%253A%252F%252Fgithub.com%252Falakmar344%252FNot-a-thing-launcher%2522%252C%2522author%2522%253A%2522alakmar344%2522%252C%2522name%2522%253A%2522Not%2520a%2520Thing%2520Launcher%2522%252C%2522preferredApkIndex%2522%253A0%252C%2522additionalSettings%2522%253A%2522%257B%255C%2522includePrereleases%255C%2522%253Afalse%252C%255C%2522fallbackToOlderReleases%255C%2522%253Atrue%252C%255C%2522apkFilterRegEx%255C%2522%253A%255C%2522app-release%255C%255C%255C%255.apk%2524%255C%2522%252C%255C%2522versionDetection%255C%2522%253Atrue%252C%255C%2522about%255C%2522%253A%255C%2522v2.1%253A%2520Full%2520v2%2520AOSP%2520plan%2520%25E2%2580%2594%252033%2520patches%252C%2520live%2520AGSL%2520SDF%2520glass%252C%2520blur%2520split%252C%2520real%2520springs%252C%2520Drawer%2520Folders%2520UI%252C%2520predictive%2520back%252C%2520and%2520lazy%2520Space.%255C%2522%257D%2522%257D)

**v2.1 — Faster. Glassier. Yours.** A calm, zero-telemetry Android home screen combining **33 minimal, documented base AOSP Launcher3 (`android-16.0.0_r4`) customizations** ([`third_party/aosp/PATCHES.md`](third_party/aosp/PATCHES.md)) with our 5-module **`NothingEnv`** design and product layer.

- **Website & Interactive Preview:** [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app) (source in [`docs/`](docs/))
- **Current Release:** [v2.1](https://github.com/alakmar344/Not-a-thing-launcher/releases/tag/v2.1) (`versionCode 5100`) · Android 12–17 (`minSdk 31`, `targetSdk 37`) · Release APK (`6.28 MiB` / `6.59 MB` unsigned local)
- **Upgrade Safe:** Keeps `com.nothinglauncher`, the same 4096-bit RSA signing key, and append-only widget IDs `0–19`.

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Lucent Paper Home with Geist Sans Hero" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Obsidian Home with Ink monochrome icons" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="2x2 Smart Clusters drawer mode" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_widgetsShowcase.png" width="24%" alt="Flagship dot-matrix widgets showcase" />
</p>

## What's New in v2.1

- **Live AGSL SDF Glass & Blur Split (`LucentGlassShader`, `LucentSurfaceDrawable`, `PixelLabActivity`):** The API 33+ rounded-box SDF AGSL contour bevel shader now renders live across cards, pills, docks, sheets, and clusters (auto-disabled on AMOLED, Classic, Lite, and Ultra Eco), alongside separate **Visual Blur** (settled) and **Animation Blur** (live drag/spring) toggles in Pixel Lab. Home dock, search pill, and widgets remain zero-`RenderEffect` over live wallpapers.
- **Full AOSP Motion, Physics & Visual Seams (`33` tracked patches vs. `v1.5`):** Real velocity-handoff `SpringAnimation` in `AllAppsTransitionController`, damped `DragView` velocity tilt (`±6.5°`), `SpringRelativeLayout` rubber-band spring overscroll, `PageIndicatorDots` spring glide, `ArrowPopup` `0.5dp` hairline dividers + expressive open/close curve, guarded `DeepShortcutTextView` font override, live `RoundedCornerEnforcement` corner scaling synced to `CornerLanguage`, `DotRenderer` high-contrast notification dot borders, non-blocking `PinRequestHelper`, `DatabaseHelper` wipe error logging, and 4 additional AOSP 16 flags (`clear_scrim_on_reset`, `use_new_icon_for_archived_apps`, `restore_archived_app_icons_from_db`, `enable_launcher_visual_refresh`).
- **Manual In-Drawer Folders UI (`DrawerFoldersSheet`):** New **Drawer Folders** entry in the drawer menu (`⋮`) lets users create, rename, edit, open, and delete custom folders pinned ahead of auto Smart Clusters (deduplicated from auto buckets).
- **Predictive Back Scrub & Performance:** API 34+ 1:1 predictive back scrub for `-1 Space` and `BatchEditBar` (preserving AOSP priority order), lazy `-1 Space` XML mounting on first gesture/open, `BatteryDotsView` consolidated onto `SystemEventHub`, hoisted `Tactile.press` listeners out of cluster binds, zero-alpha `DotGridDrawable` overdraw skipping, and cached `measureText()` widths in clock, battery, and weather views.

| | Not a Thing v2.1 | Ad-Supported / Sub Launchers | Stock OEM Launchers |
| :--- | :--- | :--- | :--- |
| **Ads & telemetry** | None (0 trackers) | Ads or paid tiers | Varies by OEM |
| **Base AOSP seams** | 33 tracked patches (`PATCHES.md`) | Proprietary forks | Locked vendor code |
| **Glass & motion** | Live AGSL SDF glass + real springs | Heavy/unbounded blur | Varies by OEM |
| **Idle battery** | 0 fps at rest + lazy `-1 Space` | Often polls in background | Basic |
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
| [`docs/index.html`](docs/index.html) | Interactive v2.1 product website & Scan-to-Copy QR setup gallery |
| [`third_party/aosp/PATCHES.md`](third_party/aosp/PATCHES.md) | Ledger of all 33 documented base AOSP `android-16.0.0_r4` patches |
| [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) | 5-module `NothingEnv` + customized AOSP architecture, storage/Room, Shizuku IPC & R8 |
| [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md) | Lucent Glass 2.0 (live AGSL SDF), blur split, `DesignTokens`, `ThemeSnapshot`, M3 springs & WCAG AA ratios |
| [`docs/FEATURES.md`](docs/FEATURES.md) | Drawer Folders UI, Folder Cover Mode, Batch-Edit bar, 6 Presets, 5-group Settings, Pixel Lab, Spotlight 2.0, 13 widgets, lazy `-1 Space` & Debloater |
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current phone, tablet & foldable Paparazzi goldens |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Toolchain, hard rules, AOSP patch ledger policy & verification |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward roadmap after v2.1 |
| [`AGENTS.md`](AGENTS.md) | Repository rules for coding agents |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived snapshots (v8 through `v2.0`) |

Fonts: Geist Sans, Geist Mono, Plus Jakarta Sans, Space Grotesk ([`licenses/`](licenses/)). See [`NOTICE`](NOTICE).
