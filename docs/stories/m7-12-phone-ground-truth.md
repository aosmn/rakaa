# M7-12 — Phone light-sensor timings as ground truth for watch traces

**Epic:** M7 — Sajda detection accuracy hardening

## Story
As the developer, I want the phone app (face-up on the mat) to record exactly when each sujood happened while the watch records its raw trace, so that natural-pace watch traces get independent, timestamped labels, and I can see where the watch pipeline agrees or disagrees with the phone.

## Why
Every M7 fix since m7-03 has passed golden and failed live. The natural-pace traces m7-10 relies on were labelled by eye from the watch's own accelerometer data, so nothing independent says when each sujood actually started and ended. The phone counter (M8) detects each sujood as a dark spell over its light sensor. That signal is strong exactly where the watch is weak: between the two sajdas of a pair the light comes back, even when the wrist stays sujood-like. Its own failure modes (a forward lean, a forehead off the sensor) are different from the watch's.

## Acceptance criteria
- [x] **Detector spell times:** `LightEvent.SujoodCounted` and `LightEvent.SpellRejected` carry the spell's `startMillis`/`endMillis` on the detector's clock, including spells replayed after a light-off (LS-27). Existing behaviour is unchanged; light tests still green.
- [x] **Phone spell log (debug builds only):**
  - every count that gets past the countdown writes `files/spells/<yyyyMMdd_HHmmss_SSS>_spells.csv` to the app's external files dir (pullable with `adb pull /sdcard/Android/data/com.rakaa/files/spells/`);
  - it has a metadata block (prayer, rakaat, sensitivity, shortest sujood, learn-first-rakaa, room lux, wall-clock start, how the count ended) and one row per dark spell (counted or rejected, wall-clock start/end, darkest share of the room, count or reason);
  - wall-clock times use `System.currentTimeMillis()` anchored against the detector's elapsed clock once at the start;
  - written when the count ends (complete or ended early); release builds write nothing.
- [x] **Watch trace anchor:** `TraceRecorder` writes `wallClockAnchorMs` and `elapsedAnchorNanos` to `metadata.csv`, captured together at `startRecording`, so accel timestamps (elapsed-realtime nanos) map to wall-clock time. Older traces without them still load.
- [x] **Comparison tool (`core-detection` tests, not shipped):**
  - loads a phone spell log and a trace's anchor;
  - runs the real `DetectionPipeline` with each event timestamped;
  - matches each counted phone sujood to a watch `SajdaDetected` that lands during it (or within a tolerance after the light returns);
  - reports matched sujood, phone-only sujood (watch misses) and watch-only sajdas (watch extras), with times in seconds from the trace start.
  - It runs automatically for every committed trace with a `<traceId>_phone_spells.csv` partner, under both `buildGoldenCalibrationProfile()` and the user's wizard profile (committed as a fixture), and prints the report.
  - Synthetic unit tests cover the time mapping and the matching.
- [x] **The user's wizard profile** (decoded from the on-watch `calibration_profile.pb`, 2026-08-22) is committed as a test fixture and loadable as a `CalibrationProfile`.
- [x] **Protocol** documented in `traces/MANIFEST.md`: how to record a combined session, pull both files, and commit them together.
- [x] **On device:** the emulator writes a spell log for a simulated prayer, and the watch writes the new anchor rows. A real combined prayer (watch on wrist, phone on mat) needs the user.

## Technical notes
- Clock alignment: the watch's time comes from the paired phone, so the two wall clocks are typically within a fraction of a second, well under a 1.5–3 s sujood. The report also prints the median offset between matched phone and watch times as a sanity check; it never moves labels.
- The phone log describes the light, not the truth: the phone can be wrong too (a forward lean that shades it, a forehead off the sensor). Disagreements are where to look, not automatic verdicts.

## Dependencies
Blocked by: m8-05-counter-screens.md (the phone counter), m1-02-trace-recorder.md.

## Implementation notes (2026-11-15)
- **Detector** (`core-detection/.../light/`): `LightEvent.SujoodCounted(count, spell)` and `SpellRejected(spell, reason)` now carry a `DarkSpell(startMillis, endMillis, darkestShare)`. Tested for a live spell, a flicker-merged spell (starts where the first part did) and a spell replayed after a light-off (keeps its own times). Detection behaviour is unchanged.
- **Shared format:** `SpellLog` + `SpellLogCsv` live in `core-detection` (`light/SpellLog.kt`), so the phone that writes the log and the tool that reads it share one format, round-trip tested in `SpellLogCsvTest`.
- **Phone** (`mobile/.../counter/SpellRecording.kt`):
  - `SpellLogBuilder` collects one count's spells and maps detector time to wall time from one anchor read at the start of counting;
  - `FileSpellRecorder` writes `files/spells/<yyyyMMdd_HHmmss_SSS>_spells.csv` under `BuildConfig.DEBUG` only (`buildConfig` enabled in `:mobile`);
  - `CounterViewModel` saves it with `ending = Complete` after the last sujood, or `Ended` when a count is ended early; a too-dark start saves nothing.
  - `CounterClock` gained `wallMillis()` next to `nowMillis()`, so the two clocks the anchor needs come from one injected source.
- **Watch:** `TraceRecorder.startRecording` reads `System.currentTimeMillis()` and `SystemClock.elapsedRealtimeNanos()` together and writes `wallClockAnchorMs` / `elapsedAnchorNanos` to `metadata.csv`. Tested in `TraceRecorderTest`.
- **Comparison tool** (`core-detection/src/test/.../GroundTruth.kt`, not shipped):
  - `TraceAnchor`, `runTimedPipeline` (stamps each event with its window via the pipeline's `onWindowClassified` hook; no production change), `compareWithPhone` and a text `report`;
  - the loaders `loadTraceAnchor`, `loadPhoneSpells`, `loadWizardProfile` and `tracesWithPhoneSpells`.
  - **Matching:** in time order, each phone sujood takes the first unmatched watch sajda from 1 s before it starts to 2 s after the light returns, because the watch confirms partway into the hold and the clocks can be slightly apart.
  - `PhoneGroundTruthReportTest` runs automatically for every trace committed with `<traceId>_phone_spells.csv` and prints the report under both the golden profile and the wizard profile. It's diagnostic and doesn't assert accuracy. None exists yet, and it says so.
- **Wizard profile fixture:** `traces/profiles/wizard_20260822.csv`, decoded byte-exact from the on-watch `calibration_profile.pb` (`recorded_at` 2026-08-22), the same profile m7-10 replayed against. `leanCentroid = null`, stillness 0.01.
- **Tests:** `GroundTruthTest` (9 cases) covers anchor mapping, spell-log placement, a hit, a merged pair showing as a watch miss (m7-10's pattern), a watch extra, a sajda that can't count twice, the fixture, older traces having no anchor, and an end-to-end run on the real Dhuhr golden trace (8/8 matched through the wall clock and back).
  - core-detection 111, mobile 56, the watch's `TraceRecorderTest` 7. detekt, ktlint and lint clean.
  - The only failures in the full run are the known `SettingsViewModelTest` timeouts under emulator load (m8-04's notes).
- **On device:**
  - **Emulator:** a simulated Witr wrote `20261115_143941_432_spells.csv` with one `rejected,…,TooShort` (a 0.3 s shade) and two `sujood` rows about 1.5 s long, in wall-clock time.
  - **Watch (SM-R900):** the new build installed over `com.rakaa` with its data kept. A short TraceRecorder recording wrote `wallClockAnchorMs` and `elapsedAnchorNanos`, with the first sample 0.83 s after the anchor. That test recording was then deleted from the watch.
- **Next, needs the user:** one real prayer with both, following `traces/MANIFEST.md`'s "Recording with the phone as ground truth" section, then commit the pair and read the report.

## Addendum (2026-11-15): first real combined prayer, a Fajr

Phone on the mat (debug build, spell log) and watch on the wrist, but the watch ran a **normal prayer session**, not TraceRecorder, so there's no raw accel trace to replay. Its debug `RakaaDetection` log (every 0.5 s window's posture and confidence, plus events) was enough to line up against the phone. Both files are in `docs/stories/evidence/2026-11-15-fajr/`.

- **Alignment:** window timestamps (elapsed ns) are mapped to wall time with the smallest log-minus-window gap (logs lag by up to 0.22 s of batching).
- **Phone:** 4 sujood, 2 rakaat, correct. Sujood at 39.7–42.9, 45.5–49.1, 72.6–75.9 and 78.4–81.0 s from the count's start; light back for about 2.5 s between each pair; darkest 1–2 % of a 83 lux room.
- **Watch:** `SUJOOD` at 0.94–0.99 **continuously** from 37.1 to 49.1 s and from 70.1 to past 84.6 s, **including the sitting between the two sajdas** (43–45 s at 0.98–0.99, and 76–78 s). It confirmed one sajda per rakaa (38.1 s, 71.1 s) and paired them across the two rakaat into one `RakaaCompleted`. Result: `1 rakaa · 2 sajda`, as the session summary showed. This is m7-09's original cross-rakaa mispairing, which m7-10's revert reopened.
- **What it confirms, independently of the watch's own data:** for this user at natural pace, the wrist's orientation during the sitting between sajdas is indistinguishable from sujood (confidence 0.98–0.99, not borderline). No single-window posture threshold can separate them, as m7-10's 2026-08-24 addendum suspected from watch-only data. The next approach needs a different signal: the movement of sitting up (variance or acceleration through the transition), or a multi-window pattern.
- **Timing detail for any fix:** the watch leaves sujood within about 0.5 s of the phone seeing light return at the final rise of each pair (49.1 vs 49.1 s), so the clocks agree. But it **enters** sujood about 1.5 s before the phone goes dark (37–38 vs 39.7 s; 70–71 vs 72.6 s), consistent with the hands reaching the ground before the forehead.
- **For next time:** record with **TraceRecorder** on the watch, so the prayer can be committed as a golden trace with these phone labels and replayed against candidate fixes.

## Addendum (2026-11-15): first paired trace, and the matcher's early tolerance
- **`20261115_145652_940`** (Fajr, recorded with TraceRecorder) is committed with `_phone_spells.csv`.
  - Phone: 4 sujood at 30.0–33.6, 36.2–39.1, 64.0–67.6 and 70.5–73.7 s into the trace, at 43 lux.
  - Report under the wizard profile: **2 matched, 2 missed, 0 extra**. The watch confirmed the first sajda of each pair and missed the second.
  - The window timeline shows why: `SUJOOD` at 0.95–0.99 through the sitting between the sajdas (34–36 s, 67.6–70.5 s) and on into tashahhud (0.98 at 80 s). In rakaa 1 a few variance-gated windows appear only around the second descent (36.5–37, 38.5–39 s); in rakaa 2 there are none.
- **Early tolerance raised from 1 s to 3 s.** In both combined prayers the watch's sujood starts 1.5–2 s before the phone darkens, because the hands reach the ground before the forehead. At 1 s, the real match at 62.0 s against phone sujood 3 (64.0 s) was split into a "miss" plus an "extra".

## Addendum (2026-11-15): baseline over 5 paired prayers
Four more paired recordings (2 Fajr, 2 Dhuhr) taken the same afternoon, paired by time: each watch trace contains exactly one phone log's spells, all of them. The phone counted all 28 sujood correctly. Current pipeline, by the m7-12 report (matcher: nearest watch sajda to each phone sujood's start, 3 s early, 2 s late):

| Trace | Prayer | Golden profile | Wizard profile (2026-08-22) |
|---|---|---|---|
| `145652_940` | Fajr | 1/4, 1 extra | 2/4 |
| `151412_679` | Fajr | 1/4 | 4/4, 1 extra |
| `151714_148` | Dhuhr | 4/7 (+1 after the phone stopped) | 5/7 |
| `152044_591` | Dhuhr | 6/8 | 6/8 |
| `152216_853` | Fajr | 4/4 | 2/4 |
| **Total** | | **16/27, 1 extra** | **19/27, 1 extra** |

- **The misses are overwhelmingly the second sujood of a pair:** the sitting between them stays sujood-like and the two merge. Neither profile is reliably better, and the same profile gets the same prayer type right one time and wrong the next, the run-to-run instability m7-10 described.
- **Matcher change:** each phone sujood now takes the unmatched watch sajda nearest its start rather than the first one in range. Otherwise, with the wide early window, a sajda the watch fired late inside one sujood was claimed by the next (seen in `151412_679`). There's a test for it.
- **This table is the measure for the next M7 fix:** any candidate signal or rule should raise "matched" without adding extras, on all five, under the wizard profile at least.

## Addendum (2026-11-15): label fixes, the phone's stopping point, and live vs replay
- **The phone can be wrong, so labels can be corrected without touching the raw log.** In `151714_148` the phone's count 5 was a forward lean rising from tashahhud (the user confirmed it; LS-26's case, counted at the 0.8 s shortest-sujood setting). `<traceId>_phone_fixes.csv` (`count,verdict,note`) marks it, and `loadPhoneFixes` plus `sujoodOn(anchor, notSujood)` drop it from the labels. The table above now uses 27 real, observed sujood.
- **The phone stops watching at its last count** (the prayer's sujood reached), so watch sajdas after its last counted spell plus the late tolerance are reported as "after the phone stopped" (unknown), not as extras. In `151714_148` that's the watch sajda at 143.5 s, almost certainly the real 8th sujood the phone never saw because the lean used up a count.
- **~~Live sessions may do better than replays.~~ Retracted the same day; see the next addendum.** A normal watch session left running from about 15:12 to 15:28 ended at 11 rakaa · 23 sajda against about 25 real sujood, versus about 18 watch sajdas when the TraceRecorder traces are replayed. That comparison was wrong: the live session also ran between prayers.

## Addendum (2026-11-15): live vs replay compared window by window: replays hold up
The live session's `RakaaDetection` log (`docs/stories/evidence/2026-11-15-live-session/`; the buffer kept only its last ~10 minutes) covers Dhuhr `152044_591` and Fajr `152216_853`. Its window timestamps share the watch's elapsed clock with those traces, so each live window was compared with the nearest replay window under the wizard profile (a throwaway test, not committed):
- **Postures agree:** 258/267 windows (Dhuhr) and 132/135 (Fajr). Every disagreement is at a posture boundary (a moving `OTHER 0.00` window on one side, a still `SUJOOD`/`RUKU_LIKE` on the other), because live windows start 0.13 s and 0.42 s later than the replay's, so boundary windows hold different samples. Both paths read the same `SensorPipeline` (same sensor and sampling period; live only adds A7 batching).
- **Live didn't detect more:** live 5 + 2 = 7 `SajdaDetected` in these two prayers, replay 6 + 2 = 8. The earlier "23 live vs ~18 replay" counted the live session *between* prayers too. Bending to place or pick up the phone on the mat looks like sujood to the wrist, so the extra live sajdas were most likely false ones from setup movements, not better detection. The part of the log that would show it was lost, so this is unconfirmed.
- **Conclusion:** TraceRecorder replays are a fair proxy for live classification; the 19/27 baseline stands.
- **New finding: window phase matters.** In the Dhuhr's rakaa 2, the replay confirmed both sajdas (55.0 s, 58.5 s) and live only one (53.6 s), on essentially the same motion, purely from a ~0.1 s window shift. Detection this sensitive to window alignment is fragile, and it may explain part of the run-to-run instability. A candidate fix should be checked at several window phases (e.g. replaying with the first 0.1–0.4 s of samples dropped), not one.
