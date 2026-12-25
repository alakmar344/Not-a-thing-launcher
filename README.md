# Not a Thing Launcher

[![Build and Release APK](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml/badge.svg)](https://github.com/alakmar344/Not-a-thing-launcher/actions/workflows/build.yml)
[![Latest Release](https://img.shields.io/github/v/release/alakmar344/Not-a-thing-launcher?label=Latest%20Release&color=4A5E82)](https://github.com/alakmar344/Not-a-thing-launcher/releases/latest)

**A calm, Warm Executive Stationery Android home screen built on unmodified AOSP Launcher3 (`android-16.0.0_r4`)** — smooth porcelain & charcoal slate surfaces, subtle dot-matrix time/telemetry, progressive customization placed cleanly at the end, zero trackers, and **0 fps at rest**.
*(https://not-a-thing-launcher-docs.vercel.app)
**Version 27.5** · Android 8.0 – 17 (`minSdk 26`, `compileSdk 37`, `targetSdk 37`) · AGP `9.4.1` · Gradle `9.9.4`

<p>
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Light Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeColor.png" width="24%" alt="Dark Home" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_customizeSheet.png" width="24%" alt="Appearance Sheet" />
  <img src="app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_settings.png" width="24%" alt="Preferences" />
</p>

## Highlights in v27.5

- **Deep Security & Privacy Hardening:** Enforced `usesCleartextTraffic="false"`, removed `noHistory` from `VaultAuthActivity` so biometric prompts survive cleanly, upgraded encrypted Vault backups to **210,000 PBKDF2 iterations** with strict base64/JSON/nesting-depth checks and zeroized plaintext buffers, tightened backup exclusion rules, filtered hidden apps from Mindful lists/exports/Dream lock screen, restricted share codes to `nothing://setup` links with deflate/inflate bounds, and enforced exact `ComponentName` matching in `NothingLockAccessibilityService`.
- **Stability, Performance & Lifecycle Audit:** Eliminated `HARDWARE` bitmap crashes in `IconFactory` and `MediaArtHalftone`, made `NothingPrefs.editBatch` transactional with thread-local rollback, moved calendar/icon-pack/voice-memo lookups off the main thread, replaced infinite battery animators with visibility-gated `postDelayed` loops, gated accelerometer/step/torch/ringer listeners strictly on screen visibility and Ultra Eco, and hardened `tools/verify_release_reflection.py` with DEX magic/bounds and `ACC_PUBLIC` constructor verification.
- **Elevated UI, UX & Widget Craft:** Fixed conflicting parent press-scaling on `BentoStackWidget`, `QuickTogglesWidget`, and `KineticMatrixWidget`; added full 5-mode clock support, midnight rollover, indicator reuse, and live tickers to `BentoStackWidget` and Word Clock; unified surface-aware pills/accents across all Obsidian/Alabaster/Glass cards; fixed compact battery overlap, foldable weather sparkline, tablet calendar centering, `w600dp` Space parity (`spaceChecklistContainer`/`spaceTimerCard`), Silk canvas availability, aligned icon style order (`Pure · Ink · Glass · Matrix`), scrollable Mindful/Habit sheets, liquid-glass sheet surfaces, warm terracotta preview vectors, and literal `100%%` whisper copy.
- **Interactive Product Website (`docs/`):** Zero-dependency **Warm Executive Stationery** launch site featuring light/dark switching, live accent swatches, interactive 10:09 phone mockup & Pip mood cycling, Mindful Pause breathing demo, Command Search sandbox, real v27.5 Paparazzi gallery with lightbox, trust ledger, comparison table, and certificate SHA-256 verification.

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
| [`docs/SCREENSHOTS.md`](docs/SCREENSHOTS.md) | Current v27.5 phone, tablet & foldable visual goldens |
| [`docs/RELEASING.md`](docs/RELEASING.md) | CI pipeline, signing, testing, GitHub Pages setup & known limitations |
| [`docs/CONTRIBUTING.md`](docs/CONTRIBUTING.md) | Setup, hard rules & extension recipes |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | Forward direction (v28+) |
| [`CHANGELOG.md`](CHANGELOG.md) · [`docs/archive/`](docs/archive/README.md) | Release history & archived prior-version docs |

Fonts: Plus Jakarta Sans (`licenses/`). See [`NOTICE`](NOTICE).
