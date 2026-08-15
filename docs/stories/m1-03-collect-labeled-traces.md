# M1-03 — Recruit testers, collect ≥15 labeled traces

**Epic:** M1 — Sensor spike & trace recorder ⚠️ go/no-go gate

## Story
As a product owner, I want real, labeled prayer-session recordings from multiple people, wrists, and strap fits, so that the detection algorithm is built against reality rather than one person's arm.

## Acceptance criteria
- [ ] ≥15 labeled traces recorded using m1-02's recorder
- [ ] ≥3 distinct people
- [ ] Both wrists represented
- [ ] At least some traces with a deliberately loose strap (worst-case signal)
- [ ] At least one trace including a ruku-heavy prayer (for negative-example separation later) and one with sujood al-sahw or extra sajdas
- [ ] All traces + metadata committed to `core-detection/src/test/resources/traces/`

## Technical notes
Reference: `PLAN.md` §4 M1 exit criterion. This is a data-collection task, not a coding task — plan real time with real testers praying.

## Dependencies
Blocked by: m1-02-trace-recorder.md
