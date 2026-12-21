# Audio & Haptics Engineering — Studio Tactile Engine

Most launchers either stay mute or bundle megabytes of static MP3/OGG clicks. **Not a Thing Launcher v26** synthesizes **every** tactile click, mode detent, focus bell, companion chirp, and ambient stereo soundscape procedurally in Kotlin—**zero audio asset bloat**—while strictly obeying calm-tech etiquette.

---

## 1. [`TactileEngine`](../app/src/main/java/com/nothinglauncher/core/TactileEngine.kt)

v26 merges the legacy `TactileAudio` and `PipChirpEngine` onto **one** lightweight daemon thread (`nt-tactile-engine`, priority `MAX_PRIORITY - 2`) with:
- **Sample rate:** `22,050 Hz`, 16-bit mono PCM (`ENCODING_PCM_16BIT`), `USAGE_ASSISTANCE_SONIFICATION`.
- **Static `AudioTrack` pool:** Reuses `MODE_STATIC` tracks capped at **6 concurrent entries** (oldest evicted if exceeded), eliminating per-chirp `AudioTrack` allocation and `Thread.sleep()` churn.
- **Memory safety:** `trimMemory()` stops, releases, and clears every pooled track on `ComponentCallbacks2` memory pressure.
- **Rate limiting:** Per-`Cue` `minGapMs` deduplicates rapid taps cleanly.

### Synthesized Cue Catalog

| Cue | Rate Limit | Default Volume | Exempt from Focus Mute? | Synthesis Recipe |
| :--- | :--- | :--- | :--- | :--- |
| `TICK` | `24 ms` | `0.36` | No | Short damped mechanical relay (`88` samples, `1950 Hz` 65% + `4200 Hz` 35%, decay `1150`) |
| `CONFIRM` | `36 ms` | `0.44` | No | Warm ascending two-step detent (`520→680 Hz` `22 ms`, `780→920 Hz` `28 ms`) |
| `MODE_SHIFT` | `70 ms` | `0.48` | **Yes** | Low tactile rotary switch (`1200` samples, `320 Hz` + `640 Hz`, decay `42`) |
| `HABIT_DONE` | `120 ms` | `0.42` | **Yes** | Rewarding fifth interval (`587 Hz` `40 ms`, `880→1046 Hz` `65 ms`) |
| `SHEET_OPEN` | `80 ms` | `0.30` | No | Subtle airy snap (`420` samples, `260 Hz` + `520 Hz`, decay `140`) |
| `FOCUS_BELL` | `600 ms` | `0.55` | **Yes** | Harmonic singing bowl (`0.42 s`, `528 Hz` 62% + `1056 Hz` 24% + `1584 Hz` 14%, `8 ms` attack, exp decay `7.5`) |
| `PIP_HAPPY` | `450 ms` | `0.24` | No | Single cheerful sweep (`660→880 Hz`, `55 ms`) |
| `PIP_LOVE` | `450 ms` | `0.24` | No | Double warm chime (`740→988 Hz` `45 ms`, `988→1175 Hz` `55 ms`) |
| `PIP_PING` | `450 ms` | `0.22` | No | Soft piezo ping (`1046 Hz`, `48 ms`) |
| `PIP_CELEBRATE` | `450 ms` | `0.26` | No | Ascending major triad (`587→740`, `740→880`, `880→1175 Hz`) |
| `PIP_STARTLED` | `450 ms` | `0.22` | No | Short descending dip (`520→340 Hz`, `50 ms`) |
| `PIP_DIZZY` | `450 ms` | `0.22` | No | Playful wobble (`680→440`, `440→620 Hz`) |

### Calm Etiquette Decision Matrix (`shouldPlayAudio()`)

| Condition | `TICK` / `CONFIRM` / `SHEET_OPEN` | `FOCUS_BELL` / `MODE_SHIFT` / `HABIT_DONE` | `PIP_*` Chirps |
| :--- | :--- | :--- | :--- |
| `ultraEcoMode == true` | Muted | Muted | Muted |
| Ringer = `SILENT` or `VIBRATE` | Muted | Muted | Muted |
| `focusMode == true` or `shouldMuteWhispersInMode()` | Muted | **Allowed** (if `tactileSound`) | Muted |
| `musicActive == true` | Allowed | Allowed | **Muted** |
| `tactileSound == false` | Muted | Muted | Follows `pipSoundChirps` |
| `pipSoundChirps == false` | Follows `tactileSound` | Follows `tactileSound` | Muted |
| Settings **Preview Studio sound** (`previewForce = true`) | — | **Allowed** (only if ringer = `NORMAL`) | — |

---

## 2. [`Tactile`](../app/src/main/java/com/nothinglauncher/Tactile.kt) Haptics & Double-Tick Deduplication

- Routes all haptics through `TactileEngine.hapticTick()`, `hapticConfirm()`, and `hapticReject()` (API 30+ `CONFIRM` / `REJECT` constants with graceful API 26–29 fallbacks).
- **Suppressed in Ultra Zero-Idle:** When `ultraEcoMode` is active, decorative vibration feedback drops cleanly to zero.
- **v26 Fix:** Deduplicates press-up (`Tactile.press()`) vs subsequent `onClick` ticks within **`80 ms`**, eliminating double-clicked buttons across Drawer, Customize, Accent swatches, and Desk HUD.

---

## 3. [`FocusSoundEngine`](../app/src/main/java/com/nothinglauncher/FocusSoundEngine.kt) — Procedural Stereo Soundscapes

Zero-asset real-time stereo `AudioTrack` synthesizer (`22,050 Hz`) available inside `-1` Essential Space and the 4-stage Desk HUD:

| Profile | Description | Synthesis Highlights |
| :--- | :--- | :--- |
| `OFF` | Silence | Streaming thread stops and exits immediately |
| `BROWN` | Deep Brown Noise | Smooth low-pass integrated noise floor ideal for masking room chatter |
| `RAIN` | Textured Rain | Filtered stochastic droplets layered over soft ambient bed |
| `GAMMA_40HZ` | 40 Hz Binaural Focus | Stereo `180 Hz` left / `220 Hz` right sine generators (`Δ = 40 Hz`) |

### Audio Guards & Telemetry (v26)
- **`AudioFocusRequest`:** Requests transient/media focus properly and pauses cleanly on focus loss.
- **Headphone Unplug Auto-Pause:** Subscribes to `SystemEventHub.subscribeAudioNoisy` (`ACTION_AUDIO_BECOMING_NOISY`) so yanking headphones never blasts rain noise through phone speakers.
- **Visualizer Feed:** Exposes live `bandLow`, `bandMid`, `bandHigh` telemetry driving `GlyphMatrixCanvasView`'s 16-bar `SPECTRUM` EQ inside Desk HUD.
- **Deadlock-Free Notifications:** Invokes listeners strictly **outside** `stateLock`.
- **Timer Integration:** [`FocusTimerRepository`](../app/src/main/java/com/nothinglauncher/FocusTimerRepository.kt) clears `autoSoundStartedByTimer` if you manually switch soundscapes, and rings `TactileEngine.Cue.FOCUS_BELL` when a Pomodoro session finishes.

---

## 4. Settings Controls

Under **Preferences → Look & feel**:
- **Tactile clicks** — toggle synthesized mechanical clicks & Focus Bell (`nt_setting_tactile_sound_sub`).
- **Preview Studio sound** — plays the 528 Hz singing-bowl `FOCUS_BELL` immediately when ringer is `NORMAL`, or shows a calm toast explaining why etiquette silenced playback.
