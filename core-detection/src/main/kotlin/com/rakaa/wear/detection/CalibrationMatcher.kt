package com.rakaa.wear.detection

/**
 * PostureClassifier v1 (PLAN.md A4): cosine similarity to the user's recorded
 * sujood centroid, gated by a stillness check, with ruku as a negative example —
 * a window that's more ruku-like than sujood-like is never classified as sujood,
 * even if it happens to clear the sujood threshold too.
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

        return when {
            rukuSimilarity >= MATCH_THRESHOLD && rukuSimilarity >= sujoodSimilarity ->
                PostureClassification(Posture.RUKU_LIKE, confidence = rukuSimilarity)
            sujoodSimilarity >= MATCH_THRESHOLD ->
                PostureClassification(Posture.SUJOOD, confidence = sujoodSimilarity)
            else ->
                PostureClassification(Posture.OTHER, confidence = maxOf(sujoodSimilarity, rukuSimilarity))
        }
    }

    private fun cosineSimilarity(
        gravity: GravityVector,
        orientation: Orientation,
    ): Double = gravity.x * orientation.x + gravity.y * orientation.y + gravity.z * orientation.z

    companion object {
        const val MATCH_THRESHOLD = 0.85
    }
}
