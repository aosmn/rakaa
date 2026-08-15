# M2-03 — PostureClassifier v1 (calibration matcher)

**Epic:** M2 — Detection core

## Story
As a worshipper, I want the app to recognize *my* sujood specifically (not a generic universal posture), so that differences in wrist, crown orientation, and strap fit don't degrade accuracy — with zero training data required up front.

## Acceptance criteria
- [x] `PostureClassifier` interface defined in `core-detection` (per A4 in `PLAN.md`): `(features) → Posture{SUJOOD, RUKU_LIKE, OTHER} + confidence`
- [x] `CalibrationMatcher` implementation: cosine similarity to a user-recorded sujood centroid + stillness threshold + ruku negative-example check
- [x] Accepts a calibration profile (sujood centroid, ruku centroid, variance envelope) as input — no hardcoded per-user data
- [x] Unit tests: given a calibration profile and a feature window, correctly classifies windows from held-out M1 traces

## Implementation notes (2026-08-15)

Same explicit-exception territory as `m2-01`/`m2-02`, plus one more: the user explicitly chose (over two safer alternatives) to build this now against the only data collected so far — 3 traces from **one person, one wrist (right), one snug strap fit**. That is a real overfitting risk, not a hidden one:

- **Design**: `Posture`/`PostureClassification`/`PostureClassifier` (a `fun interface`) live in `Posture.kt`, matching A4's `(features) → Posture + confidence` shape so a future `TflitePostureModel` (post-1.0, out of scope here) can swap in behind the same interface. `CalibrationMatcher` classifies via cosine similarity of the window's mean gravity vector against `CalibrationProfile.sujoodCentroid`/`rukuCentroid`, gated by a stillness check (`variance >= stillnessVarianceThreshold` → `OTHER` immediately, no similarity math needed). Ruku is checked as a **negative example**: if ruku similarity clears the match threshold and is >= sujood similarity, the window is `RUKU_LIKE` even when sujood similarity also clears the threshold — prevents a ruku-adjacent orientation from ever reading as a counted sajda.
- **Thresholds**: `MATCH_THRESHOLD = 0.85`, `stillnessVarianceThreshold = 0.01`, both calibrated against real held-out cross-trace numbers, not picked to force a pass: a profile built from Dhuhr (`20260815_172442_977`) classifying held-out windows from a separate Asr trace (`20260815_171939_352`) scored sajda↔sujood-centroid ~0.98 (vs ~0.45-0.48 to ruku), ruku↔ruku-centroid ~0.98 (vs ~0.28-0.36 to sujood), and qiyam well below both thresholds (~0.46/0.16) — a clean separation. All window boundaries and similarity numbers were verified by hand with a throwaway script before being encoded as test assertions.
- **Known, accepted limitation — not glossed over**: this calibration is tuned on a single person, one wrist, one strap fit. It is not expected to generalize to a different wrist, a loose strap, or another person's motion signature yet. Re-tuning against a diverse dataset (≥3 people, both wrists, a loose-strap trace, a ruku-heavy prayer, a sahw/extra-sajda example) is `m1-03`'s outstanding work; `MATCH_THRESHOLD`/`stillnessVarianceThreshold` should be revisited then, not treated as final.
- **Testing**: `CalibrationMatcherTest` covers the 4 synthetic cases the AC calls for (sujood match, ruku match, neither-match-while-still, moving-so-always-`OTHER`) plus the ruku-negative-example rule specifically — the 5th test's window was a deliberately-computed 40%/60% sujood/ruku blend, verified by hand (sim_sujood≈0.74, sim_ruku≈0.89) after an earlier draft's blend accidentally favored sujood, which would have proven nothing. `CalibrationMatcherRealTraceTest` is the AC's "held-out M1 traces" requirement: it composes the real `GravityEstimator` → `WindowFeatureExtractor` pipeline (no re-derived math) to build a profile from one trace and classify windows from a genuinely different one.

## Addendum (2026-08-15): jalsa negative example added

While building `m2-05`'s golden-trace harness, running the full pipeline
over the *entire* duration of all 3 real traces (not just the isolated
windows above) found the pipeline over-counting known 4-rakaat prayers
as 4-5 rakaat with 9-10 sajdas (full root-cause writeup in `m2-04`'s
story notes). Root cause: jalsa's wrist orientation sits close enough to
sujood's for this wrist/strap that some jalsa windows clear the 0.85
sujood match threshold, making `SUJOOD` flicker on and off mid-jalsa.

**Fix**: `CalibrationProfile` gained a third reference point,
`jalsaCentroid`, and `CalibrationMatcher` checks it as a **second
negative example**, exactly parallel to the existing ruku check — a
window that's more jalsa-like than sujood-like is never classified as
`SUJOOD` (it falls through to `OTHER`; jalsa itself never becomes a
positive `Posture` value, keeping the enum at the 3 values A4
specifies). A debounce/timing-based fix was tried first (see `m2-04`'s
notes) and rejected via a parameter sweep — this was a real orientation
ambiguity, not a timing one.

The jalsa reference window (Dhuhr `t=154.0-155.0s`, between rakaa-3's
sajda pair at 151.0s/156.0s) was hand-identified from real
`WindowFeatureExtractor` output: it's genuinely still (variance
0.0004-0.0095) with sujood-similarity 0.85-0.92 — measurably below a
real sajda's ~0.98, i.e. a real, distinguishable orientation, not noise.

Validated with a full-pipeline test (`CalibrationMatcherRealTraceTest`'s
`` `the full pipeline correctly counts all 3 real traces as 4-rakaa
prayers` `` case) that runs every real window of all 3 committed traces
through the complete `GravityEstimator → WindowFeatureExtractor →
CalibrationMatcher → PrayerStateMachine` chain: Dhuhr and Asr #1 now
land exactly on the true 4 rakaat / 8 sajdas; Asr #2 lands on the
correct 4 rakaat with one known-benign trailing extra sajda (occurs
*after* the 4th `RakaaCompleted`, doesn't affect the rakaa count — the
same kind of unpaired extra the state machine already tolerates by
design for sahw/tilawah).

This is a targeted regression proof for this fix, not `m2-05`'s formal
golden-trace harness (per-trace JVM test cases wired into CI, accuracy
% reporting) — that remains separate, not-yet-started work. It also
doesn't touch the single-person/single-wrist/single-strap limitation
above; the jalsa centroid inherits that same known risk.

## Technical notes
Reference: `PLAN.md` §1 A4, §3 `PostureClassifier` / `CalibrationMatcher`. TFLite v2 (`TflitePostureModel`) is explicitly out of scope — post-1.0, per `DESIGN-WEAROS.md` §5.

## Dependencies
Blocked by: m2-02-window-feature-extractor.md
