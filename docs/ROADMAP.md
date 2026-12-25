# Roadmap

Concise forward direction after **v27.5** (Android 16 `r4` Launcher3 + SDK/targetSdk 37 + Warm Executive Stationery + comprehensive security/stability/UX audit + GitHub Pages product website).

## Near Term (v28)
- **Clean up remaining Android 16 deprecation warnings:** Migrate remaining `LauncherAppState` calls to direct Dagger helpers.
- **Advance Paparazzi past `2.0.0-alpha05.1`:** Once AGP advances its built-in Kotlin compiler past `2.2` (currently caps metadata at `2.3.0`, blocking `2.0.0-alpha06`'s `kotlin-stdlib:2.4.21`).

## Mid Term (v29+)
- **User-curated per-app icon pack picker polish** and live preview inside Appearance → Customize.
- **Optional localized string packs** once core English copy stabilizes.
- **Evaluate future AOSP Launcher3 tags** only if upstream restores a standalone non-Quickstep target (Android 17 `r2` removed `src_no_quickstep`).
