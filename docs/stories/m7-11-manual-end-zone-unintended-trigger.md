# M7-11 — Bottom-edge manual-end zone triggers without the user's awareness

**Epic:** M7 — Sajda detection accuracy hardening

_Added 2026-08-23, from the same on-device `m7-09` retest session that surfaced `m7-10`. Filed as its own story rather than folded into `m7-10` because the mechanism is unrelated (session lifecycle / touch handling, not detection classification) — but it directly caused a real session to end mid-prayer, which is the same user-visible harm class (a real prayer, undercounted) the rest of M7 exists to close._

## Story
As a worshipper, I want the on-screen manual-end zone to only end my session on a real, deliberate action, so that incidental contact during normal prayer movement can't silently cut a session short.

## Evidence (2026-08-23)

New debug logging added this session (`SessionService.onSessionEnd`, see `m7-10`'s "How this was found") records which of the three end triggers fires: `walkAway`, `buttonOrManualEnd`, or `inactivityTimeout`. In one ~90-second on-device test, `buttonOrManualEnd` fired twice:

- `08:34:59.809` — after a deliberate, user-confirmed early end of a non-prayer practice session. Not a bug: matches the user's own account exactly.
- `08:36:21.255` — at the end of a real, user-confirmed 2-rakaat prayer, this one **was** a deliberate manual end too, per the user directly: *"had to manually end because it only counted 1 rakaa"* — a reaction to `m7-10`'s undercounting bug, not an accidental trigger.

Both firings this session turned out to be genuinely deliberate once checked directly with the user — so this story is **not** confirmed as a live bug from this session's own evidence. It's filed because of what the investigation ruled out on the way to that conclusion, worth recording for whoever hits a real accidental case next:

- `MainActivity`'s hardware-stem-button path (`onKeyDown`, `KEYCODE_STEM_1/2/3`) is confirmed physically unreachable on this test OEM (Samsung Galaxy Watch SM-R900) — intercepted as a system back-gesture before `onKeyDown` ever sees it (documented in `SessionScreen.kt`'s own comment, `m5-02`-era finding). The bottom-edge long-press zone (`SessionViewModel.triggerManualEnd`) is the *only* other caller of the same `sessionButtonSignal` — so on this device, `reason=buttonOrManualEnd` in the log is unambiguously the long-press zone, never the hardware button.
- Before asking the user directly, the investigation initially misread one `buttonOrManualEnd` firing as likely-accidental purely from touch-event timing (`ACTION_DOWN`→`ACTION_UP` gap comfortably past the ~500ms long-press threshold, landing suspiciously close to the moment of going into a real sajda). The user's own account corrected that — a reminder that touch timing alone isn't sufficient evidence of *intent*, only of *contact*, and that this class of question needs to be asked directly rather than inferred.

## What this story actually is

Not a confirmed bug — a flagged risk, worth a deliberate look given how much surface area for accidental contact real sujood/ruku motion creates against a 32dp screen-edge zone, per that zone's own doc comment (`SessionScreen.kt`: "long-press only, not a tap — filters brief incidental sujood/mat contact"). That comment's own premise (a brief tap should be filtered, only a sustained long-press should count) hasn't yet been stress-tested against a real accidental long-hold — e.g. a sleeve or mat resting against that exact strip for the ~500ms+ threshold during genuine prostration, which is a physically plausible scenario during real prayer that this project hasn't specifically gone looking for.

## Acceptance criteria
- [ ] Deliberately try to reproduce an accidental trigger of the manual-end zone during real prostration/ruku motion (sleeve, mat, wrist angle) — confirm or rule out the risk this story flags, with real evidence either way, not just review
- [ ] If reproducible: evaluate hardening options (a longer hold threshold, a confirmation step, relocating/resizing the zone, or requiring a second corroborating signal like away-from-the-body pitch) before picking one
- [ ] If not reproducible after a genuine attempt: close this story with that finding recorded, rather than leaving it open indefinitely on pure suspicion
- [ ] No regression to the zone's actual intended use — it remains this OEM class's only working manual-end path per `m4-04`'s own risk note (`PLAN.md` §6 risk 3)

## Technical notes
`SessionScreen.kt`'s `ManualEndZoneHeight` (32dp) and its `detectTapGestures(onLongPress = ...)` handler are the whole surface here; `SessionViewModel.triggerManualEnd()` and `SessionButtonSignal` are the plumbing to `SessionService`. The new `sessionEnd reason=` debug log (`SessionService`, `m7-10`'s addendum) is what would make a *future* real accidental trigger immediately diagnosable rather than requiring the touch-timing forensics this session's investigation initially had to fall back on.

## Dependencies
Related: `m7-10-ruku-misclassification-real-transitions.md` (same on-device session; the second `buttonOrManualEnd` firing here was the user's direct reaction to that story's bug, not an independent incident). Related: `m4-04`'s own manual-end-zone design (not a numbered M7 story; see `PLAN.md` §6 risk 3 and `SessionScreen.kt`'s doc comment for the original design intent this story re-examines).

## Addendum (2026-11-15): the opposite failure: the user couldn't end a session
A normal session left running by accident kept counting for about 16 minutes (11 rakaa, 23 sajda) across later TraceRecorder prayers, and the user couldn't find how to end it ("there is a running prayer in the watch app that i cant seem to end"). The side button doesn't reach the app on this watch, and the only way out, a long-press on the 20 × 2 dp gold bar at the bottom edge, wasn't discovered. It was ended with an adb long-press on that bar (`sessionEnd reason=buttonOrManualEnd`). So the manual-end zone may be too hidden as well as at risk of accidental triggers: both sides of this story's question.
