# Contributing to Not a Thing Launcher (v2.1)

## Toolchain

- **JDK 21+**, **Android SDK** (`platforms;android-37.0`, `build-tools;37.0.0`, `minSdk 31`, `compileSdk 37`, `targetSdk 37`), **Python 3**.
- Gradle `9.9.4`, AGP `9.4.1`, built-in Kotlin `2.2.10`, KSP `2.3.16`, Paparazzi `2.0.0-alpha05.1`.

## Hard Rules

1. **Minimal, documented edits in `third_party/aosp/**`.** Prefer overrides in `app/src/main/java/com/nothinglauncher/**`, `launcher3/src/overrides/**`, or `iconloader/src/overrides/**`. Every modified file under `third_party/aosp/` MUST be logged in [`third_party/aosp/PATCHES.md`](../third_party/aosp/PATCHES.md) and pass `python3 tools/verify_aosp_patches.py`.
2. **Append-only `R.array.custom_widget_providers`** (`app/src/main/res/values/nt_config.xml`). Indices `0–19` are permanent; never reorder or remove entries.
3. **One Live Environment (`NothingEnv`):** Derive colors, radii, strokes, spacing, and typography from `DesignTokens` / `ThemeSnapshot` / `NothingThemeHost` / `FontHelper` rather than hardcoded hexes or dp constants.
4. **Honest Blur:** Never apply `View.setRenderEffect()` to Home dock or widgets over the live wallpaper. Use `LucentSurfaceDrawable` + `LucentGlassShader` over wallpaper and `WindowBlurHelper` strictly on overlay windows/sheets.
5. **Debloater Safety:** Never commit GPL/AGPL lists into this Apache-2.0 repo. Never weaken `HardBlocklist.kt` or bypass the offline system-app batch lock.
6. **Storage Isolation:** Keep `BootPrefs` tiny & synchronous (`Application.onCreate()`); keep `LauncherDataStore` and `NothingDatabase` main-process-only (`exportSchema = true`, never destructive fallback); keep `DebloatUserService` completely stateless.
7. **Zero telemetry, zero ads, zero Play Services, no JitPack.**

## Verification Before PR

```bash
python3 tools/verify_aosp_patches.py                # verify PATCHES.md tracks every AOSP edit
./gradlew recordPaparazziDebug                      # when UI/font/color/layout changes
./gradlew testDebugUnitTest verifyPaparazziDebug  # unit, Robolectric & strict golden diff checks
./gradlew assembleRelease                         # R8 APK + automatic verifyReleaseReflection
```
