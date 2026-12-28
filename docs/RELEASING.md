# Releases, Signing & Testing (v29.0)

How **Not a Thing Launcher** builds, verifies, signs, and publishes releases from `main` to GitHub Releases.

---

## 1. Automated CI Pipeline

Every push to `main`, `pull_request` to `main`, `workflow_dispatch`, or matching `v*` tag runs [`.github/workflows/build.yml`](../.github/workflows/build.yml):

1. Reads `versionName` from [`app/build.gradle`](../app/build.gradle) (tag pushes must match `v<versionName>`).
2. Sets up **JDK 21** (`temurin`) and restores Gradle caches.
3. Runs `./gradlew recordPaparazziDebug` and `./gradlew testDebugUnitTest` (**251 tests / 36 suites**).
4. Uploads rendered Paparazzi PNGs (`NotAThingLauncher-screenshots`).
5. Decodes the release signing keystore from GitHub Actions secrets into `${RUNNER_TEMP}/release.p12` (`chmod 600`; fork PRs without secrets emit an unsigned release APK for R8 verification).
6. Runs `./gradlew assembleDebug` and `./gradlew assembleRelease` (including `minifyReleaseWithR8`, `lintVitalRelease`, `compileReleaseArtProfile`, and automatic **`verifyReleaseReflection`**), followed by a Python check confirming Google's `DEPENDENCY_INFO_BLOCK` (`0x504b4453`) is absent.
7. Uploads `NotAThingLauncher-debug` and `NotAThingLauncher-release` artifacts.
8. On `main` or `v*` tags, generates `SHA256SUMS.txt` and publishes **Release `v<versionName>`** (`make_latest: true`, `generate_release_notes: true`) via `softprops/action-gh-release@v2` attaching `app-release.apk` and `SHA256SUMS.txt` (while keeping `app-debug.apk` and rendered `*.png` screenshots as workflow artifacts).

---

## 2. Signing Identity & F-Droid Release Settings

| Field | Value |
| :--- | :--- |
| Current Source Version | **`v29.1`** (`versionCode 2200` — literal integer in [`app/build.gradle`](../app/build.gradle), bumped manually per release for F-Droid `AutoUpdateMode: Version`) |
| Last Verified Published Release | **[v29.0](https://github.com/alakmar344/Not-a-thing-launcher/releases/tag/v29.0)** (`5,095,575` bytes / `4.86 MB` signed `app-release.apk`) |
| Verification | `251/251` unit/Robolectric/Paparazzi tests across `36` suites · `verifyReleaseReflection`: **21/21 targets, 0 problems** · `DEPENDENCY_INFO_BLOCK` (`0x504b4453`) stripped (`includeInApk = false`, `includeInBundle = false`) |
| Signing Key | 4096-bit RSA (`notathing-release`), **v2 + v3 signing only** (`enableV1Signing false` for F-Droid reproducible builds) via `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` |
| F-Droid Metadata | [`fdroid/com.nothinglauncher.yml`](../fdroid/com.nothinglauncher.yml) + [`fastlane/metadata/android/en-US/`](../fastlane/metadata/android/en-US/) (`changelogs/<versionCode>.txt`) |
| **Certificate SHA-256** | `9F:53:42:FE:6B:3A:C5:96:18:D7:DF:13:AC:3E:14:1F:03:7A:24:DD:9F:5B:4A:F3:A2:97:19:A7:53:69:5B:97` |

Every GitHub Release since `v14.1` updates in place while preserving layouts, widgets, habits, notes, and Hidden Vault. Legacy `v14.0` or pre-`v11.0` installs require a one-time uninstall.

---

## 3. Local Build & Verification

Requires **JDK 21+**, **Android SDK** (`platforms;android-37.0`, `build-tools;37.0.0`, `minSdk 31`, `targetSdk 37`), and **Python 3**:

```bash
./gradlew recordPaparazziDebug   # regenerate goldens after UI changes
./gradlew testDebugUnitTest      # 251 unit, Robolectric 4.18.1 & Paparazzi diff tests
./gradlew assembleDebug          # debug APK
./gradlew assembleRelease        # R8-minified APK + verifyReleaseReflection
```

On constrained-memory hosts (~3–4 GB), add `--no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx2300m -XX:MaxMetaspaceSize=512m -XX:+UseSerialGC" -Pkotlin.compiler.execution.strategy=in-process` (and `-Xmx1200m -XX:MaxMetaspaceSize=450m` for `testDebugUnitTest`).

Local release signing checks: `RELEASE_KEYSTORE_*` env vars → git-ignored `keystore.properties` → debug keystore fallback. Verify APK signatures with:

```bash
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --print-certs app/build/outputs/apk/release/app-release.apk
```

---

## 4. Product Website Deployment

The zero-dependency product site lives in [`docs/`](./) (`index.html`, `styles.css`, `app.js`, `.nojekyll`, and `site-assets/`). GitHub Pages serves directly from branch `main`, folder `/docs` (live mirror: [not-a-thing-launcher-docs.vercel.app](https://not-a-thing-launcher-docs.vercel.app)).

---

## 5. Known Limitations (v29.0)

- **Android 12+ (`minSdk 31`) requirement:** Unmodified AOSP 16 Launcher3 relies on API 31+ platform APIs (`createWindowContext`, `WidgetItem.loadDescription`, etc.), so `minSdk` is pinned at `31`.
- **Paparazzi `2.0.0-alpha05.1` pin:** `2.0.0-alpha06` requires `kotlin-stdlib:2.4.21` (metadata `2.4.0`), exceeding AGP `9.4.1`'s built-in Kotlin `2.2` compiler limit (`2.3.0`).
- **Uncompressed DEX in zip (`minSdk 31`):** AGP stores `classes.dex` uncompressed for direct ART memory-mapping (`4.86 MB` / `5,095,575` bytes signed).
- **Python 3 reflection gate:** Missing local Python 3 logs a warning instead of failing `assembleRelease`; CI always enforces `verifyReleaseReflection`.
- **`WidgetVisibilityTracker` timing:** AOSP `Launcher.onCreate()` wires listeners before `NothingLauncher.onCreate()` can probe API 36.1+; the pre-destroy restore guard remains required while `third_party/aosp/**` stays unmodified.
- **Wall-clock `clockPowerOn` golden:** Renders host minute, so CI always runs `recordPaparazziDebug` before `testDebugUnitTest`.
- **No `/dev/kvm` in headless CI/cloud VMs:** Visual verification relies on Paparazzi goldens + Robolectric; live ATD screenshots output blank frames.
