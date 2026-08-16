# M5-01 — Practice sujood/ruku calibration wizard

**Epic:** M5 — Onboarding, calibration & surfaces

## Story
As a first-time user, I want to teach the app what my sujood and ruku look like with two quick practice motions, so that detection is accurate to my body and my watch from the very first real prayer.

## Acceptance criteria
- [x] Wizard screen: guided "do one practice sujood" → records a calibration sample → repeat once more (two samples for a stable centroid, per `DESIGN-WEAROS.md` §1)
- [x] Guided "now do a practice ruku" → recorded as the negative example used by `CalibrationMatcher` (M2-03)
- [x] Quality check: if practice-sujood samples show excessive noise/variance, prompt "try snugging your strap" and allow retry (per `PLAN.md` §4 M5 exit criterion and §6 risk 2)
- [x] Calibration profile (sujood centroid, ruku centroid) persisted via `core-data` `CalibrationProto` (per `PLAN.md` §3 core-data) — see notes for why the persisted schema deliberately omits a variance envelope
- [x] Wizard is re-runnable — reachable from `StartScreen`'s nav list today (no first-run-only gate; a fresh visit always restarts from the first practice sujood). "From Settings" specifically is `m5-03`'s job once it exists — same interim-entry-point pattern `m5-03`'s own story notes already describe for its other not-yet-built dependents

## Implementation notes (2026-08-16)

- **No countdown UI, one mechanism does two jobs**: `core-detection`'s new `captureCalibrationSample(samples, warmupWindowCount, captureWindowCount)` drops the first ~2s of windows (default 4) before averaging the next ~2s (default 4) into a `CalibrationSample`. The drop deliberately serves two purposes at once — letting `GravityEstimator`'s low-pass filter converge from its zero-initial-state, *and* giving the user time to actually get into the prompted posture after tapping Start — rather than needing two separate timers for what's really the same "not ready yet" period. Zero Android dependency; unit-tested with synthetic held-orientation/noisy/transient-at-start sample sequences (`CalibrationCaptureTest`, 5 cases).
- **Quality-check variance is not the runtime threshold**: `CalibrationSample.variance` gates the wizard's own "try snugging your strap" retry (compared against `defaultCalibrationProfile.stillnessVarianceThreshold`, reused rather than inventing a second magic number) but is never persisted or reused as `CalibrationProfile.stillnessVarianceThreshold` itself. Deriving a new safety-critical runtime threshold from a single ~2s practice hold would be a real regression risk this story doesn't take — the shared, already cross-trace-validated default (`m2-03`'s real numbers) keeps governing live classification regardless of calibration state. Documented directly in `captureCalibrationSample`'s and `CalibrationRepository`'s own doc comments, not left implicit.
- **Only sujood/ruku are user-specific — jalsa and lean stay shared**: `CalibrationProfile` has four centroids, but this wizard's AC only asks for two practice motions. `jalsaCentroid`/`leanCentroid` were found and fixed later via real cross-trace investigation (`m2-03`'s addenda: the jalsa negative example, then the lean negative example) that a first-run two-motion wizard has no way to reproduce from scratch. `CalibrationRepository.loadProfile()` always fills those two (and the stillness threshold) in from `defaultCalibrationProfile`, regardless of whether the user has calibrated — a deliberate, documented scope decision, not an oversight.
- **`CalibrationProto` schema deliberately narrower than `PLAN.md` §3's literal wording**: no persisted variance/stillness field at all (only `sujood_centroid`, `ruku_centroid`, `recorded_at_epoch_millis` — `0` meaning "never calibrated"), for the same reason as above. Written up directly in the `.proto` file's own comment, not silently diverged from.
- **Testable without a real device, deliberately structured for it**: `CalibrationSampleCapturer` (a `fun interface`, mirroring `InterruptionFilterAccess`/`VibratorAccess`'s existing real-hardware-behind-an-interface shape) abstracts the one real sensor touchpoint, so `CalibrationWizardViewModel`'s actual state machine (retry-on-noisy, two-sample averaging, save-then-finish) is unit-tested with a fake and a real temp-file-backed `CalibrationRepository` (`CalibrationWizardViewModelTest`, 6 cases) — no Robolectric needed. `onStartTapped()` returns the launched `Job` (ignored by the real UI) specifically so tests can `.join()` past `CalibrationRepository.saveProfile`'s real DataStore I/O rather than racing a fire-and-forget `launch` a test never awaits.
- **Not unit-tested**: the double-tap guard (`if (already capturing) return null`) — the fake capturer never actually suspends, and under `UnconfinedTestDispatcher` a launched coroutine with no real suspension point runs to completion before `onStartTapped()` even returns, so there's no reliable window to observe an overlapping second call in. Reviewed directly rather than building a `CompletableDeferred`-based fake just to exercise a one-line guard.
- **Wired into real sessions**: `SessionService` now calls `calibrationRepository.loadProfile()` (falling back to `defaultCalibrationProfile`) once per session start, inside the same coroutine that constructs `DetectionPipeline` — read fresh every session, not cached at injection time, so a recalibration mid-app-lifetime takes effect on the very next session without needing the service recreated. `SessionServiceTest`'s existing Robolectric suite still passes unchanged (the real production Hilt graph, which that test class already relies on, resolves the new `CalibrationRepository` dependency the same way it resolves every other `@Inject` field).
- **Shared chip style extracted**: `StartScreen`'s black-fill/gold-outline/centered-label chip style (built earlier this session, on request) was pulled out into a reusable `RakaaChip` composable so this new screen didn't duplicate it — `StartScreen` itself refactored to use the extracted version too, verified to produce an identical diff-equivalent screen.
- **Not yet verified on-device**: the wizard's UI/state machine and the persistence round-trip are both fully covered by JVM tests, but nobody has actually stood in front of the watch and run through the real capture flow with a real wrist yet — flagged, not assumed.

## Addendum (2026-08-16): the first real on-device attempt caught a real instruction-ordering bug

`OnboardingScreen`'s prompt text read "Get into sujood, then tap Start" — backwards from how `captureCalibrationSample` (`core-detection`) actually works: tapping Start is what begins the ~2s "get into position" window before the real ~2s capture starts (see that function's own doc comment). The screen was literally asking for something not physically possible — you can't reach up and tap the watch while already down in sujood. Caught immediately on the very first real attempt. Fixed: both prompts (sujood and ruku) now read "Tap Start, then get into position", matching the real mechanism; the capturing-phase label also updated ("Get into position now, then hold...") to describe the same window honestly instead of implying the hold starts immediately.

## Known follow-up gap (2026-08-16, from real on-device use, not yet built)

A successful capture currently jumps straight to the next stage's prompt (e.g. "Practice
sujood (1 of 2)" → "Practice sujood (2 of 2)") with no acknowledgment that the previous
one actually worked, and no explicit nudge for what to do next ("stand up, then tap Start
when ready"). Real user feedback after trying the wizard end to end: it would read better
with a brief success confirmation and an explicit prompt forward between stages, rather
than a silent jump straight to "Ready" on the new stage. Deliberately not built now —
tracked as its own story, [m5-08-onboarding-step-feedback.md](m5-08-onboarding-step-feedback.md),
rather than fixed inline here.

## Technical notes
Reference: `DESIGN-WEAROS.md` §1 "Onboarding & calibration" (design doc for the phone app — the wrist calibration flow described in `DESIGN-WEAROS.md` §1 is the direct analog), `PLAN.md` §4 M5.

## Dependencies
Blocked by: m2-03-calibration-matcher.md, m0-03-navigation-shell.md
