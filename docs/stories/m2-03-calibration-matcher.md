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

## Addendum (2026-08-16): lean negative example added, from a real user-reported symptom

The user, running the app for real prayers on-device (post-`m3-03`), reported
sajda counts occasionally coming in one over the true count — "prayers with 9
detected sajdas" on a 4-rakaat (8-sajda) prayer — and independently, correctly
guessed the mechanism: "after the middle tashahhud, often people would lean
forward to get up." They then recorded 8 new real traces specifically to
investigate this (see `MANIFEST.md`), including the first-ever LEFT-wrist and
LOOSE-strap data.

Running the fixed (jalsa-aware) pipeline over the 3 new traces with a middle
tashahhud — the only structural opportunity for this bug, since a 2-rakaat
prayer has none — reproduced it in 2 of 3 opportunities:

| Trace | Result |
|---|---|
| Maghrib 1 (`20260815_211142_643`, RIGHT/LOOSE) | False `SUJOOD` held 153.5s–154.5s, between rakaa 2's completion (134.5s) and rakaa 3's real ruku (188.5s) — confirmed as a sajda. 7 sajdas detected vs. 6 true. |
| Maghrib 2 (`20260815_211627_002`, RIGHT/LOOSE) | Same pattern: false hold at 127.0s–128.0s, between rakaa 2 (103s) and rakaa 3's ruku (160.5s). 7 vs. 6 true. |
| Isha (`20260815_212420_450`, RIGHT/LOOSE) | The same transient dip appears (181.5s–182s, 183.5s–184s) but each instance lasts only one 0.5s window — never reaches the 0.8s sustained-hold threshold, so it's correctly rejected. 8 vs. 8 true — no bug this time. |

**Root cause**: the lean-forward motion while rising from the middle
tashahhud sits *between* ruku and sujood orientation — during the false
holds, sujood similarity is 0.86–0.91 (clears `MATCH_THRESHOLD`, but well
below a real sajda's usual 0.97–0.99) while ruku similarity is
simultaneously elevated to 0.63–0.76 (vs. a real sajda's usual <0.4). It
isn't ruku-dominant, so the existing ruku negative example doesn't catch
it; it isn't jalsa-like either (jalsa similarity is actually *depressed*
during the lean, 0.53–0.64) so the jalsa fix above doesn't catch it either
— a third, genuinely distinct false-positive source.

**Why "counts are correct" but sajda count is inflated**: once the false
sajda is confirmed, it consumes the "sajda 1 of the pair" slot. The
rakaa's real first sajda then gets counted as "sajda 2," completing the
rakaa one sajda early — but since a real sajda actually did happen right
after, the rakaa arithmetic still lands on the true total. The rakaa's
real *second* sajda is then orphaned as an uncounted "sajda 1" of a
phantom next pair. Net effect: rakaa count stays right, sajda count is
off by exactly one per affected transition.

**Fix**: `CalibrationProfile` gained a fourth reference point,
`leanCentroid`, and `CalibrationMatcher` checks it as a **third negative
example**, exactly parallel to the ruku and jalsa checks — a window
that's more lean-like than sujood-like is never classified as `SUJOOD`.
Derived from the confirmed false-lean window in Maghrib 1
(`t=153.5-155.0s`) and **held out cross-trace against Maghrib 2's
independent false-lean window** (`t=127.0-129.0s`): every individual
0.5s window in *both* false-lean runs is lean-dominant after the fix
(lean similarity 0.94–0.99 vs. sujood similarity 0.85–0.92), while the
real sujood windows in the original Dhuhr calibration trace stay solidly
sujood-dominant (sujood 0.98–0.99 vs. lean 0.86–0.92) — clean separation,
verified by hand per-window, not just on the combined average.

Re-ran the full pipeline over all 3 new middle-tashahhud traces after the
fix: Maghrib 1, Maghrib 2, and Isha all now land exactly on their true
rakaat/sajda counts (3/6, 3/6, 4/8) with no false or missing events. All 3
are now committed as golden traces (`GoldenTraceTest`), so this fix has a
permanent regression guard — the two Maghrib traces are the exact ones
the centroid was derived from and validated against.

This inherits the same single-person/single-wrist/single-strap-family
limitation as the sujood/ruku/jalsa centroids (the lean data happens to
come from a LOOSE strap trace, not SNUG — untested whether that's
incidental or the strap difference did the traces' original job of
surfacing this at all). Re-tuning against a fully diverse dataset is
still `m1-03`'s outstanding work.

## Technical notes
Reference: `PLAN.md` §1 A4, §3 `PostureClassifier` / `CalibrationMatcher`. TFLite v2 (`TflitePostureModel`) is explicitly out of scope — post-1.0, per `DESIGN-WEAROS.md` §5.

## Dependencies
Blocked by: m2-02-window-feature-extractor.md
