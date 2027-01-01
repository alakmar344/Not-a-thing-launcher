# Roadmap (Post-v1.0)

Not a Thing Launcher **v1.0** unified the design system (**Lucent Paper & Obsidian**, **Geist Sans/Mono**, **Signal Red**, single `LucentSurfaceDrawable`), purged `:feature:pip` & dead prefs, added the calm 1-screen onboarding, 5-group Settings, expanded Lucent folders, Spotlight smart-promotion search, `SpringMotion` physics, 13 curated flagship widgets (`Essentials` + `Extras`), and the inline `-1 Space` `CollectorSheet`.

## Next Focus (`v1.x+`)

1. **Physical OEM Device Validation:** Community testing of Shizuku Deep Debloat across Xiaomi HyperOS, Samsung One UI 9, Vivo OriginOS, Oppo ColorOS, and OnePlus OxygenOS — updating `HardBlocklist.kt` promptly on any newly reported vendor ROM regressions.
2. **Full `LauncherDataStore` Migration Sweep:** Continue migrating remaining legacy `NothingPrefs` keys into `:core:data`'s reactive `LauncherDataStore` and Room DAOs while keeping `BootPrefs` strictly small for frame-1 reads.
3. **Interactive Batch Edit Chrome:** Promote `BatchEditController` into a persistent on-screen workspace action bar during multi-select.
4. **Localized Translations & F-Droid Inclusion:** Merge the canonical `fdroid/com.nothinglauncher.yml` submission and open community localization once `v1.0` settles.
