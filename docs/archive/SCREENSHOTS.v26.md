# Screenshots — v26 Visual Gallery

All screenshots below are rendered deterministically on JVM layoutlib via **Paparazzi `2.0.0-alpha02`** in [`ScreensTest.kt`](../app/src/test/java/com/nothinglauncher/ScreensTest.kt) and [`BigScreenScreensTest.kt`](../app/src/test/java/com/nothinglauncher/BigScreenScreensTest.kt)—zero emulator needed.

Regenerate with:
```bash
./gradlew recordPaparazziDebug
```

Outputs live under `app/src/test/snapshots/images/` as `com.nothinglauncher_<TestClass>_<testName>.png`.

---

## Foldables & Big-Screen Studio (Dark & Light)

| | |
|---|---|
| ![Tablet Bento Home Dark](../app/src/test/snapshots/images/com.nothinglauncher_BigScreenScreensTest_tabletBentoHome.png) **Tablet Bento Home (Dark)** — `PIXEL_C` | ![Tablet Bento Home Light](../app/src/test/snapshots/images/com.nothinglauncher_BigScreenLightScreensTest_tabletBentoHomeLight.png) **Tablet Bento Home (Light / Alabaster)** — WCAG AA paper contrast |
| ![Tablet Desk HUD Cockpit](../app/src/test/snapshots/images/com.nothinglauncher_BigScreenScreensTest_tabletDeskHudCockpit.png) **Tablet Desk HUD Cockpit** — 2-column matrix console | ![Tablet Essential Space](../app/src/test/snapshots/images/com.nothinglauncher_BigScreenScreensTest_tabletEssentialSpace.png) **Tablet `-1` Essential Space** — 2-column Bento deck |
| ![Foldable Unfolded Desk HUD](../app/src/test/snapshots/images/com.nothinglauncher_FoldableScreensTest_foldableUnfoldedDeskHud.png) **Foldable Unfolded Desk HUD (`673×841dp`)** — scroll-safe mode strip & roomy 2×2 toggles | ![Foldable Unfolded Space](../app/src/test/snapshots/images/com.nothinglauncher_FoldableScreensTest_foldableUnfoldedSpace.png) **Foldable Unfolded Space (`673×841dp`)** — vertical Focus Timer card |
| ![Short Landscape Customize](../app/src/test/snapshots/images/com.nothinglauncher_FoldableCoverScreensTest_shortLandscapeCustomize.png) **Short Landscape Customize Sheet** — pinned handle + `NestedScrollView` | |

---

## Phone — Dark Mode (Obsidian, `ScreensDarkTest`)

| | |
|---|---|
| ![Home Mono](../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png) Home — monochrome `Ink` icons | ![Home Color](../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeColor.png) Home — `Pure` color icons |
| ![Home Lite](../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeLite.png) Home — `LITE` tier | ![Clock power-on](../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_clockPowerOn.png) Clock power-on scan |
| ![Widgets showcase](../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_widgetsShowcase.png) Weather, Media, Timer, Habit & Kinetic Matrix | ![Desk HUD Glyph](../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_deskHudGlyph.png) Desk HUD — Ambient Glyph LED stage |
| ![Drawer](../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawer.png) App Drawer + Dot-Wave index | ![Customize sheet](../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_customizeSheet.png) Customize Studio |
| ![Settings](../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_settings.png) Unified Preferences | |

---

## Phone — Light Mode (Alabaster Paper, `ScreensLightTest`)

| | |
|---|---|
| ![Home Mono](../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeMono.png) Home — monochrome `Ink` icons | ![Home Color](../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png) Home — `Pure` color icons |
| ![Home Lite](../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeLite.png) Home — `LITE` tier | ![Clock power-on](../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_clockPowerOn.png) Clock power-on scan |
| ![Widgets showcase](../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_widgetsShowcase.png) Weather, Media, Timer, Habit & Kinetic Matrix | ![Desk HUD Glyph](../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_deskHudGlyph.png) Desk HUD — Ambient Glyph LED stage |
| ![Drawer](../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_drawer.png) App Drawer + Dot-Wave index | ![Customize sheet](../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_customizeSheet.png) Customize Studio |
| ![Settings](../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_settings.png) Unified Preferences | |

---

> Historical screenshot catalogs are preserved under [`archive/SCREENSHOTS.v10.1.md`](archive/SCREENSHOTS.v10.1.md) and [`archive/SCREENSHOTS.v25.md`](archive/SCREENSHOTS.v25.md).
