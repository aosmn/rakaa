# M7-10 — Real inter-sajda and pre-ruku movement misclassified as `RUKU_LIKE`

**Epic:** M7 — Sajda detection accuracy hardening

_Added 2026-08-23, from the first real on-device verification of `m7-09` — which itself only happened because the watch had been running a stale, pre-`m7-03`/pre-`m7-09` build since 2026-08-20 (see "How this was found" below). Once the current build was actually deployed and tested against a real, user-confirmed 2-rakaat prayer, it undercounted worse than the incident `m7-09` fixed: `rakaa=0, sajda=2` for a genuinely completed 2-rakaat prayer._

## Story
As a worshipper, I want the app to correctly distinguish a real ruku from the ordinary movement between two sajdas of the same rakaa (and from the movement leading into a real ruku), so that `m7-09`'s own ruku-boundary safety check doesn't discard a real, correctly-forming sajda pair.

## How this was found

On-device retest of `m7-09` (2026-08-23). Two earlier attempts that same morning reproduced the *original* `m7-09` symptom (`rakaa=1 sajda=2` for a 2-rakaat prayer) — but both were run against an app build whose `lastUpdateTime` (`dumpsys package`, `2026-08-20 09:15:53`) predated `m7-03`/`m7-09`'s commits (`2026-08-22`). Confirmed directly by decoding the installed APK's dex: `MATCH_MARGIN`/`decisiveOtherConfidence` were entirely absent, while `m7-02`'s `jalsaCentroid` fields were present — the build was current through `m7-02` only. **Neither of those two attempts says anything about `m7-09`'s actual fix.** Rebuilt from `main` (`2e8d119`), reinstalled (verified via dex string search that `MATCH_MARGIN`/`decisiveOtherConfidence` were now present, and `lastUpdateTime` advanced to match), and retested from there.

Also added in this session, before the conclusive retest: `SessionService.onSessionEnd` previously called `stopSelf()` identically for all three of its end triggers (walk-away, hardware-button-or-manual-end, inactivity-timeout) with no record of which one fired. A debug-only `Log.d("RakaaDetection", "sessionEnd reason=$reason")` (same `BuildConfig.DEBUG`-gated `SessionDiagnostics` object `m7-05`'s window/event logging already established) was added so a future premature-session-end incident doesn't need to be inferred from touch-event timing the way the first pass at this investigation had to. This is what makes the "manually ended, not walk-away/timeout" claim below a direct read from the log, not an inference — see `m7-11` for the separate finding that log surfaced.

## Evidence (2026-08-23, current build)

Pulled `history.pb` and the `RakaaDetection` debug log directly off the watch after a real, user-confirmed 2-rakaat prayer (user's own words: *"the second one i prayed two proper rakaas, had to manually end because it only counted 1 rakaa"*). Session recorded: `FAJR rakaa=0 sajda=2 dur=77s`, ended `2026-08-23 08:36:21 UTC`.

```
08:35:10.4–12.4   RUKU_LIKE ×5, 0.97–0.99         (rakaa 1's real ruku, clean)
08:35:16.956      SajdaDetected(ordinal=1)         (rakaa 1's real sajda 1)
08:35:26–32       SUJOOD ends (flicker-tolerance exceeded), run closed cleanly
08:35:32.944–33.942  RUKU_LIKE ×3, 0.987–0.991     ← the natural rise-and-resettle
                                                       between rakaa 1's two real
                                                       sajdas, misclassified as a
                                                       genuine ruku
                  → PrayerStateMachine.handleRukuLike fires (m7-09's own new
                    logic): sajdasInCurrentPair reset 1 → 0
08:35:37.439      SajdaDetected(ordinal=1)         ← should be ordinal=2; instead
                                                       registers as a fresh pair.
                                                       Rakaa 1 never completes.
08:35:48.9–36:03.4  OTHER, sustained ~14.5s, 0.98–0.99   ← where rakaa 2's real
                                                       ruku + qiyam must physically
                                                       be; never once classified
                                                       as RUKU_LIKE or SUJOOD
08:36:05.4–05.9   SUJOOD ×2 only (~500ms)          ← too brief to reach the 800ms
                                                       sustainedSujoodNanos bar;
                                                       never confirms
08:36:21.255      sessionEnd reason=buttonOrManualEnd   (user gave up and
                                                       long-pressed to end it —
                                                       see m7-11)
```

Final: `rakaa=0, sajda=2` — a real, completed 2-rakaat prayer credited with **zero** rakaat, worse than the `rakaa=1 sajda=2` `m7-09` itself was written to fix.

**A second occurrence of the same 3-to-5-window `RUKU_LIKE` burst between two real sajdas of one rakaa** appears in this same session's earlier (pre-rebuild) test, at `08:14:02.821–04.837` (4 windows, 0.974–0.995) — that attempt ran on the stale pre-`m7-09` build, so `handleRukuLike` didn't reset the pair counter yet and the misclassification was harmless there by accident, not by design. Two independent real occurrences, same shape, same confidence range: this isn't a one-off.

## Root cause (corrected same day — an earlier draft of this section hypothesized ruku/jalsa centroid adjacency; the actual centroid math below disproves that)

**First, what it is *not*: the profile's geometry is fine.** Decoded the actual `calibration_profile.pb` on the watch and computed the pairwise centroid separations directly:

| pair | cosine | angle |
|---|---|---|
| sujood–jalsa | 0.932 | 21.2° |
| sujood–ruku | −0.146 | 98.4° |
| ruku–jalsa | −0.489 | **119.3°** |

Ruku and jalsa are nowhere near each other. So the 0.97–0.99 `RUKU_LIKE` readings during the between-sajda transitions were **geometrically genuine**: the wrist really was within ~8° of the wizard-captured ruku orientation, and still enough (below the variance gate) to count as a held posture, for 1.5–2s of the rise-and-resettle. This is not a mis-tuned threshold or a bad capture — no threshold separates "wrist genuinely at the ruku orientation during a transition" from "wrist genuinely at the ruku orientation during a ruku" in a single window's mean-gravity vector.

**The actual root cause is session-to-session instability of the transitional signature, colliding with rules that trust single-window labels.** The *same physical movement* — the between-sajda jalsa transition, same user, same profile — has now produced three different window-level signatures on three occasions:

- 2026-08-22: continuous `SUJOOD` with a confidence dip (0.855–0.94), never leaving `SUJOOD` at all — the `m7-09` merge incident
- 2026-08-23, one session: ambiguous `OTHER` and a spurious `RUKU_LIKE` burst at 0.97–0.99 (twice)
- 2026-08-23, same morning: decisive-jalsa `OTHER` at 0.975–0.980 (the case `m7-09`'s decisive-OTHER rule correctly handles)

Relatedly, test 4's qiyam (standing, ~14.5s) read as decisive-jalsa at 0.99 — the "decisive jalsa" label is really "forearm horizontal, face up," an orientation multiple postures visit. A 0.5s mean-gravity snapshot cannot reliably label non-sujood postures, and any point fix tuned to one session's signature (as `m7-03`'s and `m7-09`'s sweeps necessarily were) gets defeated by the next session's.

**Why this only now causes harm**: the original architecture was implicitly robust to exactly this — only sujood carried state-machine consequences, and it demanded threshold + margin + 800ms sustained hold. `m7-09`'s ruku-boundary invariant handed a **single `RUKU_LIKE` window** (no sustain requirement, no margin — `CalibrationMatcher.classify()`'s ruku branch needs only a nominal lead) instant, irreversible authority over the pair counter. The invariant's *logic* is correct (a real ruku never falls between a rakaa's own two sajdas); its *premise* — that a `RUKU_LIKE` label reliably means a real ruku — is what today's evidence breaks. Direct A/B proof from today's two tests: the identical spurious burst was harmless on the pre-`m7-09` build (pair completed normally) and cost the whole rakaa on the current build.

**A sustain-duration filter will not fix this**: measured real rukus in today's traces ran 4–5 windows; the spurious bursts ran 3–4. The distributions overlap — there is no duration threshold to tune. The information needed to distinguish them does not exist at the posture-label level.

**Secondary observation, lower confidence**: test 4's rakaa 2 shows no `RUKU_LIKE` windows at all where a real ruku physically occurred — most plausibly the ruku was quick enough to fall entirely within "moving" (variance-gated, confidence 0.0) windows, with the surrounding qiyam absorbed into the decisive-jalsa stretch above. Harmless in itself today (ruku detection carries no counting role beyond the two `m7-09` triggers), but it reinforces that non-sujood labels are unreliable in both directions.

## Acceptance criteria
- [x] Root-cause the `RUKU_LIKE` misclassification — done same day, see "Root cause" above: the profile geometry is verified fine (centroids 21°/98°/119° apart, computed from the actual on-watch `calibration_profile.pb`), the `RUKU_LIKE` readings were geometrically genuine wrist dwells at the ruku orientation mid-transition, and the failing premise is `m7-09`'s single-window trust in the label, not the classifier's threshold tuning. A sustain-duration filter is disproven as a candidate (real rukus 4–5 windows vs. spurious bursts 3–4 — overlapping)
- [x] **Revert `m7-09`'s ruku-boundary pair-reset** (the `sajdasInCurrentPair = 0` line in `handleRukuLike`; keep the run-ending behavior and the decisive-OTHER rule, both still sound): on current evidence it has cost one real rakaa and prevented zero — the cross-rakaa mispairing it guarded against only occurs downstream of a sajda-merge, which the decisive-OTHER rule now independently addresses. Update `m7-09`'s regression test for the invariant accordingly (the test documents behavior this story deliberately removes — replace it with one asserting the burst-tolerant behavior, replaying this story's own field evidence)
- [ ] Record several real, natural-pace 2-rakaat prayers as **raw accel traces** (the m1-era `TraceRecorder` debug screen) and add them as golden fixtures replayed under the **user's actual wizard profile**, with hand-verified expected event sequences — the existing golden suite replays under `buildGoldenCalibrationProfile()` (trace-derived, not the wizard's) over recorded-pace traces, which is why every M7 fix so far passes golden and fails live: the corpus structurally cannot contain these failure modes. The `RakaaDetection` log carries no raw accel, so today's failing sessions cannot be converted retroactively — new recordings are required
- [x] Golden-trace suite (13/13) and all existing `PrayerStateMachineTest`/`CalibrationMatcherTest` cases still green after the revert (except the one deliberately replaced above)
- [ ] Verified on-device against a real 2-rakaat prayer, following this story's own now-established discipline: confirm the installed build's `lastUpdateTime` and dex contents actually match what was just built before trusting any on-device result (see "How this was found" above)

## Technical notes

Reference `PrayerStateMachine.kt`'s `handleRukuLike` doc comment (added by `m7-09`) for the invariant this story reverts, and `m7-09-jalsa-transition-merge.md` for the original failure mode whose *other* fix (decisive-OTHER) remains in place and correct. `CalibrationMatcher.classify()`'s precedence is worth knowing here: the ruku branch fires on `sim.ruku >= 0.85` with only a nominal lead over jalsa — no margin (`MATCH_MARGIN` protects sujood only) and no sustain requirement downstream.

**Design principle this story restores, for anything that follows it**: only sujood is trusted with state-machine consequences (it earns that trust via threshold + margin + 800ms sustained hold, and it's the only posture whose orientation is reliably distinct and reliably *held*); every non-sujood label is weak evidence. Any future rule wanting to act on a non-sujood label must either require sustained corroboration symmetric with sujood's, or be validated against a trace corpus that actually contains natural-pace transitions under a wizard profile — which is what this story's trace-recording AC starts building. The deeper follow-ups this points at: `m7-07` (tuning harness + hard negatives) and `m7-05` (persistent raw diagnostics) are effectively on the critical path now, and `m7-09`'s still-open candidate (b) (re-scoping the wizard's jalsa capture) matters less than previously thought — the profile geometry was never the problem here.

## Dependencies
Blocked by: `m7-09-jalsa-transition-merge.md` (this story's evidence is the first real on-device test of `m7-09`'s own fix, and directly builds on the ruku-boundary invariant it added). Related: `m7-05-persistent-detection-diagnostics.md` (the debug logging — now including the session-end-reason addition described above — is exactly the kind of tooling `m7-05` is meant to make permanent). See also `m7-11-manual-end-zone-unintended-trigger.md`, a separate finding surfaced by the same on-device session.

## Implementation notes (2026-08-23, same day)

**The revert**: `PrayerStateMachine.handleRukuLike` no longer touches `sajdasInCurrentPair` — one line removed, run-ending behavior kept, decisive-OTHER rule untouched. The class doc comment's m7-09 bullet is replaced with the m7-10 principle (only sujood carries state-machine consequences), and `handleRukuLike`'s own doc comment now records *why* the tempting mid-pair-reset invariant is deliberately absent — including the disproven duration-filter escape hatch — so it doesn't get "fixed" back in without confronting this story's evidence.

**Test replacement**: `PrayerStateMachineTest`'s `a ruku mid-pair discards the stale half-pair instead of completing a fake rakaa` (m7-09's invariant test) is replaced by `a spurious RUKU_LIKE burst between two sajdas does not break their pairing -- the 2026-08-23 incident` — the identical posture timeline (sujood → other → 3-window RUKU_LIKE burst → other → sujood, at the real ~0.5s cadence) with the assertions inverted to the field-verified correct outcome: `SajdaDetected(1)`, `SajdaDetected(2)`, `RakaaCompleted(1)`. The doc comment carries the field evidence (timestamps, confidences, the 119° centroid check, the cross-build A/B).

**Verification**: `core-detection` suite 68/68 green — `GoldenTraceTest` 13/13, `PrayerStateMachineTest` 18/18 (count unchanged; one test replaced), `CalibrationMatcherTest` 11/11, `CalibrationMatcherRealTraceTest` 2/2. The golden traces were expected to be unaffected (a real ruku always arrives with the pair counter already at 0, so the removed reset was a no-op on every correct trace) and were. App module re-run too: 140/140. `ktlintCheck`/`detekt` clean.

**Still open, deliberately**: the trace-recording AC (needs the user to pray real natural-pace sessions with the m1-era TraceRecorder — the golden-fixture harness work should follow the recordings, not precede them) and on-device verification of this revert against a real prayer.
