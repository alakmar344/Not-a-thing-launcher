# Releases, Signing & Testing

How **Not a Thing Launcher** builds, verifies, signs, and publishes releases from `main` to GitHub Releases.

---

## 1. Automated CI Pipeline

Every push to `main` or matching `v*` tag runs [`.github/workflows/build.yml`](../.github/workflows/build.yml):

1. Reads `versionName` from [`app/build.gradle`](../app/build.gradle) (tag pushes must equal `v<versionName>`).
2. Sets up **JDK 21** (`temurin`) and caches Gradle outputs.
3. Runs `./gradlew recordPaparazziDebug` and `./gradlew testDebugUnitTest`.
4. Uploads rendered Paparazzi PNGs as a build artifact.
5. Decodes the signing keystore from GitHub Actions secrets into `${RUNNER_TEMP}/release.p12` (`chmod 600`).
6. Runs `./gradlew assembleDebug` and `./gradlew assembleRelease` (including `minifyReleaseWithR8`, `lintVitalRelease`, `compileReleaseArtProfile`, and **`verifyReleaseReflection`**).
7. Publishes **Release `v<versionName>`** (`make_latest: true`) via `softprops/action-gh-release@v2`, attaching `app-release.apk`, `app-debug.apk`, and rendered `*.png` screenshots.

PRs run full verification (fork PRs fall back to debug signing for R8 + reflection checks) without publishing releases.

---

## 2. In-Place Upgrades & Signing Identity (v14.1+)

| Guarantee | Mechanism |
| :--- | :--- |
| Signing key | 4096-bit RSA key (`notathing-release`) stored in GitHub Actions secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`) |
| Monotonic `versionCode` | `2000 + GITHUB_RUN_NUMBER` (overrideable via `VERSION_CODE`) |
| **Certificate SHA-256** | `9F:53:42:FE:6B:3A:C5:96:18:D7:DF:13:AC:3E:14:1F:03:7A:24:DD:9F:5B:4A:F3:A2:97:19:A7:53:69:5B:97` |

Legacy installs from v14.0 or earlier (or pre-v11.0 non-Launcher3 builds) require a one-time uninstall before upgrading.

---

## 3. Local Build & Verification

Requires **JDK 21+**, **Android SDK** (`platforms;android-37.0`, `build-tools;37.0.0`, `minSdk 31`, `targetSdk 37`), and **Python 3** (for `tools/verify_release_reflection.py`).

```bash
./gradlew recordPaparazziDebug   # regenerate goldens after UI changes
./gradlew testDebugUnitTest      # 251 unit, Robolectric 4.18.1 & Paparazzi golden checks
./gradlew assembleDebug          # debug APK
./gradlew assembleRelease        # R8-minified APK + verifyReleaseReflection
```

On low-RAM hosts (~4 GB), pass `--no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx2048m -XX:MaxMetaspaceSize=512m -XX:+UseSerialGC" -Pkotlin.compiler.execution.strategy=in-process` (and `-Xmx1600m -XX:MaxMetaspaceSize=450m` for `testDebugUnitTest`).

Local release signing resolves in order: `RELEASE_KEYSTORE_*` env vars → repo-root `keystore.properties` (git-ignored) → debug keystore fallback. Verify signatures via:
```bash
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --print-certs app/build/outputs/apk/release/app-release.apk
```

---

## 4. Product Website (GitHub Pages)

The zero-dependency Matte Obsidian & Warm Gallery Paper launch site lives in [`docs/`](./) (`index.html`, `styles.css`, `app.js`, `.nojekyll`, and `site-assets/`). To publish it on GitHub Pages (one-time manual repo setting):

1. Open **Settings → Pages** on GitHub.
2. Under **Build and deployment**, set **Source** to **Deploy from a branch**.
3. Choose branch **`main`**, folder **`/docs`**, and click **Save**.

---

## 5. Known Limitations (v29.0)

- **Android 12+ (`minSdk 31`) requirement:** Raised in v28.5 so unmodified AOSP 16 Launcher3 no longer crashes on API 26–30 system APIs (`createWindowContext`, `WidgetItem.loadDescription`, etc.).
- **Paparazzi `2.0.0-alpha05.1` pin:** `2.0.0-alpha06` bundles `kotlin-stdlib:2.4.21` (metadata `2.4.0`), which exceeds AGP `9.4.1`'s built-in Kotlin `2.2.0` compiler limit (`2.3.0`). Upgrade Paparazzi past `2.0.0-alpha05.1` once AGP advances its built-in Kotlin compiler.
- **No local Python 3 check:** If Python 3 is missing locally, `verifyReleaseReflection` logs a warning (CI fails hard). Verify release DEX survival manually with `dexdump`/`apkanalyzer` when building locally without Python.
- **`WidgetVisibilityTracker` timing:** Stock AOSP `Launcher.onCreate()` runs `reapplyState()` and `addCallbacksAndLoad()` before `NothingLauncher.onCreate()` calls `disableWidgetVisibilityTrackerIfUnsupported()`; because `third_party/aosp/**` stays unmodified, keep the pre-destroy restoration guard in `NothingLauncher`.
- **Uncompressed DEX in zip (`minSdk 31`):** AGP stores `classes.dex` uncompressed for direct ART memory-mapping, so the release `.apk` zip is larger on disk (`4.86 MB` / `5,091,483` bytes vs `3.3 MB` on `minSdk 26`) even though total uncompressed content decreased.
- **Wall-clock `clockPowerOn` golden:** `Screens*Test_clockPowerOn` renders the host wall clock minute, so CI always runs `recordPaparazziDebug` before `testDebugUnitTest`.
- **Headless ATD screenshots:** Android 12 ATD compositor returns black frames on `screencap`; visual regression relies on Paparazzi goldens alongside live `android layout` and logcat verification.
