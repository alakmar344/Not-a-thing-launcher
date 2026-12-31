# Roadmap (Post-V0)

Not a Thing Launcher **V0** completed the architectural reboot (`:core:design`, `:core:data`, `:feature:pip`, `:feature:space`, `:feature:debloat`), FOSS library migration, Geist Sans + Lucent Paper & Obsidian design system, Pixel Lab, 20 native widgets, and hardened Shizuku Deep Debloater.

## Planned Focus (`v0.1+`)

1. **Physical OEM Device Validation:** Community testing of Shizuku Deep Debloat across Xiaomi HyperOS, Samsung One UI 9, Vivo OriginOS, Oppo ColorOS, and OnePlus OxygenOS — updating `HardBlocklist.kt` promptly on any newly reported vendor ROM regressions.
2. **Expanded Folder Popup Layouts:** Promote `FolderArchitect` slot geometries from preview wells into full custom expanded-folder popups with per-folder blur/shadow controls.
3. **Interactive Batch Edit UI & Collector Picker:** Wire `BatchEditController` and `PickVisualMedia` directly into long-press home workspace chrome and a dedicated Collector shelf sheet.
4. **Full `LauncherDataStore` Migration Sweep:** Continue retiring remaining legacy `NothingPrefs` keys into `:core:data`'s reactive `LauncherDataStore` and Room DAOs while keeping `BootPrefs` strictly at ~12 frame-1 boot flags.
5. **Localized Translations & F-Droid Inclusion:** Merge the canonical `fdroid/com.nothinglauncher.yml` submission and open community localization once V0 stabilizes.
