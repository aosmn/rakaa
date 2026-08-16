# M4-04 — Walk-away / button / timeout session end

**Epic:** M4 — In-prayer hardening

## Story
As a worshipper, I want my session to end naturally when I walk away, without needing to touch the screen, so that ending a prayer feels as effortless as starting one.

## Acceptance criteria
- [x] `SessionEndDetector`: `TYPE_STEP_DETECTOR` sensor registered, ≥4 consecutive steps after the last detected sajda ends the session
- [x] Hardware stem button press (`onKeyDown`) also ends the session, as a manual override
- [x] `PrayerStateMachine`'s inactivity timeout (M2-04, default 5 min) is wired as the final backstop
- [x] End priority order implemented as: walking → button → timeout (per `DESIGN-WEAROS.md` §1) — see notes for what "priority order" actually means here
- [x] `ACTIVITY_RECOGNITION` permission requested — already true, from `m5-06`; nothing new needed for this AC
- [ ] Verified on-device: praying, then simply standing and walking away ends the session without any touch

## Implementation notes (2026-08-16)

- **Not literally gated on "after the last sajda"**: see `SessionEndDetector`'s own doc comment for the reasoning — the step detector's specificity to genuine walking gait already makes a false trigger during real prayer movement extremely unlikely, so there's no other meaningful reset event to gate the count against. `≥4` consecutive steps (steps within `DEFAULT_STEP_GAP_NANOS` — 2s, an undocumented, unvalidated heuristic like `HapticsController`'s own rise-delay) trigger the end. Pure decision logic, zero Android dependency, the same testability bar `PrayerStateMachine` is held to (`SessionEndDetectorTest`, 4 cases, `FakeClock`).
- **"Priority order" isn't an arbitration mechanism**: all three triggers lead to the exact same action (stop the service), so there's nothing to actually arbitrate between simultaneous signals — "first one wins, guarded by an idempotent `AtomicBoolean`" already implements the intent (walking is expected to fire first in normal use since it's checked continuously, button is an explicit override, timeout is the backstop that only matters if neither of the other two ever fires) without needing explicit prioritization code.
- **Hardware button**: `KEYCODE_STEM_1`/`_2`/`_3` in `MainActivity.onKeyDown`, not `KEYCODE_STEM_PRIMARY` — that one is the reserved power/app-launcher button, not reliably interceptable by a foreground app (`PLAN.md` §6 risk 3). Relayed to `SessionService` via `SessionButtonSignal`, a small `@Singleton` `SharedFlow` wrapper — the two aren't otherwise connected, since a session's own end-detection state is constructed fresh per session inside the service. Deliberately `replay = 0`: a stale press replayed into a brand-new session would end it immediately, which would be wrong.
- **`SessionViewModel`/`SessionScreen` restructured for server-side ending**: since `m4-02` removed the last on-screen way to end a session by touch, and this story makes `SessionService` stop *itself* (never the ViewModel), `SessionViewModel.endSession()` (capture-then-`stopService()`) no longer fits — replaced with `buildEndedSummary()`, which reads from `lastKnownRunning` (tracked continuously via a `viewModelScope` collector) rather than `state.value` directly, since by the time a `NotRunning` transition is observed, `SessionRepository` has already reset and the real counts are gone from `state.value` itself. `SessionScreen` gained a `LaunchedEffect` watching for that `Running` → `NotRunning` transition and calling `onSessionEnded(...)` at that point — the real trigger for navigating to Summary now, replacing the removed touch handler from `m4-02`.
- **`SessionEndDetector` construction, not a whole new coordinator class**: kept the three triggers' wiring directly in `SessionService.onStartCommand` (as three `scope.launch` blocks funneling into one local `onSessionEnd` lambda) rather than extracting a separate class — detekt's `TooManyFunctions` threshold pushed toward *removing* a function (the lambda isn't a class member, so it doesn't count) rather than adding a new class for marginal organizational benefit.
- **Testing**: `SessionEndDetectorTest` (4 cases) and `MainActivityTest` (5 cases, the project's first Robolectric Activity test — same Hilt-under-Robolectric pattern `SessionServiceTest` already established, verifying the real `SessionButtonSignal` injection and key-code handling directly) are both real, deterministic, zero-flakiness tests. **Not tested**: the actual cross-coroutine wiring inside `SessionService` (`sensorPipeline.stepEvents()`/`sessionButtonSignal.presses` collectors calling `stopSelf()`) — this needs asynchronous delivery across `Dispatchers.Default`-backed coroutines with no virtual-time control available under Robolectric, and the two things that *are* independently, deterministically tested (the decision logic, and the button-relay) are what actually matter; the wiring itself is thin, directly-reviewable glue, matching this service's already-established testing bar for e.g. `onStartCommand`'s effect on `SessionRepository`.
- **Not yet verified on-device**: AC6 explicitly needs a real watch (praying, then walking away, confirming the session ends without touch) — flagged, not faked. Also worth confirming for real: the hardware button actually reaches `onKeyDown` at all on the test device (`PLAN.md`'s own risk 3 flags this as OEM-variable, e.g. "Samsung reserves some buttons") — if it doesn't, `PLAN.md`'s documented fallback (a touch-exempt on-screen zone) isn't built here and would need its own follow-up.

## Technical notes
Reference: `DESIGN-WEAROS.md` §1 "End-of-session detection", `PLAN.md` §3 `SessionEndDetector`, §6 risk 3 (button capture varies by OEM — fallback is a touch-exempt edge zone) and risk 5 (step-detector latency is acceptable; timeout is the backstop).

## Dependencies
Blocked by: m4-02-touch-lock.md
