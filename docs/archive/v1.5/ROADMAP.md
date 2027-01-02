# Roadmap (Post-v1.5)

Not a Thing Launcher **v1.5** unified the entire product under one live **`NothingEnv` (`BootPrefs` → `ThemeSnapshot` → `NothingThemeHost`)** environment with true AMOLED parity, concentric **Corner Language**, **Density Mode**, 6 one-tap **Theme Presets**, `NothingControls`, `NT3:` full-system QR sharing, Universal Spotlight 2.0, dynamic `ViewOutlineProvider` widget chrome, Android 14+ `values-v34` parity, Room schema export, EXIF-safe Collector, posture-aware `-1 Space`, and non-deadlocking Shizuku Debloater safety.

## Next Focus (`v1.6+`)

1. **Physical OEM Device Validation:** Community testing of Shizuku Deep Debloat across Xiaomi HyperOS, Samsung One UI 9, Vivo OriginOS, Oppo ColorOS, and OnePlus OxygenOS — updating `HardBlocklist.kt` promptly on any newly reported vendor ROM regressions.
2. **Additional Guardrails & Controls:** Optional `DeviceAuthGate` prompt before unlocking Debloater Expert mode, Merge vs. Replace picker on Hidden Vault backup import, and `RecyclerView`/`ListAdapter` migration for the Mindful Pause app picker.
3. **Interactive Batch Edit Chrome:** Promote `BatchEditController` into a persistent on-screen workspace action bar during multi-select.
4. **Full `LauncherDataStore` Sweep & Localization:** Migrate remaining `NothingPrefs` keys into reactive `LauncherDataStore` / Room, merge the F-Droid `fdroid/com.nothinglauncher.yml` submission, and open community translations.
