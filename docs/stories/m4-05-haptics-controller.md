# M4-05 — Sajda tick, rakaa count, final-rakaa cue

**Epic:** M4 — In-prayer hardening

## Story
As a worshipper, I want optional, silent vibration patterns that tell me my rakaa count (or resolve first-vs-second-sajda doubt) without looking at the screen, so that I have a second, fully private channel to resolve doubt during prayer.

## Acceptance criteria
- [x] `HapticsController`, three independent opt-in modes (all off by default):
  - **Rakaa count:** on `RakaaCompleted(n)`, play N taps (~80 ms pulse, ~350 ms gap), timed to fire during the rise from the second sajda (approximated — see notes), capped at the prayer's expected max (4 for fard; taraweeh not in scope yet, `PrayerType.TARAWEEH.expectedRakaat` is `null` and behaves like open mode until a future story)
  - **Final-rakaa cue:** single tap at the start of the last expected rakaa only — mutually exclusive with the rakaa-count mode by construction (`RakaaFeedbackMode`, a sealed choice, not two independent booleans)
  - **Sajda tick:** on the *first* sajda of a rakaa (fired during the jalsa, no delay), one faint/short tap (~40 ms, low amplitude) — independent toggle
- [x] Sajda tick and rakaa-count taps are texturally distinguishable (amplitude and/or duration), not just by count — unit tested directly for both the amplitude-control and no-amplitude-control cases (real device without `hasAmplitudeControl()` not available to verify physically, see notes)
- [x] Rakaa-count and final-rakaa-cue modes disabled entirely in "open" mode (no expected count to cue against)
- [x] All three toggles' inputs (`HapticsSettings`) exist and are wired into `HapticsController`; the Settings screen itself is `m5-03` — not built here, exactly as scoped

## Implementation notes (2026-08-16)

- **Not `VibratorManager`**: `PLAN.md` §3 names it, but that API needs API 31+ and this project's `minSdk` is 30. A watch has exactly one vibrator, so the plain `Vibrator` service (available since API 1, has everything needed: `hasAmplitudeControl()`, `VibrationEffect.createWaveform`) is used directly instead — no SDK-gated branch needed, and no capability lost for a single-actuator device.
- **`VibrationEffect.createWaveform`, not the newer composition-primitives API**: `PLAN.md`'s own fallback description ("texture difference then comes from pulse length") is written in terms of raw timing/amplitude, which is exactly what `createWaveform(timings, amplitudes, repeat)` gives directly — composition primitives have their own baked-in intensity semantics and would've needed extra device-capability checks (`arePrimitivesSupported`) this design doesn't call for.
- **`RakaaFeedbackMode`**: a sealed interface (`Off`/`Count`/`FinalCue`), not two independent booleans — makes the "mutually exclusive" requirement true by construction, the invalid "both on" state isn't representable at all. Mirrors this project's existing preference for illegal-states-unrepresentable modeling (e.g. `Posture`'s fixed enum in `core-detection`).
- **Anomalous rakaa counts**: if `RakaaCompleted.rakaaCount` ever exceeds the prayer's expected total (possible from a known-benign trailing extra sajda pairing, documented in `m2-03`'s addendum), the controller stays silent rather than replaying a real rakaa's own pattern under a false number — a duplicate pattern would be actively misleading, not just extra.
- **"Timed to fire during the rise"**: the pipeline has no distinct "posture left sujood" event to synchronize against — `RakaaCompleted` fires the instant the 0.8s sustained-hold threshold crosses, typically while still prostrate, not upon standing. Approximated with a fixed `riseDelayMillis` (1500ms default) before playing the rakaa-count/final-cue pattern — a deliberate, undocumented-exact-value heuristic, not a motion-synced trigger. **Known limitation, not glossed over**: not validated against real rising-motion timing on a device; the actual right delay (if any single fixed value is even right for everyone) is unknown. The sajda tick has no such delay — it's meant to land during the jalsa itself, while still seated, so it fires the instant the event arrives.
- **Wiring**: `SessionService` constructs `HapticsController` fresh per session (mirroring `DetectionPipeline`'s own per-session construction) with a hardcoded, all-off `defaultHapticsSettings` — the same interim-scaffolding pattern `defaultCalibrationProfile` already established pending `m5-01`. `onEvent` is called from the same `collect` callback already forwarding events to `SessionRepository`.
- **`HAPTICS_LATENCY_US` (A7)**: still hardcoded to `SensorPipeline.UNBATCHED` unconditionally — correct today since haptics default off, but genuinely dynamic latency selection (switch to ≤500ms only when a haptic mode is actually enabled) needs live settings to key off, which is `m5-03`'s job, not wired here.
- **Testing**: `HapticsControllerTest` (11 cases, zero Android/Robolectric dependency, `FakeVibratorAccess` recording exact calls) covers all three modes, the amplitude-control/no-amplitude-control duration fallback, open-mode suppression, the anomalous-count guard, and that the rise-delay modes genuinely don't fire before their delay elapses (asserted before `advanceUntilIdle()`, not just after). `RealVibratorAccess` itself is untested directly — thin Android system-service glue, matching the exact bar `RealInterruptionFilterAccess` (`m3-02`) is already held to.
- **Not verified on-device**: the actual felt texture/timing of these patterns — including the specific ask in AC2 to verify on a real device without `hasAmplitudeControl()` — needs a physical watch and, ideally, a device that genuinely lacks amplitude control to test the true fallback path (this project's one test device has it). Flagged, not faked.

## Technical notes
Reference: `DESIGN-WEAROS.md` §2 "Feedback" (full spec of all three modes and their rationale), `PLAN.md` §3 `HapticsController`, §1 A7 (haptics-on sessions need ≤500 ms sensor batching latency so taps land on time).

## Dependencies
Blocked by: m4-01-ambient-mode.md
