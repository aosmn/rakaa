# M0-03 — Empty Compose screens + nav shell

**Epic:** M0 — Scaffold

## Story
As a developer, I want the screen skeleton and navigation graph in place before any real feature work, so that later stories slot UI into a known structure instead of each inventing navigation.

## Acceptance criteria
- [ ] Compose for Wear OS + Horologist added
- [ ] `SwipeDismissableNavHost` wired with routes for: Start, Session, Summary, History, Settings, Onboarding (all placeholder content)
- [ ] Confirmed installable on a real watch (not just emulator) — installs and navigates between placeholders

## Technical notes
Reference: `PLAN.md` §3 app UI table. Session screen's swipe-dismiss block is NOT implemented here — that's m4-02; this story only establishes the nav graph shape.

## Dependencies
Blocked by: m0-01-gradle-scaffold.md
