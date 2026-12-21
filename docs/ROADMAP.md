# Not a Thing Launcher — Product Direction & Roadmap

Not a Thing Launcher exists to prove that an Android home screen can be **calm, tactile, adaptable, and blazingly fast**—built on stock AOSP Launcher3 instead of fragile custom drag/drop hacks, with **zero cloud accounts, zero trackers, and zero idle wakeups**.

Every milestone follows four non-negotiable pillars:

1. **Mobile-first craft, adaptive everywhere** — One-handed phones stay the north star; foldables (cover, unfolded, tabletop, book) and tablets get deliberate layouts, hinge respect, and keyboard shortcuts.
2. **Zero-idle honesty** — No background polling loops, no perpetual services, no silent wakeups. Every feature earns its battery cost.
3. **Tactile & quiet by default** — Synthesized mechanical clicks, singing-bowl focus bells, and physical motion that respect silent/vibrate, Zen/Night modes, and reduced-motion preferences.
4. **Upstream AOSP integrity** — Keep `third_party/aosp/**` unmodified and route product extensions through `app/src/main/java/com/nothinglauncher/core/**` and `launcher3/src/overrides/**`.

---

## v26 — Foundation, Adaptive Posture & Studio Audio *(Current)*

- **Modernized toolchain & Version Catalog (`gradle/libs.versions.toml`):** Gradle `8.14.9`, AGP `8.13.2`, Kotlin `2.2.21`, Material `1.14.0`, AndroidX Core `1.16.0`, Window `1.5.1`, RecyclerView `1.4.0`, Fragment `1.9.2`, DynamicAnimation `1.1.0`, ConstraintLayout `2.2.2`, ProfileInstaller `1.4.1`, Robolectric `4.16.1`, Paparazzi `2.0.0-alpha02`.
- **Decoupled Core Architecture (`com.nothinglauncher.core.*`):**
  - `LauncherStateStore` — typed topic pub/sub replacing 12 wildcard `SharedPreferences` listeners, plus atomic `editBatch`.
  - `SystemEventHub` — single ref-counted process multiplexer for date/time/timezone rollover, battery state, and audio-noisy unplug events.
  - `LauncherBridge` — explicit seam isolating ref-counted media hosts, global `LaunchInterceptor`, capability checks, additive view listener chains, reflection guards, and unified memory trim.
  - `DevicePostureManager` — live Jetpack WindowManager `1.5.1` posture engine (`COMPACT` / `MEDIUM` / `EXPANDED` / `LARGE`, `FLAT` / `TABLETOP` / `BOOK`).
  - `TactileEngine` — single-thread pooled zero-asset audio & haptics synthesizer with strict ringer/focus/eco etiquette.
- **Responsive UX & Polish:** Hinge-aware Desk HUD & Essential Space, live orientation/fold config-change handling without dropping state, scroll-safe `CustomizeSheet` and `600dp` wide layouts, dynamic `InvariantDeviceProfile` grid choices, wired Render tier (`Auto`/`Lite`/`Full`) and Studio Sound Preview, WCAG AA text contrast refinement, localized UI strings, hardware keyboard shortcuts (`Ctrl+K`, `Ctrl+D`, `Ctrl+Shift+C`, `Esc`), and `hiddenIcons` backup parity.
- **Hardened Release Verification:** Expanded `baseline-prof.txt` to v26 and extended `verify_release_reflection.py` to assert reflective field survival (`AppsSearchContainerLayout.mSearchBarController`).

---

## v27 — Upstream AOSP 16/17 Refresh & `compileSdk 36/37`

- **Goal:** Refresh `third_party/aosp/**` from `android-14.0.0_r75` to the latest stable AOSP Launcher3/SystemUI branch (unblocked once `android:attr/materialColor*` references are removed).
- Unlock `compileSdk 36+`, AGP `9.x`, Gradle `9.x`, AndroidX Core `1.17+`, and Paparazzi `2.x` on JDK 21 runners.
- Adopt **Predictive Back** across Essential Space, Drawer, and Customize sheets, plus native **Android Desktop Windowing** freeform bounds inside `DevicePostureManager`.
- Enable full **Baseline Profile** + **Startup Profile** compilation metrics via Macrobenchmark in release CI.

---

## v28 — Posture-Linked Workspaces & Live Studio Widgets

- **Posture-aware Living Modes:** Optionally bind distinct accent/dimming/widget moods to *Folded Cover*, *Unfolded Book*, *Tabletop Dock*, and *Tablet Landscape*.
- **Interactive Widget Studio:** Drag-free per-widget surface overrides (Paper / Obsidian / Crystal Glass / Monolith), live preview cards on tablets, and tabletop-native clock + Pomodoro layouts.
- **Expanded Command Search & Keyboard Nav:** Fuzzy alias pinning, launcher action macros, and full Arrow/Tab/Enter navigation across the Drawer and Essential Space for tablet keyboards and Chromebooks.
- **Localized Community Packs:** Ship crowd-translated string packs starting with German, Spanish, Japanese, Korean, Hindi, and Brazilian Portuguese (enabled by v26's string-extraction pass).

---

## v29 — Open Setup Hub & Play / F-Droid Readiness

- **Shareable `.ntsetup` Blueprints:** Export/import signed monochrome aesthetic cards (accent + surface preset + icon style + grid + Living Mode schedule) with zero personal data.
- **Reproducible F-Droid & Direct Builds:** Zero proprietary Play Services dependency, deterministic release signing notes, and transparent privacy manifest verification.
- **Creator & Community Showcase:** Public gallery of minimal setups submitted via GitHub Discussions/PRs, highlighting low-battery measurements and accessibility contrast checks.

---

## What We Will Never Add

- Mandatory accounts, telemetry SDKs, or ad frameworks.
- Background location tracking, cloud-synced search histories, or "AI feeds" that fight for attention.
- Perpetual background services that drain idle battery just to render an animation.
