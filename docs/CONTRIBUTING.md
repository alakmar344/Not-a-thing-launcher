# Contributing Guide (v29.0)

Thank you for contributing to **Not a Thing Launcher**. Everything stays lightweight, offline-first, and faithful to unmodified AOSP Launcher3.

---

## 1. Environment

- **JDK 21+** (CI baseline: Temurin 21)
- **Android SDK:** `platforms;android-37.0`, `build-tools;37.0.0` (`minSdk 31`, `compileSdk 37`, `targetSdk 37`)
- **Python 3** (runs `tools/verify_release_reflection.py` after `assembleRelease`)

```bash
./gradlew recordPaparazziDebug testDebugUnitTest assembleDebug
```

---

## 2. Hard Rules

1. **Never edit `third_party/aosp/**`.** It is an unmodified copy of AOSP Launcher3/SystemUI (`android-16.0.0_r4`). Extend from `app/src/main/java/com/nothinglauncher/**`, `launcher3/src/overrides/java/**`, `iconloader/src/overrides/java/**`, or resource overlays in `app/src/main/res*`.
2. **Never hand-edit `launcher3/src/config/java/com/android/launcher3/Flags.java`.** Regenerate via `tools/gen_launcher_flags.py`.
3. **Never commit `*/build/` directories**, keystores, or `keystore.properties`.
4. **Append only to `R.array.custom_widget_providers`** ([`nt_config.xml`](../app/src/main/res/values/nt_config.xml)) — persisted widget IDs derive from list index.
5. **Keep docs & website synced in the same PR.** Whenever code or UI changes, update `CHANGELOG.md`, relevant `docs/*.md`, `docs/index.html`, `docs/styles.css`, `docs/app.js`, and copied `docs/site-assets/*.png` screenshots.

---

## 3. Common Extension Recipes

- **Add a widget:** Extend `NothingWidget`, subscribe via `LauncherStateStore.subscribeSimple`, gate loops on `HomeSurfaceVisibility.isActive()` and `VisualTier.motionAllowed()`, route app launches through `LauncherBridge.maybeInterceptLaunch()`, register a key in `AccentTheme.WIDGET_SURFACE_KEYS`, append the class to `custom_widget_providers`, and verify `assembleRelease` (`verifyReleaseReflection`).
- **Add a preference:** Define `K_*` in `NothingPrefs.kt`, map to the narrowest `LauncherStateStore.Topic`, keep enum ordinals stable for backups, wire into `exportToJson()` / `importBackup()` with strict regex/range validation, and keep Hidden Vault fields strictly inside `BackupCrypto.VaultPayload`.
- **UI, colors, strings & accessibility:** Use tokens from `values/nt_ported.xml` & `values-night/nt_ported.xml` (≥ 4.5:1 WCAG AA contrast), `40dp–48dp` interactive targets with `fg_ripple_pill` / `fg_ripple_tile`, RTL-safe `start`/`end` padding & mirroring, TalkBack `contentDescription` / `stateDescription`, and `Tactile` single-pulse haptics (`tickOnUp = false` on confirm actions).
- **Screenshots & tests:** Add focused Robolectric/unit tests under `app/src/test/java/com/nothinglauncher/`, re-run `./gradlew recordPaparazziDebug && ./gradlew testDebugUnitTest`, visually inspect updated PNGs, and sync changed website previews into `docs/site-assets/`.
- **Product website changes:** Follow Modern Web Guidance — native `<dialog closedby="any">`, `<meta name="color-scheme" content="light dark">` with FOUC prevention, accessible tabs/tables/copy button, and `@media (prefers-reduced-motion: reduce)`.

---

## 4. Commit Hygiene

- One logical change per commit; explain *why* in the message body.
- Check `git status` before committing and confirm zero `third_party/aosp/**` edits or `*/build/` files.
- Always run the narrowest Gradle task proving your change (plus `assembleRelease` when touching keep rules, widgets, manifest, or resource overrides).
