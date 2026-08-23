# M7-09 — Real-prayer jalsa transitions merging two sajdas into one

**Epic:** M7 — Sajda detection accuracy hardening

_Added 2026-08-22, from a real field incident found the same day `m7-03` was verified: the user prayed two real 2-rakaat Fajr prayers on-device, immediately back to back, specifically to sanity-check `m7-01`/`m7-02`/`m7-03` together. Both attempts missed the second sajda of both rakaat (4 misses total, across 2 sessions × 2 rakaat each) — a new, distinct mechanism from anything `m7-01`–`m7-08` already cover._

## Story
As a worshipper, I want the app to correctly count both sajdas of a rakaa even when my real jalsa pause between them is quick and gentle enough that it never reads as a decisively different posture, so that a real sajda pair isn't silently merged into one held prostration and mis-paired across an intervening ruku.

## Evidence (2026-08-22)

Pulled `history.pb` and the `RakaaDetection`-tagged debug log (`BuildConfig.DEBUG`-gated, `SessionService`) directly off the paired watch after the user reported "it missed the second sajda." The watch's calibration profile at the time was the fresh, verified `m7-02`-format profile confirmed working earlier the same day (sujood-vs-jalsa static separation 0.933, well past both `MATCH_THRESHOLD` and `m7-03`'s new `MATCH_MARGIN`).

Both sessions show the **identical** structure. Session 1 (history: `FAJR rakaa=1 sajda=3 dur=68s`, ended `2026-08-22 18:56:51 UTC`):

```
21:55:51–53   RUKU_LIKE ×5                          (ruku #1, clean)
21:55:58–56:11 SUJOOD continuously, ~13.5s straight  (real: sajda1a → jalsa → sajda1b)
                confidence dips to 0.855–0.94 mid-stretch, never crosses to OTHER
              → only ONE SajdaDetected(ordinal=1) fires (21:55:59.743)
21:56:21–23   RUKU_LIKE ×5                          (ruku #2, clean)
21:56:27–43   SUJOOD continuously, ~16s straight     (real: sajda2a → jalsa → sajda2b)
                same dip-but-never-OTHER pattern
              → SajdaDetected(ordinal=2) + RakaaCompleted(1) fire (21:56:28.726)
                -- PrayerStateMachine paired rakaa 1's lone sajda-event with
                   rakaa 2's lone sajda-event as if they were the same rakaa's
                   pair, because it has no notion that a ruku occurred in between
21:56:41      SajdaDetected(ordinal=1)  (new pair starts; session ends before it pairs --
                                          consistent with the already-known, still-open
                                          tashahhud-lean gap left by m7-02's dropped
                                          leanCentroid, not this story's mechanism)
```

Session 2 (history: `FAJR rakaa=1 sajda=3 dur=65s`, ended `2026-08-22 18:58:03 UTC`) reproduces the exact same shape one-for-one (ruku → merged-SUJOOD-with-dip → ruku → merged-SUJOOD-with-dip → RakaaCompleted(1) → one more orphaned `SajdaDetected`).

**Root mechanism**: `PrayerStateMachine.handleSujood`/`maybeConfirm` confirm at most one `SajdaDetected` per continuous `SUJOOD`-classified run (`sujoodRunConfirmed` latches `true` after the first 0.8s and is never un-set until the run actually ends). A run only ends via `handleOther` (needs >= `sujoodFlickerToleranceNanos` = 700ms of continuous non-`SUJOOD`, non-`RUKU_LIKE` classification) or `handleRukuLike`. In both real sessions here, the live jalsa pause between the two physical sajdas of a rakaa **never dropped classification to `OTHER` at all** — `CalibrationMatcher` kept reading `SUJOOD` the entire time, just with visibly lower confidence (0.855–0.94 vs. a genuine held sajda's ~0.97–0.99). This is a *different* failure from `m7-01`'s "razor-thin margin between two static centroids" (that static separation is fine here, 0.933, and `m7-03`'s margin is doing its job — it's just never being asked to arbitrate, because jalsa similarity never even gets close enough to sujood similarity to trigger the comparison). The likely cause: a real, natural jalsa pause during an actual fast-paced prayer is quicker and less fully "settled" than the wizard's deliberate ~4-second static hold, and/or completes within a single 0.5s window's averaging — the window-level feature never clearly represents jalsa at all, just a blended dip.

**A second, compounding effect this exposed** (state-machine-level, independent of the classifier): `PrayerStateMachine.confirmSajda`'s `sajdasInCurrentPair` counter has no awareness of ruku occurring in between two counted sajda-runs. Because rakaa 1's real pair got compressed to one confirmed sajda, and rakaa 2's real pair also got compressed to one, the state machine happily paired *those two, from different real rakaat* together into a single fake `RakaaCompleted` — a `ruku` should never legitimately occur between a rakaa's own two sajdas (it always precedes both), so seeing one there is itself proof a pairing spanning it is wrong. This is a real, independently-fixable state-machine defect regardless of which fix (if any) closes the deeper classifier-side merge.

## Acceptance criteria
- [x] `PrayerStateMachine` never pairs two confirmed sajdas into a `RakaaCompleted` across an intervening `RUKU_LIKE` run — a ruku occurring while `sajdasInCurrentPair == 1` resets the pair instead of completing it (mechanical invariant fix, independently valuable regardless of the deeper mechanism below; pure `core-detection` logic, no calibration/classifier dependency)
- [x] Explicit design decision, with written rationale, on how to detect a real second sajda when the intervening jalsa never produces an `OTHER`-classified window — evaluate at least these candidates before picking one:
  - (a) **Intra-run confidence-dip splitting**: within a continuous `SUJOOD` run, a sustained drop below a second, lower confidence threshold (data-derived, not guessed — sweep against real traces the same way `m7-03` did) for some minimum duration is itself treated as a jalsa boundary, splitting the run into two confirmations even though the posture classification never left `SUJOOD`
  - (b) **Re-scope the wizard's jalsa capture** (`m7-02`) to elicit something closer to a real quick natural transition rather than a long deliberate static hold — directly targets the calibration/live mismatch this story's evidence points to, at the cost of wizard UX changes and no guarantee the live transition still clears a full window
  - (c) **Supplementary variance/motion signal**: use a secondary, lower stillness-variance threshold as an additional intra-run split trigger — explicitly flagged as likely insufficient on its own for *this* specific field evidence (no window here shows elevated variance during the dip), but still worth evaluating as a second signal layered with (a) or (b)
  - **Chosen: (a), refined.** See implementation notes below — the as-drafted description ("SUJOOD's own confidence dropping") turned out to be the wrong signal; the actual fix watches `OTHER`'s own reported confidence instead, which is more precise and was only found by actually building and testing candidate (a).
- [x] Golden-trace suite (`m2-05`) re-run and still green after any classifier/state-machine change — in particular, confirm no golden trace's existing correctly-paired sajdas get spuriously split by whichever intra-run detection is chosen
- [x] Regression test reproducing this story's own field evidence: a synthetic (or real-trace-derived) continuous-SUJOOD run with a confidence dip shaped like the 2026-08-22 sessions above is confirmed as two separate sajdas, not one
- [x] Regression test for the ruku-boundary invariant fix: a `RUKU_LIKE` run occurring with `sajdasInCurrentPair == 1` does not produce a `RakaaCompleted`

## Technical notes
Reference: `PrayerStateMachine.kt`'s own doc comment for the existing hold/flicker/pairing rules this story adds a new one to; `m7-01`'s addendum for the prior (different) "cross-session absolute reference" finding, so the two aren't conflated — that one was about calibration going *stale*, this one reproduces on a *freshly verified, same-day* profile. `m7-03`'s `MATCH_MARGIN` and `m2-03`'s jalsa negative example are both working as designed here; this story is about the case where they're never even engaged because the live signal doesn't reach them.

Whichever candidate is chosen for the confidence-dip/split question should reuse `m7-03`'s established sweep-against-the-golden-set methodology for deriving any new numeric threshold, not guess one.

## Dependencies
Blocked by: m7-03-confidence-margin-confirmation.md (this story's evidence is a same-day verification of m7-03, and any confidence-dip-based candidate builds on the similarity/margin machinery m7-03 just added). Loosely related to m7-04-sustained-hold-retune.md (both touch `PrayerStateMachine` hold/confirmation timing) and m7-05-persistent-detection-diagnostics.md (the debug logging that made this diagnosis possible is exactly what m7-05 is meant to make permanent/persistent rather than logcat-only).

## Implementation notes (2026-08-22)

**Ruku-boundary fix**: `PrayerStateMachine.handleRukuLike` now unconditionally resets `sajdasInCurrentPair = 0` alongside its existing run-ending behavior. A no-op in every normal, correctly-functioning prayer (a ruku always starts a fresh rakaa cycle with the counter already at 0) — only has an effect in the anomalous case this exists to guard against. Regression test: a `RUKU_LIKE` run occurring with `sajdasInCurrentPair == 1` no longer lets a later confirmed sajda complete a fake `RakaaCompleted` across it.

**Merge-detection fix, candidate (a) refined**: rather than watching `SUJOOD`'s own confidence for a dip (the as-drafted candidate above), `PrayerStateMachine.onPostureClassified` now also receives the classification's `confidence` (new optional parameter, defaults to 0.0 so every existing `SUJOOD`/`RUKU_LIKE` call site and every pre-existing test is unaffected), and `handleOther` uses it: `CalibrationMatcher` already reports a real, meaningful confidence for an `OTHER` classification whenever a jalsa or lean comparison decisively beat sujood — not just 0.0 for "actively moving." A single `OTHER` window whose own confidence clears a new `decisiveOtherConfidence` bar now ends an in-progress `SUJOOD` run immediately, no flicker tolerance, the same as `RUKU_LIKE` already does. `DetectionPipeline` updated to pass `classification.confidence` through.

**A real regression caught by the golden-trace suite before shipping, not glossed over**: the first version of this fix set `decisiveOtherConfidence` to `CalibrationMatcher.MATCH_THRESHOLD` (0.85) directly — reasoning that "decisive" should mean the same bar a jalsa/lean comparison needs to clear to win at all. Running the full golden-trace suite (required verification, not skipped) immediately caught this as unsafe: golden trace `20260815_173044_860` (Asr trace 2, previously clean, no trailing extra) broke. Root cause, found by direct diagnosis: a single window of pure sensor jitter, mid-hold in an otherwise genuine, continuous, correctly-classified sajda (t=164.0s), read as `OTHER` with confidence **0.9643** — comfortably clearing 0.85, but not a real jalsa transition at all. Treating it as decisive wrongly split that one real sajda into two, four seconds early, and corrupted the rest of that rakaa's pairing.

Re-derived properly instead of guessing again, matching `m7-03`'s own sweep methodology: scanned all 12 golden traces for every isolated single-window `OTHER` classification sandwiched between two `SUJOOD` windows (`SUJOOD → OTHER → SUJOOD`) — the exact shape a single-window "decisive" rule reacts to, real or noise. Across all 12 traces, **exactly one** such blip has non-zero confidence at all: the 0.9643 case above; every other one reads confidence 0.0 (plain "actively moving," nowhere near decisive). That ceiling sits with real margin below the actual field incident's own value (**0.983**, this story's own cited evidence) — a real, if thin (given only one true-positive and one false-positive data point on record), separating margin. Chose **`DEFAULT_DECISIVE_OTHER_CONFIDENCE = 0.97`**: clear of the proven noise ceiling (0.9643) while still comfortably catching the one real signal on record (0.983). Documented in the constant's own doc comment as derived from a single real example each way, not a large sample — explicitly flagged for revisiting as more field data accumulates, same posture this codebase already takes for `MATCH_THRESHOLD`/`MATCH_MARGIN`/`stillnessVarianceThreshold`.

**Known limitation, stated plainly, not overclaimed**: this closes the case where the classifier's confidence *does* clear the decisive bar at least once during the live transition — true for this story's first Fajr session (confidence 0.983 at the actual merge point). It does **not** close the case where the live jalsa transition stays ambiguous the whole way through (the second Fajr session's first rakaa had no window anywhere near decisive during its merge) — durably closing that case still needs candidate (b), re-scoping the wizard's jalsa capture to a quicker, more natural transition, which remains open, unscheduled follow-up work rather than folded into this story.

**Testing**: `PrayerStateMachineTest` gained 4 cases — the real 2026-08-22 field incident replayed directly (confidence 0.983 splits a merged run into two, completing a real `RakaaCompleted`); an exactly-at-boundary case (0.97); a direct regression replay of the Asr-trace-2 false positive (confidence 0.9643 must stay tolerated, not decisive); and the ruku-boundary invariant. `LongParameterList` (7 constructor params, all independently-named tunables) suppressed with justification, matching this file's existing pattern of exposing every timing constant as its own constructor param. Golden-trace suite re-ran green: `GoldenTraceTest` 13/13, `CalibrationMatcherRealTraceTest` 2/2, `PrayerStateMachineTest` 18/18. `ktlintCheck` and `detekt` both clean.

Not verified on-device — this closes the exact mechanism found on-device (the 2026-08-22 field incident), but confirming it end-to-end on a real prayer is the natural next step, same posture as `m7-01`/`m7-02`/`m7-03`.

## Addendum (2026-08-23) — first real on-device verification, and a new regression it surfaced

Verified on-device the following day. The first two attempts ran against a stale build (`lastUpdateTime` predating this story's own commit — see `m7-10`'s "How this was found" for the full diagnosis) and don't count as real verification of this story's fix. Once the current build was actually confirmed installed and retested against a real 2-rakaat prayer, the ruku-boundary invariant added above **did** engage — but on a false `RUKU_LIKE` reading of the real, ordinary movement between a rakaa's own two sajdas, not a stale pairing. Result: worse undercounting (`rakaa=0 sajda=2`) than the incident this story fixed. This story's own ACs are still met as written (the ruku-boundary invariant is mechanically correct, and the decisive-`OTHER` logic visibly engaged correctly elsewhere in the same test session) — the new failure is a different mechanism this story didn't anticipate, tracked separately as `m7-10-ruku-misclassification-real-transitions.md`.
