# M2-02 — Windowed feature extraction

**Epic:** M2 — Detection core

## Story
As a developer, I want gravity-vector data reduced to per-window features (mean orientation, motion variance), so that the classifier operates on a small, stable feature set instead of raw per-sample noise.

## Acceptance criteria
- [x] `WindowFeatureExtractor` in `core-detection`: 0.5 s hop windows, outputs mean gravity vector + motion variance ("stillness") per window
- [x] Unit tests: known-still windows produce low variance; known-moving windows produce high variance
- [x] Verified against M1 traces: sujood windows show the low-variance signature expected from the M1-04 analysis

## Implementation notes (2026-08-15)

Same explicit-exception territory as `m2-01`: `m1-04`'s go/no-go isn't formally closed, but this is pure signal-processing math, so built ahead by the same decision.

- **Design**: non-overlapping 0.5s windows, anchored to the first sample's own timestamp (not wall-clock-aligned) — matches `GravityEstimator`'s same `flow { }`-scoped-state pattern, so a `WindowFeatureExtractor` instance is safely reusable across concurrent collections. A window is only emitted once a sample arrives past its boundary (proven complete), matching `GravityEstimator`'s same "never emit on stream completion" rule — a live sensor stream never truly completes, and a trailing partial window's stats would be based on less data than a real one.
- **Sensor-gap handling**: if a real gap in samples skips past several window boundaries, the extractor advances directly to the boundary that actually contains the next sample rather than fabricating empty windows for the silent gap in between — covered by a dedicated test.
- **Two real test bugs, both found by running the suite, not assumed correct**:
  - A synthetic test's window-count arithmetic was wrong: 50 samples at 20ms period spans a full 1000ms (crossing *two* 500ms boundaries), not one — the test expected 1 emitted window but the real, correct behavior is 2. Also found a second bug in the same investigation: a manually-appended "trailing" sample used an absolute timestamp *earlier* than most of the preceding list (non-monotonic order a real sensor stream would never produce). Both fixed by reworking the sample construction to only fill exactly one window before appending a genuinely later trailing sample.
  - The real-trace test's first draft compared *aggregate* variance over the whole 2-second held/transition spans (matching the throwaway script's methodology) against what the *actual* per-0.5s-window computation produces — a different, generally much smaller number, since aggregating over 2 seconds captures inter-window drift that a single 0.5s window doesn't. Re-verified with a script replicating the exact production windowing logic: held-sajda windows individually range 0.00003-0.00301, and — critically — the "transition region" isn't uniformly elevated; its first ~1s is still just the tail of the held sajda (as low as 0.00009), with the real spike concentrated in one specific window (~0.013 at t=42.0s). A `min`-of-transition assertion would have incorrectly failed despite the transition being clearly, correctly detectable; switched to `max`-of-held vs `max`-of-transition, which matches how a brief, surrounded-by-stillness transition actually shows up in windowed data.
- **Reuse**: factored the CSV trace-loading helper (previously duplicated in `m2-01`'s real-trace test) into a shared `TraceLoader.kt`, used by both real-trace tests now.

## Technical notes
Reference: `PLAN.md` §3 pipeline diagram — sits between `GravityEstimator` and `PostureClassifier`.

## Dependencies
Blocked by: m2-01-gravity-estimator.md
