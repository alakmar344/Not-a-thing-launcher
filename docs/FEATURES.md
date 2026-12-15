# Features

Not a Thing Launcher **v23** pairs stock **AOSP Launcher3** (`android-14.0.0_r75`) with a **zero-idle occlusion/sleep engine (`HomeSurfaceVisibility`)**, ART `profileinstaller` AOT compilation, warm **Plus Jakarta Sans** architectural typography (restrained Regular/Medium weights with gentle contrast), diffused `0.6–0.7dp` frosted glass framing, the redesigned **Pip** Steel-Teal companion mascot across 11 launcher surfaces with interactive `PipCompanionSheet` & 30+ micro-interactions + **Pip Companion** widget, frosted [`NothingFolderIcon`](../app/src/main/java/com/nothinglauncher/home/NothingFolderIcon.kt) Home folders, continuous gesture-coupled `RenderEffect` blur, label-free floating Dock, spring-gliding controls, surgical dot-matrix craft inside instrument widgets (`BatteryDotsView`, `BatteryCalendarWidget`, `WeatherDotsView`, `DotRingGaugeView`, `HabitMatrixWidget`), idle vinyl cover-art [`MediaWidget`](../app/src/main/java/com/nothinglauncher/widgets/MediaWidget.kt), scientific Command Search, and offline encrypted backups across Android 8.0 – 17.

All workspace drag & drop, folder mechanics, and Android system widgets continue to work like stock Android. Historical v15.6, v15, v13, v12, and pre-v11 feature catalogs live under [`archive/`](archive/).

## Pip Mascot & Softened Materiality

- **Pip Companion Identity ([`MascotView`](../app/src/main/java/com/nothinglauncher/MascotView.kt)):** A signature cute-and-smart pocket robot companion crafted from the launcher's squircle/circle geometry ([`pip_concept_sheet.jpg`](assets/pip_concept_sheet.jpg)) in a distinct **Mineral Steel-Teal** satin shell (`#6B8495`–`#334553`), brushed titanium ear-nubs, connected precision antenna LED beacon, and deep Obsidian OLED visor with warm-ivory sparkle eyes. Supports 14 expressively animated moods (`CALM`, `HAPPY`, `CURIOUS`, `FOCUS`, `SLEEPY`, `JAMMING`, `CHARGING`, `GUARDIAN`, `SMART`, `THINKING`, `PROUD`, `LOVE`, `DIZZY`, `STARTLED`) and 12 transient micro-interactions (`TAP_HAPPY`, `DOUBLE_TAP_LOVE`, `PET_BLISS`, `SCROLL_CURIOUS`, `FLING_DIZZY`, `SEARCH_THINK`, `SMART_AHA`, `CELEBRATE`, `STARTLED`, `WINK`, `FLASH_BEACON`, `NOD`), plus strict `HomeSurfaceVisibility` / `VisualTier` sleep gating.
- **Pervasive Interactive Integration & Companion Hub ([`PipInteractions`](../app/src/main/java/com/nothinglauncher/PipInteractions.kt), [`PipCompanionSheet`](../app/src/main/java/com/nothinglauncher/PipCompanionSheet.kt)):** Appears across Home search (`HotseatSearchPill`), App Drawer header (`DrawerHeader`), Customize Studio (`CustomizeSheet`), `-1` Today Space (`EssentialSpaceOverlay`), Hidden Vault guardian (`HiddenVaultSheet`), Preferences & tablet Studio hero card (`NothingSettingsActivity`), Setup Hub (`LauncherEntryActivity`), StandBy HUD (`DeskHudActivity`), StandBy Dream (`NothingDreamService`), Desk Briefing widget (`DeskBriefingWidget`), `SetupPosterRenderer`, and the adaptive app icon — reacting live to workspace/drawer/settings scrolling, A–Z `DotWaveIndexView` scrubbing, search typing & smart `CommandEngine` answers, app launches, checklist/habit completions, torch/focus toggles, petting/rubbing, multi-taps, and fast flings. Tapping Pip anywhere (or searching `pip`) opens `PipCompanionSheet` with 1-tap Focus Timer, Quiet Focus, Soundscape, Habit Check-in, Quick Note, Desk HUD, Vault, expression previews, and prefilled Command Search shortcuts — toggleable via **Preferences → Mascot companion**.
- **Softened Palette, Glass & Typography:** Warm cream paper (`#F3F1EC` / `#F8F7F3`) and deep dusk slate (`#0F1014`), muted hardware accents (`#C9524D` Crimson, `#D6914C` Amber, `#52A675` Phosphor, `#5E84C2` Cobalt, `#929399` Graphite), HSV-clamped wallpaper accents, diffused `0.6–0.7dp` `LiquidGlassDrawable` catchlights, gentler `3.5`-exponent pebble squircles (`IconFactory`), and softened tonal active pills instead of stark binary inversions.

## Quiet Luxury, Subtle Liquid Glass & Viral Setup Sharing

- **Subtle Liquid Glass (`LiquidGlassDrawable`) & Dynamic Wallpaper Accent:** Floating Search Capsule, bottom sheets, `GLASS` surfaces (`SurfacePreset.LIQUID`), and optional `GLASS` icons combine calm smoked translucency with a diffused top catchlight and a `0.6–0.7dp` directional rim (`AccentTheme.Palette.DYNAMIC` extracts your wallpaper's muted hue on API 27+).
- **Signature Customize Studio, Ink/Glass/Pure Icons & Layout Lock:** Customize Studio features visual `Obsidian · Alabaster · Monolith · Crystal` look cards, `Pure · Ink · Glass · Matrix` icon styles, `Squircle · Circle` icon geometry, `Grid · Silk · Photo` canvas pills (`Background.SILK`), inline accents, and `Preferences · Wallpaper · Widgets · Share` tiles without `recreate()` flashes. `IconFactory` extracts crisp 3D-chroma + edge duotone stencils (`computeDuotoneStencilPixels()`), `NothingShortcuts.CHANGE_ICON` lets you pick custom glyphs per app, and Settings adds **Lock home layout**.
- **Calm `-1` Morning Space Checklists & Dot-Wave Drawer:** Phone `-1` Space turns `[ ]` / `- ` lines in Quick Note into tappable dot checkboxes (`toggleChecklistLine()`) while removing noisy RAM/Storage clutter; the App Drawer adds a Niagara-style right-edge A–Z `DotWaveIndexView` thumb scrubber in `List` and `Grid` views.
- **5-Second Museum Setup Poster & `NT2:` QR Sharing:** Tap **Customize → Share** to export or share a `1080×1350` setup poster PNG with a circular dot-matrix QR (`nothing://setup?c=NT2:...`) and preview incoming themes cleanly before applying — Vault apps and private notes never leave your device unless you perform a `DeviceAuthGate`-encrypted backup.

## Phone-First Experiences

- **Android System StandBy Screensaver (`NothingDreamService`):** Enable *StandBy Dot Clock* from Settings → **StandBy screensaver** (or Android Screen saver settings) to automatically display a low-glare OLED dot-matrix clock with per-minute burn-in pixel shift, charging battery percentage, weather/alarm/media line, Notification Digest status, and a 1-tap **DESK HUD** launch button whenever your phone is docked or charging.
- **Kinetic Matrix Widget (`KineticMatrixWidget`):** Interactive `16×10` LED dot playground right on your Home screen with three switchable modes — accelerometer tilt-driven **GRAVITY** beads + finger attract, tap-to-seed Conway's **LIFE**, and playable Dot **SNAKE** (with committed-tick anti-reversal input protection).
- **On-Device Notification Digest (`NotificationDigestRepository`):** Live inside `-1` Dock Space (`spaceDigestCard`) and StandBy Dream — groups and prioritizes active notifications on-device via AOSP `NotificationListener`, opens threads/apps in 1 tap (Android 14+ BAL-safe), clears state immediately if notification access is revoked, and shields low-priority alerts (`FOCUS SHIELD ACTIVE`) whenever Focus Mode is enabled.
- **Procedural Focus Soundscapes (`FocusSoundEngine`):** Zero-asset stereo `AudioTrack` synthesizer built into `-1` Dock Space and the Matrix Desk HUD (`NOISE: OFF` → `BROWN` → `RAIN` → `40HZ`), synced live with Desk HUD's Matrix visualizer pulses.

## Big-Screen Telemetry Studio (`w600dp`+)

- **Dual-Column Home Bento Grid:** Workspaces with 6+ columns automatically place a 2×2 studio grid (`ClockWidget` + `WeatherWidget` top, `BatteryCalendarWidget` + `DeskBriefingWidget` bottom).
- **2-Column `-1` Dock Space:** Tablet/foldable displays show the Daily Briefing + Switchboard + Vitals + Habit Matrix check-in on the left, alongside Scratchpad + Voice Memos + Focus Timer + Now Playing Media Deck on the right (`layout-w600dp/essential_space_overlay.xml`).
- **Studio Settings & Locked Backups:** Settings expands into two columns featuring an inline **5-dot Hardware Accent Swatch row**, synced Icon Aesthetic controls, a live **Studio 16** clock & seconds preview, direct launch pills for **Desk HUD** and **Widget Surfaces**, **Auto soundscape on timer**, native Nothing bottom-sheet selectors, and locked **Export JSON** / **Import JSON** flows (`not-a-thing-v16-setup.json`). Exporting and accepting backup data require [`DeviceAuthGate`](../app/src/main/java/com/nothinglauncher/security/DeviceAuthGate.kt) authentication, strip hidden apps from cleartext JSON, optionally encrypt Hidden Vault payloads with **AES-256-GCM + PBKDF2**, and confirm data before applying in `FLAG_SECURE` dialogs.
- **Multi-Column Smart Drawer & Search:** Minimal List expands to 2 columns (`w580dp`+) or 3 columns (`w900dp`+), Command Search cards flow into 2 columns (`w680dp`+), and bottom sheets center cleanly at up to `540dp`.

## 4-Stage Matrix Desk HUD

Launch from Customize, Drawer Header button, Desk Briefing widget, or a home gesture:

- **Four Interactive Stages & 4 Procedural Matrix Modes:** Switch live (persisted across launches) between **COCKPIT** (all-up Bento telemetry), **CLOCK** (edge-to-edge StandBy clock theatre across Digital, Analog, Word, or World faces), **FOCUS** (distraction-free Pomodoro ring with 1-tap `5M/15M/25M/45M` presets + Quick Toggles + Focus Note), and **MATRIX** (`GlyphMatrixCanvasView` cycling **REACTOR**, **BREATHE** 4-4-6 physiological coherence guide, **SPECTRUM** 16-band audio EQ synced to [`FocusSoundEngine`](../app/src/main/java/com/nothinglauncher/FocusSoundEngine.kt) + `LVL` gain control, and **RADAR** sweep beam).
- **Desk Controls & Shortcuts:** Interactive **Torch**, **Focus Mode**, **Ringer**, and 1-tap **Habit Check-in (`LOG`/`DONE`)** toggles, **AWAKE** keep-screen-on pill, optional OLED pixel shift (`deskBurnInShift`), and hardware keyboard bindings (`1–4` stage switch, `Tab`/`M` next stage, `C` clock face, `F` focus mode, `H` log habit, `Space` play/pause or timer).

## Per-Widget Surfaces, App Stack & Weather Telemetry

- **Widget Surfaces (`AccentTheme.WidgetSurface` & `SurfacePreset`):** Override any of the 17 surface keys (`"companion"` included alongside **Hardware Toggles**) independently or apply batch presets (**Default**, **Studio Mix**, **All Obsidian**, **All Paper**, **All Glass**) between **Default**, **Obsidian Dark**, **Bone Paper**, and **Frosted Glass** from Customize → *Widget surfaces* or Settings → *Widget surfaces* (included in JSON backup exports/imports, with live widget auto-sync).
- **App Stack (`SmartFolderWidget`):** Configure 1 app for an oversized **Max Icon** card or up to 4 apps for a classic 2×2 stack (supports icon packs & cached icons).
- **Enhanced Weather (`WeatherDotsView`):** Displays wind speed (`KM/H`) and an accent-tinted 12-hour precipitation probability baseline along the bottom of the wide sparkline, aligned to the forecast location's local timezone.

## Visuals, Accents & Quality Tiers

- **5 Hardware Accent Palettes (`AccentTheme`):** Muted **Signal Crimson** (`#C9524D`), **Warm Amber**, **Phosphor Green**, **Cobalt Blue**, and **Graphite Monochrome**.
- **Interactive Dot-Grid (`DotGridDrawable`), Icons & Physics:** Dot grid / solid / wallpaper backdrops with parallax light pool, empty-space ripples, Night-dimming, Focus Mode attenuation, Pure Monochrome / Original Colour / **13×13 Dot-Matrix Symbols** icons + ADW/Nova icon packs, `SpringAnimation` rebound + optional 4 ms mechanical click audio (cached HAL-safe static buffer), and automatic **Lite / Balanced / Full** `VisualTier` scaling (honouring system reduced-motion & Battery Saver across all animators).

## `-1` Dock Space Overlay

Swipe right from Home page 0 to reveal Daily Briefing (greeting, weather pill, alarm & calendar event), Hardware Switchboard, Scratchpad Note & local `.m4a` Voice Memos, Focus Timer / Stopwatch + **Procedural Soundscapes**, **On-Device Notification Digest**, Device Vitals, plus Tablet Habit Matrix check-in and Now Playing Media Deck (with full card-area swipe-to-dismiss and strict listener teardown on close).

## 16 Dot-Matrix Widgets

Available under *Not a Thing* in `Customize → Widgets`:

1. **Clock (`ClockWidget`)** — Editorial typographic face (`EditorialClockView` default), 13-seg LED Matrix, `AnalogDotClockView`, editorial `WordClockFormatter`, and live-timezone World Clock.
2. **Battery & Calendar (`BatteryCalendarWidget`)** — Full-width Battery dot ring + charging bolt and Calendar card (empty alarm row auto-hidden).
3. **Weather (`WeatherWidget`)** — Live Open-Meteo conditions, 12h temperature sparkline, hourly rain baseline, & wind speed.
4. **Media Player (`MediaWidget`)** — Track/artist, transport controls, audio route, `52dp` squircle album cover + subtle album-color glow on `Pure`/`Glass`, and Bayer halftone fallback in `Ink`/`Matrix`.
5. **Hardware Toggles (`QuickTogglesWidget`)** — Torch, Focus Mode, Caffeine, and Ringer cycle.
6. **Focus Timer (`FocusTimerWidget`)** — `DotRingGaugeView` Pomodoro countdown (`5/10/15/25/45M`) & stopwatch.
7. **Focus Note (`EssentialNoteWidget`)** — Scratchpad synced across Home, Dock Space, and Desk HUD.
8. **Habit Matrix (`HabitMatrixWidget`)** — 7×7 dot streak grid with 1-tap check-in and editable habit title.
9. **Device Vitals (`VitalsWidget`)** — Live Storage, RAM, and optional daily screen time.
10. **Compass & Steps (`CompassStepWidget`)** — Visibility-gated azimuth dial & step counter.
11. **App Stack (`SmartFolderWidget`)** — Single oversized Max Icon tile or 2×2 quick-launch stack.
12. **Desk Briefing (`DeskBriefingWidget`)** — Greeting, weather, next calendar/alarm briefing, live Focus Timer pill, and 1-tap **ENTER DESK HUD** launch.
13. **Kinetic Matrix (`KineticMatrixWidget`)** — Live `GRAVITY` tilt beads, Conway's `LIFE`, and playable Dot `SNAKE` on Home.
14. **Bento Stack (`BentoStackWidget`)** — Vertically swipeable Clock, Weather, Battery, Focus & Year card stack with edge indicator rail.
15. **Year Progress (`YearDotsWidget`)** — 365/366-dot year grid highlighting today in your accent color.
16. **Pip Companion (`CompanionWidget`)** — Live animated Pip mascot widget reacting to Focus Timer, charging state, active media, daily habits, cached weather, and night hours with tap mood cycling.

## Offline Command Search, 3-Mode Smart Drawer & Hidden Vault

- **Command Search (`CommandEngine`):** Press `/` or Search on Home (or tap the drawer bar) for offline math & percentages, bill split/tip math, radix conversions (`hex`/`bin`/`oct`/`dec`), calendar week & countdowns, unit/temperature conversions, city timezones, hex/RGB color inspection, utilities (`uuid`, `pass`, `dice`, `coin`), quick actions (`timer 25m`, `note ...`, `preset ...`, `accent ...`, `bg ...`, `noise`/`rain`/`40hz`, `sessions`, `desk`, `hub`), contacts, web search, and acronym/1-typo fuzzy app matching (sequence-guarded against out-of-order async results, with Enter launch on both grid icons and list rows).
- **3-Mode Smart Drawer (`DrawerHeader` + `NothingAllAppsContainerView` + `AppCategorizer`):** Cycle **GRID → LIST → CATS** directly in the drawer header (or Settings) to switch between stock icon grid, responsive multi-column minimal list, and categorized dot-section groups with rebuilt fast-scroller indices, alongside the recent apps strip and fail-closed `FLAG_SECURE` biometric/credential [`HiddenVaultSheet`](../app/src/main/java/com/nothinglauncher/drawer/HiddenVaultSheet.kt) (`VaultAuthActivity` support across Android 8–17, with hidden apps isolated from notifications, media sessions, recents, and disabled on secondary displays).
