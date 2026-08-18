# Rakaa for Wear OS — Product Design Document

A standalone Wear OS app that counts sajdas and rakaas from wrist motion, silences the watch for the duration of the prayer, and stays completely invisible from takbir to salam. No phone required on the mat — or at all.

Inherits the product principles from [DESIGN.md](DESIGN.md): invisible during prayer, an aid not an authority, movement-free, private by default. This doc covers what's different on the wrist. Implementation plan: [PLAN.md](PLAN.md).

---

## 1. Sensing model

Watches have no usable proximity sensor, so counting is **posture recognition from the IMU** (accelerometer + gyroscope). The wrist passes through a repeating, highly distinctive sequence during salah; the detector anchors on **sujood** — palm flat on the ground, forearm near floor level, extremely still for 1–3 seconds, in a wrist orientation that occurs almost nowhere else in daily life. Sujood is also the one posture identical across madhabs and prayer styles (qiyam arm position varies — qabd vs sadl — but hands-on-ground does not).

### Pipeline

```
Accelerometer @ 50 Hz (batched)
  → low-pass filter → gravity vector (wrist orientation)
  → per-window features (0.5 s): orientation, motion variance (stillness)
  → posture classifier
  → sajda events → same state machine as the phone app:
      sajda → gap (jalsa ≥ 0.5 s) → sajda  ⇒  rakaa++
```

- **v1 classifier — personal calibration, not universal thresholds.** During onboarding the user performs two practice sujoods; the app records their personal sujood orientation cluster. At runtime: nearest-match against that cluster + stillness threshold + minimum duration (~1 s). This sidesteps wrist choice, crown orientation, strap looseness, and individual posture differences in one step, with zero training data required.
- **v2 classifier — on-device ML.** Opt-in recording of labeled sessions (user confirms the count afterward) feeds a small TensorFlow Lite model. Gyroscope added only if accelerometer-only accuracy plateaus (gyro costs meaningfully more battery).
- **Ruku rejection:** hands-on-knees produces a steep-downward forearm with the body bent — measurably different orientation cluster from sujood, and captured as a negative example during calibration ("now do a practice ruku").
- **Sitting prayer (illness/travel):** sujood posture differs; offer a "praying seated" toggle at session start that swaps the calibration profile (recorded separately if the user needs it).

### End-of-session detection

Priority order:
1. **Walking:** `TYPE_STEP_DETECTOR` fires a few consecutive steps after the last sajda → session ends (the wrist equivalent of "picked the phone up").
2. **Hardware button press** during the session (touch is ignored — see UX).
3. **Timeout:** no sajda for N minutes (default 5).

---

## 2. Session UX

### Start — two taps or fewer from the watch face
- **Tile** (primary): one swipe → "Rakaa" tile pre-selects the likely prayer from time of day → single tap starts. Tiles are the fastest surface on Wear OS and cost nothing when idle.
- In-app: rotary bezel/crown scrolls the prayer list (Fajr 2 · Dhuhr 4 · ʿAsr 4 · Maghrib 3 · ʿIshā 4 · Open) — round-screen-native selection, no keyboard, no typing.
- **Grace period:** 5-second countdown after start so the user can drop their wrist and begin.

### During prayer — the ambient screen
- The session runs in **ambient (always-on) mode**: near-black background, one dim numeral (current rakaa), plus two small dots below it showing sajda progress *within the current rakaa* (both empty → first sajda → both filled, resetting each rakaa) — nothing else. No animation, no seconds ticking, no ring. Numeral dimness is user-configurable (a Settings-screen control, `m5-07` — tracked separately, blocked on `m5-03`'s Settings screen existing at all).
- The interactive (screen-on) view shows the exact same numeral+dots, just at full brightness instead of dim — not a separate "N / rakaa" text layout. The display is meant to read as one persistent thing across ambient⇄interactive transitions, not two different designs swapping (`m5-09`).
- Ambient refresh is normally once per minute; the app additionally invalidates the display on each rakaa increment, so the numeral is always current. A rakaa takes ~a minute anyway. (In practice, found during `m4-01` that no current Wear OS ambient API exposes an app-triggerable early-invalidate hook at all — see that story's notes; the numeral/dots are drawn from live state so they're never stale-by-construction, but the *redraw* itself only happens on the system's own ~once/minute schedule.)
- **Glance moment:** during tashahhud the hands rest on the thighs — the watch face is naturally in view with zero extra movement. That's the designed doubt-resolution moment. (Wrist-raise to interactive mode also works but requires more motion; the ambient numeral makes it unnecessary.)
- **Touch is disabled** for the whole session (sleeves, mat contact, sujood pressure would cause phantom touches). Only the hardware button interacts.
- **Ongoing Activity API** pins the session to the watch face and recents, so an accidental exit is one tap from recovery.

### Feedback — the watch unlocks what the phone had to ban
A watch taptic tap is silent and felt only by the wearer, unlike a phone buzzing on the floor. Haptics are **opt-in, off by default**; when enabled, the primary mode is:

- *Rakaa count:* on completing rakaa N, the watch plays **N soft taps** (~160 ms pulse, ~350 ms gap — lengthened from an original ~80 ms after real on-device feedback that rakaa 1's single tap read too close to the sajda tick below) — one tap after the first rakaa, two after the second, and so on. The count itself is delivered to the wrist; no glance needed.
  - Timed to fire as the user rises from the second sajda, so the pattern plays during transition movement rather than during stillness.
  - Capped at the prayer's expected count (max 4). In taraweeh mode the pattern counts within the current set (1–2), with the cumulative total left to the glance display.
  - Disabled in open mode — unbounded counts would produce absurd patterns (18 taps at rakaa 18).
- *Final-rakaa cue:* alternative minimal mode — a single tap only at the start of the last expected rakaa, for users who find the counting pattern too much.
- *Sajda tick* (separate toggle, independent of the modes above): one **faint, short** tick fired during the jalsa after the *first* sajda — "that was sajda one." Resolves the most common within-rakaa doubt (first or second sajda?), which neither the glance numeral nor the rakaa pattern addresses.
  - The sajda tick and the rakaa-count taps must be unmistakably different in *texture* (faint/short vs. firm/longer), not just count — otherwise "first sajda" and "rakaa 1 complete" are both a single tap and indistinguishable.
  - This roughly triples haptic moments per prayer, each adjacent to sujood — the strongest tension with the invisibility principle anywhere in the design. Hence: its own toggle, off by default, intended for users with genuine first-vs-second-sajda waswasa.
- No audio, ever.

Known trade-off, accepted: a multi-tap pattern is more stimulation than a glance, and a missed pulse (wrist pressed against thigh, sleeve damping) could mislead. Mitigations: firm-but-soft pulse amplitude, generous inter-tap spacing, and the ambient numeral always available as ground truth.

### After salam — summary
Rakaas counted, sajda count, duration, per-rakaa timing. Anomalies (odd sajda count, unmatched posture events) reported as *sensor observations*, never as judgments about the prayer's validity. History stored locally on the watch (DataStore); phone sync is explicitly out of scope for now.

---

## 3. Do Not Disturb — watch only (phone DND is out of scope)

Wear OS is Android: `NotificationManager.setInterruptionFilter()` with `ACCESS_NOTIFICATION_POLICY` works exactly as on the phone.

- One-time setup: deep-link to the notification-policy access screen on the watch during onboarding.
- Session start: save the current interruption filter → set DND. Session end: **restore the saved filter exactly** (never assume it was off).
- This kills the distraction that actually lives on your body during prayer — the wrist buzz.

The paired phone is deliberately **not managed** by this app. Onboarding states it in one line: *"Your watch silences itself during prayer. Your phone is unaffected — use its own Do Not Disturb."* (Samsung watch + Samsung phone users who have "Sync Do Not Disturb" enabled get phone silence for free; that's their setting, not our feature.)

---

## 4. Architecture

| Layer | Choice |
|---|---|
| Language / UI | Kotlin, Compose for Wear OS (Material for Wear), Horologist utilities |
| Session runtime | Foreground service (`FOREGROUND_SERVICE_TYPE_HEALTH`) + partial wake lock for the session duration |
| Sensors | `SensorManager`: accelerometer @ 50 Hz with hardware batching; `TYPE_STEP_DETECTOR` for end-of-session; gyro reserved for v2 |
| Always-on | `AmbientLifecycle` / `AmbientAware` (Compose) with render invalidation on rakaa increment |
| Surfaces | Tile (quick start), complication (launcher), Ongoing Activity (session pin) |
| DND | `NotificationManager` interruption filter, save/restore |
| Storage | Proto DataStore (settings, calibration profile, history) — all on-device |
| ML (v2) | TensorFlow Lite, model + inference fully on-watch |
| Distribution | Standalone Wear OS app (`com.google.android.wearable.standalone = true`), Play Store watch listing — no phone install required |

**Battery budget:** a 30-minute session ≈ accelerometer at 50 Hz (batched) + ambient display + partial wake lock — comparable to a light workout tracking session, low single-digit percent. Taraweeh (60–90 min) stays comfortably viable. Nothing runs outside sessions; the tile is inert.

**Health Services note:** we deliberately use raw `SensorManager` rather than Health Services `ExerciseClient` — we need raw IMU for a custom classifier, not derived fitness metrics, and we avoid the session being framed (and recorded) as a "workout."

---

## 5. Scope

### MVP
- Onboarding: wrist/crown setup, practice sujood + practice ruku calibration, DND permission
- Tile quick-start, rotary prayer selection, open mode
- Calibration-based sujood detection, rakaa state machine, walking/button/timeout session end
- Ambient in-prayer screen with dim numeral, touch disabled
- Watch DND save/set/restore
- Summary + local history

### v1.x
- Opt-in taptic cues (N-taps rakaa count as primary mode; final-rakaa single tap as minimal alternative; independent sajda-tick toggle for first-vs-second-sajda doubt)
- Taraweeh mode (sets of 2, cumulative 8/20 count)
- Seated-prayer calibration profile
- Opt-in labeled-session recording → TFLite classifier v2
- Prayer-times integration for smarter tile defaults

### Non-goals (unchanged from DESIGN.md)
No streaks, badges, or social features; no fiqh rulings; no ads; no data leaves the device.

---

## 6. Risks

| Risk | Mitigation |
|---|---|
| Motion classification is probabilistic — false/missed sajdas | Personal calibration cluster; conservative debounce; stillness requirement; anomalies surfaced honestly in summary; ML v2 path |
| Loose strap degrades orientation signal | Calibration detects noisy practice sujoods and asks the user to snug the strap |
| Phone still rings during prayer | Out of scope by design; one-line onboarding message sets the expectation |
| Wear OS device fragmentation (sensor rates, ambient behavior) | Batching-tolerant pipeline; test matrix: Pixel Watch, Galaxy Watch, at least one Mobvoi/TicWatch |
| Accidental touch/button during sujood | Touch fully disabled in session; button requires press, not graze; Ongoing Activity makes recovery one tap |
