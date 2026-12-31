# Releasing & Verification (V0)

## Current Release

- **Version:** **`v0`** (`versionName "0"`, `versionCode 3000`, monotonic upgrade from `v29.1` / `2200`)
- **Signing Identity:** Same 4096-bit RSA key (`SHA-256: 9F:53:42:FE:6B:3A:C5:96:18:D7:DF:13:AC:3E:14:1F:03:7A:24:DD:9F:5B:4A:F3:A2:97:19:A7:53:69:5B:97`), v2/v3-only (`minSdk 31`).
- **F-Droid Recipe:** [`fdroid/com.nothinglauncher.yml`](../fdroid/com.nothinglauncher.yml) (`UpdateCheckData: ^v([0-9]+(?:\.[0-9]+){0,2})$`).

## Measured V0 Release Artifacts vs `v29.1` Baseline

| Metric | `v29.1` Baseline | **V0 (`versionCode 3000`)** | Delta |
| :--- | ---: | ---: | ---: |
| Unsigned release APK | `5,083,291` B (`4.85 MB`) | **`6,212,103` B (`5.92 MB`)** | `+1.07 MB` |
| `classes.dex` | `3,546,476` B | **`4,328,652` B** | `+782 KB` |
| `classes2.dex` | `1,364` B | **`1,364` B** | `0` |
| `resources.arsc` | `681,916` B | **`692,788` B** | `+10.9 KB` |
| `verifyReleaseReflection` | `21 / 21`, `0` problems | **`24 / 24`, `0` problems** | `+3 widgets` |
| `DEPENDENCY_INFO_BLOCK` | Absent | **Absent** | F-Droid clean |
| `third_party/aosp/**` diff | Empty | **Empty** | Unmodified AOSP |
| `NothingLauncher.kt` | `1,626` LOC | **`989` LOC** | `-637` LOC (`-39%`) |
| Unit / Robolectric / Paparazzi | `251` tests / `36` suites | **`274` tests / `41` suites** | `+23` tests / `+5` suites |

*(Note: Unsigned APK sizes are measured locally before CI signing; signed release APKs add only a few KB for v2/v3 signatures.)*

## CI Pipeline

[`.github/workflows/build.yml`](../.github/workflows/build.yml) reads `versionName "0"` from `app/build.gradle` → `tag="v0"`. On push/merge to `main`, it runs `recordPaparazziDebug`, `testDebugUnitTest`, `assembleDebug`, `assembleRelease` (with automatic `verifyReleaseReflection`), the F-Droid `DEPENDENCY_INFO_BLOCK` check, generates `SHA256SUMS.txt`, and publishes **`Release v0`** (`make_latest: true`).

## Known Verification Limitations

- `/dev/kvm` is unavailable in the build sandbox, so emulator runtime UI testing (and physical Xiaomi/Samsung/Vivo/OnePlus OEM ROM verification for Shizuku Deep Debloat) could not be executed here. Verification used Robolectric `4.18.1`, visually inspected Paparazzi goldens, fake-Shizuku safety tests, and full R8 release reflection checks.
