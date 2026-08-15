# M5-01 — Practice sujood/ruku calibration wizard

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a first-time user, I want to teach the app what my sujood and ruku look like with two quick practice motions, so that detection is accurate to my body and my watch from the very first real prayer.

## Acceptance criteria
- [ ] Wizard screen: guided "do one practice sujood" → records a calibration sample → repeat once more (two samples for a stable centroid, per `DESIGN-WEAROS.md` §1)
- [ ] Guided "now do a practice ruku" → recorded as the negative example used by `CalibrationMatcher` (M2-03)
- [ ] Quality check: if practice-sujood samples show excessive noise/variance, prompt "try snugging your strap" and allow retry (per `PLAN.md` §4 M5 exit criterion and §6 risk 2)
- [ ] Calibration profile (sujood centroid, ruku centroid, variance envelope) persisted via `core-data` `CalibrationProto` (per `PLAN.md` §3 core-data)
- [ ] Wizard is re-runnable later from Settings (for re-calibration after a strap change, etc.)

## Technical notes
Reference: `DESIGN-WEAROS.md` §1 "Onboarding & calibration" (design doc for the phone app — the wrist calibration flow described in `DESIGN-WEAROS.md` §1 is the direct analog), `PLAN.md` §4 M5.

## Dependencies
Blocked by: m2-03-calibration-matcher.md, m0-03-navigation-shell.md
