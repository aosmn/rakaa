# Trace collection manifest

Tracks who/what each committed trace represents, against `docs/stories/m1-03-collect-labeled-traces.md`'s acceptance criteria. The on-device `metadata.csv` per trace captures wrist/strap/prayer type but not *who* recorded it — this file is the source of truth for that.

Labels are generated offline from the accel signal + prayer structure per trace, not captured live during recording (see `m1-02`'s story notes for why). As of `m2-05`, "labeled" means a committed `_expected_events.csv` golden file (the full hand-verified `PrayerEvent` sequence — sajdas, rakaat, prayer completion — not just raw sajda timestamps), registered as its own JVM test case in `GoldenTraceTest`.

| Trace ID | Person | Wrist | Strap | Prayer | Duration | Labeled? |
|---|---|---|---|---|---|---|
| 20260815_171939_352 | alaa | RIGHT | SNUG | ASR | 394.1s (~6.5 min) | yes |
| 20260815_172442_977 | alaa | RIGHT | SNUG | DHUHR | 268.6s (~4.5 min) | yes |
| 20260815_173044_860 | alaa | RIGHT | SNUG | ASR | 315.8s (~5.3 min) | yes |

## Progress against m1-03's acceptance criteria

- **≥15 labeled traces**: 3 collected, 3 labeled (100% of what's collected so far). 12 more traces still needed.
- **≥3 distinct people**: 1 so far (alaa). 2 more people needed.
- **Both wrists represented**: only RIGHT so far. Need at least one LEFT-wrist trace.
- **Deliberately loose strap**: none yet — all 3 are SNUG. Need at least one LOOSE.
- **Ruku-heavy prayer**: not yet captured.
- **Sujood al-sahw / extra sajdas**: not yet captured.

## Discarded (not committed)

Recorded during the same session but excluded as not real/complete prayers: two short FAJR recordings (LEFT wrist, 143.0s and 107.8s — one was cut short by the app-backgrounding bug fixed in `m1-02`'s follow-up notes) and five sub-15-second recordings that were wrist/strap/prayer-toggle testing, not prayers.
