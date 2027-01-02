# Base AOSP Customization Ledger (`v2.0+`)

Baseline unmodified AOSP `android-16.0.0_r4` is preserved in git tag **`v1.5`** (`4dbac070262afc04f782c881cba11580f8b929a4`).
Every modified file under `third_party/aosp/` (excluding `README.md` and `PATCHES.md`) MUST appear below so `python3 tools/verify_aosp_patches.py` passes in CI.

| File | Category | Rationale |
| :--- | :--- | :--- |
| `third_party/aosp/launcher3/src/com/android/launcher3/LauncherProvider.java` | Reliability / Security | Null-safe `Favorites.ITEM_TYPE` check (prevents unboxing NPE) and blank `arg` guard in `METHOD_IMPORT_LAYOUT_XML`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/graphics/LauncherCustomizationProvider.kt` | Security | Replace deprecated `GET_SIGNATURES` with `GET_SIGNING_CERTIFICATES` and catch `NameNotFoundException`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/SessionCommitReceiver.java` | Reliability | Use `goAsync()` around `MODEL_EXECUTOR`, API 33 typed `getParcelableExtra`, and null-check `UserCache.getUserInfo()`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/AppWidgetsRestoredReceiver.java` | Performance / Reliability | Replace synchronous `putSync()` on main thread in `onReceive()` with async `put()`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/dragndrop/AddItemActivity.java` | Reliability | Null-check `getShortcutInfo()` and `getAppWidgetProviderInfo()` before dereferencing. |
| `third_party/aosp/launcher3/src/com/android/launcher3/widget/BaseLauncherAppWidgetHostView.java` | Reliability | Null-check `getAppWidgetInfo()` / `provider` in `switchToErrorView()`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/widget/LauncherAppWidgetHostView.java` | Reliability | Null-check `info.provider` in tracing and use `instanceof Integer` in `isTaggedAsScrollable()`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/Utilities.java` | Reliability | Match direct `TransactionTooLargeException` / `DeadObjectException` as well as `getCause()` in `isBinderSizeError()`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/notification/NotificationListener.java` | Reliability / Concurrency | Mark `mIsConnected` volatile; guard null `mSettingsCache`, `oldGroup`, `rankingMap`, `channel`, and `extras`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/dragndrop/DragController.java` | Reliability / Concurrency | Snapshot `mDropTargets` before reverse iteration in `findDropTarget()`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/widget/WidgetVisibilityTracker.kt` | Seam / Reliability | Guard API 36.1+ `start/stopVisibilityTracking()` natively against `NoSuchMethodError` (removes reflection). |
| `third_party/aosp/launcher3/src/com/android/launcher3/Launcher.java` | Reliability | Null-check `mWidgetVisibilityTracker.destroy()` in `onDestroy()`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/allapps/search/AllAppsSearchBarController.java` | Seam | Expose `setSearchAlgorithm()` directly (removes reflection). |
| `third_party/aosp/launcher3/src/com/android/launcher3/allapps/search/AppsSearchContainerLayout.java` | Seam | Expose `getSearchBarController()`, `setSearchAlgorithm()`, and `mUseCustomLayout` opt-out of grid shrink/shift. |
| `third_party/aosp/launcher3/src/com/android/launcher3/allapps/ActivityAllAppsContainerView.java` | Seam / Performance | Add `isCustomBottomSearchLayout()` so `replaceAppsRVContainer`/`setupHeader` preserve bottom-search rules. |
| `third_party/aosp/launcher3/src/com/android/launcher3/folder/Folder.java` | UI / Seam | Add `setSurfaceDrawable()` replacing private `mBackground` (fixes double-draw) and `sUseCustomTypography` guard. |
| `third_party/aosp/launcher3/src/com/android/launcher3/folder/FolderSpringAnimatorSet.kt` | UI / Reliability | Safe-cast `folder.background as? GradientDrawable` so custom Lucent Glass drawables never throw `ClassCastException`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/folder/PreviewBackground.java` | Seam / Performance | Expose `getScale()` so `NothingFolderIcon` drops per-frame `clipPath.computeBounds()` inference. |
| `third_party/aosp/launcher3/src/com/android/launcher3/views/ScrimView.java` | UI / Reliability | Fall back to `mBackgroundColor` luminance on non-`ColorDrawable` backgrounds instead of crashing. |
| `third_party/aosp/launcher3/src/com/android/launcher3/allapps/AllAppsTransitionController.java` | UI / Motion | Add `setDynamicNavScrimFlag()` for live theme polarity and damped-spring physics curve in `createSpringAnimation()`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/popup/ArrowPopup.java` | UI / Glass | Add `sUseUnifiedGlassCard` mode so popup rows sit transparently on a single frosted glass card. |
| `third_party/aosp/launcher3/src/com/android/launcher3/popup/PopupContainerWithArrow.kt` | UI / Typography | Respect `ArrowPopup.sUseUnifiedGlassCard` before overriding shortcut typeface to `google-sans-flex`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/model/LoaderTask.java` | Performance | Set `DEBUG = false` to stop wasted `FileLog` stream allocations on load. |
| `third_party/aosp/launcher3/src/com/android/launcher3/model/ModelDbController.java` | Performance | Use `getReadableDatabase()` for read-only `query()`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/BubbleTextView.java` | UI / Seam | Add `sThemeAllDisplays` so themed icons apply uniformly across drawer, search, predictions, and home. |
| `third_party/aosp/launcher3/src/com/android/launcher3/dragndrop/DragView.java` | UI / Motion | Add `sUseVelocityTilt` damped velocity-driven rotation tilt (up to `±6.5°`) with smooth settle on cancel. |
| `third_party/aosp/launcher3/src/com/android/launcher3/views/SpringRelativeLayout.java` | UI / Motion | Add `sUseRubberBandOverscroll` elastic vertical `translationY` pullback with damped `SpringAnimation` snap-back. |
| `third_party/aosp/launcher3/src/com/android/launcher3/shortcuts/DeepShortcutTextView.java` | UI / Typography | Respect `ArrowPopup.sUseUnifiedGlassCard` before overriding shortcut typeface to `variable-label-large`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/widget/RoundedCornerEnforcement.java` | UI / Seam | Add `sCornerRadiusScale` so enforced widget corners follow global `CornerLanguage`. |
| `third_party/aosp/systemui/iconloaderlib/src/com/android/launcher3/icons/DotRenderer.java` | UI / Seam | Add `sDotSizeScale` and `sHighContrastBorder` tokens for consistent high-contrast notification dots. |
| `third_party/aosp/launcher3/src/com/android/launcher3/pm/PinRequestHelper.java` | Performance | Replace blocking `SystemClock.sleep()` on single-threaded `MODEL_EXECUTOR` with `Handler.postDelayed()`. |
| `third_party/aosp/launcher3/src/com/android/launcher3/pageindicators/PageIndicatorDots.java` | UI / Motion | Add `sUseExpressivePillSpring` overshoot spring pill glide tethered to scroll distance. |
| `third_party/aosp/launcher3/src/com/android/launcher3/model/DatabaseHelper.java` | Reliability | Log version numbers and DB path clearly at `ERROR` level before wiping un-upgradable/downgradable DBs. |
