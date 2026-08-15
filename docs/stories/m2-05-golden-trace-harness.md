# M2-05 — Golden-trace regression test harness

**Epic:** M2 — Detection core

## Story
As a developer, I want every labeled prayer trace to become a permanent automated test, so that future changes to the detection pipeline can never silently regress accuracy on real, previously-working sessions.

## Acceptance criteria
- [ ] Test harness loads a trace CSV + label file, runs it through the full pipeline (`GravityEstimator` → `WindowFeatureExtractor` → `CalibrationMatcher` → `PrayerStateMachine`), and asserts the emitted event list matches expected labels
- [ ] All M1-03 traces registered as individual JVM test cases (not one giant loop with one pass/fail) — a regression in one trace should not obscure the others
- [ ] CI (m0-02) fails the build if any golden trace regresses
- [ ] Measured accuracy across the golden set reported (e.g., in test output or a small summary), tied to the ≥95% target in `PLAN.md` §4 M2 exit criterion

## Status (2026-08-15): unblocked — false-rakaa finding fixed, harness not yet built

Started per the epic's explicit ahead-of-schedule decision (see `README.md`'s
M2 preamble). Running the real pipeline over the *full* duration of all 3
committed traces (rather than just isolated windows) surfaced a genuine
false-rakaa problem: known 4-rakaat prayers were being detected as
4-5 rakaat with 9-10 sajdas instead of 8, due to `CalibrationMatcher`
misclassifying some jalsa windows as `SUJOOD`. Full root-cause writeup,
a rejected debounce fix (parameter-swept, not just tried once), and the
fix that was ultimately taken (a jalsa negative example in
`CalibrationMatcher`, not a `PrayerStateMachine` change) are in
`m2-03`'s and `m2-04`'s story notes, not duplicated here.

The fix is validated end-to-end on real data — all 3 traces now produce
correct or explainable-and-benign event counts (see `m2-03`'s addendum)
— via a targeted regression test in `CalibrationMatcherRealTraceTest`,
**not** this story's actual deliverable. This story's acceptance criteria
(per-trace JVM test cases wired into CI, formal accuracy % reporting)
remain entirely unstarted; the finding that paused this story is
resolved, but the harness itself still needs to be built.

## Technical notes
Reference: `PLAN.md` §1 A3 ("golden-trace regression testing is the primary quality gate"), §4 M2 exit criterion.

## Dependencies
Blocked by: m2-04-prayer-state-machine.md (complete, no longer a blocker)
