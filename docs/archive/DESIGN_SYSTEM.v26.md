# Design System — Visual Language & Materiality

**Not a Thing Launcher v26** blends **warm architectural stationery** (day/light mode) with **deep anodized obsidian slate** (night/dark mode), crisp `Plus Jakarta Sans` editorial typography, subtle sculpted `LiquidGlassDrawable` translucency, and surgical dot-matrix instrumentation.

---

## 1. Color Tokens & WCAG AA Contrast

Defined in [`values/nt_ported.xml`](../app/src/main/res/values/nt_ported.xml) (Light / Alabaster) and [`values-night/nt_ported.xml`](../app/src/main/res/values-night/nt_ported.xml) (Dark / Obsidian).

### Core Palette
| Token | Light Mode (Alabaster) | Dark Mode (Obsidian) | Purpose |
| :--- | :--- | :--- | :--- |
| `nothing_bg` | `#F3F1EC` | `#0F1014` | Primary canvas / wallpaper-free backdrop |
| `surface` | `#FAF9F5` | `#171921` | Card & widget fill |
| `surface_dark` | `#15161C` | `#14161D` | High-contrast instrument tiles |
| `surface_raised` | `#EEECE4` | `#252936` | Elevated control wells & active chips |
| `surface_frosted` | `#EBFFFFFF` | `#D6222632` | Dock & frosted capsule glass base |
| `surface_sheet` | `#F8FAF9F6` | `#F7181B24` | Bottom sheet backdrop |
| `dot_on` | `#2C2D33` | `#F1F0EC` | Active LED / matrix dot |
| `dot_off` | `#DDDAD0` | `#343846` | Unlit LED / background grid dot |
| `hairline` | `#E6E4DD` | `#2C303D` | Subtle architectural divider |
| `hairline_strong` | `#D4D2CA` | `#444A5C` | Focused borders & swatch rings |
| `hairline_glass` | `#1B111116` | `#28FFFFFF` | Directional Fresnel glass rim |
| `paper` | `#F8F7F3` | `#F5F3EE` | Always-ivory paper cards & battery tile |
| `pill_active_bg` | `#E5E2D9` | `#3C4152` | Selected pill background |
| `pill_active_text` | `#26272C` | `#F3F2EE` | Selected pill foreground |

### Typography Contrast (Tuned in v26 for WCAG AA)
| Token | Light Hex | Light Ratio vs `#F3F1EC` | Dark Hex | Dark Ratio vs `#171921` |
| :--- | :--- | :--- | :--- | :--- |
| `text_primary` | `#26272C` | ~13.0 : 1 | `#F0EFEB` | ~15.4 : 1 |
| `text_secondary` | `#565551` *(was `#6B6A66`)* | ~6.6 : 1 | `#ADB1BE` *(was `#A6AAB7`)* | ~8.2 : 1 |
| `text_tertiary` | `#6E6D68` *(was `#9B9994`)* | ~4.6 : 1 | `#8A8F9F` *(was `#747886`)* | ~5.3 : 1 |

---

## 2. Hardware Accent Palettes (`AccentTheme.Palette`)

Default accent is muted **Signal Red** (`#C9524D`). Users can switch live in **Customize Studio** or **Preferences**:

| Enum | Name | Hex | Personality |
| :--- | :--- | :--- | :--- |
| `RED` | Signal Red | `#C9524D` | Signature hardware indicator dot |
| `AMBER` | Warm Amber | `#D6914C` | Vintage Braun / late-night filament warmth |
| `PHOSPHOR` | Phosphor Green | `#52A675` | Oscilloscope / field instrument green |
| `COBALT` | Cobalt Blue | `#5E84C2` | Calm drafting-ink blue |
| `MONO` | Pure Monochrome | `#929399` | Strict zero-chroma minimal (preserved across Living Modes) |
| `DYNAMIC` | Wallpaper Dynamic | HSV-clamped | Extracts muted hue from system wallpaper (API 27+, cached with 60 s TTL) |

> **Living Mode harmony:** When `FocusModes` applies a temporary mode accent (e.g. Warm Amber in Night mode), swatch labels append the short active mode suffix so users always know why the accent shifted. `MONO` stays strictly monochrome.

---

## 3. Studio Looks & Per-Widget Surfaces

### Four One-Tap Looks (Customize Studio)
1. **Obsidian** — Elevated slate cards, dark glass dock, calm high contrast.
2. **Alabaster** — Crisp warm bone paper cards (`bg_tile_light` stays luminous ivory even when system dark mode is active).
3. **Monolith** — Ultra-deep high-contrast tiles (`#111319`) for OLED clarity.
4. **Crystal** — Sculpted translucent `LiquidGlassDrawable` across all supported surfaces.

### Surface Overrides (`AccentTheme.WidgetSurface`)
Every one of the **18** keys in `WIDGET_SURFACE_KEYS` (covering all 17 widgets + search/surfaces) supports individual overrides:
`DEFAULT` · `DARK` (Obsidian) · `PAPER` (Bone Paper) · `GLASS` (Liquid Glass).

Presets (`SurfacePreset`: `DEFAULT`, `CONTRAST`, `DARK`, `PAPER`, `GLASS`, `LIQUID`) apply atomically via `NothingPrefs.editBatch {}`, emitting a single `LauncherStateStore` notification.

---

## 4. Typography & Geometry

- **Editorial Family:** **Plus Jakarta Sans** (`regular`, `medium`, `semibold`, `bold`, `light`) for calm readability without boxy sci-fi fatigue.
- **Instrument Mono / Matrix:** `DotFont` + `DotMatrixView` + `DotMatrixClockView` + `SecondsTickerView` for clocks, timers, battery rings, and telemetry badges.
- **Spacing & Radii (`values/nt_ported.xml`):**
  - `page_margin`: `16dp`
  - `nt_tile_gap`: `12dp`
  - `tile_radius`: `30dp`
  - `card_radius`: `26dp`
  - `clock_matrix_height`: `96dp`

---

## 5. Optical Materials (`LiquidGlassDrawable` & `DotGridDrawable`)

- **`LiquidGlassDrawable`:** Zero-allocation 3-stop sculpted vertical gradient, diffused top/diagonal catchlight sheen, and crisp `0.6–0.85dp` directional Fresnel rim. Supports `RenderEffect` blur (`40dp` sheet scrims / optical Home depth zoom `0.94x` behind Customize Studio) on API 31+ when `VisualTier` allows.
- **`DotGridDrawable`:** Renders `DOTS` and `SILK` backdrops with scroll-reactive light-pool parallax (`setParallax()` via `Matrix.setLocalMatrix`), touch-reactive dot ripples (`triggerRipple()`), bedtime/Focus Mode dot dimming, and a **bounded `LinkedHashMap` `BitmapShader` tile cache** (capped at 16 tiles, cleared on `onTrimMemory()`).

---

## 6. Icon Factory (`IconFactory`)

- **Geometries:** Pebble `SQUIRCLE` (`3.5` superellipse exponent, default) or `CIRCLE`.
- **Styles:**
  - `COLOR` (**Pure**) — Edge-to-edge native artwork normalized cleanly into the chosen geometry.
  - `MONO` (**Ink**) — Satin multi-stop dark/light housing with perceptual duotone stencil extraction (`computeDuotoneStencilPixels()`).
  - `GLASS` (**Glass**) — Translucent sculpted lens with specular rim highlights.
  - `DOTS` (**Matrix**) — `3×` supersampled `39×39` → 4-tier `13×13` halftone LED glyph (`computeDotTiersFromPixels()`).
- **Per-App Customization:** Supports third-party icon packs (`IconPackManager`), per-app custom icons (`NothingShortcuts.CHANGE_ICON`), and custom labels (`customAppLabels`).

---

## 7. Pip Companion Geometry (`MascotView`)

Crafted from the launcher's own squircle/circle primitives (concept art: [`assets/pip_concept_sheet.jpg`](assets/pip_concept_sheet.jpg)):
- Rounded plush ear pods, quadratic spring-curved feeler antenna whip, glossy eyes with dual catchlights, soft rose-peach blush cheeks (kept warm even under `MONO` accent).
- **5 Finishes:** Sky Plush (`Steel`), Midnight (`Obsidian`), Cloud Milk (`Ceramic`), Warm Peach (`Copper`), Matcha Mint (`Sage`).
- **4 Flairs:** Dewdrop (`Beacon`), Sprout, Star, Halo.
- **3 Stage Sizes:** Mini (`Compact`), Cozy (`Standard`), Plush (`Hero`).
- **14 Expressive Moods** & **12 micro-interactions** (tap, double-tap, rub/pet, antenna poke, fling, edge-peek, drag-danger reaction). Optional: can be set to `STAGE`, `PILL`, `WIDGET_ONLY`, or turned completely off.
