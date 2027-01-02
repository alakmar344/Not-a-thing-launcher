# Design System — Unified NothingEnv (v1.5)

Not a Thing Launcher **v1.5** delivers iOS-grade cohesiveness across every screen, dock, search pill, folder, sheet, widget, `-1 Space`, StandBy HUD, Dream, Pixel Lab, and Debloater via one immutable **`ThemeSnapshot`** derived from canonical **`DesignTokens`**.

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

`ensureReadableText()` automatically nudges dynamic/HCT accent text toward pure white or black until contrast meets `4.5:1` (`MIN_CONTRAST_AA`). `tools/gen_nothing_theme.py` regenerates 319 Android resource colors including **132 Android 14+ `values-v34`/`values-night-v34` system tokens** so AOSP surfaces match `DesignTokens.kt`.

## Global `NothingEnv` Axes

Every surface reads and updates live from `BootPrefs.snapshot` → `ThemeSnapshot`:

- **Surface:** `System` / `Paper` / `Obsidian` / `AMOLED` (true `#000000` everywhere, including search dim, scrims, sheets, Desk HUD, and Debloater).
- **Backdrop:** `Wallpaper` / `Solid` / `Dots`
- **Look:** `Classic` / `Lucent` *(default, 70% Frost floor)* / `Adaptive` *(wallpaper-tinted satin)* + single **`Frost`** slider (`0%–100%`)
- **Corner Language:** `Crisp` / `Balanced` / `Soft` — concentrically scales sheets (`28dp`), tiles (`26dp`), cards (`24dp`), dock (`20dp`), pills (`19dp`), controls (`14dp`), chips (`12dp`), inner icons (`10dp`), and dynamic `ViewOutlineProvider` widgets.
- **Density Mode:** `Compact` / `Standard` / `Airy` — scales page margins (`18dp`), card padding (`16dp`), section gaps (`16dp`), tile gaps (`12dp`), and row heights (`52dp`) while keeping interactive touch targets `>= 48dp`.
- **Typography (`FontHelper` v2):** `Geist Sans`/`Mono` default (`SIL OFL 1.1`), plus `Plus Jakarta Sans` and `Space Grotesk` in Pixel Lab, propagating live via `FontHelper.FontAware.onFontFamilyChanged(family)`.
- **Accent:** Signal Red default, Cobalt, Warm Amber, Phosphor Green, Pure Mono, Dynamic, or Custom HCT Hue (`0°–360°`, Intensity `0%–100%`). Selecting any preset swatch clears custom HCT hue cleanly.

## Shared Controls (`NothingControls.kt`)

All interactive sheets and activities share one control library instead of bespoke one-offs:

- `attachSheetDragToDismiss` & `dragHandle`
- `headerBar` & `48dp` `circularIconButton`
- `SegmentedCapsuleView` (shared across Customize, Drawer Menu, and Pixel Lab)
- `LucentSlider` (replaces Material `Slider` for cohesive Frost/Hue/Intensity sliders)
- `SettingsUi.switchRow` returning `NothingSwitch` directly
- `Sheets.addOnDismissListener` composing listeners safely without overwriting

## Single Lucent Surface Engine & Honest Android 12+ Blur

`LucentSurfaceDrawable` v2 (`:core:design`) supports `AMOLED_BLACK`, live `tintProvider` / `amoledProvider`, and accurate `matchesConfig()`.

| Surface | Mechanism | Fallback (`LITE` / reduced motion / unsupported) |
| :--- | :--- | :--- |
| **Home Dock, Search Pill & Widgets (over live wallpaper)** | `LucentSurfaceDrawable`: translucent satin fill driven by **Frost (`0%–100%`)**, `0.55–0.60dp` optical rim, subtle sheen. **Zero `RenderEffect`.** | Identical — 0 GPU blur cost |
| **App Drawer, `-1 Space` & Expanded Folders** | `LucentSurfaces.canBlurSibling()` (API 31+, motion allowed, `!= LITE`) blurs sibling workspace/hotseat nodes beneath overlays | Crisp satin scrim |
| **Bottom Sheets, Dialogs & Popups (separate window)** | `LucentSurfaces.canBlurOverlay()` (`WindowBlurHelper`, `Window.setBackgroundBlurRadius()`) | High-readability satin fallback with `0.6dp` rim |

## Motion & Haptics

- **`SpringMotion`:** Interruptible `SpringAnimation` presets (`SHEET`, `EXPRESSIVE`, `CALM`) honoring Battery Saver, reduced motion, Ultra Eco, and `VisualTier.LITE`.
- **`TactileEngine`:** `tick`, `detent`, `confirm`, and `softReject` haptics with synthesized audio **off by default**.
- `DotMatrixView` and StandBy/Dream burn-in shift explicitly gate animations on `!ultraEcoMode && VisualTier.motionAllowed`.
