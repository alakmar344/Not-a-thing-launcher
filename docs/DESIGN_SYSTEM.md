# Design System — Lucent Paper & Obsidian (v1.0)

Not a Thing Launcher **v1.0** unifies every screen, dock, search pill, closed/expanded folder, sheet, `-1 Space`, and widget under one **Lucent Paper & Obsidian** design language — **Geist Sans/Mono**, **Signal Red**, and a single `LucentSurfaceDrawable` engine.

## Typography

- **Default:** **Geist Sans** (`core/design/src/main/res/font/geist*.ttf`, Regular / Medium / SemiBold / Bold) and **Geist Mono** (Regular / Bold), licensed under **SIL OFL 1.1** (`licenses/Geist-OFL.txt`).
- **Routing:** All custom views and programmatic sheets resolve fonts via `FontHelper` (`Weight.REGULAR` / `MEDIUM` / `SEMIBOLD`), eliminating hardcoded `Plus Jakarta` overrides.
- **Optional (Pixel Lab):** `Plus Jakarta Sans` and `Space Grotesk` remain bundled in `app/src/main/res/font/` and selectable in **Pixel Lab**.

## Unified Appearance Model

Every surface reads one canonical state contract backed by `BootPrefs`:

- **Surface:** `System` / `Paper` (`#F4F3EE`, ink `#141517`) / `Obsidian` (`#111214`, ink `#F2F2F0`) / `AMOLED` (`#000000`)
- **Backdrop:** `Wallpaper` / `Solid` / `Dots`
- **Look:** `Classic` / `Lucent` *(default, 70% Frost floor)* / `Adaptive` *(wallpaper-tinted satin)* + single **`Frost`** slider (`0%–100%`)
- **Accent:** **Signal Red** default (`#C41926` light / `#FF525C` dark). Selecting **any** preset swatch clears custom HCT hue (`accentHueDeg = -1f`) so presets apply immediately.

## Signal Red & Corner Radius Tokens

| Token | Light | Dark | Contrast |
| :--- | :--- | :--- | :--- |
| **Signal Red (`accent_brand` / `nothing_red`)** | `#C41926` | `#FF525C` | `5.38:1` on Paper · `5.98:1` on white · `5.90:1` on Obsidian · `5.75:1` on raised |
| **Radii** | `card_radius 24dp` | `tile_radius 26dp` | `dock_radius 20dp` · `pill_radius 19dp` |

`app/src/main/res-launcher3-theme/` is regenerated via `tools/gen_nothing_theme.py` so system tokens match `SIGNAL_RED` (no Cobalt `#4A5E82` fallback on `system_error_light`).

## Single Lucent Surface Engine & Honest Android 12+ Blur

`LiquidGlassDrawable` has been merged into **`LucentSurfaceDrawable`** (`:core:design`), adding `Style`, pressed radial hotspot, G2 squircle paths, `frostOverrideAlpha`, live `SurfaceRuntime` refresh, and `Adaptive` wallpaper tint blending (`LucentSurfaces`).

| Surface | Mechanism | Fallback (`LITE` / reduced motion / unsupported) |
| :--- | :--- | :--- |
| **Home Dock, Search Pill & Widgets (over live wallpaper)** | `LucentSurfaceDrawable`: translucent satin fill driven by **Frost (`0%–100%`, default `70%`)**, `0.6dp` optical rim, subtle top sheen. **Zero `RenderEffect`.** | Identical — razor-sharp, 0 GPU blur cost |
| **App Drawer, `-1 Space` & Expanded Folders** | `LucentSurfaces.canBlurSibling()` (API 31+, motion allowed, `!= LITE`) blurs *sibling workspace/hotseat nodes beneath the overlay* + translucent satin backdrop | Crisp scale/alpha settle + solid/translucent satin scrim |
| **Bottom Sheets, Dialogs & Popups (separate window)** | `LucentSurfaces.canBlurOverlay()` (`WindowBlurHelper`, `Window.setBackgroundBlurRadius()` + `FLAG_BLUR_BEHIND`, reacting live to `isCrossWindowBlurEnabled`) | High-readability satin fallback with `0.6dp` rim |

## Motion & Haptics

- **`SpringMotion`:** Interruptible `SpringAnimation` presets (`SHEET`, `EXPRESSIVE`, `CALM`) across `springTo`, `springFloat`, `pulseScale`, and `slideInY`, honoring Battery Saver, reduced motion, Ultra Eco, and `VisualTier.LITE`.
- **`TactileEngine`:** 4 distinct haptic cues (`tick`, `detent`, `confirm`, `softReject`). `Tactile.press()` composes cleanly with existing `OnTouchListener`s without clobbering them. Synthesized PCM sound is **off by default** (opt-in in Pixel Lab).
