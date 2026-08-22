# M7-07 — Offline detection tuning/sweep harness + hard-negative traces

**Epic:** M7 — Sajda detection accuracy hardening

## Story
As a developer tuning detection thresholds, I want an offline sweep tool that replays the golden trace set across a grid of threshold/margin/hold-duration values and reports precision/recall, so that future threshold changes are chosen by measurement instead of one-off manual checks.

## Acceptance criteria
- [ ] A script/tool (plain Kotlin or a JVM test harness — not shipped in the app) replays all committed golden traces through the real `GravityEstimator → WindowFeatureExtractor → CalibrationMatcher → PrayerStateMachine` pipeline across a parameterized grid of `MATCH_THRESHOLD` / confirmation margin (`m7-03`) / sustained-hold duration (`m7-04`)
- [ ] Reports per-configuration accuracy and false-positive/false-negative counts
- [ ] Used to justify the specific constants chosen in `m7-03`/`m7-04`, rather than the reverse
- [ ] Hard-negative traces added to the golden/held-out set: everyday non-prayer wrist motions plausibly confusable with sujood (tying shoes, bending to pick something off the floor, wudu) — today's suite only measures false positives *within* a prayer, never against ordinary daily motion around it
- [ ] Documented as internal tooling, not user-facing

## Technical notes
Reference: `m1-03`'s still-open diverse-data gap and `m6-06`'s beta-trace expansion mechanism — this is the internal tooling that makes both of those more than manual spot-checks once more data exists.

## Dependencies
Blocked by: m2-05-golden-trace-harness.md. Loosely coordinate with `m6-06` — shares the same trace corpus as it grows.
