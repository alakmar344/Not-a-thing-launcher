# Design System — Lucent Paper & Obsidian (V0)

Not a Thing Launcher **V0** introduces the **Lucent Paper & Obsidian** design language inspired by Nothing OS 5, One UI 9, and Android 17 Material 3 Expressive — designed for calm clarity out of the box, with pixel-level controls tucked inside **Pixel Lab**.

## Typography

- **Default:** **Geist Sans** (`core/design/src/main/res/font/geist*.ttf`, Regular / Medium / SemiBold / Bold) and **Geist Mono** (Regular / Bold), licensed under **SIL OFL 1.1** (`licenses/Geist-OFL.txt`).
- **Optional (Pixel Lab):** `Plus Jakarta Sans` and `Space Grotesk` remain bundled in `app/src/main/res/font/` and selectable via `FontHelper`.

## Honest Android 12+ Blur Contract

On Android, `View.setRenderEffect()` blurs a view's *own* icons/text — **not** the live wallpaper behind it. V0 enforces strict honest separation:

| Surface | Mechanism | Fallback (`isCrossWindowBlurEnabled == false` / `VisualTier.LITE`) |
| :--- | :--- | :--- |
| **Home Dock, Search Pill & Widgets (over live wallpaper)** | `LucentSurfaceDrawable` / `LiquidGlassDrawable`: translucent satin fill driven by **Frost/Readability slider (`0%–100%`, default `70%`)**, `0.6dp` optical rim, subtle top sheen. **Zero `RenderEffect`.** | Identical — always razor-sharp, 0 GPU blur cost, works on live & static wallpapers |
| **App Drawer & `-1` Today Space** | Sibling workspace/hotseat node blur (blurs *Home icons beneath the overlay*, never overlay text/wallpaper) + tinted satin scrim | Clean scale/alpha fade + solid satin scrim |
| **Bottom Sheets, Dialogs & Popups (separate window)** | **`WindowBlurHelper`** (`Window.setBackgroundBlurRadius()` + `FLAG_BLUR_BEHIND`), reacting live via `addCrossWindowBlurEnabledListener` | High-readability satin fallback (`0xFC` light / `0xF6` dark) with `0.6dp` rim |

## Looks & Frost Slider

- **`Classic`:** Solid, ultra-crisp porcelain (`#F4F3EE`) / obsidian (`#111214`).
- **`Lucent` (default):** Translucent satin layers calibrated to a **70% Frost/Readability floor**.
- **`Adaptive`:** Gently tints satin surfaces toward wallpaper dominant color.

## Color & HCT Hue / Intensity (WCAG AA)

- **Reference Surfaces:** Paper `#F4F3EE` (ink `#141517`), Obsidian `#111214` (ink `#F2F2F0`), AMOLED `#000000`.
- **Android 17 QPR2 Custom Accent (`HctColorEngine`):** Move **Hue (`0°–360°`)** and **Intensity (`0%–100%`)** in **Pixel Lab**; `DesignTokens.ensureReadableText()` mathematically guarantees **WCAG 2.1 AA (`≥ 4.5:1`)** contrast against both Paper and Obsidian surfaces at every hue and intensity (verified by unit tests in `V0Phase3DesignSystemTest`).
- **Motion:** Interruptible `SpringMotion` (`androidx.dynamicanimation:dynamicanimation` `SpringForce`) honoring Battery Saver, reduced motion, Ultra Eco, and `VisualTier.LITE`.
