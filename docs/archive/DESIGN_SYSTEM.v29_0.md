# Design System — Matte Obsidian & Warm Gallery Paper (v29.0)

**Not a Thing Launcher v29.0** applies Tesler's Law to a calm Nothing OS × Pixel × One UI 7 × iOS design language: true matte obsidian in dark mode (`#07080A`), warm gallery paper in light mode (`#F4F3EE`), crisp `Plus Jakarta Sans` editorial hierarchy with dot-matrix strictly as hardware punctuation, muted **Slate Indigo** default accents, frameless Home typography, and a thumb-zone bottom-anchored App Drawer.

---

## 1. Color Tokens (`nt_ported.xml`)

Defined in [`values/nt_ported.xml`](../app/src/main/res/values/nt_ported.xml) (Light / Warm Gallery Paper) and [`values-night/nt_ported.xml`](../app/src/main/res/values-night/nt_ported.xml) (Dark / Matte Obsidian).

| Token | Light (Warm Paper) | Dark (Matte Obsidian) | Purpose |
| :--- | :--- | :--- | :--- |
| `nothing_bg` | `#F4F3EE` | `#07080A` | Default **Silk** canvas |
| `surface` | `#FFFFFF` | `#13151A` | Elevated tonal cards, widgets & 2×2 Smart Clusters |
| `surface_dark` | `#161920` | `#0E1015` | High-contrast instrument tiles |
| `surface_raised` | `#ECEAE3` | `#1C2028` | Control wells & badge pills |
| `surface_frosted` | `#F5FFFFFF` | `#E8171A20` | Dock & search pill translucent glass |
| `surface_sheet` | `#FCFCFA` | `#FA111318` | Bottom sheets & folders |
| `hairline_glass` | `#141A1E28` | `#16FFFFFF` | Crisp optical rim (`0.6dp`) |
| `dot_on` / `dot_off` | `#1E222B` / `#E1DFD8` | `#F4F3EF` / `#262B34` | Active / unlit LED dots |
| `accent_brand` | `#4A5E82` | `#7E96C2` | Default **Slate Indigo** accent |
| `nothing_red` | `#A84742` | `#C96864` | Destructive / alert indicator (WCAG AA) |
| `text_primary` | `#1B1F28` | `#F4F3EF` | Headings, Hero time & primary copy |
| `text_secondary` | `#545A68` | `#9EA4B2` | Labels & secondary metadata |
| `text_tertiary` | `#5E6472` | `#8991A1` | Quiet captions & resting edge hairline (WCAG AA) |
| `segmented_thumb_bg` | `#FFFFFF` | `#282C35` | Floating active pill inside track |
| `segmented_track_bg` | `#E8E6DF` | `#121419` | Borderless segmented capsule track |

---

## 2. Accent Palettes (`AccentTheme.Palette`)

Default is **Slate Indigo** (`COBALT`). Enum ordinal order is preserved for backup compatibility. Light-mode variants are darkened inside `AccentTheme.rawAccentColor()` to meet WCAG AA (≥ 4.5:1) against white cards and Warm Gallery Paper.

| Enum | Label | Light Hex (AA) | Dark / Notes |
| :--- | :--- | :--- | :--- |
| `RED` | Signal Red | `#A84742` | Resolves `#C96864` in dark mode |
| `AMBER` | Warm Amber | `#945E21` | Warm late-night filament tone (`#C2874A` swatch) |
| `PHOSPHOR` | Phosphor Green | `#336F50` | Quiet botanical/instrument green (`#4B8E6C` swatch) |
| `COBALT` | **Slate Indigo** *(default)* | `#4A5E82` | Resolves `#7E96C2` in dark mode |
| `MONO` | Pure Monochrome | `#5A606E` | Strictly neutral across Living Modes (`#7D828E` swatch) |
| `DYNAMIC` | Wallpaper Dynamic | HSV-clamped | Extracts muted tone from wallpaper (API 27+, falls back to Slate Indigo) |

---

## 3. Home, Surfaces & Geometry

- **Frameless Viewing Area (~38%) / Bottom Interaction Area (~55%):** Bare typography (`Sat, Dec 26 · W52`, bold tabular `10:09`, inline `• 78% · 21° Clear`) prints directly on the canvas with zero card fill or border, separated by open negative space from the thumb-reachable app grid below.
- **Grounded Dock + Compact Centered `Search` Pill:** A single translucent `18dp` concentric Dock anchors at the bottom edge above the gesture bar so square/squircle outer icons sit comfortably inside the pill corners; a compact `38dp` centered `Search` pill hovers `12dp` above it.
- **Default Backdrop:** Smooth **Silk** (`Background.SILK`) with zero dot-grid noise and soft ambient glow. Dot **Grid**, flat **Black**, and system **Wallpaper** remain available under **Customize**.
- **Optical Surfaces:** [`LiquidGlassDrawable`](../app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt) uses matte obsidian / warm porcelain satin vertical elevation, softened top sheen, `0.55dp` rims, optional focus `accentStrokeColor`, and G2 squircle geometry for folder wells (`NothingFolderIcon`).
- **Typography & Radii:** `Plus Jakarta Sans` throughout (`plus_jakarta_semibold` for Hero time, Battery dial & sheet titles; `plus_jakarta_medium` for labels, Search pill & app names); `DotFont` / `DotMatrixView` reserved for opt-in dot-matrix instrumentation; `card_radius = 24dp`, `tile_radius = 26dp`, dock capsule `18dp`.

---

## 4. Icons, Drawer & Pip Presence

- **Unified Icon Factory (`IconFactory` + `OpticalShapes` + `NothingBubbleTextView`):** Analytic G2-continuous `SQUIRCLE` (`cornerRatio = 0.24`, `smoothing = 0.62`) or classic `CIRCLE` across **Pure** (`COLOR`), **Ink** (`MONO`), **Glass** (`GLASS`), and **Matrix** (`DOTS`). Applied identically across Home, Dock, Folders, Frequent row, Drawer Grid, List, Smart Clusters, expanded cluster sheets, and Search Results via `NothingBubbleTextView` (`shouldUseTheme() = true`) and `NothingIconLogic.drawableForInfo()`.
- **Bottom-Anchored App Drawer Hierarchy:** Whisper grabber handle at top → borderless 4-icon **Frequent** row → `0.5dp` hairline divider → spacious vertical A–Z grid → `24dp` fade-to-solid bottom scrim → single bottom **Search + `⋮` / `✕` capsule** with smooth IME lifting and bottom-up search matches. `DotWaveIndexView` rests as a whisper-faint edge hairline; cosine letter fan-out and G2 squircle loupe appear strictly during active drag.
- **Default Pip Presence:** **`WIDGET_ONLY`** — the compact `Search` pill stays whisper-minimal with zero mascot or 9-dot noise by default. Users can opt back into **`PILL`**, **`STAGE`**, or the **Pip Companion** widget from Settings.
