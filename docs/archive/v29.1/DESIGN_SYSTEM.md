# Design System — Matte Obsidian & Warm Gallery Paper (v29.0)

**Not a Thing Launcher v29.0** pairs Tesler's Law restraint with hardware-grade legibility: **Matte Obsidian** (`#07080A`) in dark mode, **Warm Gallery Paper** (`#F4F3EE`) in light mode, **WCAG AA** contrast across tertiary copy and light-mode accents, `Plus Jakarta Sans` editorial typography with dot-matrix strictly as instrumentation, muted **Slate Indigo** default accents, and tactile spring physics.

---

## 1. Color Tokens (`nt_ported.xml`)

Source of truth: [`values/nt_ported.xml`](../app/src/main/res/values/nt_ported.xml) (Light / Warm Gallery Paper) and [`values-night/nt_ported.xml`](../app/src/main/res/values-night/nt_ported.xml) (Dark / Matte Obsidian).

| Token | Light (Warm Paper) | Dark (Matte Obsidian) | Role |
| :--- | :--- | :--- | :--- |
| `nothing_bg` | `#F4F3EE` | `#07080A` | Default **Silk** canvas & dynamic Drawer/Settings scrims |
| `nothing_black` | `#14171E` | `#050608` | Deep obsidian ink / contrast anchor |
| `surface` | `#FFFFFF` | `#13151A` | Tonal cards, widgets & 2×2 Smart Clusters |
| `surface_dark` | `#161920` | `#0E1015` | High-contrast instrument tiles |
| `surface_raised` | `#ECEAE3` | `#1C2028` | Control wells, badge pills & chip surfaces |
| `surface_frosted` | `#F5FFFFFF` | `#E8171A20` | Translucent Dock & Search pill glass |
| `surface_sheet` | `#FCFCFA` | `#FA111318` | Bottom sheets & expanded folders |
| `hairline` / `hairline_strong` | `#EAE8E2` / `#D5D2CA` | `#1E222A` / `#2C313C` | Dividers & structural strokes |
| `hairline_glass` | `#141A1E28` | `#16FFFFFF` | Optical `0.55dp–0.6dp` glass rim |
| `dot_on` / `dot_off` | `#1E222B` / `#E1DFD8` | `#F4F3EF` / `#262B34` | Lit / unlit dot-matrix LEDs |
| `accent_brand` | `#4A5E82` | `#7E96C2` | Default **Slate Indigo** accent |
| `nothing_red` | `#A84742` *(AA)* | `#C96864` | Alert / destructive indicator |
| `text_primary` | `#1B1F28` | `#F4F3EF` | Hero time, titles & primary copy |
| `text_secondary` | `#545A68` | `#9EA4B2` | Labels & secondary metadata |
| `text_tertiary` | `#5E6472` *(AA)* | `#8991A1` *(AA)* | Quiet captions, hints & resting edge hairline |
| `pill_active_bg` / `pill_active_text` | `#1F2430` / `#FAF9F7` | `#F4F3EF` / `#101217` | Selected pills & primary sheet buttons |
| `segmented_thumb_bg` / `segmented_track_bg` | `#FFFFFF` / `#E8E6DF` | `#282C35` / `#121419` | Floating capsule thumb & track |

---

## 2. Accent Palettes (`AccentTheme.Palette`)

Enum ordinal order is preserved for backup compatibility. In light mode, `AccentTheme.rawAccentColor()` applies darkened **WCAG AA (≥ 4.5:1)** variants so text and indicators remain crisp over white cards and Warm Gallery Paper.

| Enum | Label | Light Mode (Resolved AA) | Dark Mode (Resolved) | Enum Base Swatch |
| :--- | :--- | :--- | :--- | :--- |
| `RED` | Signal Red | `#A84742` | `#C96864` | `#B8534E` |
| `AMBER` | Warm Amber | `#945E21` | `#C2874A` | `#C2874A` |
| `PHOSPHOR` | Phosphor Green | `#336F50` | `#4B8E6C` | `#4B8E6C` |
| `COBALT` | **Slate Indigo** *(default)* | `#4A5E82` | `#7E96C2` | `#4A5E82` |
| `MONO` | Pure Monochrome | `#5A606E` | `#7D828E` | `#7D828E` |
| `DYNAMIC` | Wallpaper Dynamic | HSV-clamped | HSV-clamped | Falls back to Slate Indigo |

---

## 3. Surfaces, Typography & Layout Geometry

- **Frameless Viewing Area (~38%) / Interaction Area (~55%):** Bare `Sat, Dec 26 · W52`, auto-sizing bold tabular `10:09` (`42sp–66sp`), and inline telemetry (`• 78% · 21° Clear`) sit directly on the canvas with zero card fill or border.
- **Grounded Dock + Centered `Search` Pill:** Concentric `18dp` translucent Dock anchored above the gesture bar; compact `38dp` centered `Search` pill hovering `12dp` above it.
- **Canvas Options:** Smooth **Silk** (default), Dot **Grid**, true **Black** (`Color.BLACK` across Home, Drawer, Entry Hub, and Settings with matched scrims), and system **Wallpaper**.
- **Theme Cards (`CustomizeSheet`):** Active selection rings use a crisp `2.2dp` stroke, with pure-black **Monolith** (`#000000`) visibly distinct from dark-slate **Obsidian** (`#1A1E26`).
- **Optical Material:** [`LiquidGlassDrawable`](../app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt) renders matte obsidian / warm porcelain satin gradients, subtle top sheen, `0.55dp` rims, focus strokes, and tiny-bound guards.
- **Typography & Radii:** `Plus Jakarta Sans` (`plus_jakarta_semibold` for Hero time, dials & titles; `plus_jakarta_medium` for labels, Search pill & app names). `DotFont` / `DotMatrixView` stays reserved for instrumentation. Radii: `card_radius = 24dp`, `tile_radius = 26dp`, dock capsule `18dp`.

---

## 4. Touch Targets, Haptics, Accessibility & RTL

- **Generous Interactive Sizing:** Drawer trailing action **`48dp`**, Settings segmented rows / hero actions / accent swatches **`44dp`**, media and voice-memo controls **`40dp`**, Appearance chips **`36dp–38dp`** (`wrap_content` height), and unclipped Habit Matrix `"+ Log"` pill (`minWidth 36dp`, `minHeight 32dp`). Interactive surfaces carry `fg_ripple_pill` or `fg_ripple_tile`.
- **Single-Pulse Tactile Grammar:** `Tactile` enforces `ViewConfiguration.scaledTouchSlop`, drag-out rebound on `ACTION_MOVE`, and `tickOnUp = false` for confirm/save/switch actions so controls never emit double haptic ticks.
- **TalkBack & Text Scaling:** Explicit `isSelected`, `isCheckable`, `isChecked`, and `stateDescription` delegates on switches, accent swatches, look cards, chips, quick tiles, habits, soundscapes, and checklist rows. Complete `contentDescription` labels cover StandBy Desk HUD, Essential Space, Media, Timer Ring, Voice Memos, and Smart Clusters. `DotWaveIndexView` scales glyphs in `sp` and announces scrubbed letters.
- **Motion & RTL:** Desk HUD burn-in shifting respects `VisualTier.motionAllowed`. `NothingSwitch` and `SegmentedCapsuleView` mirror cleanly in RTL layouts, and folder icons use `paddingStart` / `paddingEnd`.
- **Unified Icon Factory:** Analytic G2 squircle (`cornerRatio = 0.24`, `smoothing = 0.62`) or classic circle across **Pure**, **Ink**, **Glass**, and **Matrix**, applied identically on Home, Dock, Folders, Frequent row, Drawer Grid, List, Smart Clusters, expanded sheets, and Search Results.
