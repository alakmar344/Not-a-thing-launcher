# Roadmap

Concise forward direction after **v28.6** (Full A–Z Live Audit, `DisabledWallpaperManager` & Android 12 system-broadcast fixes, Settings ANR decomposition, telemetry/touch/a11y polish, and zero-idle tightening).

## Near Term (v28.7+)
- **Upstream `LauncherAppState` limitation:** `LauncherBaseAppComponent` exposes `getIDP()` and deprecated `getLauncherAppState()` — it does not expose `model` or `iconCache` directly without editing `third_party/aosp/**`. Keep remaining calls isolated until upstream adds direct Dagger accessors.
- **Advance Paparazzi past `2.0.0-alpha05.1`:** Once AGP advances its built-in Kotlin compiler past `2.2` (currently caps metadata at `2.3.0`, blocking `2.0.0-alpha06`'s `kotlin-stdlib:2.4.21`).
- **Deferred audit follow-ups:** Restore-position UX for Hidden Vault removing home/dock/folder shortcuts; moving `ContactsContract`, `ShareSetupSheet` poster rendering, and `NothingShortcuts` icon-pack preview off main thread; `MediaSessionRepository.start` ref-counting cleanup; `MediaWidget` XML tint parity.

## Mid Term (v29+)
- **User-curated per-app icon pack picker polish** and live preview inside Appearance → Customize.
- **Optional localized string packs** once core English copy stabilizes.
- **Evaluate future AOSP Launcher3 tags** only if upstream restores a standalone non-Quickstep target (Android 17 `r2` removed `src_no_quickstep`).
