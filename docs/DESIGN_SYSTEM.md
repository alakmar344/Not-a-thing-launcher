# Design System — Warm Executive Stationery (v27.6)

**Not a Thing Launcher v27.6** trades heavy borders and dark-terminal styling for **Warm Executive Stationery**: warm porcelain paper in light mode, deep obsidian slate in dark mode, muted **Slate Indigo** default accents, subtle satin tonal cards, crisp `Plus Jakarta Sans` typography, unified G2-squircle icon theming across Home and App Drawer, and a quiet dot-matrix signature for time and telemetry.

---

## 1. Color Tokens (`nt_ported.xml`)

Defined in [`values/nt_ported.xml`](../app/src/main/res/values/nt_ported.xml) (Light / Porcelain) and [`values-night/nt_ported.xml`](../app/src/main/res/values-night/nt_ported.xml) (Dark / Obsidian Slate).

| Token | Light (Porcelain) | Dark (Obsidian Slate) | Purpose |
| :--- | :--- | :--- | :--- |
| `nothing_bg` | `#F3F2ED` | `#0D0F13` | Default **Silk** canvas |
| `surface` | `#FFFFFF` | `#171B23` | Elevated tonal cards, widgets & category wells |
| `surface_dark` | `#161920` | `#141820` | High-contrast instrument tiles |
| `surface_raised` | `#ECEAE3` | `#222732` | Control wells & badge pills |
| `surface_frosted` | `#F5FFFFFF` | `#E81D212B` | Dock & search pill translucent glass |
| `surface_sheet` | `#FCFCFA` | `#FA151820` | Bottom sheets & folders |
| `hairline_glass` | `#141A1E28` | `#18FFFFFF` | Crisp optical rim (`0.6dp`) |
| `dot_on` / `dot_off` | `#1E222B` / `#E1DFD8` | `#F1F0EB` / `#2B303B` | Active / unlit LED dots |
| `accent_brand` | `#4A5E82` | `#7E96C2` | Default **Slate Indigo** accent |
| `nothing_red` | `#B8534E` | `#C96864` | Destructive / alert indicator |
| `text_primary` | `#1B1F28` | `#F3F2EE` | Headings & primary copy |
| `text_secondary` | `#545A68` | `#A6ACB9` | Labels & secondary metadata |
| `text_tertiary` | `#6E7482` | `#808898` | Quiet captions & resting rail |
| `segmented_thumb_bg` | `#FFFFFF` | `#2C323F` | Floating active pill inside track |
| `segmented_track_bg` | `#E8E6DF` | `#161A22` | Borderless segmented capsule track |

---

## 2. Accent Palettes (`AccentTheme.Palette`)

Default is **Slate Indigo** (`COBALT`). Enum ordinal order is preserved for backup compatibility.

| Enum | Label | Light Hex | Dark / Notes |
| :--- | :--- | :--- | :--- |
| `RED` | Signal Red | `#B8534E` | Muted crimson hardware indicator |
| `AMBER` | Warm Amber | `#C2874A` | Warm late-night filament tone |
| `PHOSPHOR` | Phosphor Green | `#4B8E6C` | Quiet botanical/instrument green |
| `COBALT` | **Slate Indigo** *(default)* | `#4A5E82` | Resolves `#7E96C2` in dark mode |
| `MONO` | Pure Monochrome | `#7D828E` | Strictly neutral across Living Modes |
| `DYNAMIC` | Wallpaper Dynamic | HSV-clamped | Extracts muted tone from wallpaper (API 27+, falls back to Slate Indigo) |

---

## 3. Surfaces, Materials & Geometry

- **Default Backdrop:** Smooth **Silk** (`Background.SILK`) with zero dot-grid noise and soft ambient glow. Dot **Grid**, flat **Black**, and system **Wallpaper** remain available under **Customize**.
- **Optical Surfaces:** [`LiquidGlassDrawable`](../app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt) uses satin vertical elevation with softened top sheen, `0.55dp` rims, optional focus `accentStrokeColor` (active drawer search capsule), and G2 squircle geometry for folder wells (`NothingFolderIcon`). [`DotGridDrawable`](../app/src/main/java/com/nothinglauncher/DotGridDrawable.kt) keeps a bounded `BitmapShader` tile cache (16 tiles max).
- **One-Tap Themes (Appearance sheet):** `Obsidian`, `Alabaster`, `Monolith`, and `Crystal` — all previewed with consistent `10:09` miniature cards and a `1.6dp` Slate Indigo ring on selection.
- **Per-Widget Surface Keys:** All 18 keys in `AccentTheme.WIDGET_SURFACE_KEYS` accept `DEFAULT`, `DARK`, `PAPER`, or `GLASS` (or atomic `SurfacePreset` batches).
- **Typography & Radii:** `Plus Jakarta Sans` throughout (`plus_jakarta_medium` for hero Editorial Clock & Weather numerals, `plus_jakarta_semibold` for Battery dial, Drawer masthead, and card titles); `DotFont` / `DotMatrixView` reserved for clock/date/telemetry instrumentation; `card_radius = 24dp`, `tile_radius = 26dp`, dock capsule `28dp`.

---

## 4. Icons, Drawer & Pip Presence

- **Unified Icon Factory (`IconFactory` + `OpticalShapes` + `NothingBubbleTextView`):** Analytic G2-continuous `SQUIRCLE` (`cornerRatio = 0.24`, `smoothing = 0.62`) or classic `CIRCLE` across **Pure** (`COLOR`), **Ink** (`MONO`), **Glass** (`GLASS`), and **Matrix** (`DOTS`). Applied identically across Home, Dock, Folders, Drawer Grid, List, Groups, Recents, Prediction Row, and Search Results via `NothingBubbleTextView` (`shouldUseTheme() = true`) and `NothingIconLogic.drawableForInfo()`. Synthetic `BaseIconFactory` legacy wrappers are unwrapped before rendering so legacy icons share identical scale and satin optical rims.
- **App Drawer Hierarchy:** Centered sheet grabber, bold `Apps` title + tabular count badge + paired `38dp` utility discs (`Vault`, `Preferences`), visible 3-way segmented mode bar (`Grid · List · Groups`), elevated `50dp` search capsule with leading `ic_search_sm` glyph and accent focus ring, uniform themed Recents tray, rounded Bento category cards (`CategoryCardDecoration`), vertical fading scroll edges, and a quiet hairline-groove right-edge `DotWaveIndexView`.
- **Default Pip Presence:** **`PILL`** — a calm `28dp` Pip sits inside the left edge of the bottom Search Pill so it never overlaps workspace icon labels. Users can switch to **`STAGE`** (draggable `68dp` Home companion), **`WIDGET_ONLY`**, or turn Pip completely off.
