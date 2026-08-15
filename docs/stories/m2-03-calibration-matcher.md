# M2-03 — PostureClassifier v1 (calibration matcher)

**Epic:** M2 — Detection core

## Story
As a worshipper, I want the app to recognize *my* sujood specifically (not a generic universal posture), so that differences in wrist, crown orientation, and strap fit don't degrade accuracy — with zero training data required up front.

## Acceptance criteria
- [ ] `PostureClassifier` interface defined in `core-detection` (per A4 in `PLAN.md`): `(features) → Posture{SUJOOD, RUKU_LIKE, OTHER} + confidence`
- [ ] `CalibrationMatcher` implementation: cosine similarity to a user-recorded sujood centroid + stillness threshold + ruku negative-example check
- [ ] Accepts a calibration profile (sujood centroid, ruku centroid, variance envelope) as input — no hardcoded per-user data
- [ ] Unit tests: given a calibration profile and a feature window, correctly classifies windows from held-out M1 traces

## Technical notes
Reference: `PLAN.md` §1 A4, §3 `PostureClassifier` / `CalibrationMatcher`. TFLite v2 (`TflitePostureModel`) is explicitly out of scope — post-1.0, per `DESIGN-WEAROS.md` §5.

## Dependencies
Blocked by: m2-02-window-feature-extractor.md
