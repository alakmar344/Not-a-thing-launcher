# Screenshots — Visual Goldens (v29.0)

Every image below is rendered directly from live XML layouts and custom views via Paparazzi (`2.0.0-alpha05.1`) into [`app/src/test/snapshots/images/`](../app/src/test/snapshots/images/) and verified on every CI run.

---

## Phone — Home & Bottom-Anchored App Drawer

<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_homeColor.png" width="24%" alt="Warm Gallery Paper Home — frameless Hero and compact Search pill above Dock" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_homeMono.png" width="24%" alt="Matte Obsidian Home — uniform Ink monochrome G2 squircle icons" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerMono.png" width="24%" alt="Bottom-anchored App Drawer Grid — Frequent row and Search/⋮ capsule" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerSearch.png" width="24%" alt="Bottom-up Search results anchored above thumb and IME keyboard" />
</p>

<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerGroups.png" width="24%" alt="Smart Clusters 2x2 tonal cards — Dark Matte Obsidian" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_drawerGroups.png" width="24%" alt="Smart Clusters 2x2 tonal cards — Light Warm Gallery Paper" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_drawerMenu.png" width="24%" alt="DrawerMenuSheet (Grid · Smart · List, Vault & Settings) — Dark" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_drawerMenu.png" width="24%" alt="DrawerMenuSheet — Light" />
</p>

---

## Appearance, Preferences & 17 Native Widgets

<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_customizeSheet.png" width="24%" alt="Appearance Sheet (Dark) — 2.2dp active ring and distinct Monolith vs Obsidian" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensLightTest_settings.png" width="24%" alt="Preferences (Light) — WCAG AA contrast and 44dp segmented capsules" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_settings.png" width="24%" alt="Preferences (Dark) — Frameless Hero switch and Mindful Flow" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_ScreensDarkTest_widgetsShowcase.png" width="24%" alt="Widgets Showcase — Weather sparkline, Media, Focus, 28-day Habits, Snake & Pip" />
</p>

---

## Tablet & Foldable (`w600dp`+)

<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_BigScreenScreensTest_tabletBentoHome.png" width="48%" alt="Tablet Frameless Hero Home — Dark Matte Obsidian" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_BigScreenLightScreensTest_tabletBentoHomeLight.png" width="48%" alt="Tablet Frameless Hero Home — Light Warm Gallery Paper" />
</p>
<p>
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_BigScreenScreensTest_tabletEssentialSpace.png" width="48%" alt="Tablet Today Space (-1) two-column deck" />
  <img src="../app/src/test/snapshots/images/com.nothinglauncher_FoldableScreensTest_foldableUnfoldedDeskHud.png" width="48%" alt="Foldable Unfolded StandBy Desk HUD with 91% Ready battery dial" />
</p>

Regenerate goldens after any UI, string, font, drawable, or color change and sync the 15 site renders into `docs/site-assets/`:

```bash
./gradlew recordPaparazziDebug
```
