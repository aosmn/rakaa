# Trace collection manifest

Tracks who/what each committed trace represents, against `docs/stories/m1-03-collect-labeled-traces.md`'s acceptance criteria. The on-device `metadata.csv` per trace captures wrist/strap/prayer type but not *who* recorded it — this file is the source of truth for that.

Labels are generated offline from the accel signal + prayer structure per trace, not captured live during recording (see `m1-02`'s story notes for why). As of `m2-05`, "labeled" means a committed `_expected_events.csv` golden file (the full hand-verified `PrayerEvent` sequence — sajdas, rakaat, prayer completion — not just raw sajda timestamps), registered as its own JVM test case in `GoldenTraceTest`.

| Trace ID | Person | Wrist | Strap | Prayer | Duration | Labeled? |
|---|---|---|---|---|---|---|
| 20260815_171939_352 | alaa | RIGHT | SNUG | ASR | 394.1s (~6.5 min) | yes |
| 20260815_172442_977 | alaa | RIGHT | SNUG | DHUHR | 268.6s (~4.5 min) | yes |
| 20260815_173044_860 | alaa | RIGHT | SNUG | ASR | 315.8s (~5.3 min) | yes |
| 20260815_210549_998 | alaa | LEFT | SNUG | MAGHRIB | 326.5s (~5.4 min) | no |
| 20260815_211142_643 | alaa | RIGHT | LOOSE | MAGHRIB | 303.0s (~5.1 min) | yes |
| 20260815_211627_002 | alaa | RIGHT | LOOSE | MAGHRIB | 223.3s (~3.7 min) | yes |
| 20260815_212420_450 | alaa | RIGHT | LOOSE | ISHA | 363.5s (~6.1 min) | no |
| 20260816_060455_311 | alaa | RIGHT | SNUG | FAJR | 212.9s (~3.5 min) | no |
| 20260816_060918_095 | alaa | RIGHT | SNUG | FAJR | 237.4s (~4.0 min) | no |
| 20260816_061236_006 | alaa | RIGHT | SNUG | FAJR | 177.1s (~3.0 min) | no |
| 20260816_061821_752 | alaa | RIGHT | SNUG | FAJR | 275.9s (~4.6 min) | no |

## Progress against m1-03's acceptance criteria

- **≥15 labeled traces**: 11 collected, 5 labeled (2 of the new ones gained golden files as part of the tashahhud-lean fix below; see `m2-03`'s story notes). 4 more traces, 10 more labels still needed.
- **≥3 distinct people**: still 1 (alaa). 2 more people needed.
- **Both wrists represented**: LEFT now represented for the first time (`20260815_210549_998`) — see the finding below. Still only one LEFT-wrist trace.
- **Deliberately loose strap**: LOOSE now represented for the first time (3 traces: the two Maghrib + the Isha above).
- **Ruku-heavy prayer**: not yet captured.
- **Sujood al-sahw / extra sajdas**: not yet captured.

### Finding from `20260815_210549_998` (the LEFT-wrist trace)

Run through the real production pipeline with the existing (RIGHT-wrist-calibrated) `CalibrationProfile`: **zero sajdas detected across the entire prayer.** Sujood similarity briefly touches 0.92–0.97 at two points but never sustains the 0.8s hold — confirming with real data, not just as a documented risk, that the current centroids don't transfer to the left wrist. Re-calibrating for LEFT wrist (a mirrored profile, most likely) is `m1-03`'s outstanding work, not addressed here.

### Finding that led to the tashahhud-lean fix (2026-08-16)

Running the pipeline against the three MAGHRIB/ISHA traces above (the only new traces with a middle tashahhud) reproduced the "9 detected sajdas instead of 8" symptom the user reported from real use, in 2 of 3 opportunities: the lean-forward motion while rising from the middle tashahhud briefly clears the sujood match threshold and — when it happens to hold just past 0.8s — gets confirmed as a false sajda, corrupting the ordinal pairing for the rest of that rakaa's sajdas (rakaa count still lands correctly; sajda count is inflated by one). See `CalibrationMatcher`'s new `leanCentroid` negative example and `m2-03`'s story notes for the fix and the real windows it was derived from.

## Discarded (not committed)

Recorded during the same session but excluded as not real/complete prayers: two short FAJR recordings (LEFT wrist, 143.0s and 107.8s — one was cut short by the app-backgrounding bug fixed in `m1-02`'s follow-up notes) and five sub-15-second recordings that were wrist/strap/prayer-toggle testing, not prayers.
