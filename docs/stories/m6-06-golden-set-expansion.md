# M6-06 — Expand golden set from beta traces

**Epic:** M6 — Beta & polish

## Story
As a developer, I want beta testers' real sessions (with their consent) folded into the golden-trace regression suite, so that the test suite reflects the diversity of real users, not just the original M1 tracing group.

## Acceptance criteria
- [ ] Opt-in mechanism for beta testers to contribute a session trace + corrected label (e.g., confirming or correcting the count after the fact) back to the project
- [ ] New traces reviewed and added to `core-detection/src/test/resources/traces/`, following the same format as M1-03
- [ ] Golden-trace suite (M2-05) re-run against the expanded set; any newly-surfaced failures triaged and fixed before 1.0
- [ ] This mechanism is explicitly framed as beta-only data collection, distinct from the general opt-in labeled-session recording feature planned post-1.0 for the TFLite v2 classifier (per `DESIGN-WEAROS.md` §5) — this story does not build that general feature, only the beta-specific contribution path

## Technical notes
Reference: `PLAN.md` §4 M6 exit list "golden-set expansion from beta feedback traces", §1 A3.

## Dependencies
Blocked by: m6-05-play-beta-rollout.md
