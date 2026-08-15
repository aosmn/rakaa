# M3-03 — Start → Session → Summary (interactive only)

**Epic:** M3 — Live session vertical slice

## Story
As a worshipper, I want to start a prayer session, pray, and see an accurate summary afterward, so that the core value of the app is provable end-to-end before any polish work begins.

## Acceptance criteria
- [x] Start screen: manual prayer selection (rotary/list is fine for now — full rotary picker polish is not required here)
- [x] Starting a session launches `SessionService` (M3-01) and navigates to a minimal Session screen (interactive mode only — ambient mode is m4-01)
- [x] Session screen shows live rakaa count (interactive, not yet ambient-optimized)
- [x] Manual "end session" action navigates to Summary
- [x] Summary shows rakaa count, sajda count, duration
- [x] Uses hardcoded/placeholder calibration data from M1 traces (full calibration wizard is m5-01) — inherited unchanged from `m3-01`'s `defaultCalibrationProfile`; no new work needed here

## Implementation notes (2026-08-15)

- **Navigation argument passing**: `RakaaDestination.Session`/`.Summary` became parameterized route templates (`session/{prayerType}`, `summary/{rakaaCount}/{sajdaCount}/{durationSeconds}`), registered via standard `androidx.navigation` `navArgument`/`NavType` (resolved transitively through `androidx-wear-compose-navigation`, no new dependency needed). Final counts are captured by the caller (`SessionViewModel.endSession`) and passed as route args to Summary — **not** re-read from `SessionRepository` after navigating, since `SessionService.onDestroy` (m3-01) resets it back to `NotRunning` by design. Getting this wrong would have shown a zeroed Summary every time; caught by reasoning through the existing m3-01 design before writing code, not discovered by a failing test.
- **`hiltViewModel()` reads the same `SavedStateHandle` the nav host populates**: `SessionScreen`'s composable doesn't need to manually parse the `prayerType` argument and re-pass it down — `SessionViewModel`'s `@Inject constructor(savedStateHandle: SavedStateHandle, ...)` receives it automatically from the same back-stack entry Hilt-Navigation-Compose scopes the ViewModel to. Simpler than the first draft, which threaded `prayerType` through an extra composable parameter that turned out to be redundant.
- **`SessionViewModel.init` doesn't guard against double-starting** the service (e.g. on a config-change recreation) — it relies entirely on `SessionService`'s own `collectJob == null` idempotency (m3-01) rather than re-implementing that check here. Verified explicitly, not just assumed: a dedicated test constructs two ViewModel instances and confirms both harmlessly call `startForegroundService` (the *service's* guard is what stops a real double-start, proven in m3-01's own tests, not re-proven here).
- **Start screen** shows the 6 MVP-selectable prayers (Fajr/Dhuhr/Asr/Maghrib/Isha/Open) in `DESIGN-WEAROS.md`'s stated order — Taraweeh is excluded even though `PrayerType` the enum has it, since taraweeh mode is explicitly post-1.0 (`DESIGN-WEAROS.md` §5). The old direct Start→Summary shortcut chip (from m0-03's placeholder wiring) was removed rather than kept: once Summary requires real arguments, a no-data shortcut into it doesn't make sense and would just render zeros.
- **Testing**: `SessionViewModelTest` (6 Robolectric cases, `SessionRepository`/`FakeClock` constructed directly rather than via Hilt — same plain-DI pattern `SessionRepositoryTest` established) covers the service-start intent (correct extra, defaults to `OPEN` on a missing/unrecognized extra), `endSession`'s captured-summary math (verified against a real elapsed-duration computation via the fake clock, not just presence of *some* number), the zeroed-summary case when nothing is running, and the double-init idempotency point above.
- **Known, honest verification gap — the same one already on record for m3-01/m3-02**: this project has no Compose UI test infrastructure yet (`m0-03`'s own screens were verified on-device, not via automated Compose tests — no precedent to extend here without a separate decision to introduce one). `RakaaNavHost`'s route wiring and all three screens' actual on-screen rendering are reviewed directly and confirmed to compile/assemble, but **not verified on a real device or emulator** — `PLAN.md` §4's M3 exit criterion ("a real prayed 4-rakaa session on-wrist counts correctly end-to-end") remains unconfirmed until that happens. This is the natural next step once a watch is available to test against.
- **Unrelated, pre-existing, non-blocking**: `hiltViewModel()` (used in `SessionScreen`) emits a deprecation warning under this project's dependency versions — the function moved to a new package upstream. Doesn't fail the build; not fixed here since it's a dependency-hygiene item orthogonal to this story's scope, but worth a follow-up.

## Technical notes
Reference: `PLAN.md` §4 M3 exit criterion: "a real prayed 4-rakaa session on-wrist counts correctly end-to-end; DND provably restores the pre-session filter, including after force-kill." This story is the first point at which a real person can pray a real prayer against the real app.

## Dependencies
Blocked by: m3-01-session-service.md, m3-02-dnd-controller.md
