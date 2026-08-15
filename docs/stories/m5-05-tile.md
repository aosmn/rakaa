# M5-05 — Quick-start tile with time-of-day default

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a user, I want to start a session in a single tap from a watch face swipe, pre-selecting the most likely prayer for the current time of day, so that starting is as frictionless as the "invisible during prayer" principle demands.

## Acceptance criteria
- [ ] ProtoTile implemented: shows the time-of-day-inferred likely prayer
- [ ] Single tap starts `SessionService` (M3-01) and launches directly into the Session screen
- [ ] Tile name/label fits without truncation on both Pixel Watch and Galaxy Watch tile templates (per naming discussion — "Rakaa" is 5 characters, verify against actual tile templates)
- [ ] Tile remains inert (no background work, no battery cost) when no session is active

## Technical notes
Reference: `PLAN.md` §3 "Tile", §2 UX "Start — two taps or fewer from the watch face" in `DESIGN-WEAROS.md`. Full prayer-times-based smart defaults (vs. simple time-of-day heuristic) are post-1.0 per `DESIGN-WEAROS.md` §5.

## Dependencies
Blocked by: m3-01-session-service.md
