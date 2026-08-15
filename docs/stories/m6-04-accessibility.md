# M6-04 — TalkBack accessibility pass

**Epic:** M6 — Beta & polish

## Story
As a user relying on screen-reader support, I want the non-session screens (start, settings, history, onboarding) to work correctly with TalkBack, so that the app is usable regardless of vision.

## Acceptance criteria
- [ ] TalkBack pass across Start, Settings, History, Onboarding/Calibration screens — content descriptions, focus order, and actionable-element labeling correct
- [ ] Explicitly scoped to non-session screens only: the Session screen's touch-lock (M4-02) intentionally disables interaction during prayer, and remains out of scope for TalkBack navigation per that design decision — this should be a documented, deliberate exclusion, not an oversight
- [ ] Verified on a real device with TalkBack enabled, not just via lint accessibility warnings

## Technical notes
Reference: `PLAN.md` §4 M6 exit list ("TalkBack pass on non-session screens" — note the explicit scoping already present in the plan).

## Dependencies
Blocked by: m5-03-settings-screen.md, m5-04-history-screen.md, m5-01-calibration-wizard.md
