# Roadmap (Post-v2.1)

Not a Thing Launcher **v2.1** completed the v2 customization plan across **33 documented base AOSP Launcher3 (`android-16.0.0_r4`) patches** (`PATCHES.md`), live API 33+ rounded-box SDF AGSL optical glass, the **Visual vs. Animation blur split**, real velocity-handoff `SpringAnimation` drawer physics, drag tilt, rubber-band spring overscroll, manual **Drawer Folders UI** (`DrawerFoldersSheet`), API 34+ predictive back scrub, lazy `-1 Space` mounting, and `BatteryDotsView` `SystemEventHub` consolidation.

## Next Focus (`v2.2+`)

1. **Physical Hardware Telemetry & OEM Validation:** Collect 90/120Hz Perfetto frame-time traces, live AGSL/blur GPU timings, and Shizuku `--user 0` validation across Xiaomi HyperOS, Samsung One UI 9, Vivo OriginOS, Oppo ColorOS, and OnePlus OxygenOS — updating `HardBlocklist.kt` as needed.
2. **Additional Guardrails & Controls:** Optional `DeviceAuthGate` prompt before unlocking Debloater Expert mode, Merge vs. Replace picker on Hidden Vault backup import, search filter inside `DrawerFoldersSheet` for large app libraries, and `RecyclerView`/`ListAdapter` migration for the Mindful Pause picker.
3. **Full `LauncherDataStore` Sweep & Distribution:** Migrate remaining `NothingPrefs` keys into reactive `LauncherDataStore` / Room, merge the F-Droid `fdroid/com.nothinglauncher.yml` submission, and open community translations.

