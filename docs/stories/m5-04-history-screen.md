# M5-04 — Session history

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a user, I want to see a simple list of my past prayer sessions, so that I can review counts and durations without the app treating this as a streak or a performance record.

## Acceptance criteria
- [x] History screen lists past sessions (prayer, rakaa count, sajda count, duration, timestamp) from `core-data` `HistoryProto`
- [x] Ring-buffer storage of the last 200 sessions, all on-device (per `PLAN.md` §3 core-data — no Room needed at this size)
- [x] Explicitly no streaks, badges, or comparative/gamified framing anywhere on this screen (per `DESIGN-WEAROS.md` §5 non-goals)
- [x] Anomalies from a session (odd sajda count, sensor quality issues) shown as sensor observations, never as a judgment on prayer validity (per `DESIGN-WEAROS.md` §2 "Summary")

## Technical notes
Reference: `PLAN.md` §3 core-data `HistoryProto`, `DESIGN-WEAROS.md` §2 "After salam — summary" and §5 non-goals.

## Dependencies
Blocked by: m3-03-minimal-session-flow.md

## Implementation notes (2026-08-19, done — verified on-device)

**Where it lives:** new `history.proto` (core-data) defining `HistoryProto`
(`repeated PrayerSessionProto sessions`) and its own `PrayerTypeProto` enum
(core-data can't reference `core-detection`'s plain-Kotlin `PrayerType`
directly from a `.proto` file, so this hand-mapped copy mirrors the pattern
`SettingsProto`'s `RakaaFeedbackModeProto` already established), plus
`HistorySerializer` and a new `provideHistoryStore` in `DataStoreModule`. New
`app`-module `history` package: `PrayerSession` (domain model, with
`hasUnmatchedSajda` derived from `sajdaCount % 2 != 0` — `DESIGN-WEAROS.md`
§2's "odd sajda count" / "unmatched posture events" anomaly categories
collapse into that one honestly-derivable check, since a completed rakaa
always pairs exactly 2 sajdas), `HistoryRepository` (ring-buffer write +
newest-first read, mirrors `CalibrationRepository`'s established
DataStore-repository shape), and `HistoryViewModel`. `HistoryScreen.kt`
replaces its old `PlaceholderScreen` stub with a real `ScalingLazyColumn`
list (this app's proven round-screen-scrollable pattern) or a "No sessions
yet" empty state. `PrayerType.displayName()` (`StartScreen.kt`) and
`formatDuration` (extracted from `SummaryScreen.kt` into a new shared
`DurationFormat.kt`) are reused rather than duplicated.

**A real bug found and fixed via on-device testing, not just unit tests:**
the first implementation wrote history via a fire-and-forget
`viewModelScope.launch { historyRepository.recordSession(...) }` inside
`SessionViewModel.buildEndedSummary()`, reasoning the write didn't need to
block the caller. `SessionScreen`'s caller immediately follows that call with
`navigate()` to Summary with `popUpTo(Start)`, which pops Session off the
back stack and clears its `SessionViewModel` — cancelling `viewModelScope`,
and with it, whatever in-flight write that launch hadn't yet completed. This
is exactly the same class of `kotlinx-coroutines-test` scope-cancellation
hazard this project has repeatedly found in *tests* (see `handoff.md`'s
environment notes), just surfacing for real here in production code, on a
real device, instead. Fixed by making `buildEndedSummary()` itself
`suspend` and awaiting `historyRepository.recordSession(...)` directly
rather than launching it — the write then runs on `SessionScreen`'s own
`LaunchedEffect` coroutine (the actual caller), which isn't torn down until
after this function returns and the subsequent `navigate()` call runs, so
the write is guaranteed to finish first. `SessionViewModelTest`'s two
existing `buildEndedSummary` tests and two new ones (records to history;
skips the write when no session was ever seen running) all updated to
`runBlocking` accordingly, per this file's own established reasoning for why
`runTest` isn't safe in this specific test class.

**On-device verification (2026-08-19, same SM-R900):** confirmed the empty
state ("No sessions yet") on first launch, then ran two real sessions
end-to-end (one via the bottom-edge manual-end long-press) and confirmed via
a pulled/decoded `history.pb` that both persisted with the right field
values, *and* via a real screenshot of the rendered History screen: correct
prayer name, counts, `m:ss` duration, and formatted timestamp for each,
newest session first, and — since one of the two real sessions organically
ended with an odd sajda count (1 sajda, 0 rakaa) — the exact anomaly note
("1 sajda recorded outside a completed rakaa") rendering for that entry and
*not* the other, confirming AC4 with real data rather than a contrived test
case. Did not separately re-verify the 200-entry ring-buffer cap on-device
(that's `HistoryRepositoryTest`'s own unit-test territory, no device-specific
behavior involved) or localization of the timestamp format (out of scope,
`m6-03`).
