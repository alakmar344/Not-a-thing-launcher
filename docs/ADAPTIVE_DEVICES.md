# Adaptive Devices — Phones, Foldables, Tablets & Keyboards

**Not a Thing Launcher v26** is designed mobile-first—optimized for one-handed reachability—while adapting seamlessly in real time across compact phones, short-landscape/split-screen windows, foldable cover screens, unfolded foldables (`600–720dp`), **Tabletop** & **Book** hinges, tablets, and ultra-wide desktop windows.

All policy decisions live in [`DevicePostureManager`](../app/src/main/java/com/nothinglauncher/core/DevicePostureManager.kt), backed by **Jetpack WindowManager `1.5.1`** (`WindowInfoTracker`, `FoldingFeature`, `WindowMetricsCalculator`). [`BigScreenUi`](../app/src/main/java/com/nothinglauncher/BigScreenUi.kt) remains as a concise facade delegating straight to it.

---

## 1. Breakpoint Classification (`PostureSnapshot`)

### Width Classes
| `WidthClass` | `windowWidthDp` | Typical Devices |
| :--- | :--- | :--- |
| `COMPACT` | `< 600dp` | Standard phones, foldable cover displays |
| `MEDIUM` | `600–839dp` | Unfolded book-style foldables (`673×841dp`), small portrait tablets, split-screen panes |
| `EXPANDED` | `840–1199dp` | Medium tablets landscape, unfolded landscape foldables |
| `LARGE` | `≥ 1200dp` | Large tablets, desktop windowing / DeX / ChromeOS |

### Height Classes
| `HeightClass` | `windowHeightDp` | Typical Scenarios |
| :--- | :--- | :--- |
| `SHORT` | `< 480dp` | Landscape phones, compact split-screen halves |
| `MEDIUM` | `480–899dp` | Foldables, landscape tablets |
| `TALL` | `≥ 900dp` | Modern portrait phones, portrait tablets |

### Fold Postures (`FoldingFeature`)
- `FLAT` — No separating half-opened hinge (standard phone, tablet, or fully unfolded foldable).
- `TABLETOP` — `State.HALF_OPENED` + `Orientation.HORIZONTAL` (laptop/tent stand on a desk).
- `BOOK` — `State.HALF_OPENED` + `Orientation.VERTICAL` (open paperback with vertical crease).

---

## 2. Complete `AdaptivePolicy` Matrix

| Policy Output | Compact Phone | Short Landscape | Unfolded Foldable (`600–760dp`) | `TABLETOP` Hinge | `BOOK` Hinge | Ultra-Wide Tablet (`≥ 900dp`) |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `drawerListColumns` | `1` | `2` (`≥ 580dp`) | `2` | `2` | `2` | `3` |
| `searchCommandColumns` | `1` | `2` (`≥ 680dp`) | `1` (`< 680dp`) / `2` | `1–2` | `1` (`< 820dp`) / `2` | `2` |
| `deskSplitMode` | `PHONE_STACK` | `TABLET_COCKPIT` | `TABLET_COCKPIT` | `TABLETOP_SPLIT` | `BOOK_SPLIT` | `TABLET_COCKPIT` |
| `spaceSplitMode` | `PHONE_SINGLE` | `TABLET_BENTO` | `TABLET_BENTO` | `TABLET_BENTO` | `BOOK_SPLIT` | `TABLET_BENTO` |
| `deskToggleColumns` | `4` | `4` (`≥ 760dp`) | `2` (roomy 2×2 grid) | `4` | `4` | `4` |
| `compactWideHeader` | `false` | `false` | `true` (hides `deskNextBanner`) | `true`/`false` | `true`/`false` | `false` |
| `pipScaleFactor` | `1.0f` (`0.90f` small) | `0.90f` | `1.03f` | `1.03f` | `1.03f` | `1.08f` |
| `maxSheetWidthDp` | Full width | `540dp` | `540dp` | `540dp` | `(w / 2) - 24` (`300–480dp`) | `540dp` |
| `maxSheetHeightFraction` | `0.86` (`0.90` split) | `0.94` | `0.86` | `0.86` | `0.86` | `0.86` |

---

## 3. Surface-by-Surface Adaptation

### Home (`NothingLauncher`)
- Observes `DevicePostureManager.observe(activity)` cleanly from `onStart()`/`onStop()` (coroutine scope cancelled on detach/destroy).
- Handles `onConfigurationChanged()` live without dropping active state; cancels `pendingRecreate` in `onDestroy()`.
- `HotseatSearchPill` caps inline/standalone pill width cleanly on wide screens and never re-appears when `showSearchPill` is disabled across rotations.

### App Drawer (`NothingAllAppsContainerView`)
- `LIST` mode reads `BigScreenUi.drawerListColumns(context)` dynamically inside `SpanSizeLookup` and refreshes automatically in `onConfigurationChanged()`.
- `Pip` / `DrawerHeader` honors left/right display cutout and system bar insets.

### Essential Space (`-1` Overlay)
- `< 600dp`: Calm single-column vertical flow (`layout/essential_space_overlay.xml`) with interactive dot checklist.
- `≥ 600dp`: 2-column Bento deck (`layout-w600dp/essential_space_overlay.xml`).
- **v26 Fix:** Reflowed the Focus Timer card vertically (label + soundscape pill → dot-matrix timer → roomy `Reset` / `Start` row) so nothing crushes at `600–720dp`.
- **Live fold/unfold:** `onPostureChanged()` swaps layouts in-place inside the existing wrapper, restores `NestedScrollView.scrollY`, re-registers Pip, and widens the center `Space` between the two Bento columns to clear the vertical crease in `BOOK` posture.

### 4-Stage Desk HUD (`DeskHudActivity`)
- `≥ 600dp` (`layout-w600dp/activity_desk_hud.xml`): Wraps `deskModeBar` inside a `HorizontalScrollView` so the 4 stage pills never clip at `600dp`, and arranges quick toggles (**Flashlight · Focus · Sound · Habit**) in a roomy **2×2 grid** (`44dp` tall).
- `compactWideHeader` hides `deskNextBanner` on `600–760dp` screens to give the header extra breathing room.
- `BOOK` posture expands `deskColSpacer` to `max(16dp, hingeWidthPx + 12dp)`.
- `TABLETOP` posture inserts `hingeGap / 2` top breathing padding inside `deskCockpitStage`.

### Bottom Sheets & Customize Studio (`Sheets`, `CustomizeSheet`)
- `Sheets` dynamically updates both width (`sheetWindowWidthPx`) and max height (`sheetWindowMaxHeightPx`) via `addOnLayoutChangeListener`, restoring `MATCH_PARENT` when shrinking back onto a phone cover screen.
- `sheet_customize.xml` pins the drag handle and wraps body controls inside a `NestedScrollView` so short landscape phones and split-screen windows stay fully reachable.

### Preferences & Setup Hub
- `NothingSettingsActivity` displays a live **Adaptive layout** info row (`Flat` / `Tabletop hinge` / `Book hinge` + `Wdp × Hdp`), reads real `InvariantDeviceProfile.parseAllGridOptions(this)` instead of hardcoding `3×3`/`4×4`/`5×5`, and switches seamlessly to a 2-column Bento studio with live clock preview on wide screens.

---

## 4. Hardware Keyboard Shortcuts

### Home (`NothingLauncher`)
| Shortcut | Action |
| :--- | :--- |
| `Ctrl+K` / `Meta+K` / `/` | Open App Drawer with Command Search focused |
| `Ctrl+D` | Launch 4-stage Desk HUD |
| `Ctrl+Shift+C` | Open Customize Studio |
| `Esc` | Dismiss active Customize sheet or `-1` Essential Space |

### Desk HUD (`DeskHudActivity`)
| Key | Action |
| :--- | :--- |
| `1` / `2` / `3` / `4` | Jump directly to Overview / Clock / Focus / Ambient Glyph stage |
| `Tab` / `M` | Cycle to next Desk HUD stage |
| `C` | Cycle clock face (Editorial/Matrix/Analog/Word/World) |
| `F` | Toggle Focus Mode |
| `H` | Log / undo today's Habit check-in |
| `Space` | Toggle Focus Timer (in Focus stage or no media) or Play/Pause media |
