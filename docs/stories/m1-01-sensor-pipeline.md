# M1-01 — Accelerometer capture pipeline

**Epic:** M1 — Sensor spike & trace recorder ⚠️ go/no-go gate

## Story
As a developer, I want a reliable accelerometer stream at a known sample rate, so that both the trace recorder and (later) the live detector consume identical, well-understood sensor data.

## Acceptance criteria
- [ ] `SensorPipeline` wraps `SensorManager`, exposes `callbackFlow<AccelSample(t, x, y, z)>`
- [ ] Registered at 50 Hz; batching latency configurable (default: unbatched for this spike, per A7 in `PLAN.md`)
- [ ] Handles sensor unregister/re-register across app lifecycle without dropping the flow
- [ ] Verified on-device: logged sample rate matches requested rate within tolerance

## Technical notes
Reference: `PLAN.md` §3 `SensorPipeline`, A7 (batching latency is mode-dependent — this story ships the simple unbatched case; mode-dependent batching is refined in later milestones once live sessions exist).

## Dependencies
Blocked by: m0-01-gradle-scaffold.md
