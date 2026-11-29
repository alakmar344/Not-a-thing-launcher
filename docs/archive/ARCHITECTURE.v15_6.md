# Architecture Snapshot — v15.6 (Archived)

> Historical architecture record as of **v15.6**, superseded by [`../ARCHITECTURE.md`](../ARCHITECTURE.md).

- **Foundation:** Stock AOSP Launcher3 (`android-14.0.0_r75` under `third_party/aosp/`) extended from `app/src/main/java/com/nothinglauncher/` and `launcher3/src/overrides/java/`.
- **Security Layer (`com.nothinglauncher.security`):** Added [`DeviceAuthGate`](../../app/src/main/java/com/nothinglauncher/security/DeviceAuthGate.kt) and [`BackupCrypto`](../../app/src/main/java/com/nothinglauncher/security/BackupCrypto.kt) for locked JSON backup export/import (`PBKDF2WithHmacSHA256` + `AES-256-GCM`), `FLAG_SECURE` vault/confirm dialogs, and isolated Hidden Vault filtering across Drawer, Notifications, Media, and secondary displays.
- **UI & Repositories (`15.6`):** Included `NothingLauncher`, `CustomizeSheet`, `EssentialSpaceOverlay`, `DeskHudActivity`, `NothingDreamService`, 13 `NothingWidget` elements, zero-allocation custom views (`AnalogDotClockView`, `DotRingGaugeView`, `BatteryDotsView`, `WeatherDotsView`, `MediaDotsView`, `GlyphMatrixCanvasView`, `KineticMatrixView`), `IconFactory`, `CommandEngine`, `VisualTier`, `FocusSoundEngine`, `WeatherRepository`, `NotificationDigestRepository`, `MediaSessionRepository`, `HardwareControlRepository`, `FocusTimerRepository`, and `VoiceMemoRepository`.
- **Identity & Packaging (`15.6`):** `versionName "15.6"`, `STUDIO 15.6`, `not-a-thing-v15.6-setup.json`, `baseline-prof.txt`, `resourceConfigurations += ['en']`, and `verify_release_reflection.py` release verification.
