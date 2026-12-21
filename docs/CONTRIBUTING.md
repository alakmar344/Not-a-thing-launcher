# Contributing Guide

Thank you for helping craft **Not a Thing Launcher**. This guide covers local setup, architectural guardrails, and exact recipes for common contributions.

---

## 1. Local Environment Setup

- **JDK 17** (CI baseline; JDK 21 also compiles Java 17 bytecode).
- **Android SDK** with `platforms;android-35`, `build-tools;35.0.0` (`compileSdk 35`, `minSdk 26`, `targetSdk 36`).
- **Python 3** (used by `tools/verify_release_reflection.py` during `assembleRelease`).

Verify everything builds out of the box:
```bash
./gradlew assembleDebug testDebugUnitTest
```

---

## 2. Hard Rules (Please Read First)

1. **Never edit `third_party/aosp/**`.** It is an unmodified upstream copy of AOSP Launcher3/SystemUI (`android-14.0.0_r75`). Extend behavior from:
   - `app/src/main/java/com/nothinglauncher/**` (primary product layer & `core/`)
   - `launcher3/src/overrides/java/**` (`src_ui_overrides`)
   - Resource overrides in `app/src/main/res/**` or `app/src/main/res-launcher3-theme/**`
2. **Never hand-edit `launcher3/src/config/java/.../Flags.java`.** Regenerate with `tools/gen_launcher_flags.py`.
3. **Never commit `*/build/` directories**, keystores (`.p12`, `.jks`, `.keystore`), or `keystore.properties`.
4. **Never reorder or delete entries in `R.array.custom_widget_providers`** ([`nt_config.xml`](../app/src/main/res/values/nt_config.xml))—Launcher3 derives persisted widget IDs from list index. **Append only.**
5. **Do not create workflow edits in agent PRs** without `workflow` OAuth permission (see [`AGENTS.md`](../AGENTS.md)).

---

## 3. Common Extension Recipes

### Adding a New Dot-Matrix Widget
1. Create `app/src/main/java/com/nothinglauncher/widgets/MyWidget.kt` extending `NothingWidget`.
2. Subscribe strictly to needed topics via `LauncherStateStore.subscribeSimple(...)` in `onViewAttachedToWindow` and unsubscribe in `onViewDetachedFromWindow`.
3. Gate any animation loop on `HomeSurfaceVisibility.isActive()` and `VisualTier.motionAllowed()`.
4. Add a surface key to `AccentTheme.WIDGET_SURFACE_KEYS` and support `AccentTheme.applyWidgetSurface(...)`.
5. **Append** the class name to `custom_widget_providers` in [`nt_config.xml`](../app/src/main/res/values/nt_config.xml).
6. Add strings in `app/src/main/res/values/nt_strings.xml` and update `app/src/main/baseline-prof.txt` if on the hot Home path.
7. Run `./gradlew assembleRelease` so `verifyReleaseReflection` confirms R8 keeps your widget's `(Context)` constructor!

### Adding a New Preference Key
1. Add an `internal const val K_MY_KEY` in `NothingPrefs.kt` and route reads/writes through `get*`/`put*` (or `editBatch {}`).
2. Map `K_MY_KEY` to the narrowest `LauncherStateStore.Topic` inside `LauncherStateStore.topicsForKey()`.
3. Include it in `NothingPrefs.exportToJson()` and validated `importBackup()` (unless it belongs to Hidden Vault—in which case it belongs inside `BackupCrypto.VaultPayload` only).
4. Add a unit test in `app/src/test/java/com/nothinglauncher/`.

### Adding a New Command Search Action
1. Add the match rule in `CommandEngine.kt` (avoid breaking math expressions like `log(...)`).
2. Route app launches through `LauncherBridge.maybeInterceptLaunch()` or `Intents.openApp()` so Mindful Pause stays enforced everywhere.
3. Add deterministic unit assertions for the new command.

### Adding Translations or Updating Strings
- All user-visible strings belong in `app/src/main/res/values/nt_strings.xml` (no hardcoded English in Kotlin or layout XML).
- Keep tone calm, concise, and free of diagnostic jargon (`GB RAM`, `cores`, etc. belong out of editorial Settings columns).

### Updating Any UI Layout, Drawable, Color, or String
1. Run `./gradlew recordPaparazziDebug`.
2. Visually inspect changed PNGs in `app/src/test/snapshots/images/`.
3. Verify WCAG AA contrast on both `values/nt_ported.xml` (light) and `values-night/nt_ported.xml` (dark).
4. Commit the updated golden PNGs alongside your change.

---

## 4. Commit & PR Hygiene

- **One logical change per commit**, explaining *why*, not just *what*.
- Keep PRs green on `recordPaparazziDebug`, `testDebugUnitTest`, `assembleDebug`, and `assembleRelease` (including `verifyReleaseReflection`).
- Update [`CHANGELOG.md`](../CHANGELOG.md) under `[Unreleased]` for any user-visible change and keep docs under `docs/` aligned with the live codebase.
