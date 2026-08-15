# M6-02 — Device compatibility pass

**Epic:** M6 — Beta & polish

## Story
As a user on any mainstream Wear OS device, I want the app to work correctly regardless of manufacturer quirks, so that my experience doesn't depend on which watch I happen to own.

## Acceptance criteria
- [ ] Full pass on minimum device matrix: Pixel Watch (any gen), Galaxy Watch 4+ (per `PLAN.md` §1 A6 minSdk rationale)
- [ ] Sensor batching latency verified per-device against the ≤500 ms haptics-on target (per `PLAN.md` §6 risk 1 — some OEM sensor HALs ignore requested latency; verify `flush()` on posture transitions compensates)
- [ ] Ambient invalidation-on-rakaa verified per-device (per `PLAN.md` §6 risk 2); fallback behavior confirmed on any device that clamps it
- [ ] Stem-button capture verified per-device, including Samsung's button reservations (per `PLAN.md` §6 risk 3); touch-exempt edge-zone fallback confirmed working where needed

## Technical notes
Reference: `PLAN.md` §4 M6, §6 risks 1–3. This story is where the three device-specific risk mitigations from the plan get empirically verified, not just coded defensively.

## Dependencies
Blocked by: m4-05-haptics-controller.md, m4-04-session-end-detector.md, m4-01-ambient-mode.md
