# M2-05 — Golden-trace regression test harness

**Epic:** M2 — Detection core

## Story
As a developer, I want every labeled prayer trace to become a permanent automated test, so that future changes to the detection pipeline can never silently regress accuracy on real, previously-working sessions.

## Acceptance criteria
- [x] Test harness loads a trace CSV + label file, runs it through the full pipeline (`GravityEstimator` → `WindowFeatureExtractor` → `CalibrationMatcher` → `PrayerStateMachine`), and asserts the emitted event list matches expected labels
- [x] All M1-03 traces registered as individual JVM test cases (not one giant loop with one pass/fail) — a regression in one trace should not obscure the others
- [x] CI (m0-02) fails the build if any golden trace regresses
- [x] Measured accuracy across the golden set reported (e.g., in test output or a small summary), tied to the ≥95% target in `PLAN.md` §4 M2 exit criterion

## Implementation notes (2026-08-15)

Started per the epic's explicit ahead-of-schedule decision (see `README.md`'s
M2 preamble). Along the way, running the real pipeline over the *full*
duration of all 3 committed traces (rather than just isolated windows)
surfaced a genuine false-rakaa problem, fixed before this story's own
harness was built — full root-cause writeup, a rejected debounce fix
(parameter-swept, not just tried once), and the fix taken (a jalsa
negative example in `CalibrationMatcher`) are in `m2-03`'s and `m2-04`'s
story notes, not duplicated here.

- **Label file format**: each trace gets a committed `_expected_events.csv` (`event,value` rows: `SAJDA,<ordinalInRakaa>` / `RAKAA,<cumulative count>` / `PRAYER_COMPLETE,<count>` / `TIMEOUT`) — a literal, hand-verified transcript of the correct `PrayerEvent` sequence, not sajda timestamps requiring the harness to re-derive pairing logic (which would duplicate `PrayerStateMachine`'s own logic a second time, purely for test purposes). `TraceLoader.kt` gained `loadExpectedEvents()` (parses this format) and `loadTracePrayerType()` (reads `prayerType` straight from each trace's already-committed `_metadata.csv`, so the harness never hardcodes a prayer type as a literal that could silently drift from the committed ground truth).
- **Generating the golden files, not guessing them**: each `_expected_events.csv` was produced by running the real (already-fixed) pipeline once via a throwaway scratch test, then hand-checking the output against each trace's independently known ground truth (all 3 are confirmed real 4-rakaat prayers with no sahw/tilawah, per `m1-03`'s recording notes) before committing it as golden — not generated and trusted blindly, and not hand-authored from a guess at what "should" happen. All 3 traces landed exactly on their known-correct structure (Dhuhr/Asr#1: 8 sajdas/4 rakaat; Asr#2: 8 sajdas/4 rakaat plus one known-benign trailing extra sajda, documented in `m2-03`'s addendum) — the scratch test was deleted once its output was transcribed.
- **DRY**: the full-pipeline-runner and the one calibration profile that exists (both previously private to `CalibrationMatcherRealTraceTest`) were extracted into a shared `PipelineTestSupport.kt` fixture (`buildGoldenCalibrationProfile()`, `runFullPipeline()`, `combinedFeatures()`), since `GoldenTraceTest` needed the identical wiring — avoids a second copy of pipeline-assembly code. `CalibrationMatcherRealTraceTest` was updated to call the shared functions; its own tests re-verified unchanged.
- **Individual test cases (AC2)**: 3 `@Test` methods, one per committed trace, each named with the trace's prayer/ID so a failure is immediately attributable. Verified this is real, not just structural, by deliberately corrupting one trace's golden file (`RAKAA,4` → `RAKAA,5`) and confirming only that trace's test failed while the other two still passed — then restoring the file.
- **CI (AC3)**: no new wiring needed, matching `m0-02`'s prediction — golden tests are ordinary JUnit tests already covered by `./gradlew test`, the exact command CI runs. Confirmed directly (not just by reading the workflow YAML): ran `./gradlew test` from the repo root and the golden suite executed and passed as part of the normal all-modules run. The corruption test above is the actual proof this blocks a regression, not an assumption.
- **Accuracy reporting (AC4)**: a 4th test (`` `measured accuracy across the golden set meets the PLAN_md M2 exit criterion` ``) computes accuracy as correctly-detected-rakaat / true-rakaat *summed across the whole golden set* (not averaged per-trace pass/fail — a single trace is too small a sample to call "95% accurate" on its own), asserts it against the 95% target and asserts zero false rakaat, and prints a per-trace + total summary to test output. Currently: 100% accuracy, 0 false rakaat, 6/6 traces (updated 2026-08-16, see addendum). Uses JUnit's `assertTrue` rather than Kotlin's `assert()` for this — the latter is a no-op unless the JVM runs with `-ea`, which is not something to rely on implicitly.
- **Known scope caveat on AC2's wording**: "All M1-03 traces" is satisfied for the traces that exist *today* — `m1-03` itself is still incomplete (see its own story's progress notes and `MANIFEST.md`). This harness is built to extend cleanly (drop in a new trace's 3 files + a golden events file, add one `@Test`), not to retroactively claim `m1-03`'s full eventual scope is covered.

## Addendum (2026-08-16): extended to 3 more traces, exactly the way AC2 predicted

`m2-03`'s lean-negative-example fix (see its own addendum) needed real golden
coverage as a permanent regression guard, not just a one-off validation.
`20260815_211142_643` and `20260815_211627_002` (the two traces the
`leanCentroid` fix was derived from and cross-validated against) plus
`20260815_212420_450` (a clean Isha trace, no fix-related history but
useful diverse coverage — first LOOSE-strap data in the golden set) were
added as 3 new golden files + 3 new `@Test` cases, using the exact same
"run the real fixed pipeline once, hand-check against known ground truth
before committing" process as the original 3 — no shortcuts taken just
because the harness already existed. The accuracy-gate test's trace list
was extended the same way. Confirms this story's own "built to extend
cleanly" claim above with a real second instance, not just a design
intention.

Golden set now: 6 traces, still 1 person (alaa), 2 strap fits (SNUG and
LOOSE), 4 prayer types (Dhuhr/Asr/Maghrib/Isha). The LEFT-wrist trace
exists but produced zero detections against the current profile, so it
isn't a golden trace — see `MANIFEST.md`'s finding. `m1-03`'s remaining
diversity gaps (≥3 people, a working LEFT-wrist profile, a ruku-heavy
prayer, sujood al-sahw) stay open.

## Addendum (2026-08-16): extended again to 12 traces, validating the flicker-tolerance fix

Same reasoning and process as the addendum above, one story down: `m2-04`'s
`PrayerStateMachine` flicker-tolerance fix (a real live-counting bug — see
that story's own addendum) needed real, full-prayer validation, not just
synthetic `PrayerStateMachineTest` cases and offline replays of the
existing 6 traces. 6 new traces recorded specifically for this (4 Fajr, 1
Asr, 1 Dhuhr — 2 already-committed-but-unlabeled plus 4 fresh recordings,
see `MANIFEST.md`) were run through the real fixed pipeline, hand-checked
against known ground truth (all 6 are confirmed real, complete prayers of
their stated rakaat count), and added as golden files + `@Test` cases
exactly as before. 3 of the 4 Fajr traces carry the same known-benign
trailing-extra-sajda pattern already documented for Asr trace 2 — real
post-prayer movement 60-90s after `PRAYER_COMPLETE`, not a structural
miscount, and included in the golden file rather than trimmed out.

Golden set now: 12 traces, 100% accuracy, 0 false rakaat. Still 1 person
(alaa), still no ruku-heavy or genuine in-prayer sahw trace — `m1-03`'s
remaining diversity gaps are unchanged by this addendum, just fewer of
them.

## Technical notes
Reference: `PLAN.md` §1 A3 ("golden-trace regression testing is the primary quality gate"), §4 M2 exit criterion.

## Dependencies
Blocked by: m2-04-prayer-state-machine.md (complete)
