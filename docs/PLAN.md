# Rakaa for Wear OS — Implementation Plan

Implements [DESIGN-WEAROS.md](DESIGN-WEAROS.md). Standalone Wear OS app, Kotlin, Compose for Wear OS, no network.

---

## 1. Architectural decisions

| # | Decision | Rationale |
|---|---|---|
| A1 | **Detection core is a pure-Kotlin module with zero Android dependencies.** | The hardest code (filters, classifier, state machine) becomes JVM-unit-testable against recorded sensor traces. Fast iteration on the algorithm without a watch on your wrist. Also the future code-sharing seam (phone app, watchOS via KMP). |
| A2 | **Build the trace recorder before the detector.** | The riskiest assumption in the whole project is "sujood is separable from wrist orientation + stillness." Prove it with real labeled data in week 1–2, before investing in UI. If it fails, the pivot happens cheaply. |
| A3 | **Golden-trace regression testing is the primary quality gate.** | Every recorded prayer session (CSV of accel samples + human-labeled sajda timestamps) becomes a permanent JVM test. Detector changes must not regress the golden set. Sensor apps without this rot instantly. |
| A4 | **`PostureClassifier` is an interface from day one.** | v1 calibration-matcher and v2 TFLite model swap behind it without touching the state machine or service. |
| A5 | **No `INTERNET` permission in the manifest, ever.** | Turns the privacy promise into a verifiable property, not a policy. Crash/ANR visibility comes from Play vitals (system-side, no app network needed). |
| A6 | **minSdk 30 (Wear OS 3), targetSdk latest.** | Covers Pixel Watch (all), Galaxy Watch 4+. Wear OS 2 devices are old, slow, and a shrinking market — not worth the compatibility tax. |
| A7 | **Sensor batching latency is mode-dependent.** | Batching (`maxReportLatency`) saves battery but delays events. Haptics enabled → ≤500 ms latency (taps must land during the rise from sajda). Haptics off → 2 s batching, since the ambient numeral tolerates lag. |

## 2. Module structure

```
rakaa-wear/
├── app/                    Wear OS app: UI, service, tiles, DI wiring (Hilt)
├── mobile/                 Phone app (M8): light-sensor rakaa counter, Compose
│                           Material 3, Hilt. Shares the `com.rakaa` app ID
├── core-detection/         Pure Kotlin (no Android): filters, features,
│                           classifier, prayer state machine; `light/` holds
│                           the phone's light-sensor sujood detector (m8-02)
├── core-data/              Models + Proto DataStore repositories
│                           (settings, calibration, history)
└── core-detection/src/test/resources/traces/
                            Golden traces: accel CSVs + label files
```

## 3. Component breakdown

### core-detection (pure Kotlin)

```
AccelSample(t, x, y, z)
   │
GravityEstimator          low-pass filter → gravity unit vector per sample
   │
WindowFeatureExtractor    0.5 s hop: mean gravity vector, motion variance
   │
PostureClassifier         interface: (features) → Posture{SUJOOD, RUKU_LIKE, OTHER} + confidence
 ├─ CalibrationMatcher    v1: cosine similarity to user's recorded sujood
 │                        centroid + stillness threshold + ruku negative check
 └─ TflitePostureModel    v2: same interface, model file injected
   │
PrayerStateMachine        posture stream → events; injected Clock for tests
```

- `PrayerStateMachine` owns all timing rules from the design: ≥0.8 s sustained sujood, ≥0.5 s jalsa gap, sajda pairing → `RakaaCompleted(n)`, `SajdaDetected(ordinalInRakaa)`, extra-sajda tolerance (sahw/tilawah just increment the raw count), expected-count model, taraweeh set logic, inactivity timeout.
- Everything takes an injected clock and emits pure event objects. No coroutines dependency beyond `Flow` (kotlinx-coroutines-core is fine — it's not an Android dep).

### core-data

- Proto DataStore, three stores: `SettingsProto` (haptic modes, timeout, wrist config), `CalibrationProto` (sujood/ruku centroids, variance envelope, recorded-at), `HistoryProto` (ring buffer of last 200 session summaries — no Room needed at this size).
- Repositories expose `Flow`s; no Android UI types leak in.

### app

| Component | Responsibility |
|---|---|
| `SessionService` | Foreground service (`health` type on API 34+, plain on 30–33). Owns: wake lock, `SensorPipeline`, detection core, `DndController`, `HapticsController`, step-detector end trigger, session `StateFlow`. Started via intent from tile/UI; publishes state through a singleton `SessionRepository` (no binding needed). |
| `SensorPipeline` | `SensorManager` accel @ 50 Hz → `callbackFlow<AccelSample>`; batching latency chosen per A7; re-registers on sensor flush quirks. |
| `DndController` | Check `isNotificationPolicyAccessGranted`; save current interruption filter → `INTERRUPTION_FILTER_NONE`; restore exact filter on end. Restore is guarded in `finally` + service `onDestroy` so a crash never leaves the watch stuck in DND. |
| `HapticsController` | `VibratorManager` compositions: sajda tick (faint ~40 ms, low amplitude), rakaa count (N × firm 160 ms, 350 ms gaps — lengthened from an original 80 ms after real on-device feedback that rakaa 1's single tap read too close to the sajda tick), final-rakaa cue. Falls back to timing-only patterns when `hasAmplitudeControl()` is false — texture difference then comes from pulse length (40 ms vs 200 ms). |
| `SessionEndDetector` | `TYPE_STEP_DETECTOR` (needs `ACTIVITY_RECOGNITION` permission): ≥4 steps after last sajda → end. Also stem-button `onKeyDown`, and state-machine timeout. |
| UI (Compose for Wear) | Screens: **Start** (rotary prayer picker, time-of-day default), **Session** (ambient-aware, touch consumed and ignored), **Summary**, **History**, **Settings**, **Onboarding/Calibration** wizard. Navigation: `SwipeDismissableNavHost`, but the Session screen blocks swipe-dismiss (Ongoing Activity is the recovery path). |
| Ambient | `AmbientLifecycleObserver` (Horologist `AmbientAware`): ambient composable = black + dim numeral; explicit invalidate on `RakaaCompleted`. |
| Tile | ProtoTiles: shows next-likely prayer, tap → starts `SessionService` + launches Session activity. |
| Ongoing Activity | Pin session to watch face while service runs. |
| Debug: `TraceRecorder` | Debug-build-only screen: records raw accel to CSV + tap-to-label ground truth; exports via `adb pull`. This ships in M1 and never in release builds. |

### Permissions manifest (complete list)

`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH` (34+), `WAKE_LOCK`, `VIBRATE`, `ACTIVITY_RECOGNITION` (step detector; also the prerequisite for the health FGS type), `ACCESS_NOTIFICATION_POLICY` (special access, settings deep-link). **No `INTERNET`, no `BODY_SENSORS`** (accelerometer needs no permission).

---

## 4. Milestones

Each milestone has an exit criterion; don't start the next until it's met.

### M0 — Scaffold (≈2 days)
Gradle multi-module setup, Hilt, CI (GitHub Actions: assemble + JVM tests + detekt/ktlint), empty screens.
**Exit:** CI green on a hello-world wear APK installed on a real watch.

### M1 — Sensor spike + trace recorder ⚠️ de-risking milestone (≈1 week)
`SensorPipeline` + `TraceRecorder` debug screen. Record real prayer sessions (multiple users, both wrists, loose/snug straps). Offline analysis (notebook or plain Kotlin script) of gravity clusters.
**Exit:** ≥15 labeled traces from ≥3 people; analysis shows sujood windows separable from ruku/qiyam/jalsa with a margin a simple matcher can exploit. **If not: stop and rethink (gyro, barometer fusion) before any further build-out.**

### M2 — Detection core (≈1–2 weeks)
`GravityEstimator`, `WindowFeatureExtractor`, `CalibrationMatcher`, `PrayerStateMachine`, golden-trace test harness (trace in → expected event list out).
**Exit:** ≥95% rakaa-count accuracy and zero false rakaas across the golden set; state-machine unit tests cover sahw/tilawah/interruption/timeout edge cases.

### M3 — Live session vertical slice (≈1 week)
`SessionService` + wake lock + DND save/set/restore + minimal Start → Session (interactive only) → Summary flow. Hardcoded calibration from M1 data.
**Exit:** a real prayed 4-rakaa session on-wrist counts correctly end-to-end; DND provably restores the pre-session filter, including after force-kill.

### M4 — In-prayer hardening (≈1 week)
Ambient mode + invalidate-on-rakaa, touch lock, swipe-dismiss block, Ongoing Activity, step-detector + button + timeout session end, haptics (all three modes, amplitude fallback).
**Exit:** full prayer with screen untouched: ambient numeral correct at every glance; session ends by walking away; haptic patterns distinguishable blind.

### M5 — Onboarding, calibration & surfaces (≈1–2 weeks)
Calibration wizard (practice sujood ×2 + practice ruku, quality checks: too noisy → "snug the strap"), DND permission deep-link flow, settings, history, tile, time-of-day prayer default.
**Exit:** factory-reset watch → onboarded → praying, with no adb and no phone.

### M6 — Beta & polish (≈2 weeks)
Battery bench (exit: ≤5% per 30-min session on Pixel Watch 2 & Galaxy Watch 5+), device matrix pass, Arabic localization + full RTL audit, TalkBack pass on non-session screens, Play listing, closed beta with real-prayer testers, golden-set expansion from beta feedback traces.
**Exit:** beta cohort reports ≥95% session accuracy without recalibration; no DND-stuck incidents.

### M7 — Sajda detection accuracy hardening ⚠️ correctness gate
Sequenced ahead of `m6-05`'s actual beta rollout by explicit decision, despite the numbering: real on-device use surfaced two confirmed false-count incidents in one day (a phantom rakaa from a double-counted final tashahhud, and a dropped sajda), both root-caused to the same mechanism — a thin, noise-sensitive cosine-similarity margin between sujood and jalsa/lean that a real wizard capture collapsed almost entirely. Shipping `m6-05`'s beta cohort into that defect would undermine the very ≥95%-accuracy exit criterion the beta exists to validate. Scope: a calibration-wizard capture-quality gate, a wizard-captured (not borrowed-default) jalsa negative example, confidence-margin sajda confirmation (not threshold-only), a data-derived sustained-hold duration, persistent per-session diagnostics, a history-screen check for rakaa-count mismatches (not just odd sajda counts), an offline threshold-tuning/hard-negative harness, and a lightweight pre-session drift check (catching watch-fit drift before a prayer, not just after). **Grew a ninth story same-day as `m7-03`'s own on-device verification**: a real, freshly-calibrated (not stale) profile still merged both sajdas of a rakaa into one confirmed hold whenever the live jalsa pause was quick/gentle enough to never register as `OTHER` — a distinct mechanism from the original two incidents, reproduced identically on two real Fajr prayers the same day. **Grew a tenth and eleventh story 2026-08-23, from `m7-09`'s first real on-device verification** (delayed a day by a stale, pre-`m7-03`/`m7-09` installed build — only caught by dex-inspecting the APK actually on the watch): the natural movement between a rakaa's own two sajdas can itself misclassify as `RUKU_LIKE`, and `m7-09`'s own new ruku-boundary invariant then discards the real sajda pair as if it were stale — worse than the incident `m7-09` fixed (`m7-10`). The same session also flagged, but did not confirm as a live bug, an untested accidental-contact risk on the on-screen manual-end zone (`m7-11`).
**Exit:** the two documented 2026-08-19 field incidents, the 2026-08-22 jalsa-merge incident, and the 2026-08-23 ruku-misclassification incident are reproduced as regression tests and pass; golden-trace suite still 100%/0-false-rakaat; a bad calibration capture is rejected at capture time, not discovered days later in a live prayer.

**Post-1.0 (from design v1.x):** taraweeh mode, seated profile, opt-in labeled-session recording → TFLite v2, prayer-times tile defaults.

---

## 5. Testing strategy

| Layer | Approach |
|---|---|
| Detection math | JVM unit tests; golden traces as regression suite (A3); property tests on the state machine (random valid posture sequences never produce negative/false counts) |
| State machine timing | Injected fake clock; edge cases: sahw, tilawah, mid-prayer pause, timeout, taraweeh sets |
| Service lifecycle | Robolectric: start/stop, DND restore on destroy and on crash-restart, wake-lock release |
| Haptics/DND on-device | Instrumented smoke tests on the device farm matrix: Pixel Watch, Galaxy Watch (one Wear 3, one Wear 4/5 device minimum) |
| End-to-end | Scripted "prayer robot" is impractical — real humans praying with a debug overlay that logs events; every beta session optionally exports a trace back into the golden set |
| Battery | Batterystats snapshots around a scripted 30-min session in CI-adjacent manual bench |

## 6. Top implementation risks

1. **Sensor batching vs. haptic timeliness (A7).** Verify per-device that 500 ms latency holds on Samsung — some OEM sensor HALs ignore requested latency. Mitigation: flush() on posture transitions.
2. **Ambient update throttling.** Some devices clamp ambient invalidations; verify the rakaa-increment redraw lands. Fallback: accept up-to-60 s staleness in ambient and rely on tilt-to-interactive.
3. **Stem-button capture.** Multifunction-button `onKeyDown` handling varies by OEM (Samsung reserves some buttons). Fallback: long-press on-screen zone that's exempt from touch lock, bottom-edge only.
4. **DND stuck-on.** Filter restore must survive process death → persist "pre-session filter" to DataStore *before* setting DND; reconcile on next app start if a session died dirty.
5. **Step-detector latency** (it can lag by seconds/batches). Acceptable — session end isn't time-critical; timeout is the backstop.
