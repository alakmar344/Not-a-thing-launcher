# Releases, Signing & Testing

How **Not a Thing Launcher** builds, verifies, signs, and publishes releases from `main` to GitHub Releases.

---

## 1. Automated CI Pipeline

Every push to `main` or matching `v*` tag runs [`.github/workflows/build.yml`](../.github/workflows/build.yml):

1. Reads `versionName` from [`app/build.gradle`](../app/build.gradle) (tag pushes must equal `v<versionName>`).
2. Sets up **JDK 17** (`temurin`) and caches Gradle outputs.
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

Requires **JDK 17+**, **Android SDK** (`platforms;android-37.0`, `build-tools;37.0.0`, `minSdk 26`, `targetSdk 37`), and **Python 3** (for `tools/verify_release_reflection.py`).

```bash
./gradlew recordPaparazziDebug   # regenerate goldens after UI changes
./gradlew testDebugUnitTest      # 187 unit, Robolectric 4.18.1 & Paparazzi golden checks
./gradlew assembleDebug          # debug APK
./gradlew assembleRelease        # R8-minified APK + verifyReleaseReflection
```

On low-RAM hosts (~4 GB), pass `--no-daemon --max-workers=1 -Dorg.gradle.jvmargs="-Xmx2048m -XX:MaxMetaspaceSize=512m -XX:+UseSerialGC" -Pkotlin.compiler.execution.strategy=in-process` (and `-Xmx1600m -XX:MaxMetaspaceSize=450m` for `testDebugUnitTest`).

Local release signing resolves in order: `RELEASE_KEYSTORE_*` env vars → repo-root `keystore.properties` (git-ignored) → debug keystore fallback. Verify signatures via:
```bash
"$ANDROID_HOME/build-tools/37.0.0/apksigner" verify --print-certs app/build/outputs/apk/release/app-release.apk
```

---

## 4. Known Limitations (v27)

- **JDK 17 CI pin / Paparazzi `2.0.0-alpha02`:** `.github/workflows/build.yml` runs JDK 17 (cannot be edited from agent sessions), and Paparazzi `2.0.0-alpha03+` requires JVM 21. Therefore:
  - `gradle/libs.versions.toml` pins `paparazzi = "2.0.0-alpha02"`.
  - `gradle.properties` sets `android.newDsl=false` so `alpha02` can read `BaseExtension` under AGP `9.4.1`.
  - `app/build.gradle` replaces `PaparazziTestReporter`'s Gradle 8-only HTML report generator with a no-op `Proxy` (`reports.html.required = false`) while keeping JUnit XML, console logs, and snapshot recording/diffing intact.
  - **Manual maintainer edit to unlock Paparazzi `2.x`:** change `java-version: '17'` → `'21'` in `.github/workflows/build.yml`, then upgrade `paparazzi` and remove `android.newDsl=false` and the HTML reporter proxy.
- **No local Python 3 check:** If Python 3 is missing locally, `verifyReleaseReflection` logs a warning (CI fails hard). Verify release DEX survival manually with `dexdump`/`apkanalyzer` when building locally without Python.
