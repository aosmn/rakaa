# M2-04 — Rakaa/sajda state machine

**Epic:** M2 — Detection core

## Story
As a worshipper, I want the app to correctly turn a stream of posture detections into rakaa and sajda counts — including edge cases like sujood as-sahw or a missed prayer moment — so that the count I see is trustworthy.

## Acceptance criteria
- [x] `PrayerStateMachine` in `core-detection`, takes injected `Clock` (no wall-clock dependency, per `PLAN.md` §3)
- [x] Timing rules implemented: ≥0.8 s sustained sujood to register, ≥0.5 s jalsa gap between paired sajdas
- [x] Two sajdas → `RakaaCompleted(n)` event; each individual sajda → `SajdaDetected(ordinalInRakaa)` event
- [x] Extra sajdas (sahw, tilawah) increment raw sajda count without being treated as errors or "corrected"
- [x] Expected-count model per prayer (Fajr 2 / Dhuhr 4 / etc.) and "open" mode
- [x] Taraweeh set logic (sets of 2, cumulative count) — stub interface acceptable if full taraweeh mode is post-1.0, per `DESIGN-WEAROS.md` §5
- [x] Inactivity timeout event after N minutes with no posture events
- [x] Unit tests with fake clock covering: normal 2/4-rakaa prayer, sahw, tilawah, mid-prayer pause, timeout — per `PLAN.md` §5 testing strategy

## Implementation notes (2026-08-15)

- **API shape**: `PrayerStateMachine(clock, prayerType, sustainedSujoodNanos, jalsaGapNanos, inactivityTimeoutNanos)` exposes one method, `onPostureClassified(posture: Posture): List<PrayerEvent>`, called once per classified window (~every 0.5s from `WindowFeatureExtractor`). It's driven purely by explicit `Posture` values and the injected `Clock` — no coroutines/`Flow` dependency, matching the rest of `core-detection`'s constructor-injection pattern. Because windows arrive continuously regardless of posture, the inactivity timeout is checked as a side effect of every call rather than needing a separate ticker/scheduler.
- **Sustained-hold rule**: a `SUJOOD` run is confirmed the first time cumulative time since the run's own start reaches `sustainedSujoodNanos` (0.8s default) — fires while still mid-hold (not on exit), so a live haptic cue could land promptly rather than waiting for the person to stand up. Confirmation happens at most once per physical hold (`sujoodRunConfirmed` guards re-firing).
- **Jalsa-gap merge rule**: if `SUJOOD` reappears within `jalsaGapNanos` (0.5s default) of a *confirmed* sajda's end, it's treated as the same physical sajda continuing (a classification hiccup — brief flicker to `OTHER`/`RUKU_LIKE` and back), not a second sajda. A gap `>=` the threshold starts a genuinely new, distinct run.
- **Pairing / raw count model**: two confirmed sajdas pair into one `RakaaCompleted(n)`; the pairing counter resets after each pair. An extra sajda (sahw, tilawah) simply becomes ordinal 1 of the next (possibly never-completed) pair — no error/correction event exists, deliberately: the module has no semantic notion of "this sajda doesn't count," so it reports observations, not judgments, per `DESIGN-WEAROS.md`'s "reported as sensor observations, never as judgments about the prayer's validity." One documented consequence: a tilawah sajda occurring *before* the first real rakaa sajda will pair with it rather than being excluded — covered explicitly by a test rather than hidden.
- **Expected-count / open / taraweeh**: `PrayerType` (new, `core-detection`-local — independent of the app's debug-only `TraceMetadata.PrayerType`, since `core-detection` can't depend on `app`) carries `expectedRakaat: Int?`. `PrayerCompleted(n)` fires once, the first time `rakaaCount` reaches a non-null `expectedRakaat`; `OPEN` and the `TARAWEEH` stub both use `null` and so never complete — a future taraweeh-set UI can derive `set = rakaaCount / 2` from the existing cumulative count without further state-machine work.
- **Inactivity timeout**: per `DESIGN-WEAROS.md`'s "no sajda for N minutes (default 5)," the clock tracked is *time since the last confirmed sajda* (session start, if none yet), not "time since any posture activity" — a long qiyam recitation between sajdas is normal prayer, not inactivity. Fires once (`timeoutFired` latch), never repeats.
- **Testing**: `PrayerStateMachineTest` (11 cases) covers the sustained-threshold boundary, the jalsa-gap merge boundary (both hand-timed against a `FakeClock` to the exact nanosecond, per this session's established verify-before-trusting discipline — an early draft's hand math was off by one step and 2 tests caught it before being trusted), a full 2-rakaa Fajr prayer ending in `PrayerCompleted`, sahw after completion, the tilawah-pairing quirk (documented, not hidden), a 2-minute pause well under timeout, a short-timeout-window case, `OPEN` never completing across 3 rakaat, and a `RUKU_LIKE` classification correctly cancelling an in-progress run.
- **detekt config**: added `style: MagicNumber: ignoreEnums: true` to `config/detekt/detekt.yml` — `PrayerType`'s rakaat-count literals (2/3/4) are self-evident domain constants, not arbitrary magic numbers; a companion-object `const val` approach was tried first but Kotlin rejects referencing an enum's companion from its own constant-constructor arguments (initialization-order error), so the config-level exemption is the correct fix, not a workaround.

## Known limitation found during `m2-05` (2026-08-15) — RESOLVED, see below

**Update (2026-08-15, same day)**: fixed via the jalsa-centroid negative
example — see `m2-03`'s story notes for the full fix writeup and
real-data validation. This state machine's pairing logic was **not**
changed (the ruku-anchored redesign below was considered and explicitly
not taken); the fix was entirely on the classifier side, giving
`CalibrationMatcher` a way to stop misclassifying jalsa as `SUJOOD` in
the first place, rather than making this state machine more tolerant of
a noisy input signal. The original finding is kept below for the record.

While building `m2-05`'s golden-trace harness, running the real pipeline
(`GravityEstimator` → `WindowFeatureExtractor` → `CalibrationMatcher` →
this state machine) over the *entire* duration of all 3 real traces (not
just the isolated windows `m2-03`'s test validated) surfaced a real
accuracy problem — all three are known 4-rakaat prayers with no sahw/
tilawah, and the pipeline over-counts:

| Trace | True | Detected |
|---|---|---|
| Dhuhr | 4 rakaat / 8 sajdas | 5 rakaat / 10 sajdas |
| Asr #1 | 4 rakaat / 8 sajdas | 4 rakaat / 9 sajdas (one "pair" has a 59s internal gap) |
| Asr #2 | 4 rakaat / 8 sajdas | 4 rakaat / 9 sajdas (one "pair" has a 53s internal gap) |

**Root cause** (confirmed by inspecting raw per-window classifications,
not assumed): within each rakaa's post-ruku sajda→jalsa→sajda cluster,
several real windows sit right at the classifier's decision boundary —
variance values like 0.00949/0.00997/0.01111 around the 0.01 stillness
cutoff, and orientation similarity dipping to ~0.848 (just under the
0.85 match threshold) during the jalsa sit, because jalsa's wrist
orientation is apparently close to sujood's for this wrist/strap. This
makes `SUJOOD` flicker to `OTHER` and back mid-hold. Because this
state machine's pairing logic relies purely on jalsa-gap *timing*
between confirmed sajdas — and never consults `RUKU_LIKE`, which this
same investigation found to be classified perfectly cleanly (exactly 4
distinct ruku clusters in all 3 traces, matching the true rakaat count
exactly) — a stray flicker either splits one physical sajda into two
confirmed events, or lets a spurious confirmation from one rakaa's tail
noise wander across the rakaa boundary and mispair with the next
rakaa's real sajda (the 59s/53s gaps above).

**A cheap fix was tried and rejected, not just assumed insufficient**:
a debounce (require N consecutive non-`SUJOOD` windows before treating
a run as truly over) was prototyped and swept against N ∈ {1,2,3} ×
stillness threshold ∈ {0.01, 0.015, 0.02, 0.03} across all 3 traces.
No combination hits 8 sajdas / 4 rakaat on all three at once — loosening
either parameter enough to stop Dhuhr's over-count immediately starts
under-counting (merging genuinely distinct sajdas) in the Asr traces.
This isn't sampling noise; it's the same root cause, quantified: a
single timing/variance knob can't resolve an orientation ambiguity.

**Recommended direction (not yet implemented, by explicit user decision
to stop and document instead)**: redesign sajda pairing to anchor on
`RUKU_LIKE` transitions — treat each ruku as opening a new rakaa window,
and pair/count sajdas only within that window — since ruku detection is
the one signal in this whole investigation that was completely reliable.
An alternative worth considering alongside it: give `CalibrationProfile`
a third reference point (a jalsa centroid) so the classifier can
distinguish jalsa from sujood directly, rather than relying on a
stillness-plus-single-orientation heuristic to do it implicitly.

This does **not** invalidate this story's acceptance criteria as written
— every specified timing rule is correctly implemented and unit-tested
exactly as specified (`PrayerStateMachineTest`'s 11 cases use clean,
synthetic `Posture` sequences, which is what the AC asked for). What
this surfaces is a systems-integration gap between this state machine
and `m2-03`'s classifier noise on real data, layered on top of the
single-person/single-wrist/single-strap risk `m2-03` already disclosed.
`m2-05` remains blocked on deciding how to address this — see its own
story notes.

## Addendum (2026-08-16): real live-counting bug — sustained-hold flicker tolerance

**Finding**: a real on-device session (post-`m4-04`, the app's first genuine end-to-end
live counting test — everything before this was ambient/touch/button/haptics polish, not
counting accuracy itself) confirmed only **1 sajda out of ~293 classified windows over
~146 seconds**. Root-caused with real captured data, not assumed: added temporary
diagnostic logging to `SessionService` (raw sample arrival, every window's classification,
every emitted `PrayerEvent`) and pulled logcat during a live test. Sensor delivery and
`CalibrationMatcher` classification were both working correctly — `SUJOOD`/`RUKU_LIKE`
showed up repeatedly at 0.85-0.99 confidence throughout. But almost every genuine hold was
broken by a single `OTHER`-classified window landing right before the 0.8s sustained
threshold, resetting the accumulated hold time to zero — this state machine's sustained-hold
rule had (and the jalsa-gap rule already correctly does *not* have) zero tolerance for a
single-window classification flicker mid-hold.

**Not the same idea as the debounce already tried and rejected above, despite the surface
similarity**: that earlier prototype treated *any* non-`SUJOOD` window uniformly (`OTHER` or
`RUKU_LIKE`) and swept N-consecutive-window thresholds trying to fix the opposite problem
(over-counting from jalsa flickering *as* `SUJOOD`, later fixed correctly on the classifier
side via `m2-03`'s jalsa negative example) — it failed because loosening enough to stop one
trace's over-count started under-counting genuinely distinct sajdas elsewhere. This fix is
narrower on purpose: only `OTHER` (ambiguous — "no confident posture") gets ~700ms of
tolerance since the last real `SUJOOD` sample before a run is considered over; `RUKU_LIKE`
(a decisive, positive alternate-posture signal, confirmed reliably clean in the original
investigation above) still resets a run immediately, exactly as before. Confirmation itself
still strictly requires an actual `SUJOOD`-classified window — an `OTHER` window inside a
tolerated gap can keep a run alive, but can't itself confirm one; an earlier version of this
fix *did* let a tolerated `OTHER` window confirm, and while it fixed the live bug, it shifted
which exact window a confirmation lands on and reintroduced regressions on two golden traces
(see below) — reverted to this more conservative version once found.

**A genuine side-benefit, not a coincidence**: this fix also *removes* a real quirk two
golden traces used to carry — a spurious jalsa-gap auto-confirm (a single `OTHER` window
hard-resetting a real sajda, then a brief flicker back to `SUJOOD` auto-confirming as a new
pair within the jalsa gap) that shifted every later sajda ordinal by one and, on the Asr #2
trace, surfaced as a "known-benign trailing extra sajda" after `PrayerCompleted`. With this
fix, both the Dhuhr and Asr #2 traces now pair their real 8 sajdas cleanly on the first try
— golden files updated to the corrected sequence (`GoldenTraceTest`'s own doc comments have
the full root-cause writeup), not just re-tuned to keep the old artifact passing.

**Verification**: 3 new `PrayerStateMachineTest` cases (the exact real captured live cadence
that used to confirm nothing; a genuine 2-window `OTHER` gap that correctly still ends a run;
confirmation still requiring a real `SUJOOD` window even mid-tolerated-gap) plus the full
existing suite, `GoldenTraceTest`'s complete 6-trace set (all pass, 0 false rakaat), and
`CalibrationMatcherRealTraceTest`'s full-pipeline proof — all green.

**Update (2026-08-16): on-device confirmation resolved, but not by this fix alone.** A
real, realistic-paced full prayer session was still reported as counting zero sajdas
after this fix shipped. Root-caused separately (see `m4-05`'s addendum): a missing
`VIBRATE` manifest permission was crashing the session the instant the first sajda tried
to fire a haptic tick, restarting from zero every time — a completely unrelated bug that
happened to surface at the same time and looked, from the outside, exactly like this
fix hadn't worked. Once the permission was added, a real full-length session counted
correctly. This state machine's own fix was validated correctly the whole time (6/6 real
golden traces, 0 false rakaat) — the live session failure was never actually this code's
fault, a real example of two independent bugs compounding into one confusing symptom.

## Technical notes
Reference: `PLAN.md` §3 `PrayerStateMachine`, §5 testing strategy row "State machine timing". This is the single most safety-critical component in the app — a wrong count directly contradicts the product's purpose.

## Dependencies
Blocked by: m2-03-calibration-matcher.md
