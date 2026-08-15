# M4-04 — Walk-away / button / timeout session end

**Epic:** M4 — In-prayer hardening

## Story
As a worshipper, I want my session to end naturally when I walk away, without needing to touch the screen, so that ending a prayer feels as effortless as starting one.

## Acceptance criteria
- [ ] `SessionEndDetector`: `TYPE_STEP_DETECTOR` sensor registered, ≥4 consecutive steps after the last detected sajda ends the session
- [ ] Hardware stem button press (`onKeyDown`) also ends the session, as a manual override
- [ ] `PrayerStateMachine`'s inactivity timeout (M2-04, default 5 min) is wired as the final backstop
- [ ] End priority order implemented as: walking → button → timeout (per `DESIGN-WEAROS.md` §1)
- [ ] `ACTIVITY_RECOGNITION` permission requested (also required for the health-type foreground service, per `PLAN.md` §3 permissions)
- [ ] Verified on-device: praying, then simply standing and walking away ends the session without any touch

## Technical notes
Reference: `DESIGN-WEAROS.md` §1 "End-of-session detection", `PLAN.md` §3 `SessionEndDetector`, §6 risk 3 (button capture varies by OEM — fallback is a touch-exempt edge zone) and risk 5 (step-detector latency is acceptable; timeout is the backstop).

## Dependencies
Blocked by: m4-02-touch-lock.md
