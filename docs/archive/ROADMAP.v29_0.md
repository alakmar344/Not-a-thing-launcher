# Roadmap

Concise forward direction after **v29.0** (Security & Privacy hardening, WCAG AA palette, TalkBack & RTL polish, Tactile feel refinements, off-main-thread responsiveness, ISO 18004 QR & caching fixes, and Modern Web product website).

## Near Term (v29.1+)
- **Upstream `LauncherAppState` limitation:** `LauncherBaseAppComponent` exposes `getIDP()` and deprecated `getLauncherAppState()` — it does not expose `model` or `iconCache` directly without editing `third_party/aosp/**`. Keep remaining calls isolated until upstream adds direct Dagger accessors.
- **Advance Paparazzi past `2.0.0-alpha05.1`:** Once AGP advances its built-in Kotlin compiler past `2.2` (currently caps metadata at `2.3.0`, blocking `2.0.0-alpha06`'s `kotlin-stdlib:2.4.21`).
- **Remaining craft follow-ups:** Theme-token colors for `DotWaveIndexView` drag bubble, optional in-Settings search/filter pill, `OnBackAnimationCallback` predictive-back animation inside `EssentialSpaceOverlay`, subtle ripple drawables on remaining secondary cards (`sheet_habit_log`, `widget_desk_briefing`, `dream_nothing_standby`, `widget_smart_folder`, `widget_essential_note`, `item_drawer_cluster_pair`), restore-position UX for Hidden Vault removing home/dock/folder shortcuts, moving `ContactsContract` and `NothingShortcuts` icon-pack preview off main thread, and `MediaSessionRepository.start` ref-counting cleanup.

## Mid Term (v30+)
- **User-curated per-app icon pack picker polish** and live preview inside Appearance → Customize.
- **Optional localized string packs** once core English copy stabilizes.
- **Evaluate future AOSP Launcher3 tags** only if upstream restores a standalone non-Quickstep target (Android 17 `r2` removed `src_no_quickstep`).
