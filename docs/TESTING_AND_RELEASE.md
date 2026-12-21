# Testing, Verification & Release Hardening

Because **Not a Thing Launcher** extends unmodified AOSP Launcher3 with reflective resource hooks and ships an R8-minified APK, testing combines **JVM unit tests**, **Robolectric lifecycle tests**, **Paparazzi multi-form-factor screenshot goldens**, and **post-R8 DEX reflection checks**.

---

## 1. Quick Command Reference

```bash
./gradlew compileDebugKotlin      # Fast Kotlin compile check
./gradlew recordPaparazziDebug    # Record/update screenshot goldens in app/src/test/snapshots/images/
./gradlew testDebugUnitTest       # All unit, Robolectric, and Paparazzi diff tests
./gradlew assembleDebug           # Unminified debug APK (app/build/outputs/apk/debug/app-debug.apk)
./gradlew assembleRelease         # R8-minified APK + lintVital + ART profile + verifyReleaseReflection
```

> **CI order:** [`.github/workflows/build.yml`](../.github/workflows/build.yml) runs `recordPaparazziDebug` *before* `testDebugUnitTest`, `assembleDebug`, and `assembleRelease`. Whenever you touch a layout, string, color, or drawable, re-run `recordPaparazziDebug` and commit the updated PNGs in `app/src/test/snapshots/images/`.

---

## 2. Test Suite Breakdown

| Layer | Technology | What It Verifies |
| :--- | :--- | :--- |
| **Core & Adaptive (v26)** | Robolectric `4.16.1` + JUnit `4.13.2` | [`V26ArchitectureAndAdaptiveTest`](../app/src/test/java/com/nothinglauncher/V26ArchitectureAndAdaptiveTest.kt): `LauncherStateStore` scoping & `editBatch`, `BackupCrypto.hiddenIcons` parity, `DevicePostureManager` form factors & hinges, `SystemEventHub` timezone-safe keys & ref-counting, `LauncherBridge` media hosts / `LaunchInterceptor` / listener chains, `TactileEngine` etiquette matrix, localized v26 strings |
| **Feature & Regression Tests** | Robolectric `4.16.1` | `V25MindfulFlowAndZeroIdleTest`, `V24AestheticPipAndLogTest`, `V23_5PipAliveTest`, `V22SoftMascotTest`, `V20SignatureEditorialTest`, `V19IosPolishTest`, `V18AtelierAndIconsTest`, `V17PolishAndShareTest`, `V16DeepStudioTest`, `V16UpscaleTest`, `V15_6SecurityAndBundleTest`, `V15_5OptimizationTest`, `V15FeaturesTest`, `V14_1AuditFixesTest`, `V14FeaturesTest`, `V13FeaturesTest`, `VisualTierTest`, `LauncherRuntimeTest` |
| **Phone Visual Goldens** | Paparazzi `2.0.0-alpha02` | `ScreensDarkTest` & `ScreensLightTest` (Home Mono/Color/Lite, Clock power-on, Widgets, Desk HUD Glyph, Drawer, Customize, Settings) |
| **Tablet & Foldable Goldens** | Paparazzi `2.0.0-alpha02` | `BigScreenScreensTest` (`PIXEL_C` dark Bento, Desk HUD, Space), `BigScreenLightScreensTest` (`PIXEL_C` light Bento), `FoldableScreensTest` (`673×841dp` unfolded Desk HUD & Space), `FoldableCoverScreensTest` (short landscape Customize sheet) |
| **Post-R8 DEX Audit** | Python 3 ([`tools/verify_release_reflection.py`](../tools/verify_release_reflection.py)) | Parses shipped `classes*.dex` directly to verify constructors, supertypes, reflective fields, and absence of undesugared post-API-26 calls |

---

## 3. Why Paparazzi `2.0.0-alpha02`?

On Gradle `8.13+`, Paparazzi `1.3.5` crashes with `ClassNotFoundException: org.gradle.api.internal.tasks.testing.junit.result.TestFailure` whenever a test fails (`cashapp/paparazzi#1861`).
**`2.0.0-alpha02`** is the latest Paparazzi release built for **JDK 17** and **Gradle `8.14.2`** (`alpha03+` requires JDK 21 and Gradle 9.x), keeping CI 100% green on JDK 17 while reporting test failures cleanly.

---

## 4. How `verify_release_reflection.py` Protects Releases

Debug builds are unminified—**unit and Paparazzi tests can never catch R8 stripping classes or fields loaded by reflection.** Attached automatically to `assembleRelease` (`verifyReleaseReflection`), [`tools/verify_release_reflection.py`](../tools/verify_release_reflection.py) parses the real release APK DEX and asserts:

1. Every non-empty `*_class` `ResourceBasedOverride` string in merged `values.xml` exists, inherits `ResourceBasedOverride`, and retains `(Context)` constructor.
2. Every class listed in `R.array.custom_widget_providers` (all 17 widgets) exists, implements `CustomWidgetPlugin`, and retains `(Context)` constructor.
3. Every `Overrides.getObject(Base.class, ...)` fallback concrete class retains its no-arg constructor.
4. **`AppsSearchContainerLayout.mSearchBarController`** (accessed via `LauncherBridge.searchControllerField`) survived R8 without stripping or obfuscation.
5. No disallowed undesugared post-API-26 methods (`Stream.toList`, `List.of`, `Set.of`, `Map.of`, etc.) leaked into shipped DEX.

v26 verification result: **`32 reflective targets checked, 0 problem(s).`**

---

## 5. Toolchain & Low-Memory Environment Tips

- **JDK compatibility:** CI runs **JDK 17**; local JDK 21 works too because all modules target Java 17 bytecode.
- **Windows Application Control:** Hosts blocking `libicuuc_stubdata.dll` cannot run Paparazzi layoutlib locally; all non-Paparazzi Robolectric/unit suites still execute cleanly.
- **Memory-constrained sandboxes (≤ 3 GB cgroup):**
  ```bash
  # Release build with in-process Kotlin compiler (~6 min in 3 GB cgroup):
  ./gradlew assembleRelease -x lintVitalRelease --no-daemon --max-workers=1 \
    -Dorg.gradle.jvmargs="-Xmx2300m -XX:MaxMetaspaceSize=512m -XX:+UseSerialGC" \
    -Pkotlin.compiler.execution.strategy=in-process

  # Unit tests (leaves heap room for forked Robolectric/Paparazzi JVM):
  ./gradlew testDebugUnitTest --no-daemon --max-workers=1 \
    -Dorg.gradle.jvmargs="-Xmx1200m -XX:MaxMetaspaceSize=450m -XX:+UseSerialGC"
  ```
  (Use `-Pkotlin.compiler.execution.strategy=in-process`, not `-D`, so no extra ~1 GB Kotlin daemon spawns.)
