# Contributing Guide

## 1. Environment

- **JDK 21** (CI baseline; compiles Java 17 bytecode).
- **Android SDK** with `platforms;android-37.0`, `build-tools;37.0.0` (`compileSdk 37`, `minSdk 26`, `targetSdk 37`).
- **Python 3** (runs `tools/verify_release_reflection.py` at the end of `assembleRelease`).

```bash
./gradlew assembleDebug testDebugUnitTest
```

## 2. Hard Rules

1. **Never edit `third_party/aosp/**`.** It is an unmodified copy of AOSP Launcher3/SystemUI (`android-16.0.0_r4`). Extend from `app/src/main/java/com/nothinglauncher/**`, `launcher3/src/overrides/java/**`, or resource overlays in `app/src/main/res*`.
2. **Never hand-edit `launcher3/src/config/java/com/android/launcher3/Flags.java`.** Regenerate via `tools/gen_launcher_flags.py`.
3. **Never commit `*/build/` directories**, keystores, or `keystore.properties`.
4. **Append only to `R.array.custom_widget_providers`** ([`nt_config.xml`](../app/src/main/res/values/nt_config.xml)) — persisted widget IDs derive from list index.
5. **Keep the product website in `docs/` in sync** (`index.html`, `styles.css`, `app.js`, and `site-assets/*.png`) whenever code changes (see [`AGENTS.md`](../AGENTS.md)).

## 3. Common Recipes

- **New widget:** Extend `NothingWidget`, subscribe via `LauncherStateStore.subscribeSimple`, gate loops on `HomeSurfaceVisibility.isActive()` & `VisualTier.motionAllowed()`, add key to `AccentTheme.WIDGET_SURFACE_KEYS`, append class to `custom_widget_providers`, verify `assembleRelease`.
- **New preference:** Add `K_*` in `NothingPrefs.kt`, map to narrowest `LauncherStateStore.Topic`, preserve enum ordinals for backup compatibility, wire into `exportToJson()` / `importBackup()` (vault keys go inside `BackupCrypto.VaultPayload` only).
- **UI / resource changes:** Re-run `./gradlew recordPaparazziDebug`, visually inspect changed PNGs in `app/src/test/snapshots/images/`, and commit the updated goldens alongside your change.
- **Docs, Website & Changelog:** Update `CHANGELOG.md`, the concise docs in `docs/`, and the product website (`docs/index.html`, `styles.css`, `app.js`, `site-assets/`) in the same PR. Keep one logical change per commit.
