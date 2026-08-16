# M5-07 — Ambient sajda progress dots + configurable numeral dimness

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a worshipper, I want to see how many sajdas I've done in the current rakaa (not just the rakaa count) on the ambient screen, and to set the numeral's brightness to whatever I find comfortably visible, so that the glance-during-tashahhud moment (`DESIGN-WEAROS.md` §2) resolves both kinds of doubt — "which rakaa?" and "which sajda?" — and works for my eyes specifically.

## Design decision (2026-08-16)
Confirmed with the user, ahead of writing this story:
- Two small dots below the rakaa numeral represent sajda progress *within the current rakaa*: both empty → one filled after the first sajda → both filled after the second, resetting to empty at the start of each new rakaa. Not a running total (that's already on the Summary screen) — specifically the "first or second sajda?" doubt the glance moment exists to resolve, per `DESIGN-WEAROS.md`'s haptics section describing the same doubt for the (separate, off-by-default) sajda-tick haptic.
- Numeral dimness becomes user-configurable, not a fixed value. This is bundled with the dots into one story (not split) but is blocked on `m5-03`'s Settings screen actually existing — there's nowhere to put the control otherwise. Don't build a bespoke settings UI just for this; wait for `m5-03`.
- `DESIGN-WEAROS.md` §2 updated already to reflect this decision (not deferred until implementation, since it's a confirmed product decision, not speculative).

## Acceptance criteria
- [ ] Ambient composable (`SessionScreen.kt`'s `AmbientSessionContent`, from `m4-01`) gains two small dots below the numeral, reading `sajdaCount`'s position within the current rakaa (0/1/2, resetting on `RakaaCompleted` — derive from existing `SessionState.Running` fields, not a new one, unless none currently expose it)
- [ ] Dots are static (no animation, per the ambient screen's existing "no animation" rule) and low-luminance like the numeral, not full brightness
- [ ] Numeral (and dot) dimness reads from a persisted setting instead of the current hardcoded `AmbientDimColor`
- [ ] Setting is adjustable from the Settings screen (`m5-03`) — a small addition to that story's scope, not a new screen
- [ ] Persisted via `core-data` (Proto DataStore, matching `DndController`'s established pattern from `m3-02`) so the choice survives app restarts
- [ ] Sensible default matches today's hardcoded value (`0xFF666666`) if no preference has been set yet

## Technical notes
Reference: `DESIGN-WEAROS.md` §2 (updated), `m4-01`'s `AmbientSessionContent` (what this extends), `m3-02`'s `DndController`/Proto DataStore pattern (what the persistence should mirror), `m5-03`'s Settings screen (where the control lives).

Whether `SessionState.Running` already carries enough to derive "sajdas in the current rakaa" or needs a new field is an open implementation question for whoever picks this up — check `SessionRepository`/`SessionState` (`m3-01`) first rather than assuming.

## Dependencies
Blocked by: m4-01-ambient-mode.md (complete), m5-03-settings-screen.md (not started — this story cannot begin until the Settings screen exists to host the dimness control)
