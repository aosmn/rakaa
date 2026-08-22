# M7-04 — Re-derive the sustained-sujood hold duration from real data

**Epic:** M7 — Sajda detection accuracy hardening

## Story
As a developer, I want the sustained-sujood hold duration re-derived from real measured sajda durations rather than kept at its original placeholder value, so that brief transitional postures have less opportunity to accidentally clear the confirmation bar.

## Acceptance criteria
- [ ] A throwaway analysis script (or a proper JVM test) measures the shortest real confirmed-sajda hold duration across all committed golden traces
- [ ] `PrayerStateMachine.DEFAULT_SUSTAINED_SUJOOD_NANOS` (currently 800ms) reviewed against that measurement — raised if the data supports it with real margin, left unchanged with a documented reason if not
- [ ] Golden-trace suite (`m2-05`) re-run and still green after any change
- [ ] Regression test added asserting the specific field-observed false-hold pattern is rejected, if reconstructable from the pulled field data

## Technical notes
Current value: `DEFAULT_SUSTAINED_SUJOOD_NANOS = 800_000_000L` (`PrayerStateMachine.kt`). This is a companion fix to `m7-03`'s margin work — both target the same class of failure (a brief, transitional, borderline-similarity posture getting confirmed), from two different angles: how confident the match must be, and how long it must hold.

## Dependencies
Blocked by: m2-04-prayer-state-machine.md
