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
- [x] **Move segmentation and move signature** implemented in `core-detection`, with unit tests:
  - synthetic still / move / still sequences with known displacement and rotation;
  - on the m7-14 bench recording's numbers (the clean lifts ≈ +23 and −20 cm), re-recorded as a small fixture if needed. *(Not done: the bench run wasn't kept as a trace. The synthetic tests cover sign, size, tilt and rotation instead.)*
- [x] **The detector uses it:** `DetectionPipeline` (or a new component it composes) accepts an optional gyro stream and applies the posture rule inside sujood stretches. Without gyro data, its output is identical to today's on every committed trace.
- [x] **Scored offline with the m7-12 report** on the 5 gyro traces, under the wizard profile:
  - **more phone sujood matched than 18/28, with no more than today's 5 extras**;
  - per-trace before/after recorded in this story.
- [x] **Robust to start time:** the same score holds with each trace replayed from 4 different starting points (the first 0, 0.125, 0.25 and 0.375 s of samples dropped). m7-12 found window phase can flip a result.
- [x] **Golden suite unchanged:** all 13 golden traces still green (PLAN A3). They have no gyro data, so they exercise the fallback.
- [~] **Validated beyond the tuning data:** the user records at least 3 more phone-labelled prayers on another day (TraceRecorder with gyro; ideally including a looser strap). The change is scored on them **without retuning** and must still beat the current pipeline there.
- [x] **No live change in this story.** Running the gyroscope in `SessionService` (battery cost, A7 batching, still segmentation at live latency) is a follow-up story, written only if the offline result holds.

## Notes
- Thresholds (stillness, minimum still length, the up/down cut) must be tuned on the 5 traces and then *checked* on the new ones, not tuned on all of them together.
- m7-12's matcher allows the watch's sajda to start up to 3 s before the phone darkens (the hands land first). The new detector may confirm sajdas at different points; keep the report's tolerances as they are so before and after are comparable.
- Edge cases to watch in the data: a sitting still too short to be a still period (three pairs in m7-14 had stills straddling the phone's light-return), fidgeting inside a sujood, and the move into tashahhud. That last one should read as sitting and must not create a sajda.

## Dependencies
Blocked by: m7-14-wrist-height-signal.md (gyro recording, the 5 traces, the analysis), m7-12-phone-ground-truth.md (report and labels).

## Result (2026-11-15)
- **Built:**
  - `GravityFilter`, extracted from `GravityEstimator` and shared;
  - `MoveSignatureTracker`, a port of m7-14's `gyro_zupt.py` (still: dynamic acceleration < 1 m/s² for ≥ 0.4 s; moves longer than 6 s are dropped);
  - `PrayerStateMachine.onMove`, with four rules:
    - a sit-up (< +5 cm) after a confirmed sajda → sitting;
    - up from sitting (> +12 cm) → a new sujood run;
    - standing up (> +45 cm) after sitting up from sajda 1 → credit the unseen sajda 2;
    - a descent (< −30 cm) within 3 s of a sajda → the sujood it lands in is the same sajda;
  - `DetectionPipeline.process(samples, gyro)`, which is unchanged when `gyro` is empty (the golden suite runs that way).
- **Score** (wizard profile, 5 gyro traces, 28 phone sujood), locked in by `GyroMoveSignatureScoreTest`:

  | First samples dropped | 0 s | 0.125 s | 0.25 s | 0.375 s |
  |---|---|---|---|---|
  | Matched, without gyro | 18 | 21 | 19 | 19 |
  | Matched, with gyro | **25** | **26** | **25** | **25** |
  | Extra, both | 5 | 5 | 5 | 3 |

  - The rakaat count was right in 18 of the 20 trace-phase runs, against 8 of 20 without gyro.
  - Per-trace before and after: `PhoneGroundTruthReportTest` now prints a "wizard profile + gyro (m7-15)" block for each gyro trace.
- **Caveat:** rule 3 (the credit on standing) and the 0.4 s still were designed after inspecting `165125_102` and `164731_653`, so there's no clean held-out set. The other-day prayers (the open AC) are the real test.
- **Tests:** `MoveSignatureTrackerTest` (7), `PrayerStateMachineMoveTest` (9), `GyroMoveSignatureScoreTest` (2: tuning and held out). core-detection 132/132; golden 13/13.
## Held-out validation (2026-11-15, 18:17-18:22)
Four more prayers, recorded with TraceRecorder and the phone about 1.5 h after the tuning set, scored **without retuning**:
- `181718_942` Fajr, loose strap;
- `181828_250` Fajr, loose strap;
- `182045_418` Dhuhr;
- `182246_188` Maghrib.

That makes 22 phone sujood. The phone counted every rakaa right, so the labels needed no fixes.

| First samples dropped | 0 s | 0.125 s | 0.25 s | 0.375 s |
|---|---|---|---|---|
| Matched, without gyro | 13 | 15 | 16 | 13 |
| Matched, with gyro | **19** | **18** | **20** | **18** |
| Extra, without gyro | 1 | 0 | 1 | 1 |
| Extra, with gyro | 1 | **2** | **3** | 1 |
| Prayers with the rakaat right (of 4) | 0 → 2 | 1 → 2 | 0 → 3 | 0 → 1 |

- **The signature is noisier than on the tuning set.** *(Corrected: an earlier note said every move fell inside the bands. That was judged by sign only. Lined up against the phone's sujood, it doesn't hold.)*
  - Settling moves *inside* a sujood can read −0 or +19 to +21 cm.
  - The move into a second sujood often never appears as a move of its own.
  - The sit-up out of a prayer's last sujood read +6 to +11 cm.
  - Some counts come out right partly by luck: in the loose-strap `181828_250`, a −0 settle inside sujood 1 is taken as the sit-up.
- **Matched and rakaat improve at every phase**, and `GyroMoveSignatureScoreTest` gates both on the held-out set.
- **Extras did not hold:** 3 → 7 summed over the phases, so this AC is only partly met. Where they come from:
  - **The stand-up credit (rule 3) landing late.** In Dhuhr at 0.125 s, sujood 4 was missed and then credited at the stand-up (56 s). The count is right, but the matcher scores a miss plus an extra.
  - **A move at the into-sujood threshold.** Maghrib at 53 s, out of the middle sitting, measured +12 cm, and the long still after it confirmed a sajda that wasn't there.
  - Dhuhr's 37.8 s extra (0.25 s phase) comes after a +17 cm move inside sujood 3.
- **The loose strap didn't break it,** but didn't gain either. `181718_942` matched 3 of 4 both ways: its last sujood was missed with and without the gyro.
- **Caveat:** these were recorded the same day as the tuning set, not another day. The second recording session and the loose strap only partly cover "another day".

## Fixing the held-out extras (2026-11-15)
Each extra was traced window by window. Three fixes were tried, then ablated (each on and off, summed over the 4 phases):

| Fix | Tuning (m / e / rakaat right) | Held out (m / e / rakaat right) |
|---|---|---|
| None | 101 / 18 / 18 | 75 / 7 / 8 |
| 1. Credit a second sujood (entered by a move, never held long enough) at the sit-up out of it, not at the stand-up | 101 / 18 / 18 | 76 / 7 / 8 |
| 2. A move into sujood counts only from the sitting *between* a pair; after a completed pair it's a tashahhud | 101 / 18 / 18 | 75 / 5 / 7 |
| 3. The descent rule also applies while the early run is still going | 104 / **1** / 12 | 71 / 1 / **0** |
| 1 + 2 (**kept**) | 101 / 18 / 18 | 76 / 5 / 7 |

- **Fix 3 dropped:** it removes nearly every extra, but it also removes real sajdas, and correct rakaat counts collapse (18 → 12, 8 → 0).
- **Fix 2's lost rakaa** is one where a false sajda had been making up for a missed one.
- **A wider into-sujood margin made things worse:**
  - at 0.13: held out 74 / 7 / 7;
  - at 0.14: tuning 98 / 18 / 15;
  - the cut stays at +12 cm, and fix 2 handles the +12 cm false sajda instead.
- **Net on the held-out set:**
  - matched 19/19/20/18;
  - extras 1/1/2/1 (7 → 5);
  - rakaat right 2/1/3/1 (8 → 7).

  The tuning set is unchanged.
- **These 4 prayers were used to choose the fixes**, so they're no longer a clean held-out set.
- **What still loses rakaat:** the last sujood of a prayer, missed in most runs. No stand-up follows it, and the sit-up out of it doesn't read as one (+6 to +11 cm).

- **Open:**
  - the prayer's last sujood;
  - fresh prayers to check fixes 1 and 2, ideally on another day;
  - then the live gyroscope in `SessionService`.
