# Roadmap

Concise forward direction after **v28.5** (Runtime Audit, Android 12–17 `minSdk 31` hardening, Back-button & `BitmapRenderer` crash fixes, and live Android 12 UI polish on top of v28.0's Tesler's Law Redesign).

## Near Term (v28.6)
- **Clean up remaining Android 16 deprecation warnings:** Migrate remaining `LauncherAppState` calls to direct Dagger helpers.
- **Advance Paparazzi past `2.0.0-alpha05.1`:** Once AGP advances its built-in Kotlin compiler past `2.2` (currently caps metadata at `2.3.0`, blocking `2.0.0-alpha06`'s `kotlin-stdlib:2.4.21`).

## Mid Term (v29+)
- **User-curated per-app icon pack picker polish** and live preview inside Appearance → Customize.
- **Optional localized string packs** once core English copy stabilizes.
- **Evaluate future AOSP Launcher3 tags** only if upstream restores a standalone non-Quickstep target (Android 17 `r2` removed `src_no_quickstep`).
