package com.rakaa.wear.detection

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [cosineSimilarity] is the one dot-product primitive both [CalibrationMatcher]
 * (live window vs. profile centroid) and the onboarding wizard's capture-quality
 * gate (m7-01, `CalibrationWizardViewModel`) reduce to — covered directly here
 * since it's no longer private to either caller. Deliberately a plain dot
 * product, not divided by magnitudes: every real caller's inputs are already
 * unit-ish (normalized gravity vectors / centroids averaged from them), and
 * [CalibrationMatcher]'s `MATCH_THRESHOLD` was tuned against this exact
 * unnormalized math (see `m2-03`'s story notes) — normalizing here would
 * silently shift every existing threshold.
 */
class CosineSimilarityTest {
    @Test
    fun `identical unit directions have similarity 1`() {
        // Must be a genuine unit vector: cosineSimilarity is a plain dot product (see the
        // class doc comment on why), so a non-unit input's "self-similarity" isn't 1 -- that's
        // expected, not a bug, and exactly why this case deliberately picks a unit vector.
        val a = Orientation(1.0, 0.0, 0.0)

        assertEquals(1.0, cosineSimilarity(a, a), 1e-9)
    }

    @Test
    fun `orthogonal unit directions have similarity 0`() {
        val a = Orientation(1.0, 0.0, 0.0)
        val b = Orientation(0.0, 1.0, 0.0)

        assertEquals(0.0, cosineSimilarity(a, b), 1e-9)
    }

    @Test
    fun `opposite unit directions have similarity -1`() {
        val a = Orientation(1.0, 0.0, 0.0)
        val b = Orientation(-1.0, 0.0, 0.0)

        assertEquals(-1.0, cosineSimilarity(a, b), 1e-9)
    }

    @Test
    fun `matches the known jalsa-blend value CalibrationMatcherTest already relies on`() {
        // Same 40%/60% sujood/jalsa blend and local jalsa centroid as CalibrationMatcherTest's
        // own jalsa-negative-example case -- a real regression guard that this extraction didn't
        // change the math, not just a fresh assertion. Both inputs are deliberately non-unit
        // (real windowed mean-gravity vectors and hand-built test centroids aren't normalized
        // either), so the raw dot product below (0.97942, hand-verified) isn't the same as the
        // true normalized cosine similarity -- that's consistent with the plain-dot-product
        // contract, not a discrepancy.
        val blend = Orientation(0.6433, -0.4761, 0.5996)
        val jalsa = Orientation(0.5, -0.5, 0.7)

        assertEquals(0.97942, cosineSimilarity(blend, jalsa), 1e-5)
    }
}
