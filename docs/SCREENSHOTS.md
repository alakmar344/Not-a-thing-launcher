# Screenshots (v27.6)

All visual goldens are rendered directly from the real layouts via Paparazzi in [`app/src/test/snapshots/images/`](../app/src/test/snapshots/images/) and verified on every CI run.

## Phone — Light & Dark (Warm Executive Stationery)

<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Light Home (Silk, Slate Indigo, mini Pip in pill)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Dark Home Ink (Obsidian Slate)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerMono.png" width="24%" alt="Dark App Drawer Ink" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="Dark App Drawer Groups Bento Cards" />
</p>

## Appearance, Preferences, Widgets & StandBy

<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_customizeSheet.png" width="24%" alt="Appearance Sheet (Silk/Grid/Black/Photo + Customize)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_settings.png" width="24%" alt="Preferences (Light, aligned icon styles)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_settings.png" width="24%" alt="Preferences (Dark)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_widgetsShowcase.png" width="24%" alt="Widgets Showcase" />
</p>

## Tablet & Foldable (`w600dp`+)

<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_BigScreenLightScreensTest_tabletBentoHomeLight.png" width="48%" alt="Tablet Bento Home Light (centered calendar numeral)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_BigScreenScreensTest_tabletDeskHudCockpit.png" width="48%" alt="Tablet Desk HUD Cockpit (unified dark battery tile)" />
</p>
<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_BigScreenScreensTest_tabletEssentialSpace.png" width="48%" alt="Tablet Essential Space (w600dp checklist & timer parity)" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_FoldableScreensTest_foldableUnfoldedDeskHud.png" width="48%" alt="Foldable Unfolded Desk HUD (12h weather sparkline)" />
</p>
<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_FoldableCoverScreensTest_shortLandscapeCustomize.png" width="60%" alt="Short Landscape Customize Sheet (all 4 action tiles)" />
</p>

To regenerate goldens after any UI, font, drawable, or color change:
```bash
./gradlew recordPaparazziDebug
```
