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
