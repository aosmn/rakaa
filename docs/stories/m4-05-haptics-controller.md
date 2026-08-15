# M4-05 — Sajda tick, rakaa count, final-rakaa cue

**Epic:** M4 — In-prayer hardening

## Story
As a worshipper, I want optional, silent vibration patterns that tell me my rakaa count (or resolve first-vs-second-sajda doubt) without looking at the screen, so that I have a second, fully private channel to resolve doubt during prayer.

## Acceptance criteria
- [ ] `HapticsController` using `VibratorManager` compositions, three independent opt-in modes (all off by default):
  - **Rakaa count:** on `RakaaCompleted(n)`, play N taps (~80 ms pulse, ~350 ms gap), timed to fire during the rise from the second sajda, capped at the prayer's expected max (4 for fard; within-set count of 1–2 for taraweeh, cumulative left to the numeral)
  - **Final-rakaa cue:** single tap at the start of the last expected rakaa only — mutually exclusive with the rakaa-count mode in settings (both counting the same event differently would be confusing)
  - **Sajda tick:** on the *first* sajda of a rakaa (fired during the jalsa), one faint/short tap (~40 ms, low amplitude) — independent toggle, separate from the two rakaa-level modes
- [ ] Sajda tick and rakaa-count taps are texturally distinguishable (amplitude and/or duration), not just by count, per `DESIGN-WEAROS.md` §2 — verify on a device without `hasAmplitudeControl()` that pulse-length alone still distinguishes them
- [ ] Rakaa-count and final-rakaa-cue modes disabled entirely in "open" mode (no expected count to cue against)
- [ ] All three toggles live in Settings (full settings screen is m5-03 — this story just needs the controller and its inputs to exist)

## Technical notes
Reference: `DESIGN-WEAROS.md` §2 "Feedback" (full spec of all three modes and their rationale), `PLAN.md` §3 `HapticsController`, §1 A7 (haptics-on sessions need ≤500 ms sensor batching latency so taps land on time).

## Dependencies
Blocked by: m4-01-ambient-mode.md
