# M6-07 — Left-wrist calibration fix

**Epic:** M6 — Beta & polish

## Story
As a worshipper who wears the watch on their left wrist, I want the app to actually detect my sajdas, so that the app works regardless of which wrist it's worn on, not just the one it happened to be calibrated on.

## Background
Confirmed with real data, not just a theoretical risk: running the production pipeline against a real LEFT-wrist trace (`20260815_210549_998`, see `core-detection/src/test/resources/traces/MANIFEST.md`) against the current (RIGHT-wrist-derived) `CalibrationProfile` detected **zero sajdas across the entire prayer**. Sujood similarity briefly touches 0.92–0.97 at two points but never sustains the 0.8s hold needed to confirm — the current centroids simply don't transfer to the left wrist. Found during `m2-03`'s lean-negative-example investigation; see that story's addendum.

## Acceptance criteria
- [ ] Root cause narrowed with real data: is a simple wrist-relative axis transform (e.g. mirroring) sufficient to make one calibration profile work for both wrists, or does correct detection require separately-captured LEFT-wrist reference postures? Decided from evidence, not assumed either way.
- [ ] Fix implemented in `core-detection` (module boundaries per `PLAN.md` §2 still apply — no Android types, no hardcoded per-user data)
- [ ] Verified against the existing committed LEFT-wrist trace (now correctly detects its true rakaat/sajda count) *and* at least one independent LEFT-wrist trace, ideally from a different person — avoids overfitting to the single trace this bug was found from, matching this project's established validation pattern (see `m2-03`'s jalsa/lean fixes)
- [ ] New/updated golden-trace test case(s) (`m2-05`'s harness) cover LEFT-wrist detection permanently
- [ ] Existing RIGHT-wrist golden set still passes unchanged — this must not trade one wrist's accuracy for the other's

## Technical notes
Reference: `PLAN.md` §1 A4 (`PostureClassifier`), `core-detection/src/test/resources/traces/MANIFEST.md`'s LEFT-wrist finding, `m2-03`'s story addendum (2026-08-16).

## Dependencies
Blocked by: m1-03-collect-labeled-traces.md (need at least one more independent LEFT-wrist trace — ideally from a second person, per `m1-03`'s own outstanding "both wrists" / "≥3 people" gaps), m6-06-golden-set-expansion.md (beta traces are the realistic source of that additional LEFT-wrist diversity)
