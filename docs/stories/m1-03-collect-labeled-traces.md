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

### Recording workflow (decided 2026-08-15)

Live tap-to-label during prayer was ruled out — it directly contradicts the app's own zero-interaction-during-prayer principle. Recording is fully hands-off:

1. On the watch: open **TraceRecorder**, set **Prayer**, **Wrist**, and **Strap** for this session.
2. **Start recording**, then pray normally — no interaction with the watch at all.
3. **Stop & save** when done.
4. Report which prayer it was and anything unusual (extra sajdas, sujood al-sahw, interruption) if the on-device `PrayerType` selection doesn't already cover it.

Sajda timestamps are identified **after the fact**, from the accelerometer signal plus the recorded `PrayerType`/`expectedRakaat` metadata (added to the recorder specifically to support this — see `m1-02`'s follow-up notes) rather than from live taps.

## Progress (2026-08-15)

First real recording session, from `alaa`, directly surfaced the app-backgrounding bug fixed in `m1-02`'s follow-up notes — two early recordings were discarded as not real/complete prayers (cut short by that bug and a subsequent retry), alongside five sub-15-second recordings that were wrist/strap/prayer-toggle testing, not prayers. 3 real, complete recordings committed to `core-detection/src/test/resources/traces/` — see `MANIFEST.md` there for the live tracking table against this story's acceptance criteria (person/wrist/strap/prayer coverage). All 3 are now labeled: `m2-05` added a committed `_expected_events.csv` golden file per trace and a `GoldenTraceTest` JVM test case for each.

**Status: 3/15 traces, 1/3 people, RIGHT wrist only, no loose-strap/ruku-heavy/sahw traces yet, 3/3 labeled.** Not close to done — recruiting ≥2 more people and covering the remaining wrist/strap/prayer-type variations is still outstanding.

## Dependencies
Blocked by: m1-02-trace-recorder.md
