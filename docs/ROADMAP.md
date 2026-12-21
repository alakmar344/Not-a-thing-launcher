# Roadmap

Concise forward direction after **v27** (Android 16 `r4` Launcher3 + SDK/targetSdk 37 + Warm Executive Stationery).

## Near Term (v28)
- **Native AOSP 16 `IconThemeFactory` Dagger binding:** Register a `NothingIconThemeFactory` via `@IntoMap @StringKey("nothing")` in `launcher3/src/overrides/java/com/android/launcher3/dagger/Modules.kt` so custom `IconFactory` styles (`Ink`, `Glass`, `Matrix`), icon packs, and per-app icon overrides render natively inside AOSP 16's `ThemeManager` pipeline (without altering `third_party/aosp/**`).
- **Clean up Android 16 deprecation warnings:** Migrate `LauncherPrefs` / `ThemeManager.isMonoThemeEnabled` → `ThemePreference` and `LauncherAppState` calls to direct Dagger helpers.
- **JDK 21 CI upgrade (manual `.github/workflows/build.yml` edit by maintainer):** Unlocks Paparazzi `2.0.0-alpha03+` / `2.x`, letting us remove both `android.newDsl=false` (in `gradle.properties`) and the temporary `PaparazziTestReporter` HTML no-op proxy (in `app/build.gradle`).

## Mid Term (v29+)
- **User-curated per-app icon pack picker polish** and live preview inside Appearance → Customize.
- **Optional localized string packs** once core English copy stabilizes.
- **Evaluate future AOSP Launcher3 tags** only if upstream restores a standalone non-Quickstep target (Android 17 `r2` removed `src_no_quickstep`).
