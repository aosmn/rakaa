# M4-02 — Touch lock + swipe-dismiss block

**Epic:** M4 — In-prayer hardening

## Story
As a worshipper, I want the screen to ignore all touches during a prayer session, so that sleeve contact, mat contact, or sujood pressure never trigger a phantom action or accidentally exit the session.

## Acceptance criteria
- [ ] All touch input consumed and ignored on the Session screen while a session is active
- [ ] Swipe-to-dismiss is blocked on the Session screen (per `PLAN.md` §3 UI table — Ongoing Activity, m4-03, is the intended recovery path instead)
- [ ] Hardware stem button remains the only functional input during a session (button handling itself is m4-04's `SessionEndDetector`)
- [ ] Verified on-device: deliberately touching/pressing the screen during an active session produces no navigation or state change

## Technical notes
Reference: `DESIGN-WEAROS.md` §2 "Touch is disabled for the whole session", `PLAN.md` §3 UI table, §6 risk 3 (button capture varies by OEM — relevant context for this story's button-exemption boundary).

## Dependencies
Blocked by: m4-01-ambient-mode.md
