# M2-05 — Golden-trace regression test harness

**Epic:** M2 — Detection core

## Story
As a developer, I want every labeled prayer trace to become a permanent automated test, so that future changes to the detection pipeline can never silently regress accuracy on real, previously-working sessions.

## Acceptance criteria
- [ ] Test harness loads a trace CSV + label file, runs it through the full pipeline (`GravityEstimator` → `WindowFeatureExtractor` → `CalibrationMatcher` → `PrayerStateMachine`), and asserts the emitted event list matches expected labels
- [ ] All M1-03 traces registered as individual JVM test cases (not one giant loop with one pass/fail) — a regression in one trace should not obscure the others
- [ ] CI (m0-02) fails the build if any golden trace regresses
- [ ] Measured accuracy across the golden set reported (e.g., in test output or a small summary), tied to the ≥95% target in `PLAN.md` §4 M2 exit criterion

## Status (2026-08-15): blocked, not on a missing dependency — on a real accuracy finding

Started per the epic's explicit ahead-of-schedule decision (see `README.md`'s
M2 preamble). Running the real pipeline over the *full* duration of all 3
committed traces (rather than just isolated windows) surfaced a genuine
false-rakaa problem: known 4-rakaat prayers are being detected as
4-5 rakaat with 9-10 sajdas instead of 8, due to a `PrayerStateMachine`
pairing-logic interaction with `CalibrationMatcher` noise near jalsa —
full root-cause writeup, a rejected debounce fix (parameter-swept, not
just tried once), and a recommended direction are in `m2-04`'s story
notes, not duplicated here.

This story is paused here **by explicit user decision** rather than
proceeding to build the harness against either (a) labels generated from
the pipeline's own current output — which would bake a known false-rakaa
bug into a permanent "golden" regression suite, defeating A3's purpose —
or (b) labels reflecting true prayer structure, which would currently
fail all 3 traces without a fix in hand. Resuming this story requires
first deciding how to address `m2-04`'s follow-up (ruku-anchored pairing
redesign is the current recommendation) — not just re-running with the
existing state machine.

## Technical notes
Reference: `PLAN.md` §1 A3 ("golden-trace regression testing is the primary quality gate"), §4 M2 exit criterion.

## Dependencies
Blocked by: m2-04-prayer-state-machine.md (story complete; blocked here on the follow-up documented in its notes, not on missing work)
