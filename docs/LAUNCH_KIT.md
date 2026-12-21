# Not a Thing Launcher v26 — Launch & Marketing Kit

Ready-to-publish, authentic community posts and demo storyboard for **Not a Thing Launcher v26**.

> **Note:** These drafts are **not** posted automatically. Tailor any screenshots, release links, and your own story before posting, and follow each subreddit's self-promotion guidelines (typically 10:1 community contribution, flair tags, and direct link/demo video).

---

## Core Positioning (One-Liner)

**"A calm, Nothing-inspired Android launcher built on real AOSP Launcher3—zero trackers, zero idle battery drain, works on phones, foldables, and tablets, and sounds like pocket hardware."**

### Why It Stands Out (Comparison Matrix)

| Feature | Stock Pixel / One UI | Typical Minimalist Launchers | **Not a Thing v26** |
| :--- | :--- | :--- | :--- |
| Foundation | Closed vendor fork | Custom scratch drag/drop (quirky widgets) | **Stock AOSP Launcher3 (unmodified)** |
| Foldables & Tablets | Varies | Often phone-only stretched | **Jetpack WindowManager 1.5.1 (Cover / Book / Tabletop / Tablet)** |
| Privacy & Cost | Vendor telemetry | Many require subscriptions / cloud | **Open source, 0 trackers, 0 accounts** |
| Idle Battery | Moderate | Often polling services | **Zero-Idle (0 fps at rest, minute-aligned clocks, Ultra Eco)** |
| Mindful Guard | Digital Wellbeing | Separate paid add-on | **Built-in Breath Pause, Living Modes & Daily Intention** |
| Studio Audio | Generic clicks | Silent or MP3 bloat | **Zero-asset synthesized relay clicks & singing-bowl timer bell** |
| Desk / StandBy Mode | Partial | Usually missing | **4-stage Desk HUD + Screensaver Dream + Glyph matrix** |

---

## 15-Second Demo Video Storyboard (Reels / Shorts / Reddit `v.redd.it`)

*(Shoot at 60 fps, dark studio desk or sunlit cream notebook background. Use phone audio for the real tactile clicks!)*

- **0:00–0:03 (Hook):** Thumb taps a cluttered phone → instant cut to Not a Thing **Obsidian** Home with dot-matrix clock, warm cream/charcoal contrast, and Pip peeking softly. Text overlay: *"Your phone should feel like hardware, not a billboard."*
- **0:03–0:06 (Tactile & Living Mode):** Open **Customize Studio**, tap **Alabaster Paper** → **Crystal Glass** → switch Living Mode to **Deep Work**. Let the real synthesized relay click play cleanly.
- **0:06–0:09 (Mindful Pause):** Tap Instagram/TikTok → calm breathing ring pauses for 3s (`"Inhale slowly…"` + daily intention). Tap **Stay focused** → `"1 impulse saved today"`.
- **0:09–0:12 (Foldable / Tablet Wow Moment):** Unfold a foldable (or rotate a tablet) into **Desk HUD** / **Book hinge** mode — watch the 2-column Bento Cockpit split cleanly around the crease and `Ctrl+K` Command Search pop open.
- **0:12–0:15 (Zero-Idle Close):** Show **Battery & Zero-Idle** (`0 fps resting`) + `GitHub` link / `v26` badge. Text overlay: *"100% open source. 0 trackers. Built on AOSP Launcher3."*

---

## Reddit Post Drafts

### 1. `r/androidapps` (Main Launch Post)

**Title:** `I rebuilt my open-source Nothing-inspired launcher around real AOSP Launcher3, foldable/tablet postures, and synthesized hardware audio — Not a Thing v26`

**Body:**
> Most minimalist launchers either feel clunky with widgets (custom drag/drop) or lock basic features behind subscriptions and accounts. So I built **Not a Thing Launcher** directly on top of unmodified **AOSP Launcher3**—keeping real widget/shortcut/folder stability while adding a calm, tactile design layer on top.
>
> **v26** is the biggest architectural and visual release yet:
> - **Decoupled Core Architecture:** Replaced scattered preference listeners and duplicated receivers with a typed state store, a single ref-counted system event hub, and an isolated bridge to Launcher3. Also modernized Gradle `8.14.9`, AGP `8.13.2`, Kotlin `2.2.21`, Material `1.14.0`, and AndroidX Window `1.5.1`.
> - **Built for Phones, Foldables & Tablets:** Live `FoldingFeature` posture detection for cover screens, unfolded foldables (`600–720dp`), Tabletop & Book hinges, and ultra-wide tablets—plus hardware keyboard shortcuts (`Ctrl+K` search, `Ctrl+D` Desk HUD, `Ctrl+Shift+C` Customize, `Esc`).
> - **Studio Audio & Calm Etiquette:** One lightweight thread synthesizing mechanical relay clicks and a warm singing-bowl Focus Bell—zero bundled MP3s. Automatically respects Silent/Vibrate, Ultra Eco, and Zen/Night modes.
> - **Mindful Flow Built In:** Living Modes (*Day / Work / Zen / Night*), Daily Intention, and a calm breathing pause before distracting apps (works from Home, Drawer, and Notification Digest).
> - **Zero-Idle Battery Discipline:** 0 fps at rest, minute-aligned clocks when seconds are off, and an optional Ultra Zero-Idle toggle.
> - **Visual Polish:** Tightened WCAG AA contrast on both light paper and dark obsidian palettes, scroll-safe sheets on short landscape/split-screen phones, dynamic grid options, and a working Visual Quality (`Auto`/`Lite`/`Full`) selector.
>
> 100% open source, no accounts, no trackers, no ads.
>
> - GitHub & APK: `<LINK_TO_RELEASE>`
> - Roadmap: `<LINK_TO_ROADMAP>`
>
> Happy to answer anything about building on top of AOSP Launcher3, R8 reflection checks, or foldable posture handling!

---

### 2. `r/NothingTech` (Design & Tactile Angle)

**Title:** `Not a Thing Launcher v26 — A calm, Nothing-inspired home screen with real AOSP widgets, Desk HUD & synthesized relay clicks (open source)`

**Body:**
> If you love the warm industrial aesthetic of Nothing OS—dot-matrix clocks, clean typography, subtle hardware red accents—but want it on any Android phone, foldable, or tablet with **zero bloat**, I just shipped **v26**.
>
> Highlights:
> - **4 One-Tap Studio Looks:** Obsidian, Alabaster Paper, Monolith, and Crystal Liquid Glass, plus per-widget surface overrides.
> - **StandBy Desk HUD & Screensaver:** 4 modes (Cockpit, Clock, Focus Zen, Glyph LED matrix) that automatically adapt around foldable hinges.
> - **Real Tactile Feel:** Synthesized pocket piezo/relay clicks and a singing-bowl Focus Bell (with a preview button right in Settings, muted respectfully on Silent/Vibrate and Night mode).
> - **Pip Companion (optional):** A tiny desk mascot reacting to battery, habits, music, and focus—or switch it completely off if you prefer pure minimalism.
>
> Open source and free on GitHub: `<LINK_TO_RELEASE>`
>
> Curious what dot-matrix widget or accent colorway you'd want next for v27!

---

### 3. `r/GalaxyFold` / `r/AndroidTablets` (Foldable & Tablet Angle)

**Title:** `An open-source AOSP launcher that actually respects hinges, Book/Tabletop postures, and keyboard shortcuts (Not a Thing v26)`

**Body:**
> Big-screen Android launchers often feel like stretched phone screens. For **Not a Thing Launcher v26**, I wired **Jetpack WindowManager 1.5.1** directly into the layout policy:
> - **Cover & Split-Screen:** Clean single-column stacks and scroll-safe Customize/Mode sheets with dynamic max-height caps.
> - **Unfolded (600–720dp) & Tablets:** 2-column Bento Essential Space, scroll-safe Desk HUD headers with roomy 2×2 quick toggles, and dynamic 2–3 column Minimal List drawer.
> - **Book & Tabletop Hinges:** Desk HUD and Essential Space dynamically open space around `FoldingFeature` creases instead of crushing buttons across the fold.
> - **Live Transitions:** Fold/unfold and rotate smoothly without losing your current state or disconnecting active media sessions.
> - **Keyboard Shortcuts:** `Ctrl+K` Command Search, `Ctrl+D` Desk HUD, `Ctrl+Shift+C` Customize Studio, `Esc` to dismiss.
>
> Built directly on AOSP Launcher3 (open source, zero trackers): `<LINK_TO_RELEASE>`

---

### 4. `r/digitalminimalism` (Calm Tech Angle)

**Title:** `I made an open-source launcher designed to help you put your phone down — Living Modes, Daily Intention & zero-battery breathing pauses (v26)`

**Body:**
> Instead of turning every app into a harsh grey text list, **Not a Thing Launcher v26** takes a calmer approach: keep your phone genuinely beautiful and functional, while adding gentle friction only where you want it.
>
> - **Daily Intention & Living Modes** (*Day / Deep Work / Zen / Night*) shift dimming, whispers, and pause length automatically by time of day (no background alarms).
> - **Mindful App Pause** intercepts distracting apps with a calm breathing ring and shows how many times you've checked it today—tracking impulses saved right on-device.
> - **Audio Etiquette** silences chimes and clicks whenever you're in Silent/Vibrate, listening to music, or inside Zen/Night mode.
> - **Privacy Vault & On-Device Digest** keep hidden apps out of your media deck and notification summary too.
>
> Free, offline-first, open source: `<LINK_TO_RELEASE>`

---

### 5. `r/fossdroid` (Architecture & Privacy Angle)

**Title:** `[Release] Not a Thing Launcher v26 — Unmodified AOSP Launcher3 + decoupled Kotlin core, zero trackers, reproducible release reflection checks`

**Body:**
> **Not a Thing Launcher v26** builds directly on unmodified upstream AOSP Launcher3 (`android-14.0.0_r75`) with all product code isolated in `app/src/main/java/com/nothinglauncher/`.
>
> Technical highlights for anyone curious:
> - Zero network telemetry, no accounts, optional encrypted setup backups (`BackupCrypto`, now including `hiddenIcons` parity).
> - Typed `LauncherStateStore` pub/sub replacing 12 wildcard `SharedPreferences` listeners, single ref-counted `SystemEventHub` receiver multiplexer, and explicit `LauncherBridge` reflection seams verified post-R8 by `tools/verify_release_reflection.py`.
> - Centralized Gradle Version Catalog (`gradle/libs.versions.toml`), Gradle `8.14.9`, AGP `8.13.2`, Kotlin `2.2.21`, updated v26 ART Baseline Profile.
> - Zero-idle architecture verified by unit/Robolectric/Paparazzi tests across phone, foldable, and tablet breakpoints.
>
> Source & Roadmap: `<LINK_TO_REPO>`

---

## Launch FAQ (Copy-Paste Ready)

- **Why not just build a launcher from scratch?** Stock AOSP Launcher3 already solves hard OS edge cases (drag/drop, pinned shortcuts, app widget hosts, profiles, accessibility, keyboard nav). Extending it gives us real stability plus a custom design layer.
- **Does it drain battery?** No perpetual background services or polling loops run. Clocks align to the minute when seconds are off, animations pause when Home isn't visible, and Ultra Zero-Idle drops to 0 fps static.
- **Is `Pip` (the mascot) mandatory?** No—switch to **Minimal pill**, **Widget only**, or turn Pip completely off in Settings.
- **Does it send my notifications or hidden apps anywhere?** Everything stays strictly on-device. Notification Digest and Media Deck read directly from Android's local `NotificationListener` and immediately scrub hidden packages.
- **Why isn't `compileSdk` 36 yet?** Upstream AOSP `android-14` Launcher3 resources reference `android:attr/materialColor*`, removed in SDK 36. Moving `third_party/aosp/**` to Android 16/17 is the centerpiece of **v27** (`docs/ROADMAP.md`).
- **How do I contribute or translate?** v26 extracted remaining hardcoded English labels into `app/src/main/res/values/nt_strings.xml`. PRs for translations and bug reports are welcome!

---

## Pre-Publish Checklist

1. Attach 4 crisp screenshots (Light Paper phone, Dark Obsidian phone, Unfolded Foldable Desk HUD, Tablet Bento Home) from `docs/SCREENSHOTS.md` or a real device.
2. Upload the 15-second demo video directly as native video (higher reach than external links).
3. Tag the GitHub release `v26` and attach the verified R8-minified APK.
4. Reply thoughtfully to every comment in the first 2 hours—especially battery/foldable/privacy questions.
5. Do **not** cross-post identical titles across subreddits back-to-back; space posts 24–48 hours apart and tailor each angle above.
