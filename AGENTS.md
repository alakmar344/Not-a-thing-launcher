# AGENTS.md

Instructions for AI coding agents working in this repository. Read this before making changes.

## What this is

Not a Thing Launcher (`com.nothinglauncher`) is a calm, zero-telemetry Android home screen. Since **v11.0** it is **stock AOSP Launcher3 (`android-16.0.0_r4`) with a design and product layer on top** — it is not written from scratch. Start with [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md), [`docs/DESIGN_SYSTEM.md`](docs/DESIGN_SYSTEM.md), and [`docs/FEATURES.md`](docs/FEATURES.md); they reflect the current **v1.5 (`versionCode 4500`, 5-module `NothingEnv`)** codebase. Everything under [`docs/archive/`](docs/archive/README.md) is **historical only** (spanning the retired pre-v11.0 bespoke launcher and prior documentation snapshots through `v1.0`) — never use archived files to justify or "restore" old architecture unless a human explicitly asks.

## Policy: documented, minimal base AOSP edits

`third_party/aosp/**` starts from upstream AOSP Launcher3/SystemUI `android-16.0.0_r4` (see [`third_party/aosp/README.md`](third_party/aosp/README.md) for exact revisions). Starting in **v2.0**, minimal, intentional derivative customizations inside `third_party/aosp/**` are permitted **only when they eliminate fragile reflection/layout hacks, unlock native spring/glass/theme seams, fix upstream bugs/security issues, or measurably improve performance** — never silently! Every modified file under `third_party/aosp/**` must be logged in [`third_party/aosp/PATCHES.md`](third_party/aosp/PATCHES.md) and verified by `python3 tools/verify_aosp_patches.py`.

- Keep product code in `app/src/main/java/com/nothinglauncher/**`, `:core:design`, `:core:data`, `:feature:space`, and `:feature:debloat` so both layers stay cleanly separated.
- `launcher3/src/overrides/java` (`src_ui_overrides`) and `iconloader/src/overrides/java` remain preferred extension points for Dagger bindings, `NothingWidgetHolder`, `NothingIconThemeFactory`, `FirstScreenBroadcastHelperCompat`, and `BitmapRenderer`.
- `launcher3/src/config/java` holds stand-ins for platform-generated classes (`Flags`, `BuildConfig`); regenerate `Flags.java` with `tools/gen_launcher_flags.py`, never hand-edit it.
- Keep `third_party/aosp/**` changes tightly scoped, comment why each change exists (`// NT-v2:` marker where helpful), and run `python3 tools/verify_aosp_patches.py` before committing.

Product code lives in `app/src/main/java/com/nothinglauncher/**`.

## Building and testing

**JDK 21+** + **Android SDK** (`platforms;android-37.0`, `build-tools;37.0.0`, `minSdk 31`, `compileSdk 37`, `targetSdk 37`) + **Python 3** are required. Current build stack: Gradle `9.9.4`, AGP `9.4.1`, Paparazzi `2.0.0-alpha05.1`.

```bash
./gradlew recordPaparazziDebug                      # (re)generate screenshot goldens in app/src/test/snapshots/images/
./gradlew testDebugUnitTest verifyPaparazziDebug  # unit, Robolectric 4.18.1 & strict Paparazzi golden diff tests
./gradlew assembleDebug                             # debug APK
./gradlew assembleRelease                           # R8-minified APK + automatic verifyReleaseReflection
```

CI ([`.github/workflows/build.yml`](.github/workflows/build.yml)) runs `testDebugUnitTest verifyPaparazziDebug` (never silently overwriting goldens). Whenever you change any layout, string, color, font, or drawable affecting a rendered screen, re-run `recordPaparazziDebug`, visually inspect the updated PNGs, commit them in `app/src/test/snapshots/images/`, and copy the corresponding site renders into `docs/site-assets/`.

**Always run the relevant Gradle task and read its output before claiming a change works.** Never assume a build or test passes by reading code alone.

If your sandbox has a tight memory cgroup (`cat /sys/fs/cgroup/memory.max`), lingering Kotlin compile daemons (`pgrep -af KotlinCompileDaemon`) next to R8 can trigger OOM kills. Confirm whether a failure is a real compile/test error or a vanished daemon before diagnosing code, and use:

```bash
./gradlew assembleRelease -x lintVitalRelease --no-daemon --max-workers=1 \
  -Dorg.gradle.jvmargs="-Xmx2300m -XX:MaxMetaspaceSize=512m -XX:+UseSerialGC" \
  -Pkotlin.compiler.execution.strategy=in-process
```

(Pass `-P`, not `-D`, for `kotlin.compiler.execution.strategy`.) For `testDebugUnitTest`, give the Gradle daemon less heap (e.g. `-Xmx1400m -XX:MaxMetaspaceSize=450m -XX:+UseSerialGC`) so the forked Robolectric/Paparazzi JVM has room.

## Release builds must be checked, not assumed

Debug builds are unminified, so **no unit, Robolectric, or Paparazzi test tells you whether R8 broke the release build.** Launcher3 loads several classes purely by name from resources (`R.array.custom_widget_providers`, `ResourceBasedOverride` `*_class` strings). `verifyReleaseReflection` runs automatically at the end of every `assembleRelease` (`app/build.gradle`) via:

```bash
python3 tools/verify_release_reflection.py --apk app/build/outputs/apk/release/app-release.apk \
  --values app/build/intermediates/incremental/release/mergeReleaseResources/merged.dir/values/values.xml \
  --sources third_party/aosp/launcher3/src launcher3/src app/src/main/java
```

Keep rules live in `app/proguard-rules.pro`, `core/data/consumer-rules.pro`, `feature/debloat/consumer-rules.pro`, and `launcher3/consumer-rules.pro`; resource keep rules live in `app/src/main/res/raw/keep.xml`. Never reorder or delete items in `R.array.custom_widget_providers` (`app/src/main/res/values/nt_config.xml`) — **append only**, because persisted widget IDs derive from list index.

When claiming a size or performance improvement, measure it on the release artifact (`APK`, `classes.dex`, `resources.arsc`) and note what could *not* be measured (e.g., if `/dev/kvm` is unavailable for an emulator).

Never commit anything under `*/build/`, keystores, or `keystore.properties` — check `git status` before committing.

## GitHub workflows

Agents **may** edit `.github/workflows/` directly when CI changes are needed. Read the live [`.github/workflows/build.yml`](.github/workflows/build.yml) before relying on CI behavior; it is the only workflow.

## Docs & website policy

- **Product website (`docs/index.html`, `docs/styles.css`, `docs/app.js`, `docs/site-assets/`):** Keep the version, features, WCAG AA design tokens, 13-widget curated list (+ 7 silent legacy IDs), test count, interactive preview, and `docs/site-assets/*.png` screenshots synced with the current codebase in the same change. Follow Modern Web Guidance (`<dialog closedby="any">`, `<meta name="color-scheme">`, accessible `tabs`/`responsive-table`/`copy-button`, `prefers-reduced-motion`).
- **`README.md`:** Short, current project overview, build/install summary, and links to `docs/`.
- **`docs/ARCHITECTURE.md`, `docs/DESIGN_SYSTEM.md`, `docs/FEATURES.md`, `docs/SCREENSHOTS.md`, `docs/CONTRIBUTING.md`, `docs/ROADMAP.md`:** Must describe the **current** codebase only. Update them alongside behavior changes.
- **`CHANGELOG.md`:** Add entries under `[Unreleased]` for any user-visible change using Keep-a-Changelog sections (`Added` / `Changed` / `Fixed` / `Removed`).
- **`docs/archive/`:** Append-only historical record. Never edit old entries; add new snapshots only when explicitly archiving a documentation generation or retiring a subsystem.

## Commit hygiene

- One logical change per commit, with messages explaining *why*, not just *what*.
- Run the narrowest Gradle task that proves your change before committing (`compileDebugKotlin` for quick checks, `recordPaparazziDebug` + `testDebugUnitTest` + `verifyPaparazziDebug` for UI changes, `assembleDebug` + `assembleRelease` for release/keep-rule/manifest changes).
