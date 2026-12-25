# Design System — Warm Executive Stationery (v27.1.1)

**Not a Thing Launcher v27.1.1** trades heavy borders and dark-terminal styling for **Warm Executive Stationery**: warm porcelain paper in light mode, deep charcoal slate in dark mode, muted **Slate Indigo** default accents, hairline-free tonal cards, crisp `Plus Jakarta Sans` typography, and a quiet dot-matrix signature for time and telemetry.

---

## 1. Color Tokens (`nt_ported.xml`)

Defined in [`values/nt_ported.xml`](../app/src/main/res/values/nt_ported.xml) (Light / Porcelain) and [`values-night/nt_ported.xml`](../app/src/main/res/values-night/nt_ported.xml) (Dark / Charcoal Slate).

| Token | Light (Porcelain) | Dark (Charcoal Slate) | Purpose |
| :--- | :--- | :--- | :--- |
| `nothing_bg` | `#F6F5F1` | `#101216` | Default **Silk** canvas |
| `surface` | `#FFFFFF` | `#181B22` | Borderless tonal cards & widgets |
| `surface_dark` | `#161920` | `#14171D` | High-contrast instrument tiles |
| `surface_raised` | `#ECEAE4` | `#222630` | Control wells & tracks |
| `surface_frosted` | `#EBFDFDFB` | `#E61D212A` | Dock & search pill translucent glass |
| `surface_sheet` | `#FAFAF9F6` | `#FA161920` | Bottom sheets & folders |
| `hairline_glass` | `#0E1A1E28` | `#12FFFFFF` | Whisper-thin optical rim |
| `dot_on` / `dot_off` | `#1B1F28` / `#DDDAD2` | `#F1F0EB` / `#2B303B` | Active / unlit LED dots |
| `accent_brand` | `#4A5E82` | `#7E96C2` | Default **Slate Indigo** accent |
| `nothing_red` | `#B8534E` | `#C96864` | Destructive / alert indicator |
| `text_primary` | `#1B1F28` | `#F1F0EB` | Headings & primary copy |
| `text_secondary` | `#525763` | `#A6ACB9` | Labels & secondary metadata |
| `text_tertiary` | `#6D727E` | `#7F8696` | Quiet captions & resting rail |
| `segmented_thumb_bg` | `#FFFFFF` | `#2D333F` | Floating active pill inside track |
| `segmented_track_bg` | `#ECEAE4` | `#14171D` | Borderless segmented capsule track |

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
- **Optical Surfaces:** [`LiquidGlassDrawable`](../app/src/main/java/com/nothinglauncher/LiquidGlassDrawable.kt) uses satin vertical elevation with softened top sheen, `0.45–0.55dp` rims, and optional G2 squircle geometry for folder wells (`NothingFolderIcon`). [`DotGridDrawable`](../app/src/main/java/com/nothinglauncher/DotGridDrawable.kt) keeps a bounded `BitmapShader` tile cache (16 tiles max).
- **One-Tap Themes (Appearance sheet):** `Obsidian`, `Alabaster`, `Monolith`, and `Crystal` — all previewed with consistent `10:09` miniature cards and a `1.6dp` Slate Indigo ring on selection.
- **Per-Widget Surface Keys:** All 18 keys in `AccentTheme.WIDGET_SURFACE_KEYS` accept `DEFAULT`, `DARK`, `PAPER`, or `GLASS` (or atomic `SurfacePreset` batches).
- **Unified StandBy / Desk HUD:** `deskBatteryCard` uses unified `bg_tile_dark` with `dot_on`/`dot_off`/`accent_brand` paints rather than a harsh bright-ivory card inside dark slate mode.
- **Typography & Radii:** `Plus Jakarta Sans` throughout (including `values-v33/nt_themes.xml`); `DotFont` / `DotMatrixView` reserved for clock/date/telemetry instrumentation; `card_radius = 22dp`, `tile_radius = 24dp`.

---

## 4. Icons & Pip Presence

- **Icon Factory (`IconFactory` + `OpticalShapes`):** Analytic G2-continuous `SQUIRCLE` (`cornerRatio = 0.24`, `smoothing = 0.62`, exact cubic Bézier shoulders + circular arc — shared with folder wells, `DotWaveIndexView`, and `SetupPosterRenderer`) or classic `CIRCLE` across **Pure** (`COLOR`), **Ink** (`MONO`), **Glass** (`GLASS`), and **Matrix** (`DOTS`). Housings use calm matte ceramic fills (`#20242D→#171A22` dark, `#FFFFFF→#F5F3EE` light) with a single whisper-subtle hairline rim and soft top sheen.
- **Default Pip Presence:** **`PILL`** — a calm `28dp` Pip sits inside the left edge of the bottom Search Pill so it never overlaps workspace icon labels. Users can switch to **`STAGE`** (draggable `68dp` Home companion), **`WIDGET_ONLY`**, or turn Pip completely off.
- **Progressive Customization:** Primary actions lead; **Customize** sits cleanly at the bottom of the **Appearance** sheet and **Customization** sits after essentials (`Home`, `Modes & Mindful Flow`, `StandBy/Privacy`, `Battery`, `Permissions`) inside **Preferences**.
