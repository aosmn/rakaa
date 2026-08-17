# Rakaa for Wear OS — Handoff

_Last updated: 2026-08-17_

A Wear OS app that counts sajdas/rakaas from wrist motion during prayer, silences the watch, and stays invisible until the worshipper needs to glance at it. Full product/architecture context: [docs/DESIGN.md](docs/DESIGN.md), [docs/DESIGN-WEAROS.md](docs/DESIGN-WEAROS.md), [docs/PLAN.md](docs/PLAN.md). Backlog: [docs/stories/README.md](docs/stories/README.md).

## Where things stand

**Epics M0–M4 are done. M5 (onboarding, calibration & surfaces) is in progress: 4/8 stories done, the rest either open or blocked. Working tree is clean — everything through `m5-07` is committed.**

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
| m5-02 DND onboarding deep-link | ⬜ open |
| m5-03 Settings screen | ✅ done, committed, **verified on-device** (2026-08-16) |
| m5-04 history screen | ⬜ open |
| m5-05 quick-start tile | ⬜ open |
| m5-06 ACTIVITY_RECOGNITION permission | ✅ done, committed — verified on-device |
| m5-07 ambient sajda dots + dimness | ✅ done, committed — **on-device finding: dots almost invisible, not yet fixed, see below** |
| m5-08 onboarding step feedback | ⬜ open |

## 🟡 Open right now: ambient sajda dots barely visible

`m5-07` landed two dots below the ambient rakaa numeral showing sajda progress within the current rakaa, texture-differentiated by alpha (filled = full dim color, empty = 25% alpha) rather than shape/animation. Installed and tested on the real watch: **user-reported the dots are "almost invisible."** Not root-caused yet — leading suspects, untested: `DotSize` (6.dp) may just be too small at arm's-length ambient-glance distance, and/or `EMPTY_DOT_ALPHA` (0.25f) stacked on an already-dim base color may drop below what's practically visible on this display, and even the *filled* dot might be too faint relative to the numeral's much larger `display1` text at the same base color.

**Next action**: needs a real on-device contrast/size iteration — try larger `DotSize` and/or a higher alpha floor (possibly decoupled from the numeral's own configurable dimness, so the dots stay legible even at the dimmest numeral preset) — then reinstall and get the user's read on it again before calling this AC actually satisfied. Documented in `m5-07`'s story file and `docs/stories/README.md`, not silently left implicit.

## What's built so far

- **Detection core** (`core-detection`, pure Kotlin, no Android): `SensorPipeline` → `GravityEstimator` → `WindowFeatureExtractor` → `CalibrationMatcher` (posture classifier) → `PrayerStateMachine` (rakaa/sajda counting), wired together by `DetectionPipeline`. 100% accuracy / 0 false rakaat on a 12-trace golden regression suite.
- **Live session** (`app`): foreground `SessionService` with wake lock, DND save/set/restore (persisted before change, restored in `finally`), Start → Session → Summary flow, ambient mode with dimmed numeral + sajda-progress dots, touch lock + swipe-dismiss block during a session, walk-away/button/timeout session ending (plus an on-screen bottom-edge long-press fallback since the hardware stem button never reaches the app on this OEM), Ongoing Activity notification pin.
- **Haptics** (`HapticsController`): sajda tick, rakaa-count pulse, final-rakaa cue — real `Vibrator` API. The rakaa-count tap was lengthened (80ms → 160ms, 120ms → 200ms without amplitude control) after real on-device feedback that rakaa 1's single tap read too close to the sajda tick; the texture contrast itself (faint/short vs firm/longer) is now confirmed working.
- **Settings** (`m5-03`): haptic-mode chip (Off/Count/FinalCue), independent sajda-tick toggle, inactivity-timeout preset, ambient-dimness preset, re-run-calibration entry point — all persisted via `SettingsProto`/`SettingsRepository`. Also closed a known gap from `m4-05` (sensor batching latency now actually switches based on whether haptics are on) and made the inactivity timeout configurable end-to-end. Verified on-device.
- **Ambient sajda dots + dimness** (`m5-07`): see the open item above.
- **Calibration wizard** (`m5-01`): practice sujood/ruku capture → averaged profile → persisted via `core-data` DataStore, used by `SessionService` when present, falling back to the shared default otherwise.
- **Debug-only detection diagnostics**: `SessionService` now logs every window's posture classification (posture + confidence) and every confirmed `PrayerEvent`, gated by `BuildConfig.DEBUG` — added after a real field report (see below) exposed that there was previously zero way to diagnose a live miscount after the fact.
- **Golden-trace regression suite**: 12 real recorded prayer traces (1 person, both-ish conditions on right wrist), each asserted against a hand-verified exact event sequence — the project's real safety net against detection-pipeline regressions.

## Known open gaps (not blocking, but real)

- **Ambient dots barely visible** — see the open item above, the freshest finding.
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
- This project has repeatedly found (and fixed) real `kotlinx-coroutines-test` scoping hazards — a leaked `viewModelScope`/`DataStore` internal scope across test methods in the same JVM fork surfacing as `UncaughtExceptionsBeforeTest` in a *different*, unrelated test. If a new test touching real DataStore/ViewModel coroutines is flaky only when run as part of the full suite (not in isolation), this is the first thing to suspect — see `SettingsRepositoryTest`/`SettingsViewModelTest`/`SessionViewModelTest`'s own doc comments for the established fix pattern (explicit scope, cancelled in `tearDown`; `runBlocking` instead of `runTest` if the flakiness is a noise-attribution issue with `SessionServiceTest` specifically).

## How to resume implementation work

Each story in `docs/stories/` is self-contained. To pick one up: `/implement-story <story-id>` (e.g. `/implement-story m5-04-history-screen`). The skill definition is at `.claude/skills/implement-story/SKILL.md` — it reads the story, checks dependencies, writes tested code respecting the module boundaries in `PLAN.md`, and closes the loop by ticking boxes in the story file and `docs/stories/README.md`.

Reasonable next picks: fix the ambient-dots visibility finding (small, contained, real user-facing gap on a just-shipped feature), `m5-04` (history screen), or `m5-02`/`m5-05`/`m5-08` — all independent, open, unblocked.
