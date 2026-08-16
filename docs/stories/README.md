# Rakaa for Wear OS — Story Backlog

Breaks down [PLAN.md](../PLAN.md) into implementable stories, grouped by milestone (epic). Each story is a separate file, numbered `<milestone>-<seq>-<slug>.md`, and stands alone: user story, acceptance criteria, technical notes, dependencies.

Work top to bottom within a milestone where dependencies are listed; milestones themselves are sequential per `PLAN.md` (each has an exit criterion gating the next).

## Epic M0 — Scaffold
- [x] [m0-01-gradle-scaffold.md](m0-01-gradle-scaffold.md) — Multi-module Gradle project setup
- [x] [m0-02-ci-pipeline.md](m0-02-ci-pipeline.md) — CI: assemble, JVM tests, lint (workflow written + all tasks verified locally; execution unverified — no git remote yet)
- [x] [m0-03-navigation-shell.md](m0-03-navigation-shell.md) — Empty Compose screens + nav shell (verified on a real Galaxy Watch: installs, navigates, swipe-back works)

## Epic M1 — Sensor spike & trace recorder ⚠️ go/no-go gate
- [x] [m1-01-sensor-pipeline.md](m1-01-sensor-pipeline.md) — Accelerometer capture pipeline (verified on real Galaxy Watch: 49.8 Hz measured vs 50 Hz target)
- [x] [m1-02-trace-recorder.md](m1-02-trace-recorder.md) — Debug recorder + labeling + export (verified end-to-end on real Galaxy Watch: recorded, labeled, exported, adb-pulled and inspected)
- [m1-03-collect-labeled-traces.md](m1-03-collect-labeled-traces.md) — Recruit testers, collect ≥15 traces
- [m1-04-cluster-analysis-gate.md](m1-04-cluster-analysis-gate.md) — Offline separability analysis (go/no-go)

## Epic M2 — Detection core
_Started ahead of `m1-04`'s formal go/no-go closing, by explicit decision — see `m2-01`'s notes. `m2-03`/`m2-04`/`m2-05` were additionally started ahead of `m1-03`'s diverse-data collection, by explicit user decision (accepting overfitting risk against the only data so far — one person, one wrist, one strap fit — with re-tuning tracked as `m1-03`'s outstanding work; see `m2-03`'s notes). M2's epic exit criterion (≥95% rakaa accuracy, zero false rakaas) is now met on the golden set that exists — but that set is 3 traces from 1 person, so this isn't the epic's diverse-data bar, only its own gate._
- [x] [m2-01-gravity-estimator.md](m2-01-gravity-estimator.md) — Low-pass gravity vector filter (7 tests incl. a real-trace sanity check; two real test bugs found and fixed by investigation, not by loosening thresholds blindly)
- [x] [m2-02-window-feature-extractor.md](m2-02-window-feature-extractor.md) — Windowed feature extraction (5 tests incl. real-trace held-vs-transition contrast; two real test bugs found and fixed by re-deriving from the actual per-window computation)
- [x] [m2-03-calibration-matcher.md](m2-03-calibration-matcher.md) — PostureClassifier v1 (calibration matcher) (9 tests incl. real held-out cross-trace validation + a full-pipeline proof; thresholds tuned on single-person/single-wrist data, re-tune tracked as a known limitation; gained a jalsa negative example after a false-rakaa finding, then a lean negative example after a real user-reported false-sajda finding, see addenda)
- [x] [m2-04-prayer-state-machine.md](m2-04-prayer-state-machine.md) — Rakaa/sajda state machine (11 tests with a fake clock: sustained-hold/jalsa-gap boundaries, full prayer, sahw, tilawah, pause, timeout, open mode) — real-data false-rakaa finding fixed in `m2-03` (jalsa negative example), see its notes
- [x] [m2-05-golden-trace-harness.md](m2-05-golden-trace-harness.md) — Golden-trace regression test harness (7 tests: 6 per-trace exact-event-sequence checks against hand-verified golden files + 1 aggregate accuracy gate; currently 100% accuracy / 0 false rakaat across 6 traces; regression-catching verified by deliberately corrupting a golden file and confirming only that trace's test failed)

## Epic M3 — Live session vertical slice
- [x] [m3-01-session-service.md](m3-01-session-service.md) — Foreground SessionService + wake lock (new `DetectionPipeline` in `core-detection` wires the real M2 chain live, reused by golden-trace tests too; 7 `SessionRepositoryTest` + 7 Robolectric `SessionServiceTest` cases; not yet verified on a real device — see its notes)
- [x] [m3-02-dnd-controller.md](m3-02-dnd-controller.md) — DND save/set/restore (Proto DataStore set up for the first time — protobuf-gradle-plugin bump to 0.10.0 needed for AGP 9 support; 10 `DndControllerTest` cases as a real plain-JVM temp-file DataStore, no mocks; persist-before-act and finally-wrapped-restore both proven by injecting failures, not just implemented; instrumented test written but not executed — no device in this environment)
- [x] [m3-03-minimal-session-flow.md](m3-03-minimal-session-flow.md) — Start → Session → Summary (interactive only) — prayer-picker Start screen, live-count Session screen, real Summary via captured nav args (not re-read from SessionRepository, which resets on service teardown); 6 Robolectric `SessionViewModelTest` cases; navigation/screen rendering not verified on a real device — M3 epic complete on that same caveat, see each story's notes

## Epic M4 — In-prayer hardening
- [x] [m4-01-ambient-mode.md](m4-01-ambient-mode.md) — Ambient screen + dim numeral (black bg + dim numeral wired into Session screen via `androidx.wear.compose.foundation`'s ambient API, not Horologist `AmbientAware`/`AmbientLifecycleObserver` — neither is actually available in this project, see story notes; explicit invalidate-on-`RakaaCompleted` found to be infeasible with any current ambient API, not just a per-device risk — the numeral reads live state instead so it's never stale-by-construction; verified on-device after discovering the test watch's Always-On Display was off at the OS level — not a code bug, see addendum; that setting being user-dependent is tracked as a real, open UX gap)
- [x] [m4-02-touch-lock.md](m4-02-touch-lock.md) — Touch lock + swipe-dismiss block (all pointer events swallowed on the Session screen via a full-screen `pointerInput` intercept; the old "End session" chip removed since it could never be reached once touch is consumed — `m4-04` now ends sessions server-side instead; swipe-to-dismiss blocked reactively at `RakaaNavHost` via `userSwipeEnabled`; hardware button left untouched for `m4-04` to wire; not yet verified on-device)
- [x] [m4-03-ongoing-activity.md](m4-03-ongoing-activity.md) — Ongoing Activity session pin (jumped the queue: found on-device that `MainActivity` gets backgrounded/torn down by the OS's ambient-task management even though `SessionService` keeps running correctly — exactly what this story exists to fix; new `androidx.wear:wear-ongoing` dependency, `AppStartupViewModel` makes reopening the app land on the live Session screen instead of Start when one's running. Also found `POST_NOTIFICATIONS` was silently missing from release builds (declared debug-only, never in `main`), which was suppressing the notification the Ongoing Activity depends on entirely — fixed and folded into `m5-06`'s permission-request flow, see addendum. Verified on-device, user-confirmed working, incl. notification icon polish)
- [x] [m4-04-session-end-detector.md](m4-04-session-end-detector.md) — Walk-away / button / timeout end (`SessionEndDetector`, zero Android dependency; `SessionViewModel`/`SessionScreen` restructured for server-side ending since `m4-02` removed the last touch trigger. On-device testing found two real issues: the Samsung Step Detector fires in bursts, not a steady cadence, breaking the original consecutive-steps model — fixed with a rolling-window replacement backed by the real captured sensor timing, regression-tested, and re-verified working on-device; and the hardware button never reaches `onKeyDown` at all on this OEM — confirmed via logcat (`onBackInvoked` fires instead), `PLAN.md`'s own predicted risk 3. Its documented on-screen-zone fallback (bottom-edge long-press, exempt from touch lock, reusing the same `SessionButtonSignal` the hardware button uses) has now been built — see story addendum, incl. a real test-flakiness finding/fix along the way; pending on-device confirmation)
- [x] [m4-05-haptics-controller.md](m4-05-haptics-controller.md) — Sajda tick, rakaa count, final-rakaa cue (`HapticsController` using the plain `Vibrator` API — not `VibratorManager`, which needs API 31 above this project's minSdk 30; 11 tests, zero Android dependency; wired into `SessionService` with a hardcoded all-off `HapticsSettings` pending `m5-03`'s Settings screen; not yet verified on-device)
- [x] [m4-06-aod-detection-notice.md](m4-06-aod-detection-notice.md) — Detect Always-On Display being off, explain once (the app can't force AOD on — no runtime-grantable permission for it — so this is detect-and-explain only, not a fix; jumped the queue from `m4-01`'s flagged gap; `AmbientDisplayCheck` unit tested directly, not yet verified on-device)

## Epic M5 — Onboarding, calibration & surfaces
- [m5-01-calibration-wizard.md](m5-01-calibration-wizard.md) — Practice sujood/ruku calibration wizard
- [m5-02-dnd-onboarding.md](m5-02-dnd-onboarding.md) — DND permission deep-link flow
- [m5-03-settings-screen.md](m5-03-settings-screen.md) — Settings screen
- [m5-04-history-screen.md](m5-04-history-screen.md) — Session history
- [m5-05-tile.md](m5-05-tile.md) — Quick-start tile with time-of-day default
- [x] [m5-06-activity-recognition-permission.md](m5-06-activity-recognition-permission.md) — Request `ACTIVITY_RECOGNITION` before starting a session (jumped the queue: found on-device during `m4-01` testing that the `dataSync` FGS fallback has a shared 6h/24h budget that can silently kill a real session once exhausted — see story for evidence; `StartScreen` now requests the permission opportunistically before navigating to Session, no `SessionService` changes needed; verified on-device — session now survives screen dimming instead of being killed)
- [m5-07-ambient-sajda-dots-and-dimness.md](m5-07-ambient-sajda-dots-and-dimness.md) — Ambient sajda progress dots (within-rakaa 0/1/2, resets each rakaa) + user-configurable numeral dimness — design decided 2026-08-16 (`DESIGN-WEAROS.md` §2 updated), blocked on `m5-03`'s Settings screen existing to host the dimness control

## Epic M6 — Beta & polish
- [m6-01-battery-bench.md](m6-01-battery-bench.md) — Battery benchmarking & optimization
- [m6-02-device-matrix.md](m6-02-device-matrix.md) — Device compatibility pass
- [m6-03-localization-rtl.md](m6-03-localization-rtl.md) — Arabic localization + RTL audit
- [m6-04-accessibility.md](m6-04-accessibility.md) — TalkBack accessibility pass
- [m6-05-play-beta-rollout.md](m6-05-play-beta-rollout.md) — Play listing + closed beta
- [m6-06-golden-set-expansion.md](m6-06-golden-set-expansion.md) — Expand golden set from beta traces
- [m6-07-left-wrist-calibration.md](m6-07-left-wrist-calibration.md) — Fix left-wrist detection (currently zero sajdas detected — see `m2-03`'s addendum); deliberately sequenced last, blocked on both `m1-03` and `m6-06` for the extra left-wrist data it needs

## Post-1.0 (not yet broken into stories)
Taraweeh mode, seated-prayer profile, opt-in labeled recording → TFLite v2 classifier, prayer-times tile defaults. See `DESIGN-WEAROS.md` §5.
