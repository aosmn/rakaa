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

## Technical notes
Reference: `PLAN.md` §1 A4, §3 `PostureClassifier` / `CalibrationMatcher`. TFLite v2 (`TflitePostureModel`) is explicitly out of scope — post-1.0, per `DESIGN-WEAROS.md` §5.

## Dependencies
Blocked by: m2-02-window-feature-extractor.md
