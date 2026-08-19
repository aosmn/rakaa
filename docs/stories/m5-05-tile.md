# M5-05 — Quick-start tile with time-of-day default

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a user, I want to start a session in a single tap from a watch face swipe, pre-selecting the most likely prayer for the current time of day, so that starting is as frictionless as the "invisible during prayer" principle demands.

## Acceptance criteria
- [x] ProtoTile implemented: shows the time-of-day-inferred likely prayer
- [x] Single tap starts `SessionService` (M3-01) and launches directly into the Session screen
- [ ] Tile name/label fits without truncation on both Pixel Watch and Galaxy Watch tile templates (per naming discussion — "Rakaa" is 5 characters, verify against actual tile templates) — **not visually confirmed, see implementation notes**
- [x] Tile remains inert (no background work, no battery cost) when no session is active

## Technical notes
Reference: `PLAN.md` §3 "Tile", §2 UX "Start — two taps or fewer from the watch face" in `DESIGN-WEAROS.md`. Full prayer-times-based smart defaults (vs. simple time-of-day heuristic) are post-1.0 per `DESIGN-WEAROS.md` §5.

## Dependencies
Blocked by: m3-01-session-service.md

## Implementation notes (2026-08-19, done except AC3 — verified on-device where possible)

**Where it lives:** new `androidx.wear.tiles`/`androidx.wear.protolayout` dependencies
(`tiles` 1.6.2, `protolayout` 1.4.2, `androidx.concurrent:concurrent-futures`
1.3.0 for a `ListenableFuture` without pulling in full Guava — Google's
`listenablefuture` shim artifact only carries the interface, not
`Futures.immediateFuture`). New `app`-module `tile` package:
`inferLikelyPrayerType` (pure `LocalTime -> PrayerType`, six fixed
contiguous windows, plain-JUnit-tested with no Android dependency) and
`RakaaTileService` (no Hilt, no injected dependencies at all — every
request is answered synchronously from wall-clock time and `packageName`,
both already on `this`). Built directly against `LayoutElementBuilders`/
`ModifiersBuilders`/`ActionBuilders` primitives rather than the higher-level
`protolayout-material` Chip/PrimaryLayout wrappers — deliberately, to avoid
guessing that library's exact fluent-builder method names against a version
newer than any documentation this session had available; verified the real
API shape directly by downloading and `javap`-inspecting the actual AARs
instead of relying on possibly-stale training knowledge, which is also how
every builder call in this story compiled correctly on close to the first
real attempt.

**AC2's wiring**: the tile's `Clickable` uses a `LaunchAction` targeting
`MainActivity` with a new `EXTRA_TILE_PRAYER_TYPE` string extra (lives in
`RakaaDestination.kt`, the consuming side, not on `RakaaTileService` itself —
mirrors `ARG_PRAYER_TYPE`'s existing precedent). `MainActivity.onCreate`
reads it from its own launching `Intent` and passes it into
`RakaaNavHost(tilePrayerTypeExtra = ...)`, which combines it with
`AppStartupViewModel`'s existing "already running" check (extracted into a
small, directly `internal`-testable `startDestination(...)` pure function --
see `RakaaNavHostTest` — rather than threading the tile extra through that
ViewModel and touching its own already-tested logic). Landing on the Session
route is what actually starts `SessionService`, via
`SessionViewModel.init` — the exact same path a Start-screen prayer chip
already uses, not a separate one this story invents.

**Testing**: `TimeOfDayPrayerInferenceTest` (plain JUnit, all six window
boundaries), `RakaaNavHostTest` (the three-way `startDestination` decision,
plain JUnit), `RakaaTileServiceTest` (Robolectric, using the official
`androidx.wear.tiles:tiles-testing` `TestTileClient` — a real service-bind
integration test via the same connection path the system Tiles surface
actually uses, not direct calls to `onTileRequest`/`onTileResourcesRequest`,
which Kotlin's `protected` visibility doesn't let an unrelated test class
call directly anyway). Found and fixed one real Robolectric hazard along the
way: `TestTileClient`'s bind completes via a `ServiceConnection` callback
posted to the main looper, which never fires under Robolectric's
default paused-looper mode unless something explicitly idles it first — a
plain blocking `.get()` deadlocked every time before adding
`shadowOf(Looper.getMainLooper()).idle()` before the blocking wait.

**On-device verification (2026-08-19, same SM-R900):**
- `dumpsys package com.rakaa.wear` confirms `RakaaTileService` registered
  correctly for `BIND_TILE_PROVIDER` with the right permission.
- **AC2 confirmed fully, real end-to-end**: sent the exact `Intent` the
  tile's `LaunchAction` would send (`am start -n com.rakaa.wear/.MainActivity
  --es com.rakaa.wear.EXTRA_TILE_PRAYER_TYPE ASR`) — landed directly on the
  live Session screen, no Start-screen step. Ran the session to completion
  and cross-checked the persisted `history.pb` bytes directly: `prayer_type`
  decoded to `PRAYER_TYPE_ASR` (value `3`), confirming the prayer type
  really flowed end-to-end from the tile's extra through to a real recorded
  session, not just that the screen looked right.
- **AC4 confirmed**: no started-service side effect from answering a tile
  request (see `RakaaTileServiceTest`'s own doc comment for why that's
  asserted by design/code-inspection rather than a runtime check now — an
  earlier version of that same assertion caught the test harness's own
  bind intent, a false signal, not a real one).
- **AC3 not confirmed**: spent substantial effort trying to reach the real
  OS "Add tiles" picker on this Samsung One UI Watch build to see the tile
  rendered in its actual carousel slot (long-press a tile → "Edit" →
  swipe to the trailing "+ Add tiles" entry → search/scroll a long,
  categorized Samsung Health-dominated list for "Rakaa"). Screen-timeout
  and round-trip-latency interactions repeatedly reset the picker back to
  the watch face or landed on the wrong item before a scroll depth deep
  enough to reach third-party apps in that list was found; confirmed no
  accidental tile got added to the real carousel in the process (checked
  the full existing carousel's content afterward). Not worth continuing to
  force given the real risk of further destabilizing the exploration --
  this needs a human's five seconds on the actual watch (long-press →
  Edit → swipe to "+" → find Rakaa) far more than it needs more automated
  guessing. Nothing about the risk is structural: the label is the app's
  own `"Rakaa"` string (5 characters, `strings.xml`), rendered in a `Column`
  with `expand()` width/height, not an artificially cramped box.
