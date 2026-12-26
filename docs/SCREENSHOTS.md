# Screenshots (v28.0)

All visual goldens are rendered directly from the real layouts via Paparazzi in [`app/src/test/snapshots/images/`](../app/src/test/snapshots/images/) and verified on every CI run.

## Phone — Home & Bottom-Anchored Drawer (Matte Obsidian / Warm Paper)

<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Light Home (Frameless Hero, compact Search pill above Dock)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Dark Home Ink (Matte Obsidian #07080A)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerMono.png" width="24%" alt="Dark Drawer Grid (Frequent row + bottom Search/⋮)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerSearch.png" width="24%" alt="Dark Drawer Search (Bottom-up results above keyboard)" />
</p>

<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="Dark Drawer Smart Clusters (2x2)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_drawerGroups.png" width="24%" alt="Light Drawer Smart Clusters (2x2)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerMenu.png" width="24%" alt="Dark Drawer Menu Sheet" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_drawerMenu.png" width="24%" alt="Light Drawer Menu Sheet" />
</p>

## Appearance, Preferences, Widgets & StandBy

<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_customizeSheet.png" width="24%" alt="Appearance Sheet" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_settings.png" width="24%" alt="Preferences (Light)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_settings.png" width="24%" alt="Preferences (Dark)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_widgetsShowcase.png" width="24%" alt="Widgets Showcase" />
</p>

## Tablet & Foldable (`w600dp`+)

<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_BigScreenScreensTest_tabletBentoHome.png" width="48%" alt="Tablet Frameless Hero Home Dark" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_BigScreenLightScreensTest_tabletBentoHomeLight.png" width="48%" alt="Tablet Frameless Hero Home Light" />
</p>
<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_BigScreenScreensTest_tabletEssentialSpace.png" width="48%" alt="Tablet Essential Space" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_FoldableScreensTest_foldableUnfoldedDeskHud.png" width="48%" alt="Foldable Unfolded Desk HUD" />
</p>

To regenerate goldens after any UI, font, drawable, or color change:
```bash
./gradlew recordPaparazziDebug
```
