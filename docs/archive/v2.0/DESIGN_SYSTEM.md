# Design System — Lucent Glass 2.0 & NothingEnv (v2.0)

Not a Thing Launcher **v2.0** evolves the unified **`NothingEnv` (`BootPrefs` → cached `ThemeSnapshot` → `NothingThemeHost`)** environment with **Lucent Glass 2.0**, **Contour Glow** optical rims, anti-banding micro-grain, **M3 Expressive** spring tokens, and native base AOSP glass/typography hooks.

## Canonical Palette & WCAG 2.1 AA Tokens (`DesignTokens.kt`)

| Token | Light (Paper) | Dark (Obsidian) | AMOLED | Contrast Notes |
| :--- | :--- | :--- | :--- | :--- |
| **Surface** | `#F4F3EF` | `#111214` | `#000000` | Base canvas |
| **Sheet / Card** | `#FBFBF8` | `#13151A` | `#07080A` | Primary elevated plane |
| **Raised** | `#ECEAE4` | `#1A1D23` | `#0D0E11` | Controls, chips, segmented wells |
| **Ink Primary** | `#141517` | `#F2F2F0` | `#F2F2F0` | `16.46:1` Paper · `16.72:1` Obsidian · `18.73:1` AMOLED |
| **Ink Secondary** | `#525866` | `#A5ABB8` | `#A5ABB8` | `6.42:1` Paper · `8.14:1` Obsidian |
| **Ink Tertiary** | `#5D6371` | `#8B93A3` | `#8B93A3` | `5.42:1` Paper · `5.47:1` on raised |
| **Signal Red** *(default)* | `#C41926` | `#FF525C` | `#FF525C` | `5.38:1` Paper · `5.90:1` Obsidian |
| **Cobalt** | `#445A82` | `#89A4D4` | `#89A4D4` | `6.24:1` Paper · `7.43:1` Obsidian |
| **Warm Amber** | `#945E21` | `#D99B5A` | `#D99B5A` | `4.87:1` Paper · `7.84:1` Obsidian |
| **Phosphor Green** | `#336F50` | `#66B38B` | `#66B38B` | `5.36:1` Paper · `7.48:1` Obsidian |
| **Pure Mono** | `#535967` | `#A3A9B6` | `#A3A9B6` | `6.32:1` Paper · `7.95:1` Obsidian |

`ensureReadableText()` automatically nudges dynamic/HCT accent text toward pure white or black until contrast meets `4.5:1` (`MIN_CONTRAST_AA`). `tools/gen_nothing_theme.py` keeps 319 Android resource colors aligned across `values-v34`/`values-night-v34`.

## Global `NothingEnv` Axes

Every surface reads from the cached immutable `ThemeSnapshot` (invalidated only when `BootPrefs.revision`, dark/AMOLED state, accent, focus mute, or density changes):

- **Surface:** `System` / `Paper` / `Obsidian` / `AMOLED` (true `#000000` everywhere, including search dim, scrims, sheets, Desk HUD, and Debloater).
- **Backdrop:** `Wallpaper` / `Solid` / `Dots`
- **Look:** `Classic` / `Lucent` *(default, 70% Frost floor)* / `Adaptive` *(wallpaper-tinted satin)* + single **`Frost`** slider (`0%–100%`)
- **Corner Language:** `Crisp` / `Balanced` / `Soft` — concentrically scales sheets (`28dp`), tiles (`26dp`), cards (`24dp`), dock (`20dp`), pills (`19dp`), controls (`14dp`), chips (`12dp`), inner icons (`10dp`), and dynamic `ViewOutlineProvider` widgets.
- **Density Mode:** `Compact` / `Standard` / `Airy` — scales margins and paddings while keeping touch targets `>= 48dp`.
- **Typography (`FontHelper` v2):** `Geist Sans`/`Mono` default (`SIL OFL 1.1`), plus true `Plus Jakarta Sans` (fixed `plus_jakarta.xml` weight mapping in v2.0) and `Space Grotesk` in Pixel Lab. Unused `space_mono` assets were retired in favor of `geist_mono_regular` across `-1 Space`.
- **Accent:** Signal Red default, Cobalt, Warm Amber, Phosphor Green, Pure Mono, Dynamic, or Custom HCT Hue (`0°–360°`, Intensity `0%–100%`).

## Lucent Glass 2.0 & Honest Android 12+ Blur

`LucentSurfaceDrawable` v2 + `LucentGlassShader` (`:core:design`) provide crisp optical depth with minimal GPU overhead:

- **Contour Glow Optical Rim:** Directional top-lit rim highlight improving figure-ground separation over varied wallpapers and dark surfaces.
- **Micro-Grain Dither:** Deterministic 64×64 `BitmapShader` (zero `java.util.Random` allocation) preventing OLED gradient banding on dark/AMOLED glass surfaces.
- **API 33+ AGSL Helper (`LucentGlassShader.contourShader()`):** Reusable compiled-once `RuntimeShader` with graceful fallback on API 31–32 and layoutlib/Paparazzi renderers.
- **Zero `clipPath` Sheen Overhead:** Uses `drawRoundRect` sheen when `!squircle`.
- **Single-Layer Native AOSP Glass:** `Folder.setSurfaceDrawable()` eliminates double background draws; `ArrowPopup.sUseUnifiedGlassCard` removes stacked opaque shortcut pills and hardcoded `google-sans-flex` font overrides.

| Surface | Mechanism | Fallback (`LITE` / reduced motion / AMOLED) |
| :--- | :--- | :--- |
| **Home Dock, Search Pill, Widgets & Batch-Edit Bar (over live wallpaper)** | `LucentSurfaceDrawable` + Contour Glow + micro-grain. **Zero `RenderEffect`.** | Identical — 0 GPU blur cost |
| **App Drawer, `-1 Space` & Expanded Folders** | `LucentSurfaces.canBlurSibling()` (API 31+, motion allowed, `!= LITE`, `!isAmoled`) with **4dp blur quantization** | Crisp satin scrim (pure `#000000` on AMOLED) |
| **Bottom Sheets, Dialogs & Popups (separate window)** | `LucentSurfaces.canBlurOverlay()` (`WindowBlurHelper`, `Window.setBackgroundBlurRadius()`) | High-readability satin fallback with optical rim |

## Motion & Haptics

- **`SpringMotion`:** Interruptible `SpringAnimation` presets (`SHEET`, `EXPRESSIVE`, `CALM`) plus v2.0 **M3 Expressive** tokens (`SPATIAL_FAST_*`, `SPATIAL_DEFAULT_*`, `EFFECT_CRISP_*`), honoring cached `VisualTier.motionAllowed()`, Battery Saver, reduced motion, Ultra Eco, and `VisualTier.LITE`.
- **Base AOSP Motion & Flags:** Analytical damped-spring settle curve (`ζ=0.88`, `ω=19.5`) in `AllAppsTransitionController`, `enable_expressive_folder_expansion`, and `msdl_feedback` (`third_party/aosp/systemui/msdllib`).
- **`TactileEngine`:** `tick`, `detent`, `confirm`, and `softReject` haptics with synthesized audio **off by default**.
