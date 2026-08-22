package com.rakaa.wear.detection

/**
 * PostureClassifier v1 (PLAN.md A4): cosine similarity to the user's recorded
 * sujood centroid, gated by a stillness check, with ruku, jalsa, and lean as
 * negative examples — a window that's more ruku-like, jalsa-like, or
 * lean-like than sujood-like is never classified as sujood, even if it
 * happens to clear the sujood threshold too.
 *
 * The jalsa negative example exists because jalsa's wrist orientation sits
 * close enough to sujood's (for at least this wrist/strap) that some jalsa
 * windows clear the sujood match threshold on their own — without it, that
 * flickers `SUJOOD` on and off mid-jalsa and corrupts `PrayerStateMachine`'s
 * pairing. Found and fixed during `m2-05`'s investigation; see m2-03's story
 * notes for the real-trace evidence and validation numbers.
 *
 * The lean negative example exists for the same reason, against a different
 * posture: leaning forward while rising from the middle tashahhud briefly
 * clears the sujood threshold too (it's a transition between sitting and
 * standing, not jalsa or ruku), and — when the lean happens to hold just
 * past the sustained-sujood threshold — gets confirmed as a false sajda,
 * inflating the session's sajda count by one without affecting the rakaa
 * count (see `PrayerStateMachine`'s pairing logic for why). Found from real
 * user-reported "9 sajdas instead of 8" traces; see m2-03's story notes for
 * the evidence and validation numbers.
 *
 * [CalibrationProfile.leanCentroid] is nullable (m7-02): a user-calibrated profile
 * may not have one (the wizard can't elicit a transitional lean the way it elicits a
 * held posture). When absent, the lean check is simply skipped — a real, accepted
 * residual gap for calibrated users, not a crash or a silent fallback to another
 * session's lean vector (which `m7-01`'s addendum found causes worse problems than
 * having none, on a device where watch fit can drift between wearings).
 *
 * Sujood confirmation also requires a minimum margin (m7-03, [MATCH_MARGIN]) over
 * whichever negative example is closest — not just a nominal lead. A captured profile
 * can make that lead razor-thin (see [MATCH_MARGIN]'s own doc comment for the real
 * field incident this closes), and ordinary sensor jitter can flip which side of a
 * near-tie a live window lands on window-to-window; the margin makes that flip
 * consistently land on the safe side instead of a coin toss.
 *
 * Thresholds are calibrated against real trace data (see m2-03's story notes for
 * the actual cross-trace similarity numbers that justified them), but from a
 * single person, one wrist, snug strap — known not to generalize yet. Re-tuning
 * against a diverse dataset is `m1-03`'s outstanding work, tracked explicitly
 * rather than assumed away.
 */
class CalibrationMatcher(
    private val profile: CalibrationProfile,
) : PostureClassifier {
    override fun classify(features: WindowFeatures): PostureClassification {
        if (features.variance >= profile.stillnessVarianceThreshold) {
            // Actively moving/transitioning — not a held posture at all.
            return PostureClassification(Posture.OTHER, confidence = 0.0)
        }
        return classify(similaritiesFor(features.meanGravity))
    }

    /** The window's cosine similarity to every reference centroid the profile has. */
    private fun similaritiesFor(gravity: GravityVector) =
        Similarities(
            sujood = cosineSimilarity(gravity, profile.sujoodCentroid),
            ruku = cosineSimilarity(gravity, profile.rukuCentroid),
            jalsa = cosineSimilarity(gravity, profile.jalsaCentroid),
            lean = profile.leanCentroid?.let { cosineSimilarity(gravity, it) },
        )

    /**
     * The actual classification decision, split out from [classify] purely to keep both
     * this and the moving-window early-out under detekt's cyclomatic-complexity limit —
     * behaves exactly as if inlined there.
     */
    private fun classify(sim: Similarities): PostureClassification {
        val rukuDominates = sim.ruku >= sim.sujood && sim.ruku >= sim.jalsa
        val jalsaDominatesSujood = sim.jalsa >= sim.sujood
        val leanDominatesSujood = sim.lean != null && sim.lean >= sim.sujood
        // m7-03: not just "sujood is nominally ahead" (margin >= 0, the dominance checks
        // above already require that much) -- ahead by a real, defined margin. A window
        // sitting a hair on the sujood side of a near-tied negative example is exactly
        // as untrustworthy as one a hair on the other side; ordinary sensor jitter can
        // flip which side it lands on window-to-window (see MATCH_MARGIN's own doc
        // comment for the confirmed field incident this closes).
        val sujoodMarginSatisfied = sim.sujood - sim.bestNegative >= MATCH_MARGIN

        return when {
            sim.ruku >= MATCH_THRESHOLD && rukuDominates ->
                PostureClassification(Posture.RUKU_LIKE, confidence = sim.ruku)
            sim.jalsa >= MATCH_THRESHOLD && jalsaDominatesSujood ->
                PostureClassification(Posture.OTHER, confidence = sim.jalsa)
            sim.lean != null && sim.lean >= MATCH_THRESHOLD && leanDominatesSujood ->
                PostureClassification(Posture.OTHER, confidence = sim.lean)
            sim.sujood >= MATCH_THRESHOLD && sujoodMarginSatisfied ->
                PostureClassification(Posture.SUJOOD, confidence = sim.sujood)
            else -> PostureClassification(Posture.OTHER, confidence = sim.best)
        }
    }

    /** [cosineSimilarity] operates on two [Orientation]s; a window's mean gravity is one first. */
    private fun cosineSimilarity(
        gravity: GravityVector,
        orientation: Orientation,
    ): Double = cosineSimilarity(gravity.toOrientation(), orientation)

    /** One window's similarity to every reference centroid a profile might have. */
    private data class Similarities(
        val sujood: Double,
        val ruku: Double,
        val jalsa: Double,
        val lean: Double?,
    ) {
        /** The strongest non-sujood similarity — every negative example's own best case. */
        val bestNegative: Double get() = listOfNotNull(ruku, jalsa, lean).max()

        /** The strongest similarity overall — reported as confidence when nothing matches. */
        val best: Double get() = listOfNotNull(sujood, ruku, jalsa, lean).max()
    }

    companion object {
        const val MATCH_THRESHOLD = 0.85

        /**
         * m7-03: the minimum lead sujood similarity must hold over the best of the
         * ruku/jalsa/lean similarities, on top of [MATCH_THRESHOLD] -- not instead of it.
         *
         * Exists because [MATCH_THRESHOLD] alone only requires sujood to be *nominally*
         * ahead (the dominance checks above already reject a tie), and a real captured
         * profile can make that lead razor-thin: the confirmed 2026-08-19 field incident
         * (`m7-01`'s notes) had a captured "sujood" centroid reading 0.9958 against the
         * default `jalsaCentroid` vs. only 0.9150 against the real sujood centroid it
         * should have matched -- a lead so thin that ordinary sensor jitter could (and
         * did) flip which side a live window landed on window-to-window, producing both
         * a confirmed double-count (a real jalsa hold flickering into `SUJOOD`) and a
         * confirmed drop (a real sujood window losing to the jalsa negative) on the same
         * day. `m7-01`/`m7-02` close the capture-time and stale-reference-frame causes of
         * that specific incident; this margin is the runtime backstop for the same class
         * of failure in general -- a thin margin surviving capture-time gating (or
         * reappearing later as fit drifts, per `m7-08`) still can't produce a flicker.
         *
         * Value derived from a real sweep against the 12-trace golden set (`m2-05`), not
         * guessed: the tightest true-positive margin among windows the *existing*
         * (margin-less) matcher already correctly classifies `SUJOOD` is ~0.00087, and
         * every margin up to 0.009 still reproduces all 12 traces' exact golden event
         * sequences with 0 false rakaat -- 0.01 is the first value that breaks one (Asr
         * trace 2, `20260815_173044_860`, which already carries a documented thin-margin
         * flicker history of its own). `0.005` sits with real headroom under that ceiling
         * while still requiring a materially non-trivial lead, not a token one.
         *
         * Same footing as [MATCH_THRESHOLD] and [CalibrationProfile.stillnessVarianceThreshold]:
         * calibrated against a single person, one wrist, both strap fits available so far
         * (`m2-03`'s own caveat) -- not treated as final. Re-tuning against a diverse
         * dataset is still `m1-03`'s outstanding work.
         */
        const val MATCH_MARGIN = 0.005
    }
}
