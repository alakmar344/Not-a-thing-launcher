# Not a Thing Launcher v26 — Documentation Index

Welcome to the **v26 documentation suite** for **Not a Thing Launcher** (`com.nothinglauncher`). Every guide here describes the **current v26 codebase** directly; historical snapshots through v25 are preserved unmodified under [`archive/`](archive/).

---

## Start Here by Role

| Audience | Recommended reading path |
| :--- | :--- |
| **New user / enthusiast** | [`HOW_NOT_A_THING_WORKS.md`](HOW_NOT_A_THING_WORKS.md) → [`PRODUCT_VISION.md`](PRODUCT_VISION.md) → [`FEATURES.md`](FEATURES.md) → [`SCREENSHOTS.md`](SCREENSHOTS.md) → [`RELEASING.md`](RELEASING.md) |
| **Foldable / tablet user** | [`ADAPTIVE_DEVICES.md`](ADAPTIVE_DEVICES.md) → [`FEATURES.md`](FEATURES.md) |
| **Designer / typographer** | [`DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md) → [`AUDIO_AND_HAPTICS.md`](AUDIO_AND_HAPTICS.md) → [`SCREENSHOTS.md`](SCREENSHOTS.md) |
| **Android engineer** | [`HOW_NOT_A_THING_WORKS.md`](HOW_NOT_A_THING_WORKS.md) → [`V26_DEEP_DIVE.md`](V26_DEEP_DIVE.md) → [`ARCHITECTURE.md`](ARCHITECTURE.md) → [`CORE_ENGINE.md`](CORE_ENGINE.md) → [`PRIVACY_AND_SECURITY.md`](PRIVACY_AND_SECURITY.md) → [`PERFORMANCE_AND_BATTERY.md`](PERFORMANCE_AND_BATTERY.md) |
| **Contributor / maintainer** | [`MOTIVES_AND_PRINCIPLES.md`](MOTIVES_AND_PRINCIPLES.md) → [`WHAT_WE_WOULD_DO_NEXT.md`](WHAT_WE_WOULD_DO_NEXT.md) → [`CONTRIBUTING.md`](CONTRIBUTING.md) → [`TESTING_AND_RELEASE.md`](TESTING_AND_RELEASE.md) → [`RELEASING.md`](RELEASING.md) |
| **Product / community** | [`MOTIVES_AND_PRINCIPLES.md`](MOTIVES_AND_PRINCIPLES.md) → [`WHAT_WE_WOULD_DO_NEXT.md`](WHAT_WE_WOULD_DO_NEXT.md) → [`ROADMAP.md`](ROADMAP.md) → [`LAUNCH_KIT.md`](LAUNCH_KIT.md) → [`../CHANGELOG.md`](../CHANGELOG.md) |

---

## Complete v26 Documentation Library

### Overview, v26 & Direction
| Document | Deep Coverage |
| :--- | :--- |
| [`HOW_NOT_A_THING_WORKS.md`](HOW_NOT_A_THING_WORKS.md) | End-to-end walkthrough of how Not a Thing runs on AOSP Launcher3 from cold boot to bedtime |
| [`V26_DEEP_DIVE.md`](V26_DEEP_DIVE.md) | What's new in v26, how each subsystem works, CI/release verification evidence, and known boundaries |
| [`MOTIVES_AND_PRINCIPLES.md`](MOTIVES_AND_PRINCIPLES.md) | Why we built Not a Thing, why v26 focused on architecture, trade-offs, and non-negotiable principles |
| [`WHAT_WE_WOULD_DO_NEXT.md`](WHAT_WE_WOULD_DO_NEXT.md) | Concrete v27–v29 plan, open post-v26 opportunities, and how we prioritize PRs |

### Product & Design
| Document | Deep Coverage |
| :--- | :--- |
| [`PRODUCT_VISION.md`](PRODUCT_VISION.md) | Calm-tech manifesto, why unmodified AOSP Launcher3, target personas, anti-goals, competitive comparison |
| [`DESIGN_SYSTEM.md`](DESIGN_SYSTEM.md) | Warm paper & obsidian color tokens, WCAG AA contrast table, typography, Liquid Glass anatomy, icon engine, accents, Pip geometry |
| [`AUDIO_AND_HAPTICS.md`](AUDIO_AND_HAPTICS.md) | `TactileEngine` single-thread synthesizer, waveform formulas, `FocusSoundEngine` stereo DSP, audio etiquette matrix |
| [`FEATURES.md`](FEATURES.md) | Exhaustive surface-by-surface guide: Home, Drawer, Command Search, Essential Space, Desk HUD, StandBy Dream, Vault, QR Sharing, all 17 widgets |
| [`SCREENSHOTS.md`](SCREENSHOTS.md) | Deterministic Paparazzi visual gallery across phone (dark/light), unfolded foldable (`673×841dp`), short landscape, and tablet (dark/light) |
| [`ROADMAP.md`](ROADMAP.md) | Definite product direction from v26 through v29 |
| [`LAUNCH_KIT.md`](LAUNCH_KIT.md) | Community launch drafts (`r/androidapps`, `r/NothingTech`, `r/GalaxyFold`, `r/digitalminimalism`, `r/fossdroid`), 15s demo storyboard, FAQ |

### Engineering & Architecture
| Document | Deep Coverage |
| :--- | :--- |
| [`ARCHITECTURE.md`](ARCHITECTURE.md) | High-level system architecture, Mermaid layer diagrams, AOSP extension boundaries, module graph, Version Catalog, threading & lifecycle |
| [`CORE_ENGINE.md`](CORE_ENGINE.md) | Deep reference for `LauncherStateStore`, `SystemEventHub`, `LauncherBridge`, `NothingPrefs`, `editBatch`, and reflection seams |
| [`ADAPTIVE_DEVICES.md`](ADAPTIVE_DEVICES.md) | Jetpack WindowManager `1.5.1` posture classification, `AdaptivePolicy` matrix, hinge handling (`BOOK`/`TABLETOP`), keyboard shortcuts |
| [`PRIVACY_AND_SECURITY.md`](PRIVACY_AND_SECURITY.md) | Threat model, permissions matrix, `DeviceAuthGate`, `BackupCrypto` PBKDF2 + AES-256-GCM format, `HIDDEN_APPS` scrubbing, manifest hardening |
| [`PERFORMANCE_AND_BATTERY.md`](PERFORMANCE_AND_BATTERY.md) | Zero-idle architecture, `VisualTier`, Ultra Zero-Idle, `HomeSurfaceVisibility`, minute-aligned clocks, FIFO sensors, ART Baseline Profile, APK/DEX metrics |

### Build, Testing & Releases
| Document | Deep Coverage |
| :--- | :--- |
| [`TESTING_AND_RELEASE.md`](TESTING_AND_RELEASE.md) | Test pyramid, Robolectric `4.16.1`, Paparazzi `2.0.0-alpha02`, `verify_release_reflection.py`, R8/L8 rules, JDK 17/21 & sandbox tips |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) | Local setup, step-by-step extension recipes (widgets, search commands, strings, goldens), AOSP & CI hard rules |
| [`RELEASING.md`](RELEASING.md) | Automated CI release pipeline, RSA release signing key details, in-place upgrade rules, local signing configuration |

### Historical Record
| Directory | Contents |
| :--- | :--- |
| [`archive/`](archive/README.md) | Preserved snapshots from v8.0, v9.0, v10.x, v12, v13, v15, v15.6, and **v25** (historical only — do not use for current code) |

---

## Project Metadata

- **Package ID:** `com.nothinglauncher`
- **Current Version:** `v26` (`versionName "26"`)
- **Platform Support:** Android 8.0 (`minSdk 26`) – Android 17 (`targetSdk 36`, `compileSdk 35`)
- **Upstream Base:** Unmodified AOSP Launcher3 `android-14.0.0_r75` (`third_party/aosp/`)
- **License & Notices:** [`../NOTICE`](../NOTICE) · **Agent Rules:** [`../AGENTS.md`](../AGENTS.md)
