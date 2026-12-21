# What We Would Do Next — Engineering Plan & Priorities

With **v26** shipped and live, the foundation is clean: `com.nothinglauncher.core.*` decouples state, OS events, Launcher3 seams, foldable posture, and tactile audio; the toolchain is modernized via `gradle/libs.versions.toml`; and CI enforces unit tests, Paparazzi goldens across form factors, and post-R8 reflection checks.

This document lays out **what we would do next**, **why in that order**, and the **open opportunities / technical debt** to keep on the radar.

> **High-level milestone summary:** [`ROADMAP.md`](ROADMAP.md)

---

## 1. Phase-by-Phase Plan (v27 → v29)

### v27 — Upstream AOSP 16/17 Refresh & `compileSdk 36/37` *(Highest Leverage)*
**Why first:** `compileSdk 35` is the single biggest ceiling left after v26. Removing the `android-14.0.0_r75` `android:attr/materialColor*` dependency unlocks the entire modern Android ecosystem.
- Refresh `third_party/aosp/**` to the latest stable AOSP Launcher3/SystemUI release.
- Unlock `compileSdk 36+`, AGP `9.x`, Gradle `9.x`, AndroidX Core `1.17+`, and Paparazzi `2.x` on JDK 21 CI runners.
- Adopt **Predictive Back** animations cleanly across Essential Space, Drawer, and Customize Studio.
- Add **Android Desktop Windowing** freeform bounds inside `DevicePostureManager`.
- Add hardware **Macrobenchmark** / Startup Profile metrics in release verification so startup and drawer-scroll gains are measured, not estimated.

### v28 — Posture-Linked Workspaces & Community Localization
**Why second:** v26 built the posture engine (`DevicePostureManager`) and extracted hardcoded strings into `nt_strings.xml`. v28 cashes in on both investments.
- **Posture-aware Living Modes:** Optional distinct accent, dimming, or widget moods for *Folded Cover*, *Unfolded Book*, *Tabletop Dock*, and *Tablet Landscape*.
- **Interactive Widget Studio:** Per-widget surface overrides (Paper / Obsidian / Crystal Glass / Monolith) and tabletop-native Clock + Pomodoro layouts.
- **Keyboard-first Navigation:** Full Arrow/Tab/Enter traversal across the Drawer and Essential Space, plus fuzzy alias pinning and action macros in `CommandEngine`.
- **Crowd-Translated Language Packs:** Starting with German, Spanish, Japanese, Korean, Hindi, and Brazilian Portuguese (removing the English-only `resourceConfigurations` ceiling selectively as packs land).

### v29 — Open Setup Hub & F-Droid / Direct Distribution Readiness
**Why third:** Once the engine and localization are mature, make sharing and independent distribution effortless.
- **Shareable `.ntsetup` Blueprints:** Signed, zero-personal-data aesthetic presets (accent, surface look, icon style, grid, Living Mode schedule).
- **Reproducible F-Droid & Direct Builds:** Zero proprietary Play Services dependency, deterministic signing notes, and transparent privacy verification.
- **Community Setup Gallery:** Curated monochrome setups highlighting battery discipline and WCAG AA contrast.

---

## 2. Concrete Opportunities Open Right After v26

These are smaller, self-contained improvements we can ship between major versions without risking stability:

1. **GitHub Actions Node 24 / `setup-java@v5` cleanup:** The v26 release run flagged deprecation notices for `actions/cache@v4`, `actions/checkout@v4`, `actions/setup-java@v4`, `actions/upload-artifact@v4`, and `softprops/action-gh-release@v2` (manual edit in GitHub web editor per [`AGENTS.md`](../AGENTS.md) rule against pushing `.github/workflows/` from agent sessions).
2. **Legacy `*/build/` directories in git history:** Keep monitoring `git status` before commits so no build outputs are re-added.
3. **Tablet & foldable real-device dogfooding:** While Paparazzi covers `673×841dp` unfolded, short landscape, and tablet Bento Home, real-world hinge drag animations, split-screen resizing, and physical Bluetooth keyboard shortcuts deserve ongoing hands-on checks.
4. **Expanded `TactileEngine` accessibility options:** Per-cue intensity scaling (subtle vs. crisp) while keeping global silent/focus etiquette intact.
5. **Quick-toggle & Desk HUD polish:** Continue pruning any remaining minor layout overlaps on narrow `320–360dp` devices and high font-scale (`1.3×–1.5×`) accessibility settings.

---

## 3. How We Decide What Gets Built First

Every proposed PR should clear four fast checks before we write code:

1. **Does it preserve zero-idle honesty?** (No polling services, no 1Hz hidden timers, no wake locks.)
2. **Does it keep `third_party/aosp/**` untouched?** (Extend through `app/` or `launcher3/src/overrides/java`.)
3. **Does it work across phone, cover, unfolded foldable, and tablet?** (Add or update Paparazzi goldens when layouts change.)
4. **Does it survive R8 minification?** (`assembleRelease` + `verifyReleaseReflection` must stay green.)

If a feature improves calm focus, responsiveness, accessibility, or privacy while passing those four checks—it belongs in Not a Thing.
