# Rakaa for Wear OS — Handoff

_Last updated: 2026-08-15_

A Wear OS app that counts sajdas/rakaas from wrist motion during prayer, silences the watch, and stays invisible until the worshipper needs to glance at it. Full product/architecture context: [docs/DESIGN.md](docs/DESIGN.md), [docs/DESIGN-WEAROS.md](docs/DESIGN-WEAROS.md), [docs/PLAN.md](docs/PLAN.md). Backlog: [docs/stories/README.md](docs/stories/README.md).

## Where things stand

**Epic M0 (Scaffold) is done. Epic M1 (sensor spike & trace recorder — the go/no-go gate for the whole project) is 2/4 stories in, and now blocked on a human task, not a coding task.**

| Story | Status |
|---|---|
| m0-01 Gradle scaffold | ✅ done, committed |
| m0-02 CI pipeline | ✅ done, committed (workflow untested on GitHub — no push yet) |
| m0-03 Compose nav shell | ✅ done, committed — verified on real Galaxy Watch |
| m1-01 Accelerometer pipeline | ✅ done, committed — verified on real watch (49.8 Hz measured vs 50 Hz target) |
| m1-02 Trace recorder | ✅ implemented and verified end-to-end on real watch — **not yet committed** (see below) |
| m1-03 Collect ≥15 traces | ⏳ **next — needs a human doing real recordings, see below** |
| m1-04 Go/no-go analysis | blocked on m1-03 |
| M2 onward | blocked on m1-04's go decision |

## ⚠️ Uncommitted work

`m1-02`'s implementation is done and verified but sitting uncommitted in the working tree (`git status` shows modified/new files under `app/src/debug`, `app/src/release`, `app/src/testDebug`, plus nav/catalog changes). Commit it before doing anything else — say "commit current progress" and it'll be staged and committed the same way every prior story was.

Local `main` is also 2 commits ahead of `origin/main` (nothing has been pushed since the initial `git remote add`). Push whenever you're ready; nothing depends on it yet except that CI (`m0-02`) has never actually run.

## What's built so far

- **Project skeleton**: 3-module Gradle project (`core-detection` pure Kotlin, `core-data` Android library, `app` Android app), Hilt DI, detekt + ktlint, GitHub Actions CI config.
- **Compose for Wear OS nav shell**: `MainActivity` → `RakaaNavHost` with all 6 screens from the design (Start, Session, Summary, History, Settings, Onboarding) as placeholders, verified installing and navigating on a real Galaxy Watch.
- **`SensorPipeline`**: wraps the accelerometer as a `Flow<AccelSample>` at 50 Hz, verified against real hardware.
- **Trace recorder** (debug-build-only, structurally absent from release — verified by inspecting the compiled release APK's class list): records accel + tap-to-label sajda events + wrist/strap metadata, exports CSV via `adb pull`. Full record→label→stop→pull→inspect flow verified on the real watch.

## Environment notes (for picking this up on a different machine)

- JDK 17 via asdf (`.tool-versions` in repo root), not the machine's global JDK.
- `compileSdk`/`targetSdk` pinned to **36**, not the newest installed platform — several dependency versions (Compose BOM, lifecycle, hilt-navigation-compose) required stepping down from their absolute-latest release because those needed `compileSdk 37`, which isn't an installable platform anywhere yet. Versions in `gradle/libs.versions.toml` are the ones that actually resolve and build; don't casually bump to "latest" without checking this.
- A Samsung Galaxy Watch (SM-R900) has been paired over Wi-Fi debugging in prior sessions (`adb pair`/`adb connect`). If it's a new session or the pairing expired, `adb devices` will show nothing connected — re-pair via the watch's Developer Options → Wireless debugging.
- No `sdkmanager`/`avdmanager`/Wear system image exists on this machine — there's no way to spin up a Wear emulator here; all "on-device" verification so far has used the real paired watch.

## Next step: m1-03 — needs a human, not code

This is real-world data collection, detailed in [docs/stories/m1-03-collect-labeled-traces.md](docs/stories/m1-03-collect-labeled-traces.md):

- **≥15 recorded prayer sessions**, using the trace recorder built in `m1-02`
- **≥3 different people**
- **Both wrists** represented across the set
- **Some sessions with a deliberately loose strap** (worst-case signal)
- **At least one ruku-heavy prayer** (negative-example separation) and **one with sujood al-sahw or extra sajdas**
- All traces committed to `core-detection/src/test/resources/traces/`

How to record one: open Rakaa on the watch → scroll to **TraceRecorder** → set wrist/strap → **Start recording** → pray, tapping **Label sajda** at each sajda → **Stop & save** → `adb pull /sdcard/Android/data/com.rakaa.wear/files/traces/`.

Once traces exist (from you and/or other testers), hand them over and the mechanical part — organizing and committing them into `core-detection/src/test/resources/traces/` — can be done in a session.

## Why this gates everything else

`m1-04` (the next story after this) is the actual go/no-go checkpoint: an offline analysis of whether sujood is separable from ruku/qiyam/jalsa in the real recorded data. If it isn't separable with the planned approach, the detection strategy needs rethinking *before* any of `M2` (the real detection pipeline) gets built. Nothing in `M2` onward should start until `m1-04` reaches a "go" decision.

## How to resume implementation work

Each story in `docs/stories/` is self-contained. To pick one up: `/implement-story <story-id>` (e.g. `/implement-story m1-04-cluster-analysis-gate`). The skill definition is at `.claude/skills/implement-story/SKILL.md` — it reads the story, checks dependencies, writes tested code respecting the module boundaries in `PLAN.md`, and closes the loop by ticking boxes in the story file and `docs/stories/README.md`.
