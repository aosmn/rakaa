# M3-03 — Start → Session → Summary (interactive only)

**Epic:** M3 — Live session vertical slice

## Story
As a worshipper, I want to start a prayer session, pray, and see an accurate summary afterward, so that the core value of the app is provable end-to-end before any polish work begins.

## Acceptance criteria
- [ ] Start screen: manual prayer selection (rotary/list is fine for now — full rotary picker polish is not required here)
- [ ] Starting a session launches `SessionService` (M3-01) and navigates to a minimal Session screen (interactive mode only — ambient mode is m4-01)
- [ ] Session screen shows live rakaa count (interactive, not yet ambient-optimized)
- [ ] Manual "end session" action navigates to Summary
- [ ] Summary shows rakaa count, sajda count, duration
- [ ] Uses hardcoded/placeholder calibration data from M1 traces (full calibration wizard is m5-01)

## Technical notes
Reference: `PLAN.md` §4 M3 exit criterion: "a real prayed 4-rakaa session on-wrist counts correctly end-to-end; DND provably restores the pre-session filter, including after force-kill." This story is the first point at which a real person can pray a real prayer against the real app.

## Dependencies
Blocked by: m3-01-session-service.md, m3-02-dnd-controller.md
