# M4-03 — Ongoing Activity session pin

**Epic:** M4 — In-prayer hardening

## Story
As a worshipper, I want my active prayer session pinned to the watch face and recents, so that if I accidentally leave the session screen, I can return to it in one tap instead of losing my count.

## Acceptance criteria
- [ ] Ongoing Activity API used to pin the active session while `SessionService` (M3-01) is running
- [ ] Tapping the Ongoing Activity indicator returns directly to the live Session screen (ambient or interactive, matching current state)
- [ ] Ongoing Activity clears automatically when the session ends (summary shown, or service stopped)

## Technical notes
Reference: `PLAN.md` §3 "Ongoing Activity", §3 UI table note "Ongoing Activity is the recovery path" (referenced from m4-02).

## Dependencies
Blocked by: m3-01-session-service.md
