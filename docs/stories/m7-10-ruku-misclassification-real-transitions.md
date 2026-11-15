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
- [x] **Revert `m7-09`'s ruku-boundary pair-reset** — done 2026-08-23, but see the 2026-08-24 addendum below: a broader same-day comparison against real natural-pace data shows this revert reopens the *original* `m7-09` bug (cross-rakaa false completions) more often, in this small sample, than it prevents the incident it was written for. Left in place per explicit user direction (2026-08-24: pursue the root cause before touching this policy again), but **do not treat this revert as settled** — see the open item added below.
- [x] Record several real, natural-pace 2-rakaat prayers as **raw accel traces** — done 2026-08-24: 4 traces (Asr/Fajr/Maghrib/Isha, real prayers, self-reported prayer type as metadata) recorded via `TraceRecorder` and committed to `core-detection/src/test/resources/traces/`. **Not yet turned into golden fixtures with hand-verified assertions** — replaying them under the wizard profile surfaced real, still-open counting failures (see addendum), and asserting a specific expected sequence requires first resolving what "correct" should mean for a trace whose own recorded classification is part of what's being investigated. Fixture-ization is follow-up work, not blocked on anything technical.
- [x] Golden-trace suite (13/13) and all existing `PrayerStateMachineTest`/`CalibrationMatcherTest` cases still green after the revert (except the one deliberately replaced above)
- [ ] Verified on-device against a real 2-rakaat prayer, following this story's own now-established discipline: confirm the installed build's `lastUpdateTime` and dex contents actually match what was just built before trusting any on-device result (see "How this was found" above)
- [ ] **New, 2026-08-24**: decide the ruku-boundary policy for real, informed by the addendum's A/B data — not a unilateral re-flip. Both policies (reset / no-reset) produce wrong counts on merge-heavy prayers; they differ only in *how* they're wrong (silent undercount vs. false cross-rakaa completion). This needs a deliberate call, not another same-week reversal.
- [ ] **New, 2026-08-24**: the real root cause (natural jalsa transitions not reliably separable from sujood at the single-window level) remains unfixed. Two candidates were investigated and ruled out with real data (see addendum) — next candidates need either richer per-window features, a multi-window/integrated signal, or more diverse data (`m1-03`) rather than another single-window threshold.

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

## Addendum (2026-08-24) — the revert reopens the original bug on real data, and two candidate fixes were ruled out

**The on-device verification session (see previous addendum's plan) never produced usable data** — the watch rebooted overnight before the verification prayer ended, so no session was recorded. Recovered something more valuable instead: the user had independently recorded 4 real, natural-pace prayers (Asr, Fajr, Maghrib, Isha) via `TraceRecorder` the previous evening. Pulled and committed to `core-detection/src/test/resources/traces/` (`20260823_210115_987` Asr, `20260823_210245_494` Fajr, `20260823_215742_532` Maghrib, `20260823_220149_590` Isha).

**Replayed all four through the real production pipeline under the user's exact wizard profile** (centroids decoded byte-exact from the on-watch `calibration_profile.pb`; `leanCentroid = null` per `m7-02`; `stillnessVarianceThreshold = 0.01` matching `CalibrationRepository`) — the first time any M7 fix has been checked against real prayer data broader than a single field incident.

**Direct A/B, with vs. without `m7-09`'s ruku-boundary reset, on the currently-committed code (no-reset) vs. temporarily restoring it:**

| Trace | With reset | Without reset (current) | Actual prayer |
|---|---|---|---|
| Fajr | `rakaat=0, sajdas=2` (silently undercounts) | `rakaat=1, sajdas=2` (via cross-rakaa false pairing) | Real 2-rakaat prayer |
| Maghrib | `rakaat=2, sajdas=5` — but rakaa 2 and 3 pair *correctly* (genuine 7.5s and 3s jalsa gaps); rakaa 1 is silently dropped | `rakaat=2, sajdas=5` — same total, but via **two** cross-rakaa false pairings (rakaa1×rakaa2, then leftover×rakaa3) | Real 3-rakaat prayer |
| Asr | `rakaat=3, sajdas=6` | `rakaat=3, sajdas=6` (identical — no merge occurred on this trace's transitions) | Likely a recording stopped mid-rakaa-4 qiyam, not a bug (see below) |
| Isha | `rakaat=4, sajdas=9` | `rakaat=4, sajdas=9` (identical — all 4 rakaat paired correctly on genuine short gaps) | Correct core count; +1 dangling sajda ~8.5s after `PrayerCompleted`, almost certainly the already-known, deliberately-accepted `m7-02` tashahhud-lean gap (`leanCentroid = null`) showing up in real data for the first time |

The totals look close, but Fajr and Maghrib's *mechanism* without the reset is the important part: **both show a real ruku firing between two genuinely separate rakaat, and the state machine cross-pairs a leftover sajda from one rakaa with one from the next into a fake `RakaaCompleted`** — the exact original `m7-09` bug, reopened by this story's own revert, and it showed up in half of four independently-recorded real prayers. With the reset restored, the same two traces instead just silently drop the merged rakaa — a materially safer failure (a quiet undercount) than a confident, wrong "rakaa complete."

**Presented this to the user directly; explicit decision: do not re-flip the reset yet, go straight at the root cause instead** (recorded via `AskUserQuestion`, 2026-08-24). The revert therefore stays as committed — this is a known, open tradeoff, not a resolved one.

**Two candidate root-cause fixes investigated, both with real sweeps, both ruled out (kept out of the codebase — no speculative changes committed):**

1. **Recover the jalsa/lean similarity signal `CalibrationMatcher` discards during a "moving" (variance-gated) window.** Per-window raw similarity dumps of the actual merge blips (not just posture+confidence) showed the classifier's variance gate returns a hardcoded `confidence=0.0` the instant `variance >= stillnessVarianceThreshold`, before ever computing cosine similarities — even when the underlying orientation is already decisively non-sujood. One promising data point (a pre-first-sajda descent window at `jalsa=0.9787` vs. `sujood=0.9750`) turned out, on closer inspection, to be part of the *approach into* the first sajda, not a between-sajda transition. Checking every *actual* between-sajda blip in Fajr and Maghrib: sujood similarity stays higher than jalsa at every single one (e.g. `sujood=0.987` vs. `jalsa=0.919`) — the fast transition in this user's real movement stays sujood-adjacent the whole time, never crossing into jalsa-dominant. A prototype fix (compute similarities during motion too; let a decisive jalsa/lean match still report real confidence; motion still blocks `SUJOOD`/`RUKU_LIKE` confirmation) was implemented, verified against the full golden suite (68/68, zero regressions), then found to make **zero difference** to any of the four real traces — reverted rather than keeping unproven complexity.
2. **Treat a "moving" (variance-gated) blip mid-hold as itself decisive**, on the theory that genuine stillness-jitter during an actual held sajda shouldn't produce meaningfully elevated variance. Swept all 12 golden traces plus the 4 new natural traces for every isolated `SUJOOD → OTHER → SUJOOD` blip and compared variance values. Result: 5 of the 12 golden traces — which must stay single, correctly-classified sajdas — have incidental variance-gated blips mid-hold in the **0.0102–0.0150** range. The natural traces' real merge points measure **0.0100–0.0184**. The ranges overlap directly; no threshold separates "golden incidental jitter" from "natural real transition." Not implemented.

**The deeper pattern, now confirmed three separate times on this dataset**: `m7-03`'s confidence-margin sweep, `m7-09`'s decisive-OTHER-confidence sweep, this story's ruku-burst-duration check, and now this addendum's motion-variance check have *all* found the same shape — genuine and spurious instances of whatever signal was tried overlap on a single person's ~17 traces, with no clean separating value. This stopped looking like a threshold-tuning problem after the third confirmation. The natural next candidates are structurally different, not incrementally different: a richer per-window feature than mean-gravity + variance, a multi-window/integrated signal instead of a single 0.5s snapshot, or (most directly, and already tracked) `m1-03`'s outstanding diverse-data collection — a single person's data may simply not contain the separation a fix needs to be validated against.

## Addendum (2026-11-15): first real combined prayer, a Fajr

Phone on the mat (debug build, spell log) and watch on the wrist, but the watch ran a **normal prayer session**, not TraceRecorder, so there's no raw accel trace to replay. Its debug `RakaaDetection` log (every 0.5 s window's posture and confidence, plus events) was enough to line up against the phone. Both files (and the m7-12 tooling that made the comparison possible) are in `docs/stories/evidence/2026-11-15-fajr/`.

- **Alignment:** window timestamps (elapsed ns) are mapped to wall time with the smallest log-minus-window gap (logs lag by up to 0.22 s of batching).
- **Phone:** 4 sujood, 2 rakaat, correct. Sujood at 39.7–42.9, 45.5–49.1, 72.6–75.9 and 78.4–81.0 s from the count's start; light back for about 2.5 s between each pair; darkest 1–2 % of a 83 lux room.
- **Watch:** `SUJOOD` at 0.94–0.99 **continuously** from 37.1 to 49.1 s and from 70.1 to past 84.6 s, **including the sitting between the two sajdas** (43–45 s at 0.98–0.99, and 76–78 s). It confirmed one sajda per rakaa (38.1 s, 71.1 s) and paired them across the two rakaat into one `RakaaCompleted`. Result: `1 rakaa · 2 sajda`, as the session summary showed. This is m7-09's original cross-rakaa mispairing, which m7-10's revert reopened.
- **What it confirms, independently of the watch's own data:** for this user at natural pace, the wrist's orientation during the sitting between sajdas is indistinguishable from sujood (confidence 0.98–0.99, not borderline). No single-window posture threshold can separate them, as m7-10's 2026-08-24 addendum suspected from watch-only data. The next approach needs a different signal: the movement of sitting up (variance or acceleration through the transition), or a multi-window pattern.
- **Timing detail for any fix:** the watch leaves sujood within about 0.5 s of the phone seeing light return at the final rise of each pair (49.1 vs 49.1 s), so the clocks agree. But it **enters** sujood about 1.5 s before the phone goes dark (37–38 vs 39.7 s; 70–71 vs 72.6 s), consistent with the hands reaching the ground before the forehead.
- **For next time:** record with **TraceRecorder** on the watch, so the prayer can be committed as a golden trace with these phone labels and replayed against candidate fixes.
