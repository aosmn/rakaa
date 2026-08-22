# M7-03 — Confidence-margin sajda confirmation

**Epic:** M7 — Sajda detection accuracy hardening

## Story
As a worshipper, I want a sajda to require clearly beating the nearest confusable posture, not just clearing a fixed threshold, so that a thin margin between sujood and jalsa/lean/ruku can't flip a real posture into a false confirmation (or vice versa) on ordinary sensor jitter.

## Acceptance criteria
- [ ] `CalibrationMatcher` requires the winning sujood similarity to exceed the best of the ruku/jalsa/lean similarities by a defined minimum margin — in addition to the existing `MATCH_THRESHOLD` gate, not instead of it
- [ ] Margin value derived from real data, not guessed: sweep against the golden trace set to find a margin that keeps 100% accuracy / 0 false rakaat on the existing 12 traces while rejecting the confirmed-bad field capture documented in `m7-01` (0.9958 sujood-vs-jalsa similarity against 0.9150 sujood-vs-sujood)
- [ ] Golden-trace suite (`m2-05`) re-run and still green after the change
- [ ] Unit tests: a window just past `MATCH_THRESHOLD` but within-margin of a negative example is rejected (`OTHER`, not `SUJOOD`)
- [ ] Documented as a tunable constant, same footing as `MATCH_THRESHOLD` and `stillnessVarianceThreshold` — carries the same explicit "single person/wrist/strap" caveat already on record for those, not treated as final

## Technical notes
Reference: `CalibrationMatcher.kt`'s `MATCH_THRESHOLD = 0.85` and `m2-03`'s own cross-trace validation numbers — real sajdas measured at 0.97–0.99 similarity, the confirmed tashahhud-lean false positives at 0.85–0.92. The separating margin already exists in the measured data; this story encodes it in the algorithm instead of relying on a single absolute threshold that a thin real-world margin (see `m7-01`) can collapse past.

## Dependencies
Blocked by: m2-03-calibration-matcher.md. Should land after `m7-01`/`m7-02` so the margin is tuned against a world where capture-time quality gating and a personalized jalsa centroid already exist — tuning against garbage-in calibration data would just re-hide the same problem.
