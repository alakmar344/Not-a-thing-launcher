# Motives, Trade-Offs & Design Principles

Software accumulates clutter fast when a project only documents *what* it built and forgets *why*. This document records **our motives**, the **trade-offs we chose intentionally**, and the **principles we refuse to compromise** in Not a Thing Launcher.

---

## 1. Why We Built Not a Thing Launcher

Most Android users get stuck between two flawed extremes:

1. **Stock vendor launchers** (Pixel Launcher, One UI, etc.) have great widget hosting, drag-and-drop, and foldable handling—but they are noisy, packed with algorithmic feeds, telemetry, and attention-grabbing defaults.
2. **Minimalist text launchers** reduce clutter—but often throw away visual delight, re-invent fragile custom home-screen grids that break native widgets/folders, stretch awkwardly on foldables/tablets, or lock basic customization behind accounts and subscriptions.

**Our motive:** prove that a phone's home screen can be **calm, tactile, adaptable, fast, and completely private**—without giving up native Android Launcher3 stability.

---

## 2. Why v26 Focused on Architecture Instead of Gimmicks

By v25, Not a Thing already had a rich product surface: 17 custom widgets, Essential Space, Desk HUD, StandBy Dream, Pip companion, Living Modes, Mindful Pause, and an encrypted Vault.

That rapid feature growth exposed natural growing pains:
- **12 wildcard `SharedPreferences` listeners** meant unrelated setting changes could re-bind widgets unnecessarily.
- **Duplicate `BroadcastReceiver`s** wasted registrations and risked stale timezones in `ThreadLocal` formatters.
- **Unscoped media lifecycle** let Home pause `MediaSessionRepository` while Desk HUD was still open.
- **Phone-first layouts** felt cramped on `600–720dp` unfolded foldables and short landscape covers.
- **Aging toolchain pins** (Gradle `8.4`, AGP `8.2.2`, Kotlin `1.9.10`) created friction for modern Jetpack WindowManager and testing libraries.

**Our motive in v26** was to pay down structural debt early—making the codebase *smaller to reason about, safer to refactor, truly adaptive across screen sizes, and genuinely respectful of battery and hearing*—before attempting the big AOSP 16/17 refresh in v27.

---

## 3. Core Trade-Offs We Made on Purpose

| Decision | What we gave up | What we gained |
| :--- | :--- | :--- |
| **Unmodified AOSP Launcher3 (`third_party/aosp/**`)** | Easy direct edits inside Launcher3 Java/XML; staying pinned to `compileSdk 35` until AOSP refresh | Rock-solid drag & drop, native widgets, folders, work profiles, accessibility, and clean future upstream upgrades |
| **Zero cloud / zero accounts / zero analytics** | Crash telemetry dashboards, cross-device cloud sync, monetization funnels | Absolute user privacy, instant offline speed, zero trackers, and trustworthy open-source posture |
| **Synthesized audio (`TactileEngine`) instead of MP3s** | Rich pre-recorded studio samples | Zero APK asset bloat, instant parameterized pitch/decay, single daemon thread, and strict etiquette gating |
| **Gentle Mindful Pause inside `LauncherBridge`** | Blocking apps launched from Recents or external notifications | **0% background battery**, zero `AccessibilityService` privacy risk, zero `UsageStats` polling |
| **Static `baseline-prof.txt` + R8 reflection verifier** | Zero-maintenance reflection tricks | Smaller release APK (`3.31 MB` in v26), faster cold boot, and CI-enforced proof that R8 never strips widgets or search hooks |
| **Deterministic Paparazzi goldens** | Some extra PR effort when layouts change | Catching visual regressions, contrast slips, and foldable crowding automatically without needing physical phones in CI |
| **Centralized `gradle/libs.versions.toml`** | One-off quick bumps inside individual module files | Single source of truth across `:app`, `:launcher3`, `:iconloader`, and `:animationlib` |

---

## 4. Non-Negotiable Principles (What We Will Never Do)

1. **No attention traps:** No "Discover" news feeds, no sponsored slots, no badge anxiety, no cloud search histories.
2. **No privacy debt:** No mandatory accounts, no analytics/ad SDKs, no `AccessibilityService` scraping to fake app blocking.
3. **Zero-idle honesty:** Every animation, sensor, receiver, and timer must earn its battery cost—and sleep at **0 fps / 0 wakeups** when hidden, off-page, or asleep.
4. **Respect physical context:** Respect Silent/Vibrate, Ultra Zero-Idle, reduced-motion settings, Living Modes, active music playback, and physical foldable hinges.
5. **Upstream integrity:** Never silently fork `third_party/aosp/**`. If behavior needs to change, override it from `app/` or `launcher3/src/overrides/java`.

---

## 5. Why "Calm Instrument" Beats "Blank Minimalism"

We believe removing joy isn't the only way to remove distraction. Warm Alabaster paper (`#F3F1EC`), sculpted Obsidian slate (`#0F1014`), WCAG AA typography, subtle dot-matrix gauges, a tiny hardware relay click, and a sleepy Pip companion who sits at **0 fps** give your phone *character* without demanding your attention.

When you unlock your phone, Not a Thing should help you do what you came to do—or gently remind you not to—and then get out of the way.
