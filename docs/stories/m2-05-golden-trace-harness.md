# M2-05 — Golden-trace regression test harness

**Epic:** M2 — Detection core

## Story
As a developer, I want every labeled prayer trace to become a permanent automated test, so that future changes to the detection pipeline can never silently regress accuracy on real, previously-working sessions.

## Acceptance criteria
- [ ] Test harness loads a trace CSV + label file, runs it through the full pipeline (`GravityEstimator` → `WindowFeatureExtractor` → `CalibrationMatcher` → `PrayerStateMachine`), and asserts the emitted event list matches expected labels
- [ ] All M1-03 traces registered as individual JVM test cases (not one giant loop with one pass/fail) — a regression in one trace should not obscure the others
- [ ] CI (m0-02) fails the build if any golden trace regresses
- [ ] Measured accuracy across the golden set reported (e.g., in test output or a small summary), tied to the ≥95% target in `PLAN.md` §4 M2 exit criterion

## Technical notes
Reference: `PLAN.md` §1 A3 ("golden-trace regression testing is the primary quality gate"), §4 M2 exit criterion.

## Dependencies
Blocked by: m2-04-prayer-state-machine.md
