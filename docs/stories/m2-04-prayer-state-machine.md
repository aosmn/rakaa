# M2-04 — Rakaa/sajda state machine

**Epic:** M2 — Detection core

## Story
As a worshipper, I want the app to correctly turn a stream of posture detections into rakaa and sajda counts — including edge cases like sujood as-sahw or a missed prayer moment — so that the count I see is trustworthy.

## Acceptance criteria
- [ ] `PrayerStateMachine` in `core-detection`, takes injected `Clock` (no wall-clock dependency, per `PLAN.md` §3)
- [ ] Timing rules implemented: ≥0.8 s sustained sujood to register, ≥0.5 s jalsa gap between paired sajdas
- [ ] Two sajdas → `RakaaCompleted(n)` event; each individual sajda → `SajdaDetected(ordinalInRakaa)` event
- [ ] Extra sajdas (sahw, tilawah) increment raw sajda count without being treated as errors or "corrected"
- [ ] Expected-count model per prayer (Fajr 2 / Dhuhr 4 / etc.) and "open" mode
- [ ] Taraweeh set logic (sets of 2, cumulative count) — stub interface acceptable if full taraweeh mode is post-1.0, per `DESIGN-WEAROS.md` §5
- [ ] Inactivity timeout event after N minutes with no posture events
- [ ] Unit tests with fake clock covering: normal 2/4-rakaa prayer, sahw, tilawah, mid-prayer pause, timeout — per `PLAN.md` §5 testing strategy

## Technical notes
Reference: `PLAN.md` §3 `PrayerStateMachine`, §5 testing strategy row "State machine timing". This is the single most safety-critical component in the app — a wrong count directly contradicts the product's purpose.

## Dependencies
Blocked by: m2-03-calibration-matcher.md
