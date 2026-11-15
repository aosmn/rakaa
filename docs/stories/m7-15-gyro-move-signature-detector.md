# M7-15 — Split each sajda pair using the gyro-aided move signature (offline prototype)

**Epic:** M7 — Sajda detection accuracy hardening

## Story
As the developer, I want the detector to use the sign of each wrist move (measured with the gyroscope) to tell when the user has sat up between two sajdas, so that the watch counts both sajdas of a pair instead of merging them, the main cause of its missed sujood. Proven offline against the phone's labels before anything goes live.

## Why
m7-12 → m7-14 established, against the phone's light-sensor labels:
- The watch merges each sajda pair because the sitting between them (jalsa), and the tashahhud, read as sujood (wrist still, palm-down). No accelerometer-only per-moment signal separates them (m7-13).
- The barometer doesn't work in prayer (m7-14).
- **Gyro-aided, velocity-zeroed integration of each move between still periods does separate them** (m7-14, 5 prayers, 14 sajda pairs): every move **into the sitting** reads **−2 to −18 cm**, every move **into a sujood** reads **+15 to +23 cm**. That's a gap of at least 17 cm, with no exceptions. It's a consistent move signature rather than a literal hand height (the bench shows the sign is right, yet the sitting comes out lower than sujood).
- **Baseline to beat**, on the 5 gyro traces under the user's wizard profile by the m7-12 report: **18/28 phone sujood matched, 5 extra**.

## Design (to prototype; adjust on evidence)
All in `core-detection`, pure Kotlin, so it replays on recorded traces.
1. **Move segmentation:** still periods from the accelerometer (dynamic acceleration below a threshold for ≥ 0.5 s, as in m7-13's `still.py`), and the moves between them.
2. **Move signature:** for each move, track orientation with the gyroscope from the preceding still's gravity direction, rotate acceleration into world-up, remove gravity, and double-integrate with velocity zeroed at both still ends. The result is the move's net vertical displacement. Port m7-14's `gyro_zupt.py`; the gyroscope runs at 100 Hz to the accelerometer's 50 Hz, so gyro samples are interpolated or integrated across accel steps.
3. **Posture inside a sujood stretch:** once a sajda is confirmed and the orientation stays sujood-like, the sign of each completed move **sets** the posture:
   - a downward move (below an upward threshold, about +5 cm) means **sitting**: the current sajda ends, and no new sajda can be confirmed while sitting;
   - an upward move (above the threshold, about +12 cm) means **sujood**: a new sajda can be confirmed after the usual sustained hold.
   - This posture setting is the point: m7-14 showed that merely *ending* the sajda at the sitting would let the sitting's own still, and later the tashahhud's, confirm extra sajdas.
4. **Fallback:** when no gyro samples are available (all traces before m7-14, or a watch without a gyroscope), the pipeline behaves exactly as today.

## Acceptance criteria
- [ ] **Move segmentation and move signature** implemented in `core-detection`, with unit tests:
  - synthetic still / move / still sequences with known displacement and rotation;
  - on the m7-14 bench recording's numbers (the clean lifts ≈ +23 and −20 cm), re-recorded as a small fixture if needed.
- [ ] **The detector uses it:** `DetectionPipeline` (or a new component it composes) accepts an optional gyro stream and applies the posture rule inside sujood stretches. Without gyro data, its output is identical to today's on every committed trace.
- [ ] **Scored offline with the m7-12 report** on the 5 gyro traces, under the wizard profile:
  - **more phone sujood matched than 18/28, with no more than today's 5 extras**;
  - per-trace before/after recorded in this story.
- [ ] **Robust to start time:** the same score holds with each trace replayed from 4 different starting points (the first 0, 0.125, 0.25 and 0.375 s of samples dropped). m7-12 found window phase can flip a result.
- [ ] **Golden suite unchanged:** all 13 golden traces still green (PLAN A3). They have no gyro data, so they exercise the fallback.
- [ ] **Validated beyond the tuning data:** the user records at least 3 more phone-labelled prayers on another day (TraceRecorder with gyro; ideally including a looser strap). The change is scored on them **without retuning** and must still beat the current pipeline there.
- [ ] **No live change in this story.** Running the gyroscope in `SessionService` (battery cost, A7 batching, still segmentation at live latency) is a follow-up story, written only if the offline result holds.

## Notes
- Thresholds (stillness, minimum still length, the up/down cut) must be tuned on the 5 traces and then *checked* on the new ones, not tuned on all of them together.
- m7-12's matcher allows the watch's sajda to start up to 3 s before the phone darkens (the hands land first). The new detector may confirm sajdas at different points; keep the report's tolerances as they are so before and after are comparable.
- Edge cases to watch in the data: a sitting still too short to be a still period (three pairs in m7-14 had stills straddling the phone's light-return), fidgeting inside a sujood, and the move into tashahhud. That last one should read as sitting and must not create a sajda.

## Dependencies
Blocked by: m7-14-wrist-height-signal.md (gyro recording, the 5 traces, the analysis), m7-12-phone-ground-truth.md (report and labels).
