# M7-13 — Find a signal that separates the sitting between sajdas from sujood

**Epic:** M7 — Sajda detection accuracy hardening

## Story
As the developer, I want a measured signal that tells the sitting between two sajdas (jalsa) apart from sujood for this user's natural movement, so that the watch stops merging each sajda pair into one, the main cause of its missed sujood.

## Why
m7-12's phone ground truth (5 paired prayers, 27 real sujood) puts the current pipeline at **19/27 under the user's wizard profile**, and the misses are almost all the *second* sujood of a pair. The window timeline shows why: the jalsa between sajdas, and often the tashahhud, classify as `SUJOOD` at 0.95–1.00. The wrist's gravity direction doesn't change enough. Three single-window thresholds have already been ruled out (m7-03 margin, m7-09 decisive-OTHER, m7-10 motion variance). Two m7-12 findings also constrain any fix:
- the watch's sujood starts 1.5–2 s before the forehead (the hands land first);
- detection depends on window phase (a ~0.1 s window shift changed a result).

## Acceptance criteria
- [x] **Spike, analysis first:** for each paired trace, the phone labels split the timeline into sujood (dark) and the jalsa between the two sujood of a pair (light back). Candidate signals computed from the recorded accelerometer are compared between jalsa and sujood, and between the jalsa gaps and the sujood holds. At least: gravity direction (the current signal, as a reference), dynamic acceleration (raw minus gravity: peak and energy), and change in gravity direction over time (rotation rate from accel). The separation found per signal, per trace, is reported with numbers.
- [x] **Decision recorded:** either a signal that separates every jalsa gap in all 5 paired traces from the sujood around it (with margin), or a documented "none of these separate it", with what would be needed instead (e.g. gyroscope data, which no trace records yet).
- [ ] **If a signal is found:** a detector change that uses it, behind the m7-12 report:
  - raises matched sujood on the 5 paired traces under the wizard profile without adding extras;
  - holds at 4 window phases (traces replayed with the first 0, 0.125, 0.25 and 0.375 s of samples dropped);
  - keeps all 13 golden traces green (PLAN A3).
- [x] Findings written up in this story, with the numbers.

## Dependencies
Blocked by: m7-12-phone-ground-truth.md (the labelled traces and the report).

## Findings (2026-11-15)
The analysis scripts are in `docs/stories/evidence/m7-13/` (Python + numpy, reading the committed traces, phone logs and fixes). Signals come from the recorded accelerometer only; TraceRecorder doesn't record the gyroscope.

### 1. No per-moment signal separates the sitting (jalsa) from sujood
Over the 13 sajda pairs in the 5 paired traces, using the phone's labels:

| Signal | Jalsa | Inside the sujood holds | Separates? |
|---|---|---|---|
| Gravity-direction angle, jalsa vs the sujood around it | 4–20° | sujood-to-sujood 4–12° | No |
| Peak dynamic accel (raw − gravity, 0.3 s EMA like `GravityEstimator`) | 3.5–17 m/s² | 3.9–9.4 | No |
| Rotation rate of gravity direction | 25–47 °/s | 49–131 °/s | No (inverted) |

**Why, physically:** the timelines show the wrist is *completely still* through the jalsa (dynamic ~0.2 m/s², \|a\| steady at 9.8), with the palm face-down on the thigh, about the same orientation as palm-down on the floor. The motion happens at the *edges* of each sujood, as the head goes down or up while the hands carry weight, which is why the phone's dark spells contain the bursts.

Still periods (dynamic < 1 m/s² for ≥ 0.5 s) come closest: in all 13 pairs a still period of **1.4–2.7 s** covers the jalsa, longer than any still period inside the phone's sujood (≤ 1.5 s). But that's no margin (1.4 vs 1.5), and the still period before the first sujood (hands planted, head descending: 2–3 s) looks the same to the watch. Adding the angle change since the previous still period and the strength of the burst between them doesn't separate them either (overlapping ranges, `still2.py`). **Decision: no single-moment accelerometer signal, alone or combined, separates jalsa from sujood for this user.** A gyroscope wouldn't fix it either, because the ambiguous parts are still, not moving.

### 2. Prayer structure does: ruku, then one sujood stretch = one rakaa
- Under the wizard profile, with up to 1 s of non-sujood windows bridged, **every rakaa in the 5 paired traces is exactly one continuous sujood-like stretch (8.5–25.5 s; the long ones include the tashahhud) containing exactly two real sujood**.
- **Every rakaa is preceded by a clean `RUKU_LIKE` run** (1.5–2.5 s), with no stray ones.
- Rule tested on all 21 right-wrist traces against each prayer's known rakaat: *count a rakaa when a `RUKU_LIKE` run of ≥ 1 s is followed by a sujood stretch of ≥ 4 s, gaps of ≤ 1 s bridged*:

| Traces | Current pipeline (wizard) | Structure rule (wizard) |
|---|---|---|
| 2026-11-15, phone-verified (5) | 2/5 | **5/5** |
| 2026-08-15/16 golden (12) | 3/12 | **10/12** |
| 2026-08-23 natural pace (4) | 1/4 | 1/4 |
| **Total** | **6/21** | **16/21** |

- **Failure modes seen:**
  - (a) fragmented sujood stretches in the August traces (e.g. `215742_532` rakaa 3 reads 1.5 + 0.5 + 2.0 + 1.0 s with gaps over 1 s), which a longer bridge (~2 s) would probably join;
  - (b) one ruku under 1 s (`210115_987`: 3 ruku runs for 4 rakaat).
- **It depends on the profile:** under `buildGoldenCalibrationProfile()` the structure rule collapses (its ruku centroid doesn't match), where the per-sajda pipeline is tuned to 13/13. The rule needs ruku to be recognised, so it needs a good ruku calibration.

### Recommendation
Don't change the per-moment classifier again. Build a **structural rakaa counter** as a new story: a rakaa is a ruku followed by a sujood stretch, credited as two sajdas.
- Tune the bridge length and minimum durations on **all 21 traces at 4 window phases**, not on the failures above.
- Decide how it coexists with per-sajda events, which the haptic sajda tick and the "sujood k of 2" dots rely on.
- Cover the edge cases: sujood al-sahw and tilawah (a sujood stretch without a ruku before it), and Witr / 1-rakaa prayers.

The detector-change AC above is left open: there's no single-moment signal to build on, and the structural change needs its own story and a decision on those product questions.
