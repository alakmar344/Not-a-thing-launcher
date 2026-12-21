# Performance & Zero-Idle Battery Engineering

A launcher lives in memory all day—every unnecessary frame, sensor wakeup, IPC call, or disk `commit()` compounds into measurable battery drain. **Not a Thing Launcher v26** engineers for **0 fps at rest and 0 background polling**.

---

## 1. Visual Tiers (`VisualTier`)

[`VisualTier`](../app/src/main/java/com/nothinglauncher/perf/VisualTier.kt) classifies devices automatically (or accepts manual override via **Preferences → Battery & Zero-Idle → Render tier**):

| Tier | Hardware Heuristic | Visual & Motion Profile |
| :--- | :--- | :--- |
| `LITE` | `isLowRamDevice`, RAM `< 4.5 GiB` (approx. marketed 4 GB), `≤ 4` cores, or prior `memoryPressureSeen` | Flat dot grid, no glow, calmer motion, reduced cache footprint |
| `BALANCED` | Mid-range (`4.5–6.7 GiB` or `5` cores) | Light pool, ripple feedback, balanced caches |
| `RICH` | RAM `≥ 6.8 GiB` (marketed 8 GB+) and `≥ 6` cores | Full dot glow, optical light pool, `RenderEffect` blur, entrance motion |

### Ultra Zero-Idle Mode
Toggling **Ultra Zero-Idle** globally forces `VisualTier.motionAllowed() == false`:
- Stops Pip blinks, ambient idle life, dot ripples, optical blur, and charging pulses.
- Silences `TactileEngine` audio cues and decorative haptics.
- Switches `MindfulPauseManager`'s breathing ring from `48 ms` animation frames to a calm `500 ms` countdown update.

---

## 2. Zero-Idle Lifecycle Rules

| Subsystem | Resting / Hidden Cost | How It Achieves Zero-Idle |
| :--- | :--- | :--- |
| **Clocks (`ClockWidget`, `DeskHudActivity`, `NothingDreamService`)** | **1 wakeup / min** (default `showSeconds = false`) | **60× fewer wakeups/hour** than 1 Hz ticking; `NothingDreamService` and `DeskHudActivity` both skip 1 Hz ticks whenever seconds are off |
| **Pip (`MascotView`)** | **0 fps** resting/dozing | No perpetual breathing loop; blinks spaced to `12 s` (off in Ultra Eco); `JAMMING` capped at `10 fps`; paused strictly on `alpha > 0.01f` and `HomeSurfaceVisibility` |
| **Visibility Gate (`HomeSurfaceVisibility`)** | 1 dynamic screen receiver | Tracks foreground, Drawer/Space occlusion, workspace page, and `ACTION_SCREEN_OFF`/`ON`; skips redundant `PowerManager.isInteractive` IPC while active |
| **Media Deck (`MediaSessionRepository`)** | Ref-counted | Detaches session callbacks immediately when all hosts (`home`, `desk`, `dream`) stop |
| **Media Visualizer (`MediaDotsView`)** | **0 fps** hidden | Strictly gated on `HomeSurfaceVisibility.isActive()` |
| **Compass / Step (`CompassStepWidget`)** | 1 active sensor, FIFO-batched | Registers only the visible mode's sensor; unregisters on `onVisibilityAggregated(false)` |
| **Kinetic Matrix (`KineticMatrixView`)** | **0 fps** hidden | Accelerometer batched; stops cleanly on screen-off / Ultra Eco |
| **Notification Digest** | Debounced | Coalesces bursty chat/download storms with a `900 ms` window |
| **Weather (`WeatherRepository`)** | On-demand only | `5 min` offline retry backoff (`@Volatile lastAttemptMs`) |
| **Preferences (`NothingPrefs`)** | Non-blocking | `apply()` only (zero main-thread fsync stalls) + `editBatch {}` coalescing |
| **System Receivers (`SystemEventHub`)** | 0 when detached | Single ref-counted receiver per event class, unregistered immediately when count reaches `0` |

---

## 3. Caching & Rendering Discipline

- **`DotGridDrawable`:** Bounded `LinkedHashMap` `BitmapShader` tile cache (max 16 entries) shared across Home, Settings, Desk HUD, and Space—cleared automatically on `onTrimMemory()`.
- **`MediaWidget`:** Caches vinyl cover art bitmap; eliminates recursive `LayerDrawable` wrapping.
- **`NothingFolderIcon`:** Includes `lastBoxSize` in `LiquidGlassDrawable` cache key so resizes never distort stale frames.
- **`AccentTheme`:** Caches `resolveDynamicAccent()` with a `60 s` TTL (`invalidateDynamicAccentCache()`).
- **`IconFactory`:** Pools per-thread scratch arrays (`ThreadScratch`) and tier-sized LRU caches.
- **Scoped Reactivity:** All 12 former wildcard `SharedPreferences` listeners now use `LauncherStateStore` topic filtering so unrelated preference writes never trigger widget re-binds.

---

## 4. Measured v26 Release Artifacts

Measured on local R8-minified build (`./gradlew assembleDebug assembleRelease`, JDK 21 host targeting Java 17 bytecode, `compileSdk 35`, `targetSdk 36`, `minSdk 26`):

| Artifact | Size |
| :--- | :--- |
| **`app-release.apk`** (R8 + `shrinkResources`) | **3.2 MB** |
| `classes.dex` | `3,421,264` bytes (~3.26 MB uncompressed) |
| `classes2.dex` | `1,220` bytes |
| `assets/dexopt/baseline.prof` | `2,789` bytes |
| `assets/dexopt/baseline.profm` | `404` bytes |
| `app-debug.apk` (unminified) | **11 MB** |
| `verifyReleaseReflection` | **32 reflective targets checked, 0 problem(s)** |

> *Note:* Runtime startup latency and real-device battery milliamp deltas require physical Android hardware profiling (Macrobenchmark / Batterystats) and are **not** measured in this Linux VM environment.
