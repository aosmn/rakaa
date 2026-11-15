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
