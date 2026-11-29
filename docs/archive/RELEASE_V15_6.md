# Release v15.6 — Security Hardening, Encrypted Backup Locks & App Bundle Size Reduction (Archived)

> Archived historical release record for **v15.6** (superseded by **v16**). Current documentation lives in [`../../README.md`](../../README.md), [`../ARCHITECTURE.md`](../ARCHITECTURE.md), and [`../FEATURES.md`](../FEATURES.md).

## Highlights

- **Biometric/Device-Credential Locked Backup & Restore (`DeviceAuthGate` + `BackupCrypto` + `SetupBackupManager`):** Export and import flows gated behind single-use `120 s` tokens; cleartext JSON exports strip hidden packages/labels, `recentComponents`, `quickFolderApps`, and `maxAppComponent`; optional **PBKDF2WithHmacSHA256** (`120,000` iterations) + **AES-256-GCM** encrypted Hidden Vault backups.
- **Hidden Vault Isolation:** Removed `SecondaryDisplayLauncher` and `TestInformationProvider`; disabled Android Auto Backup (`android:allowBackup="false"`); added `FLAG_SECURE` across Vault and Backup dialogs; masked hidden counts in Settings; filtered hidden apps out of Notification Digest and Media Sessions.
- **Security & Robustness Fixes:** `SecureRandom` CSPRNG utilities in `CommandEngine` (`Extra IS_SENSITIVE` clipboard handling), DOCTYPE suppression + entry caps in `IconPackManager`, `VaultAuthActivity` duplicate-prompt guards, and `VoiceMemoRepository` path confinement.
- **App Bundle & APK Size Reduction:** Tightened Protobuf keep rules, enabled `android.r8.optimizedResourceShrinking=true`, trimmed dependencies (`cardview`, `slice-view` → `slice-core`), filtered resources to `en`, and excluded metadata — reducing `app-release.apk` from `5,014,407` B → `3,159,669` B (-37.0%) and `app-release.aab` from `5,519,641` B → `4,735,571` B (-14.2%).
- **Identity & Tests:** Bumped `versionName` to `"15.6"`, added `V15_6SecurityAndBundleTest`, and passed `verifyReleaseReflection`.
