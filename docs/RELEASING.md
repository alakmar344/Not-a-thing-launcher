# Releases, Signing & Updates

How a change moves from `main` to signed GitHub Releases, how in-place Android updates work, and how to configure local release signing.

---

## 1. Automated Release Pipeline

Every push to `main` or matching `v*` tag executes [`.github/workflows/build.yml`](../.github/workflows/build.yml):

1. Reads `versionName` from [`app/build.gradle`](../app/build.gradle) (for a tag push, fails immediately if the tag does not equal `v<versionName>`).
2. Sets up **JDK 17** (`temurin`) and caches Gradle artifacts.
3. Runs `./gradlew recordPaparazziDebug` and `./gradlew testDebugUnitTest`.
4. Uploads rendered Paparazzi PNGs as an artifact.
5. Decodes the private signing keystore from GitHub Actions secrets into `${RUNNER_TEMP}/release.p12` (`chmod 600`).
6. Runs `./gradlew assembleDebug` and `./gradlew assembleRelease` (which includes `minifyReleaseWithR8`, `lintVitalRelease`, `compileReleaseArtProfile`, and **`verifyReleaseReflection`**).
7. Publishes **Release `v<versionName>`** (`make_latest: true`) via `softprops/action-gh-release@v2`, attaching `app-release.apk`, `app-debug.apk`, and all `*.png` screenshots.

Pull requests run full verification builds (fork PRs without repository secrets verify debug-signed R8 builds + `verifyReleaseReflection`) without publishing releases.

---

## 2. In-Place Upgrades & Signing Identity (v14.1+)

Every CI release installs cleanly **over** previous v14.1+ builds without uninstalling:

| Guarantee | Mechanism |
| :--- | :--- |
| Consistent signing key | 4096-bit RSA key (`notathing-release`) stored solely in GitHub Actions secrets (`RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`) |
| Monotonic `versionCode` | `2000 + GITHUB_RUN_NUMBER` (overrideable with `VERSION_CODE`) |
| **Certificate SHA-256** | `9F:53:42:FE:6B:3A:C5:96:18:D7:DF:13:AC:3E:14:1F:03:7A:24:DD:9F:5B:4A:F3:A2:97:19:A7:53:69:5B:97` |

### Legacy Upgrade Notes
- **From v14.0 or earlier:** Uninstall once before installing v14.1+ because v14.1 rotated away from the old public repository keystore.
- **From v2–v10.0:** Uninstall once (those pre-Launcher3 releases used throwaway CI keys and a custom workspace database).

---

## 3. Publishing a Numbered Release

1. Bump `versionName` in `app/build.gradle` (e.g. `"26"` → `"27"`).
2. Add/move entries under `## [<version>]` in [`CHANGELOG.md`](../CHANGELOG.md) and update `docs/` + `README.md`.
3. Re-record Paparazzi goldens if UI changed (`./gradlew recordPaparazziDebug`) and verify `assembleRelease`.
4. Merge the PR into `main`. CI automatically creates/updates `Release v<versionName>`.
5. Optionally push matching tag `v<versionName>` (must exactly match `versionName`).

---

## 4. Installing on a Device

1. Open the repository [Releases](https://github.com/alakmar344/Not-a-thing-launcher/releases) page.
2. Download **`app-release.apk`** from the latest release (`app-debug.apk` is unminified for debugging).
3. Install and select **Not a Thing** as your default Home app (or open **Not a Thing** from your drawer to launch the guided Setup & Permissions Hub).
4. Verify installed version anytime under **Preferences → System → About**.

---

## 5. Local Release Signing Configuration

`app/build.gradle` resolves release signing in priority order:
1. Environment variables: `RELEASE_KEYSTORE_FILE`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` (used by CI).
2. Repo-root `keystore.properties` (local developer builds, git-ignored).
3. Debug keystore fallback (unconfigured local builds / fork PR verification only).

Verify the signature of any built APK:
```bash
"$ANDROID_HOME/build-tools/35.0.0/apksigner" verify --print-certs app/build/outputs/apk/release/app-release.apk
```
