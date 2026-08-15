# M2-01 — Low-pass gravity vector filter

**Epic:** M2 — Detection core

## Story
As a developer, I want a pure-Kotlin low-pass filter that turns raw accelerometer samples into a stable gravity unit vector, so that downstream posture classification works on orientation, not noisy raw motion.

## Acceptance criteria
- [ ] `GravityEstimator` in `core-detection`, no Android dependency
- [ ] Input: `AccelSample` stream; output: gravity unit vector per sample
- [ ] Unit tests against synthetic signals (known static orientations, known noise injected)
- [ ] Sanity-checked against at least one real M1 trace: estimated gravity vector during a labeled sujood window matches the expected "palm down, forearm horizontal" orientation

## Technical notes
Reference: `PLAN.md` §3 `core-detection` pipeline diagram.

## Dependencies
Blocked by: m1-04-cluster-analysis-gate.md (go decision)
