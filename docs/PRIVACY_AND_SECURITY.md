# Privacy & Security Architecture

**Not a Thing Launcher v26** is built on a zero-trust, local-first premise: **your home screen sees every app you open and every notification you receive, so it should never talk to anyone's server except when you explicitly ask for weather.**

---

## 1. Zero-Data Guarantees

- **No accounts, no sign-in, no cloud sync.**
- **No analytics, telemetry, crash-reporting, or ad SDKs.**
- **No background network traffic** — the sole outbound network call is optional **Open-Meteo** weather refresh (plus HTTPS IP geolocation fallback only if `ACCESS_COARSE_LOCATION` is denied and no manual city is set).
- **Android Cloud Backup disabled:** `android:allowBackup="false"` paired with explicit `nt_backup_rules.xml` and `nt_data_extraction_rules.xml`.

---

## 2. Permissions Matrix (`AndroidManifest.xml`)

Every permission is strictly optional or scoped to a concrete user feature; denying any permission degrades gracefully without blocking Home:

| Permission | Why It Exists | Graceful Fallback When Denied |
| :--- | :--- | :--- |
| `INTERNET` / `ACCESS_NETWORK_STATE` | Open-Meteo weather (no API key) | Shows cached weather or `Offline` |
| `ACCESS_COARSE_LOCATION` | Local city name for weather | Manual city in Settings or IP lookup |
| `RECORD_AUDIO` | Voice memos inside `-1` Essential Space | Record button prompts for permission |
| `READ_CALENDAR` | Next event line in Briefing / Desk HUD | Calendar line stays cleanly hidden |
| `READ_CONTACTS` | Optional contact hits in Command Search | Search stays app/command-only |
| `USE_BIOMETRIC` | `DeviceAuthGate` for Vault & Backups | Falls back to device credential (`VaultAuthActivity`) |
| `EXPAND_STATUS_BAR` | Swipe-down notification shade gesture | Gesture remains unassigned/no-op |
| `PACKAGE_USAGE_STATS` | Opt-in today's screen-time page in `VitalsWidget` | Skips screen time readout (checked via `unsafeCheckOpNoThrow` on API 29+) |
| `BIND_NOTIFICATION_LISTENER_SERVICE` *(user toggle)* | On-device Notification Digest & Media Deck | Shows `Enable notification access` prompt; detaches cleanly on revoke |
| `BIND_ACCESSIBILITY_SERVICE` *(user toggle)* | Optional **Lock screen** gesture only (`NothingLockAccessibilityService`) | Never used for app blocking or scraping |
| `BIND_DREAM_SERVICE` *(user toggle)* | Optional Android StandBy screensaver (`NothingDreamService`) | Standard OS screensaver unaffected |

---

## 3. Authentication Boundaries (`DeviceAuthGate`)

[`DeviceAuthGate`](../app/src/main/java/com/nothinglauncher/security/DeviceAuthGate.kt) protects:
- Opening the **Hidden Vault** (`HiddenVaultSheet`).
- Exporting or importing **`.nothing.json` backups** (`SetupBackupManager`).

Key guarantees:
- **Fail-closed:** Uses `BiometricPrompt` (API 29+) or [`VaultAuthActivity`](../app/src/main/java/com/nothinglauncher/drawer/VaultAuthActivity.kt) device credential confirmation. If no lock screen or biometric check succeeds, access is denied.
- **Single-use tokens:** Authorizations expire after `120 s` and cannot be replayed across sessions.
- **`FLAG_SECURE`:** Sensitive Vault and Backup dialogs prevent screenshots and recents-switcher previews.

---

## 4. Encrypted Vault Backups (`BackupCrypto`)

Pure JVM + `javax.crypto` implementation ([`BackupCrypto`](../app/src/main/java/com/nothinglauncher/security/BackupCrypto.kt)) with zero external crypto dependencies:

| Parameter | Value |
| :--- | :--- |
| Format version | `1` |
| KDF | `PBKDF2WithHmacSHA256` (`120,000` default iterations; validated range `50,000–500,000`) |
| Salt | `16` random bytes (`SecureRandom`) |
| Cipher | `AES-256-GCM` (`256`-bit key, `12`-byte IV, `128`-bit authentication tag) |
| AAD | `"not-a-thing-vault-v1"` (UTF-8) |
| Ciphertext limit | `64 KiB` cap |
| Min passphrase | `6` characters |

### v26 `VaultPayload` Parity
- Encrypted vault payloads now store and validate **`hiddenPackages`**, **`hiddenLabels`**, **and `hiddenIcons`** (regex-validated package names, `|`-delimited icon specs, capped lengths).
- **Cleartext safety:** Standard unencrypted JSON exports (`exportToJson()`) strip all hidden package traces, and `importBackup()` never mutates `hiddenPackages` from cleartext input.
- **Public Setup Posters (`NT2:`):** [`SetupCodec`](../app/src/main/java/com/nothinglauncher/share/SetupCodec.kt) encodes strictly non-sensitive aesthetic preferences (accent, surface look, icon style/shape, canvas, grid)—never notes, habits, hidden apps, or location.

---

## 5. Immediate Hidden-App Scrubbing (`Topic.HIDDEN_APPS`)

In **v26**, hiding an app immediately broadcasts `LauncherStateStore.Topic.HIDDEN_APPS`:
- **Drawer & Recents:** Filtered out across both Personal (`MAIN`) and Work (`WORK`) tabs plus `DrawerHeader` recents.
- **Media Deck:** [`MediaSessionRepository`](../app/src/main/java/com/nothinglauncher/MediaSessionRepository.kt) immediately refreshes and hides playback metadata/art from hidden packages.
- **Notification Digest:** [`NotificationDigestRepository`](../app/src/main/java/com/nothinglauncher/NotificationDigestRepository.kt) immediately schedules a filtered resync so hidden app notifications vanish without waiting for the next broadcast.

---

## 6. Manifest Hardening

- `GridCustomizationsProvider` requires signature-level `READ_SETTINGS` / `WRITE_SETTINGS`.
- `SecondaryDisplayLauncher` and `TestInformationProvider` are excluded from the shipped manifest.
- Internal broadcast receivers inside [`SystemEventHub`](../app/src/main/java/com/nothinglauncher/core/SystemEventHub.kt) register with `ContextCompat.RECEIVER_NOT_EXPORTED`.
- `verify_release_reflection.py` scans shipped release DEX to ensure no undesugared post-API-26 calls slip into Android 8–10 builds.
