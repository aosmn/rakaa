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
- [ ] `PrayerStateMachine` never pairs two confirmed sajdas into a `RakaaCompleted` across an intervening `RUKU_LIKE` run — a ruku occurring while `sajdasInCurrentPair == 1` resets the pair instead of completing it (mechanical invariant fix, independently valuable regardless of the deeper mechanism below; pure `core-detection` logic, no calibration/classifier dependency)
- [ ] Explicit design decision, with written rationale, on how to detect a real second sajda when the intervening jalsa never produces an `OTHER`-classified window — evaluate at least these candidates before picking one:
  - (a) **Intra-run confidence-dip splitting**: within a continuous `SUJOOD` run, a sustained drop below a second, lower confidence threshold (data-derived, not guessed — sweep against real traces the same way `m7-03` did) for some minimum duration is itself treated as a jalsa boundary, splitting the run into two confirmations even though the posture classification never left `SUJOOD`
  - (b) **Re-scope the wizard's jalsa capture** (`m7-02`) to elicit something closer to a real quick natural transition rather than a long deliberate static hold — directly targets the calibration/live mismatch this story's evidence points to, at the cost of wizard UX changes and no guarantee the live transition still clears a full window
  - (c) **Supplementary variance/motion signal**: use a secondary, lower stillness-variance threshold as an additional intra-run split trigger — explicitly flagged as likely insufficient on its own for *this* specific field evidence (no window here shows elevated variance during the dip), but still worth evaluating as a second signal layered with (a) or (b)
- [ ] Golden-trace suite (`m2-05`) re-run and still green after any classifier/state-machine change — in particular, confirm no golden trace's existing correctly-paired sajdas get spuriously split by whichever intra-run detection is chosen
- [ ] Regression test reproducing this story's own field evidence: a synthetic (or real-trace-derived) continuous-SUJOOD run with a confidence dip shaped like the 2026-08-22 sessions above is confirmed as two separate sajdas, not one
- [ ] Regression test for the ruku-boundary invariant fix: a `RUKU_LIKE` run occurring with `sajdasInCurrentPair == 1` does not produce a `RakaaCompleted`

## Technical notes
Reference: `PrayerStateMachine.kt`'s own doc comment for the existing hold/flicker/pairing rules this story adds a new one to; `m7-01`'s addendum for the prior (different) "cross-session absolute reference" finding, so the two aren't conflated — that one was about calibration going *stale*, this one reproduces on a *freshly verified, same-day* profile. `m7-03`'s `MATCH_MARGIN` and `m2-03`'s jalsa negative example are both working as designed here; this story is about the case where they're never even engaged because the live signal doesn't reach them.

Whichever candidate is chosen for the confidence-dip/split question should reuse `m7-03`'s established sweep-against-the-golden-set methodology for deriving any new numeric threshold, not guess one.

## Dependencies
Blocked by: m7-03-confidence-margin-confirmation.md (this story's evidence is a same-day verification of m7-03, and any confidence-dip-based candidate builds on the similarity/margin machinery m7-03 just added). Loosely related to m7-04-sustained-hold-retune.md (both touch `PrayerStateMachine` hold/confirmation timing) and m7-05-persistent-detection-diagnostics.md (the debug logging that made this diagnosis possible is exactly what m7-05 is meant to make permanent/persistent rather than logcat-only).
