package com.rakaa.wear.detection

/**
 * Turns a stream of [Posture] classifications into [PrayerEvent]s. Safety-critical: a wrong
 * count directly contradicts the product's purpose, so every rule below is a deliberate
 * timing decision, not an incidental default.
 *
 * - A sujood hold must last >= [sustainedSujoodNanos] before it's confirmed as a sajda —
 *   filters out brief posture noise from ever registering as a full prostration.
 * - A single `OTHER`-classified window mid-hold, less than [sujoodFlickerToleranceNanos]
 *   since the last real `SUJOOD` sample, doesn't reset the accumulated hold time — see
 *   the m4-04-era addendum on the real on-device finding this exists to fix:
 *   `OTHER` means "no confident posture," not a decisive contrary signal, and real live
 *   classifier output flickers to it for a single window even mid-genuine-hold far more
 *   than offline golden-trace replay ever exercised. `RUKU_LIKE` is a genuine, decisive
 *   alternate posture and still resets the run immediately, with no tolerance — unchanged.
 * - m7-09: that tolerance only covers *ambiguous* `OTHER` — an `OTHER` classification whose
 *   own reported confidence clears [decisiveOtherConfidence] means a negative example
 *   (jalsa or lean) positively won the comparison, not mere absence of a match. That's a
 *   decisive signal exactly like `RUKU_LIKE`, and now ends an in-progress hold immediately
 *   too, no tolerance — see this class's own doc comment on [decisiveOtherConfidence] for
 *   the real field incident (two real sajdas of one rakaa silently merging into one held
 *   posture) this closes.
 * - If posture flickers away from `SUJOOD` and back within < [jalsaGapNanos] of a *confirmed*
 *   sajda's end, it's treated as the same physical sajda continuing (a classification
 *   hiccup, not a real stand-sit-down), so it doesn't confirm a second sajda.
 * - Two confirmed sajdas pair into one [PrayerEvent.RakaaCompleted]; a sajda beyond a
 *   completed pair (sahw, tilawah) still fires [PrayerEvent.SajdaDetected] as ordinal 1 of
 *   the next pair — it just increments the raw count, exactly as the story requires, with
 *   no error/correction event.
 * - m7-10: `RUKU_LIKE` deliberately has *no* effect on sajda pairing. m7-09 briefly gave a
 *   mid-pair ruku the power to discard the half-pair as stale; real on-device evidence
 *   (2026-08-23) showed the wrist genuinely dwelling at the ruku orientation during the
 *   ordinary movement between a rakaa's own two sajdas, so that rule cost a real rakaa —
 *   see [handleRukuLike]'s doc comment. Only sujood, which earns its trust through
 *   threshold + margin + sustained hold, carries state-machine consequences here.
 * - [PrayerEvent.InactivityTimeout] fires once, [inactivityTimeoutNanos] after the last
 *   confirmed sajda (or session start, if none yet) — matches `DESIGN-WEAROS.md` §"no sajda
 *   for N minutes (default 5)"; a long qiyam recitation between sajdas is normal and must
 *   not trip this.
 *
 * Called once per classified window (~every 0.5 s from [WindowFeatureExtractor], so the
 * timeout is checked as a side effect of ordinary posture calls — no separate ticker needed).
 *
 * Every constructor param below is its own named, independently-tunable timing constant —
 * see the companion object for each one's default and derivation.
 */
@Suppress("LongParameterList")
class PrayerStateMachine(
    private val clock: Clock,
    private val prayerType: PrayerType,
    private val sustainedSujoodNanos: Long = DEFAULT_SUSTAINED_SUJOOD_NANOS,
    private val jalsaGapNanos: Long = DEFAULT_JALSA_GAP_NANOS,
    private val inactivityTimeoutNanos: Long = DEFAULT_INACTIVITY_TIMEOUT_NANOS,
    private val sujoodFlickerToleranceNanos: Long = DEFAULT_SUJOOD_FLICKER_TOLERANCE_NANOS,
    private val decisiveOtherConfidence: Double = DEFAULT_DECISIVE_OTHER_CONFIDENCE,
    private val satUpBelowMeters: Double = DEFAULT_SAT_UP_BELOW_METERS,
    private val intoSujoodAboveMeters: Double = DEFAULT_INTO_SUJOOD_ABOVE_METERS,
    private val standUpAboveMeters: Double = DEFAULT_STAND_UP_ABOVE_METERS,
    private val descentBelowMeters: Double = DEFAULT_DESCENT_BELOW_METERS,
    private val descentAfterSajdaNanos: Long = DEFAULT_DESCENT_AFTER_SAJDA_NANOS,
) {
    private var sujoodRunStartNanos: Long? = null
    private var sujoodRunConfirmed = false
    private var lastSujoodSampleNanos: Long? = null
    private var lastConfirmedSajdaEndNanos: Long? = null
    private var sajdasInCurrentPair = 0
    private var rakaaCount = 0
    private var lastSajdaNanos = clock.nowNanos()
    private var timeoutFired = false
    private var prayerCompleted = false

    // m7-15: set by a sit-up move (see [onMove]) while a sajda is confirmed. While sitting,
    // sujood-like windows (the jalsa and tashahhud read as sujood) confirm nothing; an
    // into-sujood move ends it, as does leaving the sujood-like posture.
    private var sitting = false
    private var lastSittingSujoodNanos: Long? = null

    // m7-15: sat up after the first sajda of the current rakaa, until the next sajda counts.
    private var satUpAfterFirstSajda = false

    // m7-15: a sajda was counted mid-descent; the sujood run that follows is that same sajda.
    private var nextRunAlreadyCounted = false

    // m7-15: a move into sujood was seen after sitting up from the pair's first sajda. If
    // that sujood ends (a sit-up or stand-up move) without its run confirming, it's credited then.
    private var enteredSecondSujood = false
    private var lastConfirmedSajdaNanos: Long? = null

    /**
     * [confidence] matters only for [Posture.OTHER] (see [decisiveOtherConfidence]) — defaults
     * to 0.0 (never decisive) so every `SUJOOD`/`RUKU_LIKE` caller, and any `OTHER` caller that
     * genuinely has nothing more specific to report, doesn't need to pass it.
     */
    fun onPostureClassified(
        posture: Posture,
        confidence: Double = 0.0,
    ): List<PrayerEvent> {
        val now = clock.nowNanos()
        val events = mutableListOf<PrayerEvent>()

        if (!timeoutFired && now - lastSajdaNanos >= inactivityTimeoutNanos) {
            events += PrayerEvent.InactivityTimeout
            timeoutFired = true
        }

        when (posture) {
            Posture.SUJOOD -> handleSujood(now, events)
            Posture.OTHER -> handleOther(now, confidence)
            Posture.RUKU_LIKE -> handleRukuLike(now)
        }

        return events
    }

    /**
     * m7-15: a wrist move between two still periods and its vertical
     * displacement on [MoveSignatureTracker]'s estimate. Below
     * [satUpBelowMeters] it's the move into the sitting between sajdas (or the
     * tashahhud): a confirmed sajda ends there and the posture becomes sitting.
     * Above [intoSujoodAboveMeters] from sitting, it's the move into the next
     * sujood: a fresh sujood run starts, confirmed by the usual sustained hold.
     * Moves in between, and moves with no sajda in progress (going down to the
     * floor, into ruku), change nothing.
     */
    fun onMove(
        atNanos: Long,
        verticalMeters: Double,
    ): List<PrayerEvent> {
        val events = mutableListOf<PrayerEvent>()
        when {
            verticalMeters < descentBelowMeters -> onDescent(atNanos)
            verticalMeters < satUpBelowMeters -> onSitUp(atNanos, events)
            verticalMeters > standUpAboveMeters && satUpAfterFirstSajda && sajdasInCurrentPair == 1 -> {
                // Sat up after the first sajda, then stood: the second sajda happened unseen
                // (a rakaa can't skip it). It's credited now.
                nextRunAlreadyCounted = false
                sitting = false
                confirmSajda(atNanos, events)
                endSujoodRun(atNanos)
            }
            // Only the sitting between a pair's sajdas leads into sujood; after a
            // completed pair the sitting is a tashahhud, and what follows is standing.
            verticalMeters > intoSujoodAboveMeters && sitting && sajdasInCurrentPair == 1 -> {
                nextRunAlreadyCounted = false
                sitting = false
                enteredSecondSujood = true
                lastConfirmedSajdaEndNanos = null // a new sujood, not a flicker of the last one
                sujoodRunStartNanos = atNanos
                sujoodRunConfirmed = false
                lastSujoodSampleNanos = atNanos
            }
        }
        return events
    }

    /**
     * No staleness/expiry check of its own, deliberately: [handleOther] is the *sole*
     * authority on when a run has gone stale (killing it via [endSujoodRun] once
     * [sujoodFlickerToleranceNanos] is exceeded). Every window is classified as exactly
     * one of `SUJOOD`/`OTHER`/`RUKU_LIKE`, so between any two `SUJOOD` windows every
     * intervening window already passed through [handleOther] or [handleRukuLike] — if
     * [sujoodRunStartNanos] is still non-null here, the run is guaranteed still fresh.
     * (An earlier version re-checked staleness here too, against [lastSujoodSampleNanos]
     * — redundant, and actively wrong: [lastSujoodSampleNanos] only advances on real
     * `SUJOOD` samples, so a *tolerated* `OTHER` window in between made this second
     * check see a gap [handleOther] had already correctly decided to forgive, forcing a
     * false reset mid-hold. A real live capture caught this producing a false rakaa —
     * see [PrayerStateMachineTest]'s dedicated regression case.)
     */
    private fun handleSujood(
        now: Long,
        events: MutableList<PrayerEvent>,
    ) {
        if (sitting) {
            lastSittingSujoodNanos = now
            return
        }
        if (sujoodRunStartNanos == null) {
            val gapSinceLastSajda = lastConfirmedSajdaEndNanos?.let { now - it }
            sujoodRunStartNanos = now
            sujoodRunConfirmed =
                nextRunAlreadyCounted ||
                (gapSinceLastSajda != null && gapSinceLastSajda < jalsaGapNanos)
            nextRunAlreadyCounted = false
        }
        lastSujoodSampleNanos = now
        maybeConfirm(now, events)
    }

    /**
     * `OTHER` is *usually* ambiguous ("no confident posture"), not a decisive signal that the
     * person really stood up — tolerated for up to [sujoodFlickerToleranceNanos] since the
     * last real `SUJOOD` sample before the run is actually ended, unlike [handleRukuLike].
     * Deliberately does *not* call [maybeConfirm] here, even while tolerated: confirmation
     * still strictly requires an actual `SUJOOD`-classified window, matching the original
     * design contract — this only buys the run continuity across one ambiguous window, not a
     * second way to confirm. (An earlier version also confirmed from here; it re-paired a real
     * trailing post-prayer sajda one window early on some golden traces and missed it on
     * others — the exact-window a confirmation lands on turns out to matter for those
     * already-fragile, hand-verified trailing-sajda cases, so this stays conservative.)
     *
     * m7-09: [confidence] can also make this call *not* ambiguous. [CalibrationMatcher]
     * reports a real, meaningful confidence — the winning negative example's own similarity —
     * whenever a jalsa or lean comparison beats sujood (`>= CalibrationMatcher.MATCH_THRESHOLD`,
     * 0.85), not just 0.0 or "whatever was closest but still lost." A real field incident
     * (2026-08-22, two real Fajr prayers, missed second sajdas both times) showed this happen
     * for real: a live jalsa pause between two sajdas of a rakaa produced exactly one `OTHER`
     * window with confidence 0.983 sandwiched between confidently-`SUJOOD` windows on either
     * side. At [sujoodFlickerToleranceNanos]'s ~0.5s live window cadence, one window is well
     * within tolerance, so the two real sajdas silently merged into a single held run and only
     * one ever confirmed.
     *
     * [decisiveOtherConfidence] is *not* the same as `MATCH_THRESHOLD`, deliberately —
     * see its own doc comment for why 0.85 alone was tried first and found genuinely unsafe
     * by a real golden-trace regression (single-window sensor noise, mid-genuine-hold, can
     * also clear 0.85). A window clearing this higher bar ends the run immediately, no
     * tolerance, the same as `RUKU_LIKE` already does; a window that doesn't still gets the
     * ordinary duration-based tolerance above, unchanged.
     *
     * Known limitation, not glossed over: this only helps when the classifier's confidence
     * *does* clear [decisiveOtherConfidence] at least once during the live transition. The
     * same field incident's second Fajr attempt had a merged run where the intervening jalsa
     * never produced a single confidently-jalsa-classified window at all (every `OTHER` sample
     * stayed ambiguous, well under the bar) — durably closing *that* case needs the transition
     * itself to be more separable, which is `m7-09`'s still-open re-scope-the-wizard's-jalsa-
     * capture candidate, not a state-machine timing fix.
     */
    private fun handleOther(
        now: Long,
        confidence: Double,
    ) {
        if (sitting) {
            val since = lastSittingSujoodNanos ?: now
            if (confidence >= decisiveOtherConfidence || now - since >= sujoodFlickerToleranceNanos) sitting = false
            return
        }
        val runStart = sujoodRunStartNanos ?: return
        val lastRealSample = lastSujoodSampleNanos ?: runStart
        val isDecisive = confidence >= decisiveOtherConfidence
        if (isDecisive || now - lastRealSample >= sujoodFlickerToleranceNanos) {
            endSujoodRun(lastRealSample)
        }
    }

    /**
     * A genuine, decisive alternate posture — always ends an in-progress run immediately, no
     * tolerance.
     *
     * Deliberately does NOT touch [sajdasInCurrentPair] (m7-10). m7-09 added a reset here,
     * reasoning that a real ruku can only legitimately precede *both* of a rakaa's sajdas, so
     * one arriving mid-pair proves the pairing stale. The logic was sound; the premise wasn't:
     * the first real on-device test (2026-08-23) showed the wrist genuinely dwelling at the
     * captured ruku orientation — still, 0.97–0.99 similarity, 3–4 consecutive windows —
     * during the ordinary rise-and-resettle *between* a rakaa's own two sajdas, and the reset
     * turned that into a lost rakaa (`rakaa=0` for a real, completed 2-rakaat prayer). A
     * duration filter can't save it either: measured real rukus ran 4–5 windows vs. the
     * spurious bursts' 3–4 — overlapping. A single-window `RUKU_LIKE` label is not reliable
     * enough to carry irreversible pair-state consequences; see `m7-10`'s story for the full
     * evidence, including the direct A/B across builds, before re-adding anything here.
     */
    private fun handleRukuLike(now: Long) {
        sitting = false
        nextRunAlreadyCounted = false
        enteredSecondSujood = false
        if (sujoodRunStartNanos != null) {
            endSujoodRun(now)
        }
    }

    private fun maybeConfirm(
        now: Long,
        events: MutableList<PrayerEvent>,
    ) {
        val runStart = sujoodRunStartNanos ?: return
        if (!sujoodRunConfirmed && now - runStart >= sustainedSujoodNanos) {
            confirmSajda(now, events)
        }
    }

    private fun confirmSajda(
        now: Long,
        events: MutableList<PrayerEvent>,
    ) {
        sujoodRunConfirmed = true
        lastSajdaNanos = now
        lastConfirmedSajdaNanos = now
        satUpAfterFirstSajda = false
        enteredSecondSujood = false
        sajdasInCurrentPair += 1
        events += PrayerEvent.SajdaDetected(ordinalInRakaa = sajdasInCurrentPair)

        if (sajdasInCurrentPair >= 2) {
            rakaaCount += 1
            sajdasInCurrentPair = 0
            events += PrayerEvent.RakaaCompleted(rakaaCount)

            val expected = prayerType.expectedRakaat
            if (!prayerCompleted && expected != null && rakaaCount >= expected) {
                prayerCompleted = true
                events += PrayerEvent.PrayerCompleted(rakaaCount)
            }
        }
    }

    /**
     * Going down to the floor. A sajda counted just before it was counted
     * mid-descent (the wrist passes a sujood-like angle): don't count the
     * sujood it lands in again. Only when that early run has already ended:
     * extending this to a run still in progress (so a later break in it
     * couldn't count twice) removed real sajdas too, and cost far more
     * correct rakaat than the extras it saved (m7-15 held-out check).
     */
    private fun onDescent(atNanos: Long) {
        val sinceSajda = lastConfirmedSajdaNanos?.let { atNanos - it }
        if (sinceSajda != null && sinceSajda <= descentAfterSajdaNanos && !sujoodRunConfirmed) {
            nextRunAlreadyCounted = true
        }
    }

    private fun onSitUp(
        atNanos: Long,
        events: MutableList<PrayerEvent>,
    ) {
        // Out of a second sujood the classifier never held long enough: credit it as it ends.
        val creditUnseen = enteredSecondSujood && !sujoodRunConfirmed
        if (!creditUnseen && !sujoodRunConfirmed) return
        if (creditUnseen) confirmSajda(atNanos, events)
        nextRunAlreadyCounted = false
        satUpAfterFirstSajda = sajdasInCurrentPair == 1
        endSujoodRun(atNanos)
        sitting = true
        lastSittingSujoodNanos = atNanos
    }

    private fun endSujoodRun(endNanos: Long) {
        if (sujoodRunConfirmed) {
            lastConfirmedSajdaEndNanos = endNanos
        }
        sujoodRunStartNanos = null
        sujoodRunConfirmed = false
        lastSujoodSampleNanos = null
    }

    companion object {
        const val DEFAULT_SUSTAINED_SUJOOD_NANOS = 800_000_000L
        const val DEFAULT_JALSA_GAP_NANOS = 500_000_000L
        const val DEFAULT_INACTIVITY_TIMEOUT_NANOS = 5 * 60 * 1_000_000_000L

        // Bridges exactly one flickered window at the real ~0.5s live window cadence
        // (observed jitter up to ~530ms) without also bridging two consecutive
        // non-SUJOOD windows (~1000ms+), which is much more likely a real stand-up.
        const val DEFAULT_SUJOOD_FLICKER_TOLERANCE_NANOS = 700_000_000L

        // m7-09: NOT CalibrationMatcher.MATCH_THRESHOLD (0.85) -- an earlier version of this
        // constant reused that value directly and a real golden-trace sweep caught it as a
        // real regression before it shipped: a single window of pure sensor jitter, mid-hold
        // in an otherwise genuine, continuous, correctly-classified sajda (20260815_173044_860
        // @ t=164.0s), read as OTHER with confidence 0.9643 -- comfortably clearing 0.85, but
        // not a real jalsa transition at all, just noise. Treating it as decisive wrongly
        // split one real sajda into two and corrupted that rakaa's pairing -- a genuine
        // regression the golden suite exists to catch, and did.
        //
        // Re-derived properly, matching m7-03's own methodology: scanned all 12 golden traces
        // for every isolated single-window OTHER classification sandwiched between two
        // SUJOOD windows (SUJOOD -> OTHER -> SUJOOD) -- the exact shape a single-window
        // "decisive OTHER" rule reacts to, whether it's real or noise. Across all 12 traces,
        // exactly one such blip has non-zero confidence at all: the 0.9643 case above; every
        // other one reads confidence 0.0 (the plain "actively moving" variance gate, nowhere
        // near decisive). That ceiling sits well below the real field incident's own value
        // (0.983, `m7-01`'s cited 2026-08-22 field evidence) -- a real, if thin, separating
        // margin. 0.97 sits with real headroom above the proven noise ceiling (0.9643) while
        // still comfortably catching the one real signal on record (0.983).
        //
        // Same footing as every other tunable in this file: derived from real data, but from
        // a single real true-positive example and a single real false-positive example --
        // nowhere near the diversity `m1-03`'s outstanding work would give this. Revisit
        // against more real field data as it accumulates, not treated as final.
        const val DEFAULT_DECISIVE_OTHER_CONFIDENCE = 0.97

        /**
         * m7-15: move signatures, from m7-14's 14 sajda pairs
         * (into the sitting −2 to −18 cm, into sujood +15 to +23).
         */
        const val DEFAULT_SAT_UP_BELOW_METERS = 0.05
        const val DEFAULT_INTO_SUJOOD_ABOVE_METERS = 0.12

        /** m7-15: standing up from the floor measures +71 to +89 cm in m7-14's prayers. */
        const val DEFAULT_STAND_UP_ABOVE_METERS = 0.45

        /** m7-15: going down to the floor measures −50 to −69 cm; a sit-up only −2 to −18. */
        const val DEFAULT_DESCENT_BELOW_METERS = -0.30
        const val DEFAULT_DESCENT_AFTER_SAJDA_NANOS = 3_000_000_000L
    }
}
