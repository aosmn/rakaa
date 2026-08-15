# M2-02 — Windowed feature extraction

**Epic:** M2 — Detection core

## Story
As a developer, I want gravity-vector data reduced to per-window features (mean orientation, motion variance), so that the classifier operates on a small, stable feature set instead of raw per-sample noise.

## Acceptance criteria
- [ ] `WindowFeatureExtractor` in `core-detection`: 0.5 s hop windows, outputs mean gravity vector + motion variance ("stillness") per window
- [ ] Unit tests: known-still windows produce low variance; known-moving windows produce high variance
- [ ] Verified against M1 traces: sujood windows show the low-variance signature expected from the M1-04 analysis

## Technical notes
Reference: `PLAN.md` §3 pipeline diagram — sits between `GravityEstimator` and `PostureClassifier`.

## Dependencies
Blocked by: m2-01-gravity-estimator.md
