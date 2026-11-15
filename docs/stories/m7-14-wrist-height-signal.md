# M7-14 — Wrist height (barometer + gyroscope) to tell the sitting between sajdas from sujood

**Epic:** M7 — Sajda detection accuracy hardening

## Story
As the developer, I want to know whether the watch's height above the floor separates the sitting between two sajdas (jalsa) from sujood, so that the watch can stop merging each sajda pair into one.

## Why
m7-13 found no accelerometer signal that separates jalsa from sujood: the wrist is still and palm-down in both. But the user's hands are **on the floor in sujood and on the thighs/knees in jalsa** (confirmed by the user, 2026-11-15), a real 20–30 cm height change. Estimating height from the recorded accelerometer alone (velocity-zeroed double integration between still periods) was too noisy: ±26 cm of false height within a sujood, as big as the signal. The likely cause is that without a gyroscope the wrist's rotation during a move leaks into the vertical axis.

The watch (SM-R900) has an **LPS25H barometer** and an **LSM6DSO gyroscope**, but TraceRecorder recorded neither.

## Acceptance criteria
- [x] **TraceRecorder records the barometer and gyroscope** (debug only; live sessions untouched): `<traceId>_pressure.csv` (`timestampNanos,hPa`) and `<traceId>_gyro.csv` (`timestampNanos,x,y,z`, rad/s) beside the accel file, on the same elapsed-realtime clock. `metadata.csv` gains a `sensors` row listing what was recorded. A watch without one of the sensors still records the rest.
- [x] **Loaders** in `core-detection` tests (`loadPressure`, `loadGyro`) return nothing for older traces without the files.
- [x] **Bench check:** a recording of the watch lifted about 25 cm and held, several times, shows whether the barometer resolves that height over its noise.
- [x] **3–5 new phone-labelled prayers** recorded by the user with both devices, committed with `_phone_spells.csv`.
- [x] **Measured per sajda pair** against the phone labels and m7-13's still periods:
  - barometer height of the jalsa still relative to the sujood still periods on both sides;
  - gyro-aided, velocity-zeroed integration of the moves into and out of the jalsa;
  - each against its within-sujood noise.
- [x] **Decision recorded:** height separates jalsa from sujood in every pair with a clear margin (target ≥ 2× the largest within-sujood move), and a live-detection story follows; or it doesn't, and m7-13's structural rakaa counter is next.

## Dependencies
Blocked by: m7-12-phone-ground-truth.md, m7-13-sujood-jalsa-separation-signal.md.

## Progress (2026-11-15)
- **Recording built:**
  - `SensorPipeline` gets `gyroSamples()` and `pressureSamples()` through one shared `events()` helper (the accelerometer and step detector use it too; no behaviour change);
  - `PressureSample` and `GyroSample` sit in `core-detection` beside `AccelSample`;
  - `TraceRecorder` writes `_gyro.csv`, `_pressure.csv` and a `sensors` metadata row; `TraceRecordingService` collects all three, carrying on without a missing sensor;
  - `loadPressure` / `loadGyro` are in the test loaders.
- **Fixed on the way:** the known flaky `TraceRecorderTest` case. Two recordings stopped in the same millisecond got the same trace id; `freeTraceId` now steps a millisecond forward while the id is taken. 3/3 runs pass.
- **On the watch (SM-R900):** a short recording had all three files on the same clock: accel 50 Hz, **gyro 100 Hz** (it delivers faster than the 50 Hz asked), **pressure 10 Hz** (not the 25 Hz asked). The pressure's spread in that recording (0.035 hPa ≈ 29 cm) was with the watch probably on a moving wrist, so it says nothing about noise yet; the bench check is next. The test recording was deleted from the watch.

## Bench check (2026-11-15): the barometer resolves a 25 cm lift
The user recorded about 2 minutes with TraceRecorder: watch still on a surface, then lifted about 25 cm, held about 5 s, and lowered, four times. Still periods found from the accelerometer; mean barometer height per period (−Δp × 8.4 m/hPa):
- **Steps between neighbouring still periods:** +21.8, −22.2, +12.9, −17.1, +14.7, −18.2, +26.4, −19.8 cm. Every lift and every lowering, with the right sign; the lifts were by hand, so not all exactly 25 cm.
- **Noise:** a single 10 Hz reading wanders by ±12.6 cm (std), but **2-second means vary by only 3.8 cm**, so a 20–30 cm floor-to-thigh change is 5–8σ over the 1.4–2.7 s jalsa.
- **Drift:** the resting level wandered by up to about 8 cm over a minute (room air pressure), so heights must be compared between *neighbouring* still periods (sujood → jalsa → sujood), never against a fixed floor level.
- **Decision: the barometer path stays in.** Next are the 3–5 phone-labelled prayers. The bench recording was deleted from the watch, and its numbers are kept here.

## Prayers and results (2026-11-15)
**Data:** 5 phone-labelled prayers recorded with all three sensors (Fajr `164625_063`, `164731_653`, `165251_818`; Dhuhr `164934_582`, `165125_102`; RIGHT, SNUG), committed with `_phone_spells.csv`. The phone counted all 28 sujood correctly at the 2 s shortest sujood, and rejected two 0.7–0.8 s forward leans. Scripts: `docs/stories/evidence/m7-14/`.

### Barometer: doesn't work in prayer
Comparing still periods only (accelerometer-still; the first 0.5 s after each move skipped for settling), the jalsa reads higher than **both** neighbouring hand-on-floor stills in only **2 of 4** comparable pairs. Against the floor still before it the difference is −19 to +19 cm (median +3.7). Two floor stills differ by 44 cm, and 3 pairs had no jalsa still long enough to measure. The big posture changes are visible (standing reads about 1.2–1.5 m above sujood), but prayer movement disturbs the reading far more than the bench did, and the jalsa is too short to average it out. **Ruled out.**

### Gyro-aided, velocity-zeroed integration: separates every pair
Each move between still periods (dynamic accel < 1 m/s² for ≥ 0.5 s) is integrated: orientation tracked with the gyro (100 Hz) from the still before, accel rotated to world-up, gravity removed, double-integrated with velocity zeroed at both still ends (`gyro_zupt.py`). The end-orientation check against the next still's measured gravity has a median error of 6°, max 14°.
- **Bench check of the sign** (the earlier 4-lift recording): lifts come out positive and lowerings negative; the clean ones match the barometer (+23 vs +27 cm, −20 vs −20 cm). Short, gentle lifts are underestimated.
- **Big moves are physically plausible:** into ruku about −40 cm, down to the floor −50 to −69, standing up +71 to +89.
- **Inside each sajda pair**, with moves labelled by the phone:
  - **every move into the jalsa: −2 to −18 cm (14/14)**;
  - **every move into a sujood: +15 to +23 cm** (the move into the first sujood after landing, and jalsa → second sujood).
  - That's a gap of at least 17 cm, in every pair. Three "floor-to-floor" negatives in a first pass were moves into the jalsa whose still period straddled the phone's light-return; checked directly, they belong with the jalsa moves.
- **Not literally hand height:** the bench shows the sign is right, yet the jalsa comes out *lower* than sujood, the opposite of palm-on-floor vs palm-on-thigh. Body movement while the hand is planted probably leaks in, consistently by move type. Treat it as a **move signature**, not an altitude.

### Decision
- **The barometer is out.**
- **The gyro move signature is a candidate.** Once the posture is sujood-like (a sajda confirmed), the sign of each move between still periods gives the posture: downward → sitting (jalsa or tashahhud), upward → sujood. Downward moves elsewhere (into ruku, down to the floor) come before the first sajda or end in a non-sujood orientation, so context excludes them.
- **This rules out a naive design:** "end the sajda at the jalsa move" alone would let the jalsa still and the tashahhud still confirm extra sajdas. The move sign has to *set* the posture, so a new sajda is only confirmed after an *upward* move.
- **Limits:**
  - 14 pairs, one person, one afternoon. It must be checked on more prayers (another day, both wrists, loose strap).
  - Live use needs the gyroscope running in `SessionService` (a battery cost to measure, A7).
  - The still-period segmentation has to work live, at the batching latency.
- **Next:** a new story to prototype this as an offline detector change, scored with the m7-12 report on the 5 gyro traces (golden traces have no gyro, so they still gate the existing path), plus more recordings to validate it.
