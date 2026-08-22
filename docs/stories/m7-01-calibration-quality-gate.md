# M7-01 — Calibration wizard capture-quality gate

**Epic:** M7 — Sajda detection accuracy hardening

## Story
As a worshipper completing the onboarding wizard, I want the app to catch a bad sujood/ruku capture at calibration time, so that a mis-posed capture never silently becomes my live detection profile.

## Acceptance criteria
- [x] The wizard's SUJOOD capture stage checks the captured centroid's cosine similarity against the default profile's `jalsaCentroid` and `leanCentroid` negative examples — not just its existing stillness-variance retry check
- [x] If sujood-vs-jalsa or sujood-vs-lean similarity exceeds a defined too-close threshold, the wizard shows a distinct retry prompt (separate from the existing "hold steadier" stillness copy) — e.g. "That looked more like a sitting position — try a full prostration, forehead near the floor" — and requires a fresh capture rather than averaging the bad one in
- [x] The same check applies to the RUKU capture stage against `sujoodCentroid`/`jalsaCentroid` (symmetric protection)
- [x] Unit tests: a synthetic "sujood capture" that is actually jalsa-shaped is rejected with the correct retry state; a genuine sujood capture passes through unaffected
- [x] Regression check: replay this gate against the real captured profile pulled from the field (see notes below) and confirm it would have been rejected

## Technical notes
Reference: `CalibrationMatcher`'s existing threshold math (`core-detection`), `CalibrationWizardViewModel`'s existing retry/averaging state machine (m5-01).

**Real field evidence (2026-08-20):** pulling `calibration_profile.pb` directly off the paired watch (`adb shell run-as com.rakaa.wear cat files/datastore/calibration_profile.pb`, hand-decoded against `calibration_profile.proto`'s wire format) showed a wizard-captured `sujoodCentroid` (recorded 2026-08-19 16:31) with cosine similarity **0.9958** to the *default profile's* `jalsaCentroid` — vs. only **0.9150** to the default `sujoodCentroid` it should have resembled. The wizard capture was effectively a jalsa (sitting) posture, not a prostration.

This directly explains two confirmed on-device incidents from the same day, cross-referenced against the user's own account and the pulled `history.pb`:
- A 4-rakaa Isha session (2026-08-19 22:44) recorded **5 rakaas / 10 sajdas** — user visually confirmed a double-count during the final tashahhud, consistent with the razor-thin sujood/jalsa margin flipping to SUJOOD mid-hold.
- A 3-rakaa Maghrib session (2026-08-19 20:27) recorded **2 rakaas / 5 sajdas** — a real sajda dropped, consistent with the same collapsed margin flipping the *other* direction (a real sujood window scoring only ~0.915 against the bad centroid, below the jalsa negative at ~0.885).

This story is the capture-time fix — catching the bad capture before it ever becomes a runtime profile. `m7-02` (personalizing the jalsa negative example) and `m7-03` (margin-based confirmation) are the complementary structural fixes for the same underlying fragility.

## Implementation notes (2026-08-20)

`cosineSimilarity(Orientation, Orientation)` extracted as a shared top-level function in `core-detection`'s `CalibrationProfile.kt` — `CalibrationMatcher`'s own private `cosineSimilarity(GravityVector, Orientation)` now delegates to it via the existing `GravityVector.toOrientation()` extension, so there's exactly one dot-product implementation instead of a second copy for the wizard's gate. Deliberately a plain (unnormalized) dot product, matching `CalibrationMatcher`'s existing convention that `MATCH_THRESHOLD` was tuned against — normalizing would have silently shifted every existing threshold.

`CalibrationWizardViewModel` gained `sujoodMismatch()`/`rukuMismatch()`, run after the existing stillness-variance check and before a capture is accepted. Both return a `PostureMismatchReason` (`JALSA_LIKE`/`LEAN_LIKE`/`SUJOOD_LIKE`) picking whichever negative example is the stronger match, mirroring `CalibrationMatcher`'s own dominance logic. A new `CapturePhase.PostureMismatch(reason)` variant drives distinct retry copy in `OnboardingScreen.kt` per stage/reason combination (4 real copy variants; `TooNoisy` and `PostureMismatch` share one "Retry" chip since both re-do the same stage).

`POSTURE_MISMATCH_THRESHOLD = 0.95`, chosen against the real numbers this story exists to fix (unnormalized dot product, matching `CalibrationMatcher`'s convention): the confirmed-bad field capture read **0.986** against the default `jalsaCentroid`, while the default profile's own known-good `sujoodCentroid` reads only **~0.88** against both `jalsaCentroid` and `leanCentroid` — 0.95 sits cleanly between them. The default `rukuCentroid` reads even lower against `sujoodCentroid`/`jalsaCentroid` (0.33 / -0.14), so the same threshold is comfortably conservative for the RUKU-stage check too.

**Testing**: `CosineSimilarityTest` (4 cases, `core-detection`) covers the extracted primitive directly, including a regression check against a value `CalibrationMatcherTest`'s own jalsa-negative-example case already relies on. `CalibrationWizardViewModelTest` gained 6 cases: JALSA_LIKE and LEAN_LIKE rejection on a sujood capture, a successful retry after a mismatch, SUJOOD_LIKE and JALSA_LIKE rejection on a ruku capture, and — AC5's regression check — the exact real field-captured bad centroid (`Orientation(0.5482511487954218, -0.5518118346774803, 0.6196738131360595)`, pulled off the paired watch's `calibration_profile.pb`) is confirmed rejected as `JALSA_LIKE`. `OnboardingScreenTest` gained 4 cases covering all copy variants. All pre-existing tests in both files still pass unchanged, confirming no regression to the accept path. The golden-trace suite (`GoldenTraceTest`, `CalibrationMatcherTest`) re-ran green (13/13, 7/7) after the `CalibrationMatcher` refactor, confirming the dot-product extraction changed nothing about live classification. `ktlintCheck` and `detekt` both clean.

**Not verified on-device**: the AC as written doesn't require it (this is pure ViewModel logic, already unit-tested against a fake capturer, same pattern the rest of this class uses), and the paired watch's *existing* bad calibration profile is still live on it — re-running calibration there to confirm the gate rejects a real bad attempt in practice would be a good real-world sanity check, and is the natural next step now that this code exists, but it's a manual verification step beyond what this story's ACs ask for.

## Addendum (2026-08-20): on-device verification found the gate's foundational assumption is broken

Same-day on-device use by the real user: the gate repeatedly rejected **genuine, properly-held prostrations** as JALSA_LIKE. Two rounds of debug diagnostics were added to investigate (a per-capture summary log in `CalibrationWizardViewModel`, then a per-window log via a new pure-Kotlin `onWindow` callback on `captureCalibrationSample` — both `BuildConfig.DEBUG`-gated, following `SessionService`'s established diagnostics pattern, and both left in place as permanent debug tooling).

**The per-window data ruled out a capture-mechanics problem**: two controlled attempts (one natural pace, one dropping into prostration as fast as physically possible) both settled by window 4 of 8, held dead-still through the captured windows (variance ≤ 0.0003), and converged to within **~1.4°** of each other — a genuinely held, highly repeatable posture. The warmup duration is adequate; nothing was caught mid-descent on these attempts (though some of the earlier scattered attempts likely were).

**The real finding**: the user's genuine held sujood now reads **0.991** against the default profile's `jalsaCentroid` and only **0.86** against its `sujoodCentroid` — their prostration today sits almost exactly where their *sitting posture* was when the default profile was derived (2026-08-15). Most likely cause: the watch sits differently on the wrist now (even a modest rotation shifts every posture's gravity direction coherently). Implication, bigger than this story:

**Cross-session absolute reference orientations are unreliable on this device.** Any profile that mixes references from different wearings — like the runtime profile's fresh user sujood/ruku alongside borrowed default jalsa/lean negatives, or this gate's comparison of a fresh capture against the default jalsa — compares vectors in disagreeing frames. This likely also explains the dropped-sajda Maghrib incident (real sujood windows losing the dominance check to a stale jalsa negative), not just the wizard rejections.

**Verdict on this story's gate**: its *decision* is correct relative to the runtime system as it stands (a profile saved from these captures genuinely would miscount against the stale runtime negatives — that's exactly what happened on 2026-08-19), but the absolute-similarity-to-default-centroids *design* cannot distinguish "bad capture" from "stale reference frame," so it blocks legitimate recalibration whenever the watch fit has drifted. The durable fix is `m7-02` as rescoped same-day: capture the user's own jalsa in the same wizard session and replace this gate's absolute default-centroid checks with **relative separation checks among same-session captures** (the user's real sujood↔jalsa separation was ~28° in the 2026-08-15 traces). The gate shipped here stays in as-is protection until `m7-02` lands — it is currently, correctly, the only thing standing between this device and a third bad profile.

## Dependencies
Blocked by: m5-01-calibration-wizard.md
