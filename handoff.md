# Rakaa for Wear OS — Handoff

_Last updated: 2026-08-19_

A Wear OS app that counts sajdas/rakaas from wrist motion during prayer, silences the watch, and stays invisible until the worshipper needs to glance at it. Full product/architecture context: [docs/DESIGN.md](docs/DESIGN.md), [docs/DESIGN-WEAROS.md](docs/DESIGN-WEAROS.md), [docs/PLAN.md](docs/PLAN.md). Backlog: [docs/stories/README.md](docs/stories/README.md).

## Where things stand

**Epics M0–M4 are done. M5 (onboarding, calibration & surfaces) is in progress: 6/9 stories done (`m5-02` and `m5-09` just closed out, both verified on-device), the rest open or blocked. `m5-07`'s ambient-dots follow-up is resolved and user-confirmed on-device.**

## ✅ Closed: `m5-02` (DND onboarding deep-link) — verified on-device 2026-08-19

Resumed and finished. First reconnect attempt found the device wasn't actually in a fresh state (`dnd_notice_shown` was already persisted `true` from prior testing, so the gate silently no-op'd) — reset with `adb shell pm clear com.rakaa.wear` for a genuinely clean run before re-verifying. **Note for future on-device retesting of onboarding gates: a plain reinstall over the same package doesn't necessarily clear `SharedPreferences`; `pm clear` does.**

Two real on-device findings from the original implementation pass, both fixed in code and now confirmed:
1. **This watch (Samsung Galaxy Watch SM-R900, One UI Watch/API 36) has no activity for `ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS` at all** — confirmed independently via `adb shell am start -a android.settings.NOTIFICATION_POLICY_ACCESS_SETTINGS` ("unable to resolve Intent") — a real device/OEM gap, not an app bug. Dialog now checks `Intent.resolveActivity` up front and shows a no-"Enable"-button fallback ("This watch doesn't offer a way to grant notification-policy access...") with a single "Got it" when it's unavailable, plus a `try/catch` around the actual launch as defense-in-depth.
2. **The dialog's content overflowed the round screen** — fixed with `ScalingLazyColumn`, this app's own already-proven round-screen-scrollable pattern.

Confirmed on-device: fallback copy renders correctly (screenshotted), scrolls without clipping, "Got it" proceeds into the session, and a second prayer-chip tap doesn't re-show the dialog. All three ACs ticked in `docs/stories/m5-02-dnd-onboarding.md` and `docs/stories/README.md`.

## ✅ Closed: `m5-09` (persistent numeral + dots) — verified on-device 2026-08-19

`SessionScreen.kt`'s ambient-only `AmbientSessionContent` renamed to `SessionDisplay` and parameterized by `ambient: Boolean`; the old separate interactive `"$rakaaCount"` + static `"rakaa"` label layout was deleted and replaced with a call to the same composable. Only numeral/dot/background color differ now — ambient keeps its existing `ambientDimGray`/`MIN_DOT_GRAY` logic, interactive resolves to full-brightness `MaterialTheme.colors.onBackground` over the app's themed near-black background.

On-device verification hit a real snag worth knowing about: this test device's Always-On Display is off at the OS level (`m4-06`'s pre-existing, known gap), so the system never grants the app an ambient state under normal conditions — the screen just sleeps. Worked around it by force-enabling with `adb shell settings put global ambient_enabled 1` (the same technique `m4-06`'s addendum already flagged as temporarily effective before Samsung's power management reverts it), which was enough to actually screenshot a real ambient render and confirm identical numeral/dot position, size, and spacing against the interactive screenshot — no layout jump. Touch-lock and the bottom-edge manual-end zone were both re-confirmed unaffected (mid-screen tap did nothing; long-press ended the session cleanly into Summary). Reverted `ambient_enabled` back to `0` afterward. All five ACs ticked in `docs/stories/m5-09-persistent-numeral-and-dots.md` and `docs/stories/README.md`.

| Epic | Status |
|---|---|
| M0 — Scaffold | ✅ done |
| M1 — Sensor spike & trace recorder | mostly done; `m1-03` (≥15 diverse traces) still short — 13/15 traces, 1 person, no ruku-heavy/genuine-sahw trace, no left wrist; `m1-04` (formal go/no-go) not formally closed but superseded in practice — M2 already shipped and hit its own accuracy gate |
| M2 — Detection core | ✅ done — 100% accuracy / 0 false rakaat on the 12-trace golden set (single person/wrist/strap; diverse re-validation still owed, tracked under `m1-03`/`m6-06`) |
| M3 — Live session vertical slice | ✅ done |
| M4 — In-prayer hardening | ✅ done |
| M5 — Onboarding, calibration & surfaces | in progress — see below |
| M6 — Beta & polish | not started |

### M5 detail

| Story | Status |
|---|---|
| m5-01 calibration wizard | ✅ done, committed — not yet verified on-device |
| m5-02 DND onboarding deep-link | ✅ done, committed, **verified on-device** (2026-08-19) |
| m5-03 Settings screen | ✅ done, committed, **verified on-device** (2026-08-16) |
| m5-04 history screen | ⬜ open |
| m5-05 quick-start tile | ⬜ open |
| m5-06 ACTIVITY_RECOGNITION permission | ✅ done, committed — verified on-device |
| m5-07 ambient sajda dots + dimness | ✅ done, committed — **on-device visibility finding resolved and user-confirmed (2026-08-18), see below** |
| m5-08 onboarding step feedback | ⬜ open |
| m5-09 persistent numeral + dots (ambient/interactive) | ✅ done, committed, **verified on-device** (2026-08-19) |

## ✅ Resolved: ambient sajda dots barely visible

`m5-07` landed two dots below the ambient rakaa numeral showing sajda progress within the current rakaa. First on-device pass came back "almost invisible." Fixed across three further real on-device iteration passes: `DotSize` 6dp → 10dp → 16dp → 24dp, `EMPTY_DOT_ALPHA` 0.25 → 0.45, a new `MIN_DOT_GRAY` (0x66) floor decoupling dot brightness from the numeral's own configurable dimness (so the dimmest numeral preset can't drag the dots below legibility too), and an explicit `NumeralFontSize` (60sp, up from `display1`'s 40sp default) added along the way after a request for a bigger numeral too. **User-confirmed on-device (2026-08-18): sizing now looks good.** Details in `m5-07`'s story file addendum.

## What's built so far

- **Detection core** (`core-detection`, pure Kotlin, no Android): `SensorPipeline` → `GravityEstimator` → `WindowFeatureExtractor` → `CalibrationMatcher` (posture classifier) → `PrayerStateMachine` (rakaa/sajda counting), wired together by `DetectionPipeline`. 100% accuracy / 0 false rakaat on a 12-trace golden regression suite.
- **Live session** (`app`): foreground `SessionService` with wake lock, DND save/set/restore (persisted before change, restored in `finally`), Start → Session → Summary flow, ambient mode with dimmed numeral + sajda-progress dots, touch lock + swipe-dismiss block during a session, walk-away/button/timeout session ending (plus an on-screen bottom-edge long-press fallback since the hardware stem button never reaches the app on this OEM), Ongoing Activity notification pin.
- **Haptics** (`HapticsController`): sajda tick, rakaa-count pulse, final-rakaa cue — real `Vibrator` API. The rakaa-count tap was lengthened (80ms → 160ms, 120ms → 200ms without amplitude control) after real on-device feedback that rakaa 1's single tap read too close to the sajda tick; the texture contrast itself (faint/short vs firm/longer) is now confirmed working.
- **Settings** (`m5-03`): haptic-mode chip (Off/Count/FinalCue), independent sajda-tick toggle, inactivity-timeout preset, ambient-dimness preset, re-run-calibration entry point — all persisted via `SettingsProto`/`SettingsRepository`. Also closed a known gap from `m4-05` (sensor batching latency now actually switches based on whether haptics are on) and made the inactivity timeout configurable end-to-end. Verified on-device.
- **Ambient sajda dots + dimness** (`m5-07`): user-confirmed on-device — see the resolved item above.
- **Persistent numeral + dots** (`m5-09`): interactive and ambient Session screens now share one `SessionDisplay` composable, differing only in color — no more separate "N / rakaa" text layout swapping in on every ambient⇄interactive transition. Verified on-device.
- **Calibration wizard** (`m5-01`): practice sujood/ruku capture → averaged profile → persisted via `core-data` DataStore, used by `SessionService` when present, falling back to the shared default otherwise.
- **DND onboarding deep-link** (`m5-02`): one-time gate ahead of `m4-06`'s AOD notice, checks `isNotificationPolicyAccessGranted` and deep-links to notification-policy settings; falls back to a no-"Enable" dialog on OEMs (like the test SM-R900) with no such settings activity at all. Verified on-device.
- **Debug-only detection diagnostics**: `SessionService` now logs every window's posture classification (posture + confidence) and every confirmed `PrayerEvent`, gated by `BuildConfig.DEBUG` — added after a real field report (see below) exposed that there was previously zero way to diagnose a live miscount after the fact.
- **Golden-trace regression suite**: 12 real recorded prayer traces (1 person, both-ish conditions on right wrist), each asserted against a hand-verified exact event sequence — the project's real safety net against detection-pipeline regressions.

## Known open gaps (not blocking, but real)

- **False-sajda field report, unresolved**: a live Asr session counted 9 sajdas instead of 8. No crash caused it (confirmed via logcat — the process ran continuously through the whole session). Leading hypothesis: the already-documented tashahhud-lean false-sajda pattern (`CalibrationMatcher`'s `leanCentroid` negative example mitigates but doesn't guarantee zero on thin, single-person calibration data) — Asr has a middle tashahhud, which fits, but this hasn't been confirmed with real data yet. The debug diagnostic logging above exists specifically to catch the next occurrence with real evidence instead of a guess.
- **Left wrist**: currently detects zero sajdas — `m2-03`'s addendum, fix tracked as `m6-07`, deliberately sequenced last pending more left-wrist data.
- **AOD (Always-On Display)**: can't be force-enabled by the app (no permission for that); `m4-06` detects it being off and explains once, but a real device quirk (Samsung power management reverting even an `adb`-level override) means this stays a cosmetic gap, not a counting-correctness one.
- **`m1-03` diverse data collection** is still short (1 person, 1 wrist, 1 strap fit) — everything built on top of it (all of M2 onward) is accepted risk pending more real-world traces, per the user's own explicit earlier decision.
- **Nothing has been pushed to `origin/main`** — local `main` is ~59 commits ahead of `origin/main`. CI (`m0-02`) has never actually run against real pushes.

## Environment notes (for picking this up on a different machine)

- JDK 17 via asdf (`.tool-versions` in repo root), not the machine's global JDK.
- `compileSdk`/`targetSdk` pinned to **36** — several dependency versions needed stepping down from absolute-latest because those required `compileSdk 37`, not installable anywhere yet. Don't casually bump without checking `gradle/libs.versions.toml` still resolves.
- A Samsung Galaxy Watch (SM-R900) is paired over Wi-Fi debugging (`adb devices -l` should show `adb-RFAT73J3KNP-...`). The transport ID changes across reconnects but the device ID stays stable; if it's a new session or the pairing expired, re-pair via the watch's Developer Options → Wireless debugging.
- No `sdkmanager`/`avdmanager`/Wear system image on this machine — no Wear emulator; all on-device verification uses the real paired watch.
- Launch the installed app with `adb shell am start -n com.rakaa.wear/.MainActivity`, **not** `adb shell monkey -p com.rakaa.wear -c android.intent.category.LAUNCHER 1` — the latter was used casually earlier in this project's on-device testing and turned out to inject one *random* UI event alongside the launch (that's what the trailing `1` argument means to `monkey`), not just open the app cleanly. Real, confirmed source of confusing "the prompt doesn't show up" symptoms during `m5-02`'s testing.
- **To visually test ambient-mode UI on this device**, `adb shell settings put global ambient_enabled 1` temporarily forces Always-On Display on (it's off by default at the OS level here, `m4-06`'s known gap) long enough to screenshot a real ambient render instead of the screen just sleeping — confirmed working again for `m5-09`'s verification. Revert with `... ambient_enabled 0` when done; it may also revert on its own (Samsung power management, per `m4-06`'s addendum).
- This project has repeatedly found (and fixed) real `kotlinx-coroutines-test` scoping hazards — a leaked `viewModelScope`/`DataStore` internal scope across test methods in the same JVM fork surfacing as `UncaughtExceptionsBeforeTest` in a *different*, unrelated test. If a new test touching real DataStore/ViewModel coroutines is flaky only when run as part of the full suite (not in isolation), this is the first thing to suspect — see `SettingsRepositoryTest`/`SettingsViewModelTest`/`SessionViewModelTest`'s own doc comments for the established fix pattern (explicit scope, cancelled in `tearDown`; `runBlocking` instead of `runTest` if the flakiness is a noise-attribution issue with `SessionServiceTest` specifically).

## How to resume implementation work

Each story in `docs/stories/` is self-contained. To pick one up: `/implement-story <story-id>` (e.g. `/implement-story m5-04-history-screen`). The skill definition is at `.claude/skills/implement-story/SKILL.md` — it reads the story, checks dependencies, writes tested code respecting the module boundaries in `PLAN.md`, and closes the loop by ticking boxes in the story file and `docs/stories/README.md`.

Reasonable next pick: `m5-04` (history screen), `m5-05` (quick-start tile), or `m5-08` (onboarding step feedback) — all independent, open, unblocked.
