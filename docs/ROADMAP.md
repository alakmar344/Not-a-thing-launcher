# Roadmap (Post-v2.0)

Not a Thing Launcher **v2.0** delivered minimal, tracked base AOSP Launcher3 (`android-16.0.0_r4`) customizations (`PATCHES.md`), **Lucent Glass 2.0** (Contour Glow, micro-grain, API 33+ AGSL helper, 4dp quantized blur), M3 Expressive springs, enabled AOSP 16 expressive folder/MSDL flags, **Folder Cover Mode**, the persistent frosted **Batch-Edit glass bar**, `DrawerFolderStore`, major runtime/cold-start speedups, and manifest/IPC/data hardening.

## Next Focus (`v2.1+`)

1. **In-Drawer Manual Folders UI:** Wire a calm drawer sheet/menu UI on top of `DrawerFolderStore` so users can create, rename, and pin custom manual folders right alongside Smart Clusters.
2. **Physical Hardware Telemetry & OEM Validation:** Collect 90/120Hz Perfetto frame-time traces, live AGSL/blur GPU timings, and Shizuku `--user 0` validation across Xiaomi HyperOS, Samsung One UI 9, Vivo OriginOS, Oppo ColorOS, and OnePlus OxygenOS — updating `HardBlocklist.kt` as needed.
3. **Additional Guardrails & Controls:** Optional `DeviceAuthGate` prompt before unlocking Debloater Expert mode, Merge vs. Replace picker on Hidden Vault backup import, lazy `EssentialSpaceOverlay` inflation on first gesture, and `RecyclerView`/`ListAdapter` migration for the Mindful Pause picker.
4. **Full `LauncherDataStore` Sweep & Distribution:** Migrate remaining `NothingPrefs` keys into reactive `LauncherDataStore` / Room, merge the F-Droid `fdroid/com.nothinglauncher.yml` submission, and open community translations.
