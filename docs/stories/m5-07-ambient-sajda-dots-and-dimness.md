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
- [x] Ambient composable (`SessionScreen.kt`'s `AmbientSessionContent`, from `m4-01`) gains two small dots below the numeral, reading `sajdaCount`'s position within the current rakaa (0/1/2, resetting on `RakaaCompleted` — derive from existing `SessionState.Running` fields, not a new one, unless none currently expose it)
- [x] Dots are static (no animation, per the ambient screen's existing "no animation" rule) and low-luminance like the numeral, not full brightness
- [x] Numeral (and dot) dimness reads from a persisted setting instead of the current hardcoded `AmbientDimColor`
- [x] Setting is adjustable from the Settings screen (`m5-03`) — a small addition to that story's scope, not a new screen
- [x] Persisted via `core-data` (Proto DataStore, matching `DndController`'s established pattern from `m3-02`) so the choice survives app restarts
- [x] Sensible default matches today's hardcoded value (`0xFF666666`) if no preference has been set yet

## Technical notes
Reference: `DESIGN-WEAROS.md` §2 (updated), `m4-01`'s `AmbientSessionContent` (what this extends), `m3-02`'s `DndController`/Proto DataStore pattern (what the persistence should mirror), `m5-03`'s Settings screen (where the control lives).

Whether `SessionState.Running` already carries enough to derive "sajdas in the current rakaa" or needs a new field is an open implementation question for whoever picks this up — check `SessionRepository`/`SessionState` (`m3-01`) first rather than assuming.

## Dependencies
Blocked by: m4-01-ambient-mode.md (complete), m5-03-settings-screen.md (complete)

## Implementation notes (2026-08-16)

**Persistence and Settings-screen control were already done.** `m5-03`
landed `SettingsProto.ambient_numeral_dim_gray`, `SettingsRepository`'s
zero-resolves-to-`AppSettings.DEFAULT_AMBIENT_DIM_GRAY` (`0x66`, matching
today's hardcoded `0xFF666666` exactly) logic, and the Settings screen's
"Dimness" chip (`SettingsViewModel.cycleAmbientDimness()`, cycling
dim/medium/bright presets) as deliberate added scope for this story — its
own doc comment says so explicitly. This story's real remaining work was
making the ambient screen actually *read* that persisted value, plus the
dots.

**`sajdasInCurrentRakaa` is a derived property, not a new field** —
`SessionState.Running.sajdasInCurrentRakaa = sajdaCount - rakaaCount * 2`.
`SessionRepository.onEvent` already keeps `sajdaCount` (running total) and
`rakaaCount` (completed pairs) in exact lockstep with `PrayerStateMachine`'s
own internal `sajdasInCurrentPair` counter, so this arithmetic can never go
negative or exceed 2 — verified both by reasoning through the state
machine's own synchronous event-pairing and by a dedicated
`SessionStateTest` covering the boundary cases (fresh rakaa, mid-pair,
the instant `rakaaCount` catches up, and a trailing extra sajda beyond a
prayer's expected total).

**Dots are texture-differentiated by alpha, not shape** — filled = the dim
color at full alpha, empty = the same color at 25% alpha. No animation, no
outline/border composable. Mirrors the haptics side's own "same signal,
different intensity" approach (`HapticsController`'s faint/short vs
firm/longer) rather than introducing a second visual language for
on/off state.

**`SessionViewModel.ambientDimGray`** wires `SettingsRepository.settings`
through via `SharingStarted.Eagerly` — matching `SettingsViewModel`'s own
established reasoning (see that class's doc comment) even though this
value is only ever read for display here, not to compute a "next" value;
Eagerly is the already-proven-safe choice, not worth re-litigating whether
`WhileSubscribed` would also be fine for a screen that's always collecting.

**Real test-flakiness finding, distinct from `m5-03`'s three**: adding a
real `SettingsRepository`-backed coroutine to `SessionViewModel` for the
first time exposed a *fourth* async-testing hazard, in `SessionViewModelTest`
specifically (Robolectric-based, adjacent to `SessionServiceTest`).
Confirmed via a real failing run, not assumed:
1. `SessionViewModelTest` never cancelled a constructed `SessionViewModel`'s
   `viewModelScope` at all before this story — harmless as long as the only
   thing a leaked collector watched was `SessionRepository`'s in-memory,
   never-torn-down `StateFlow`. Once `ambientDimGray` added a real
   DataStore-backed collector, a leaked `viewModelScope` outliving its own
   test method and reacting to `settingsDataStoreScope` getting cancelled in
   `tearDown` started throwing asynchronously into *later* tests. Fixed by
   tracking every constructed `SessionViewModel` and cancelling each one's
   `viewModelScope` in `tearDown`.
2. That alone wasn't sufficient for a `runTest`-based assertion specifically:
   this file's own existing doc comment already documented, for
   `triggerManualEnd`'s test, that `runTest`'s uncaught-exception tracking
   isn't properly scoped per test class within the same JVM fork and picks
   up `SessionServiceTest`'s own pre-existing, harmless "No step detector
   available on this device" async noise as if it were the current test's
   own failure. Hit the exact same thing again here (confirmed via the
   actual failure's stack trace, not assumed to be the same cause) — fixed
   the same documented way: `runBlocking` instead of `runTest` for this one
   assertion.

**Verification:** new `SessionStateTest` (5 cases), extended
`SessionViewModelTest` (2 new cases for `ambientDimGray`), extended
`SessionRepositoryTest` unaffected (no change to its own contract). Full
project `test` task run 5x, `detekt`/`ktlintCheck`, and both
`assembleDebug`/`assembleRelease` all pass.

**On-device finding (2026-08-17), not yet fixed:** user-reported the dots
are "almost invisible" on the real ambient screen. Likely contributing
factors, not yet root-caused against the real device: `DotSize` (6.dp) may
simply be too small at a glance/arm's-length distance; `EMPTY_DOT_ALPHA`
(0.25f) applied on top of an already-dim base color may drop the empty dot
below the display's practically-perceivable range entirely, and even the
*filled* dot (full `dimColor`, i.e. the same low-luminance gray as the
numeral) may read as too faint at that much smaller size than the numeral's
`display1` text. Open follow-up, not addressed in this pass — needs a
real on-device contrast/size pass (larger dots and/or a higher minimum
alpha/luminance floor distinct from the numeral's own dimness setting)
before this AC can be considered genuinely satisfied in practice, not just
by code review.

**Resolved on-device (2026-08-18), after three real iteration passes:**
1. `DotSize` 6.dp → 10.dp, `EMPTY_DOT_ALPHA` 0.25f → 0.45f, plus a new
   `MIN_DOT_GRAY` (0x66) floor on the dots' own color — decoupled from the
   numeral's configurable dimness so the dimmest numeral preset can't also
   drag the dots below legibility. Still reported too faint/small.
2. Second on-device request, this time for a bigger numeral too:
   `NumeralFontSize` added at 60.sp (explicit override — `display1` is
   already Wear Compose Material's largest built-in style, so this needs a
   literal size, not a different named style), `DotSize` 10.dp → 16.dp.
   Numeral read fine; dots still reported too small.
3. Third pass, dots only: `DotSize` 16.dp → 24.dp, spacing/padding nudged
   to match (10.dp/12.dp). **User-confirmed on-device (2026-08-18): dots
   sizing now looks good.** This AC is genuinely satisfied now, not just by
   code review — closing the loop this story's own previous addendum asked
   for.
