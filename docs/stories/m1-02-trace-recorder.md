# M1-02 — Debug recorder + labeling + export

**Epic:** M1 — Sensor spike & trace recorder ⚠️ go/no-go gate

## Story
As a developer, I want a debug-only screen that records raw accelerometer data alongside human-entered sajda timestamps, so that I can build a labeled dataset to prove (or disprove) that sujood is detectable before investing in the full detector.

## Acceptance criteria
- [ ] Debug-build-only screen (must not exist in release builds — gate via build variant, not just a hidden menu)
- [ ] Start/stop recording; tap-to-label button the tester presses at each sajda during a real prayer, timestamped against the same clock as the accel stream
- [ ] Export to CSV via `adb pull` (accel samples + label events, per `PLAN.md` §2 `core-detection/src/test/resources/traces/` format)
- [ ] Recorder captures wrist (left/right) and strap fit (loose/snug) as trace metadata

## Technical notes
Reference: `PLAN.md` §3 `TraceRecorder`, §4 M1 exit criterion. This is the highest-leverage story in the whole backlog — it produces the data that determines whether the project's core technical bet is sound.

## Dependencies
Blocked by: m1-01-sensor-pipeline.md
