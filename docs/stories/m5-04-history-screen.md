# M5-04 — Session history

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a user, I want to see a simple list of my past prayer sessions, so that I can review counts and durations without the app treating this as a streak or a performance record.

## Acceptance criteria
- [ ] History screen lists past sessions (prayer, rakaa count, sajda count, duration, timestamp) from `core-data` `HistoryProto`
- [ ] Ring-buffer storage of the last 200 sessions, all on-device (per `PLAN.md` §3 core-data — no Room needed at this size)
- [ ] Explicitly no streaks, badges, or comparative/gamified framing anywhere on this screen (per `DESIGN-WEAROS.md` §5 non-goals)
- [ ] Anomalies from a session (odd sajda count, sensor quality issues) shown as sensor observations, never as a judgment on prayer validity (per `DESIGN-WEAROS.md` §2 "Summary")

## Technical notes
Reference: `PLAN.md` §3 core-data `HistoryProto`, `DESIGN-WEAROS.md` §2 "After salam — summary" and §5 non-goals.

## Dependencies
Blocked by: m3-03-minimal-session-flow.md
