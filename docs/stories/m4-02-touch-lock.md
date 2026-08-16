# M4-02 — Touch lock + swipe-dismiss block

**Epic:** M4 — In-prayer hardening

## Story
As a worshipper, I want the screen to ignore all touches during a prayer session, so that sleeve contact, mat contact, or sujood pressure never trigger a phantom action or accidentally exit the session.

## Acceptance criteria
- [x] All touch input consumed and ignored on the Session screen while a session is active
- [x] Swipe-to-dismiss is blocked on the Session screen (per `PLAN.md` §3 UI table — Ongoing Activity, m4-03, is the intended recovery path instead)
- [x] Hardware stem button remains the only functional input during a session (button handling itself is m4-04's `SessionEndDetector`)
- [ ] Verified on-device: deliberately touching/pressing the screen during an active session produces no navigation or state change

## Implementation notes (2026-08-16)

- **`SessionScreen`**: every pointer event landing anywhere on the screen — ambient or interactive — is swallowed by a `Modifier.pointerInput` that consumes each `PointerEvent` at `PointerEventPass.Initial` (on the way *down* the tree, before any child ever sees it) in an infinite loop matching the composable's own lifetime. Deliberately not scoped to "only where there happens to be a clickable element" — a belt-and-suspenders full-screen intercept, not reliant on there being nothing left to accidentally trigger.
- **The old "End session" chip is gone**, not just inert. Once touch is fully consumed, a visible-but-unreachable button would be actively misleading UI. `SessionViewModel.endSession()` and the `onSessionEnded` navigation callback are both still present and correct — `m4-04`'s `SessionEndDetector` (walk-away/button/timeout, the very next story) is what will call them, not a touch handler. This is a real, deliberate ~1-story gap in *manual* session-ending (no way to end a session at all, by touch or button, until `m4-04` lands) — acceptable given the two stories are being built back-to-back in this same session, not left open-ended.
- **Swipe-to-dismiss**: handled at `RakaaNavHost`, not inside `SessionScreen` — that gesture belongs to `SwipeDismissableNavHost`'s own box, outside this composable's tree. `userSwipeEnabled` is computed reactively from `navController.currentBackStackEntryFlow` (collected via `collectAsState`), `false` exactly when the current route is the Session route — not a one-time check, since the same `NavHost` instance persists across the whole back stack's lifetime as the user navigates.
- **Hardware button**: untouched by this story on purpose — only pointer/touch events are intercepted, key events (`onKeyDown`) are left completely alone, so `m4-04` has a clean surface to wire the stem button against.
- **Testing**: no new automated test. This project has no Compose UI test infrastructure (an established, repeated choice across `m4-01`/`m5-06`/`m4-06` — not a gap specific to this story), and the low-level `pointerInput`/`awaitPointerEvent` gesture-consuming code would need synthetic `PointerInputChange` events to test meaningfully, which is exactly the class of thing this project defers to on-device verification for rather than building brittle infrastructure around. `userSwipeEnabled`'s own route-comparison expression is a single boolean check against a live `NavController`, too trivial and too Android-dependent to warrant extracting into a separately-tested pure function, matching the bar `m5-06`'s permission-branching logic was already held to. Verified by direct code review, plus the full test suite, detekt, and ktlint passing unchanged, and both debug and release builds compiling cleanly.
- **Not yet verified on-device**: AC4 explicitly needs a real watch (deliberate touching/pressing during an active session, confirming no navigation or state change) — flagged, not faked.

## Technical notes
Reference: `DESIGN-WEAROS.md` §2 "Touch is disabled for the whole session", `PLAN.md` §3 UI table, §6 risk 3 (button capture varies by OEM — relevant context for this story's button-exemption boundary).

## Dependencies
Blocked by: m4-01-ambient-mode.md
