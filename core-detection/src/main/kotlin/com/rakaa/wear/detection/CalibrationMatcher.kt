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

        val sujoodSimilarity = cosineSimilarity(features.meanGravity, profile.sujoodCentroid)
        val rukuSimilarity = cosineSimilarity(features.meanGravity, profile.rukuCentroid)
        val jalsaSimilarity = cosineSimilarity(features.meanGravity, profile.jalsaCentroid)
        val leanSimilarity = profile.leanCentroid?.let { cosineSimilarity(features.meanGravity, it) }
        val rukuDominates = rukuSimilarity >= sujoodSimilarity && rukuSimilarity >= jalsaSimilarity
        val jalsaDominatesSujood = jalsaSimilarity >= sujoodSimilarity
        val leanDominatesSujood = leanSimilarity != null && leanSimilarity >= sujoodSimilarity

        return when {
            rukuSimilarity >= MATCH_THRESHOLD && rukuDominates ->
                PostureClassification(Posture.RUKU_LIKE, confidence = rukuSimilarity)
            jalsaSimilarity >= MATCH_THRESHOLD && jalsaDominatesSujood ->
                PostureClassification(Posture.OTHER, confidence = jalsaSimilarity)
            leanSimilarity != null && leanSimilarity >= MATCH_THRESHOLD && leanDominatesSujood ->
                PostureClassification(Posture.OTHER, confidence = leanSimilarity)
            sujoodSimilarity >= MATCH_THRESHOLD ->
                PostureClassification(Posture.SUJOOD, confidence = sujoodSimilarity)
            else -> {
                val similarities = listOfNotNull(sujoodSimilarity, rukuSimilarity, jalsaSimilarity, leanSimilarity)
                PostureClassification(Posture.OTHER, confidence = similarities.max())
            }
        }
    }

    /** [cosineSimilarity] operates on two [Orientation]s; a window's mean gravity is one first. */
    private fun cosineSimilarity(
        gravity: GravityVector,
        orientation: Orientation,
    ): Double = cosineSimilarity(gravity.toOrientation(), orientation)

    companion object {
        const val MATCH_THRESHOLD = 0.85
    }
}
