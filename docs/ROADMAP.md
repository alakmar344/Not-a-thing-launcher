# Roadmap

Forward direction following **[v29.0](https://github.com/alakmar344/Not-a-thing-launcher/releases/tag/v29.0)** (Security & Privacy hardening, WCAG AA contrast, TalkBack & RTL polish, Tactile single-pulse haptics, off-main-thread I/O, ISO 18004 QR sharing, refreshed docs archive, and redesigned product website).

---

## Near Term (`v29.1+`)

- **Remaining craft polish:** Theme-token colors for `DotWaveIndexView`'s drag bubble (currently hardcoded constants), subtle ripple drawables on secondary cards (`sheet_habit_log`, `widget_desk_briefing`, `dream_nothing_standby`, `widget_smart_folder`, `widget_essential_note`, `item_drawer_cluster_pair`), and an optional in-Settings search/filter pill.
- **Predictive back inside overlays:** Add `OnBackAnimationCallback` choreography inside `EssentialSpaceOverlay` matching the manifest opt-in already live on `LauncherEntryActivity` and `DeskHudActivity`.
- **Hidden Vault restore UX & remaining background work:** Restore-position guidance when un-hiding previously placed shortcuts; move `ContactsContract` and `NothingShortcuts` icon-pack previews off the main thread; tidy `MediaSessionRepository.start` ref-counting.
- **Upstream `LauncherAppState` tracking:** Keep deprecated `LauncherBaseAppComponent.getLauncherAppState()` calls isolated until upstream exposes direct Dagger accessors without editing `third_party/aosp/**`.
- **Paparazzi upgrade:** Advance past `2.0.0-alpha05.1` once AGP moves its built-in Kotlin compiler past `2.2` (metadata limit `2.3.0`).

---

## Mid Term (`v30+`)

- **Per-app icon pack picker polish:** Live preview inside Appearance → Customize.
- **Optional localized string packs:** Expand beyond English once core copy settles.
- **Upstream AOSP watch:** Re-evaluate newer Launcher3 tags only if AOSP restores a standalone non-Quickstep target.
