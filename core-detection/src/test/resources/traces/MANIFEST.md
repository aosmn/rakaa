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
| 20260815_212420_450 | alaa | RIGHT | LOOSE | ISHA | 363.5s (~6.1 min) | yes |
| 20260816_060455_311 | alaa | RIGHT | SNUG | FAJR | 212.9s (~3.5 min) | yes |
| 20260816_060918_095 | alaa | RIGHT | SNUG | FAJR | 237.4s (~4.0 min) | yes |
| 20260816_061236_006 | alaa | RIGHT | SNUG | FAJR | 177.1s (~3.0 min) | yes |
| 20260816_061821_752 | alaa | RIGHT | SNUG | FAJR | 275.9s (~4.6 min) | yes |
| 20260816_153025_222 | alaa | RIGHT | SNUG | ASR | 267.8s (~4.5 min) | yes |
| 20260816_153730_289 | alaa | RIGHT | SNUG | DHUHR | 386.6s (~6.4 min) | yes |

## Recording with the phone as ground truth (m7-12)

A combined session gives a watch trace independent, timestamped sujood labels from the phone's light sensor. Both apps must be **debug builds** (the phone only saves its spell log in debug builds).

1. **Watch:** open TraceRecorder, set Prayer, Wrist and Strap, then **Start recording**.
2. **Phone:** open Rakaa, tap the same prayer, and place the phone face-up with its top edge where your forehead lands. Step back during the countdown.
3. Pray normally, without touching either device.
4. After salam: tap the phone (Count complete), then **Stop & save** on the watch.
5. Pull both files with the SDK's adb:
   - watch: `adb -s <watch> pull /sdcard/Android/data/com.rakaa/files/traces/`
   - phone: `adb -s <phone> pull /sdcard/Android/data/com.rakaa/files/spells/`
6. Copy the watch's `<traceId>_accel.csv` and `_metadata.csv` here, plus the phone's `<started>_spells.csv` from the same prayer renamed to **`<traceId>_phone_spells.csv`**.
7. Run `./gradlew :core-detection:test --tests '*PhoneGroundTruthReportTest*' -i`. For each paired trace it prints, under the golden profile and the user's wizard profile, every phone sujood with the watch sajda that matched it (or `MISSED by the watch`), any `EXTRA` watch sajdas, and the median lag. Disagreements are where to look; the phone can be wrong too (a forward lean that shades it, a forehead off the sensor).

**Paired traces so far** (all from the user, RIGHT wrist, SNUG, 2026-11-15; the phone counted every one correctly):
- `20261115_151412_679`: Fajr, phone at 73 lux.
- `20261115_151714_148`: Dhuhr (4 rakaat), 48 lux. **Phone count 5 (81.4–82.4 s) was a forward lean rising from tashahhud, not a sujood** (confirmed by the user). It got counted at the 0.8 s shortest-sujood setting, and the user used 2 s for the later prayers. It's marked in `20261115_151714_148_phone_fixes.csv` (`count,verdict,note`), which the report applies; the raw `_phone_spells.csv` is left exactly as the phone wrote it. Because the lean used up one of the 8 counts, the phone stopped before the real 8th sujood. Watch sajdas after its last counted spell are reported as "after the phone stopped" (unknown), not as extras.
- `20261115_152044_591`: Dhuhr (4 rakaat), 48 lux. The phone also rejected one brief shade as too short.
- `20261115_152216_853`: Fajr, 43 lux.
- `20261115_145652_940`: Fajr, RIGHT, SNUG, phone at 43 lux. The phone counted 4 sujood correctly. The watch, under the wizard profile, confirmed only the first of each pair (2 matched, 2 missed): the sitting between sajdas and the tashahhud read as sujood at 0.95–1.00. **None of these has a golden test case yet**: the current pipeline gets them wrong, so they're the target for the next M7 fix rather than regression guards. When a fix lands, add `_expected_events.csv` (SAJDA 1, SAJDA 2, RAKAA 1, SAJDA 1, SAJDA 2, then PRAYER_COMPLETE 2) and a `GoldenTraceTest` case.

The trace's metadata must have `wallClockAnchorMs` and `elapsedAnchorNanos` (TraceRecorder writes them from m7-12 on), or the report can't line the two up.

## Progress against m1-03's acceptance criteria

- **≥15 labeled traces**: 13 collected, 12 labeled (the 6 newest all gained golden files as part of the `PrayerStateMachine` flicker-tolerance fix's on-device confirmation — see `m2-04`'s addendum and `GoldenTraceTest`). 2 more traces, 1 more label needed (the remaining unlabeled one is the LEFT-wrist trace below, blocked on left-wrist calibration, not just unlabeled by omission).
- **≥3 distinct people**: still 1 (alaa). 2 more people needed.
- **Both wrists represented**: LEFT now represented for the first time (`20260815_210549_998`) — see the finding below. Still only one LEFT-wrist trace.
- **Deliberately loose strap**: LOOSE now represented for the first time (3 traces: the two Maghrib + the Isha above).
- **Ruku-heavy prayer**: not yet captured.
- **Sujood al-sahw / extra sajdas**: not yet captured. Three of the newest FAJR traces do each carry one isolated, unpaired trailing sajda ~60-90s after `PRAYER_COMPLETE`, but that's real post-prayer movement (taking the watch off, standing up), not an intentional sahw during the prayer itself — see the golden-file notes in `GoldenTraceTest` for each.

### Finding from `20260815_210549_998` (the LEFT-wrist trace)

Run through the real production pipeline with the existing (RIGHT-wrist-calibrated) `CalibrationProfile`: **zero sajdas detected across the entire prayer.** Sujood similarity briefly touches 0.92–0.97 at two points but never sustains the 0.8s hold — confirming with real data, not just as a documented risk, that the current centroids don't transfer to the left wrist. Re-calibrating for LEFT wrist (a mirrored profile, most likely) is `m1-03`'s outstanding work, not addressed here.

### Finding that led to the tashahhud-lean fix (2026-08-16)

Running the pipeline against the three MAGHRIB/ISHA traces above (the only new traces with a middle tashahhud) reproduced the "9 detected sajdas instead of 8" symptom the user reported from real use, in 2 of 3 opportunities: the lean-forward motion while rising from the middle tashahhud briefly clears the sujood match threshold and — when it happens to hold just past 0.8s — gets confirmed as a false sajda, corrupting the ordinal pairing for the rest of that rakaa's sajdas (rakaa count still lands correctly; sajda count is inflated by one). See `CalibrationMatcher`'s new `leanCentroid` negative example and `m2-03`'s story notes for the fix and the real windows it was derived from.

### The 6 newest traces (2026-08-16 morning + afternoon): real validation of the `PrayerStateMachine` flicker-tolerance fix

Recorded specifically to validate a real live-counting bug fix against full, uninterrupted real prayers rather than only offline unit tests. All 6 processed through the fixed pipeline correctly: rakaa counts exactly match `expectedRakaat` on every one (2/2/2/2/4/4), 0 false rakaat, 100% accuracy across the now-12-trace labeled set. See `m2-04`'s story addendum for the full root-cause writeup this data validates.

## Discarded (not committed)

Recorded during the same session but excluded as not real/complete prayers: two short FAJR recordings (LEFT wrist, 143.0s and 107.8s — one was cut short by the app-backgrounding bug fixed in `m1-02`'s follow-up notes) and five sub-15-second recordings that were wrist/strap/prayer-toggle testing, not prayers.
