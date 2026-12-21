# Product Vision & Design Philosophy

Not a Thing Launcher exists to answer a simple question: **what if your phone's home screen felt like a calm, finely machined pocket instrument instead of a notification billboard?**

Most Android users face a false choice:
- **Stock vendor launchers** are reliable with widgets, drag-and-drop, and foldables—but visually noisy, filled with search feeds, telemetry, and attention traps.
- **Minimalist text launchers** reduce distraction—but often strip away visual delight, break native Android widget/folder muscle memory, stretch awkwardly on foldables/tablets, or gate basic customization behind recurring subscriptions.

**Not a Thing Launcher v26** takes a third path: **stock AOSP Launcher3 fidelity underneath, hardware-inspired industrial minimalism and tactile joy on top, zero cloud dependencies anywhere.**

---

## Core Product Pillars

### 1. Calm Instrument Aesthetic (Warm Paper & Obsidian)
- Inspiration comes from dot-matrix departure boards, Braun/Dieter Rams field recorders, and Nothing's disciplined grid rhythm—**never** dark-neon gamer clichés or distracting wallpaper clutter.
- Every surface pairs **Plus Jakarta Sans** editorial legibility with surgical dot-matrix accents (`DotMatrixClockView`, `BatteryDotsView`, `DotRingGaugeView`, `YearDotsWidget`).
- Both **Alabaster Paper** (`#F3F1EC`) and **Obsidian Slate** (`#0F1014` / `#171921`) are tuned to **WCAG AA contrast** so quiet UI still stays effortlessly readable in sunlight or at midnight.

### 2. Real AOSP Stability — Never Re-Invent Drag & Drop
Since v11.0, Not a Thing stopped maintaining a from-scratch workspace engine and moved directly onto unmodified upstream **AOSP Launcher3** (`android-14.0.0_r75`). That single architectural choice gives users:
- Native app widget hosting, resizing, and stacked configuration flows.
- Standard drag-and-drop, folders, pinned shortcuts, work profiles, and accessibility semantics.
- Rock-solid launcher process lifecycle, keyboard focus traversal, and icon database integrity.

All product differentiation lives cleanly above Launcher3 inside `app/src/main/java/com/nothinglauncher/` (and `core/` introduced in v26).

### 3. Mobile-First, Adaptive Everywhere
A phone in one hand is always the primary canvas—clean reachability, bottom-docked search capsule, thumb-friendly A–Z `DotWaveIndexView`. Yet when you open a foldable or dock a tablet, the launcher never stretches like an overgrown phone:
- **Cover & Split-Screen:** Single-column focus and scroll-safe sheets capped dynamically to viewport height.
- **Unfolded Foldables (`600–720dp`) & Tablets:** 2-column Bento Essential Space, scroll-safe Desk HUD headers with roomy 2×2 quick toggles, 2–3 column Minimal List drawer, and dynamic grid choices.
- **Hinge Respect (`BOOK` / `TABLETOP`):** Live Jetpack WindowManager `1.5.1` tracking keeps columns and dialogs clear of physical creases.
- **Keyboard Fluency:** `Ctrl+K` / `Meta+K` Command Search, `Ctrl+D` Desk HUD, `Ctrl+Shift+C` Customize Studio, `Esc` to dismiss, plus full Desk HUD single-key shortcuts (`1–4`, `Tab`/`M`, `C`, `F`, `H`, `Space`).

### 4. Tactile & Respectfully Quiet
Sound and motion should feel like physical detent switches—not gimmicks:
- `TactileEngine` synthesizes every click, chime, and singing-bowl Focus Bell in memory (zero bundled MP3 bloat).
- It stays silent automatically whenever your phone is on **Silent/Vibrate**, in **Ultra Zero-Idle**, or inside **Focus / Zen / Night** Living Modes (with only deliberate exempt cues like the Focus Bell allowed through).
- Pip's decorative chirps even step aside whenever music is actively playing.

### 5. Zero-Idle Honesty & Mindful Flow
- **Zero idle wakeups:** Clocks default to minute-aligned ticks, resting Pip runs at **0 fps**, screen-off shuts down all render loops instantly, and sensors use single-mode FIFO batching.
- **Gentle friction, not harsh restriction:** Living Modes (*Auto · Day · Deep Work · Zen · Night*), Daily Intention, and the zero-battery Mindful App Pause intercept distracting launches only when you ask—helping you keep the beauty of your phone while saving impulses locally.

### 6. Radical Privacy & Local Ownership
- **No accounts. No analytics SDKs. No ads. No cloud sync.**
- Your notes, habits, checklists, hidden apps, and notification digest stay exclusively on your device.
- Setup sharing (`NT2:` QR posters) strips private data automatically; full Hidden Vault backups require `DeviceAuthGate` + `PBKDF2-HMAC-SHA256` + `AES-256-GCM` passphrase encryption.

---

## Who It Is For

| Persona | What makes Not a Thing click |
| :--- | :--- |
| **Design Minimalist** | Four 1-tap Studio Looks (*Obsidian · Alabaster · Monolith · Crystal*), satin icon styles (*Pure · Ink · Glass · Matrix*), editorial clock, and `NT2:` setup posters |
| **Foldable & Tablet Power User** | Live `FoldingFeature` hinge spacing, 2-column Bento cockpit, dynamic grids, keyboard shortcuts, and seamless rotation without dropping music |
| **Mindful Phone User** | Daily Intention, auto-scheduled Living Modes, zero-battery Breath Pause gate, impulse-saved counter, and 28-day Habit Matrix |
| **Privacy & FOSS Advocate** | Open source, zero trackers, offline-first utilities (`CommandEngine`), `HIDDEN_APPS` scrubbing across media/digest, encrypted backups, reproducible R8 verification |
| **Desk / StandBy Enthusiast** | 4-stage Desk HUD (*Overview · Clock · Focus · Ambient Glyph matrix*), Android Dream screensaver, synthesized brown noise/rain/40Hz focus soundscapes |

---

## Competitive Positioning

| Capability | Stock Pixel / One UI | Typical Minimalist Launchers | **Not a Thing v26** |
| :--- | :--- | :--- | :--- |
| Workspace engine | Closed vendor fork | Custom scratch grid (quirky widgets) | **Unmodified AOSP Launcher3** |
| Foldable & tablet postures | Partial/varies | Often phone-only stretched | **Jetpack WindowManager 1.5.1 (Cover / Book / Tabletop / Tablet)** |
| Idle battery discipline | Moderate | Often polling services | **Zero-Idle (0 fps resting, minute-aligned clocks, Ultra Eco)** |
| Privacy & monetization | Vendor telemetry / feeds | Subscriptions / accounts common | **Open source, 0 trackers, 0 accounts, 0 ads** |
| Studio audio | Generic clicks | Silent or MP3 assets | **Synthesized relay clicks & 528Hz Focus Bell + etiquette gating** |
| Built-in mindful friction | Separate OS panel | Paid add-on | **Global Breath Pause, Living Modes & Daily Intention** |
| Desk / StandBy console | Limited | Usually absent | **4-stage Desk HUD + System Dream + Glyph matrix** |

---

## Intentional Non-Goals

We explicitly refuse to add:
1. Mandatory user accounts, remote config, crash/analytics SDKs, or monetization walls.
2. Attention-seeking "Discover" feeds, news cards, or cloud-backed search histories.
3. Perpetual foreground services, `AccessibilityService` scraping for app blocking, or polling loops that hurt standby battery.
4. Destructive forks of `third_party/aosp/**` that make future upstream AOSP refreshes painful.

---

## Brand Voice & Craft Check

When designing any new feature, screen, or string in Not a Thing, run it through four tests:
1. **Quiet at a glance?** Does it remove visual noise instead of adding badges or diagnostic jargon?
2. **Feels physical?** Does interaction give crisp ripple/haptic/audio feedback without double-firing or fighting the OS?
3. **Works everywhere?** Does it breathe cleanly at `360dp`, `412dp`, `673dp` unfolded, `BOOK` hinge, `TABLETOP` hinge, short landscape, and `1280dp` tablet?
4. **Sleeps at zero?** When hidden, docked, or idle, does it cost **0 fps** and **0 background wakeups**?
