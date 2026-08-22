package com.rakaa.wear.detection

import org.junit.Assert.assertEquals
import org.junit.Test

class CalibrationMatcherTest {
    private val profile =
        CalibrationProfile(
            sujoodCentroid = Orientation(0.8, -0.4, 0.4),
            rukuCentroid = Orientation(0.8, 0.1, -0.6),
            jalsaCentroid = Orientation(0.5, -0.5, 0.7),
            leanCentroid = Orientation(0.9, -0.3, -0.1),
            stillnessVarianceThreshold = 0.01,
        )
    private val matcher = CalibrationMatcher(profile)

    @Test
    fun `a still window matching the sujood centroid classifies as SUJOOD`() {
        val result = matcher.classify(window(x = 0.8, y = -0.4, z = 0.4, variance = 0.001))

        assertEquals(Posture.SUJOOD, result.posture)
    }

    @Test
    fun `a still window matching the ruku centroid classifies as RUKU_LIKE`() {
        val result = matcher.classify(window(x = 0.8, y = 0.1, z = -0.6, variance = 0.001))

        assertEquals(Posture.RUKU_LIKE, result.posture)
    }

    @Test
    fun `a window matching neither centroid classifies as OTHER even while still`() {
        // Roughly the standing/qiyam direction from real trace data — distinct
        // from both centroids above.
        val result = matcher.classify(window(x = 0.1, y = -0.97, z = -0.25, variance = 0.001))

        assertEquals(Posture.OTHER, result.posture)
    }

    @Test
    fun `an actively moving window classifies as OTHER regardless of orientation match`() {
        // Orientation matches sujood exactly, but variance is at the threshold —
        // a transition, not a held pose, per the stillness gate.
        val result = matcher.classify(window(x = 0.8, y = -0.4, z = 0.4, variance = 0.01))

        assertEquals(Posture.OTHER, result.posture)
    }

    @Test
    fun `ruku is a negative example -- a window closer to ruku than sujood never becomes SUJOOD`() {
        // A 40% sujood / 60% ruku blend of the two (normalized) centroids: has a
        // non-trivial sujood similarity (~0.74, verified by hand), but ruku
        // similarity is higher (~0.89) and clears the match threshold, so ruku
        // wins rather than falling through to a same-priority tie-break.
        val result = matcher.classify(window(x = 0.9643, y = -0.1242, z = -0.2337, variance = 0.001))

        assertEquals(Posture.RUKU_LIKE, result.posture)
    }

    @Test
    fun `jalsa is a negative example -- a window closer to jalsa than sujood never becomes SUJOOD`() {
        // A 40% sujood / 60% jalsa blend of the two (normalized) centroids: sim_sujood
        // (~0.964, verified by hand) and sim_jalsa (~0.984) both clear MATCH_THRESHOLD,
        // but jalsa's is higher, so this must fall through to OTHER rather than SUJOOD --
        // exactly the real-world flicker (m2-05's investigation) this guard exists for.
        val result = matcher.classify(window(x = 0.6433, y = -0.4761, z = 0.5996, variance = 0.001))

        assertEquals(Posture.OTHER, result.posture)
    }

    @Test
    fun `lean is a negative example -- a window closer to lean than sujood never becomes SUJOOD`() {
        // A 30% sujood / 70% lean blend of the two (normalized) centroids: sim_sujood
        // (~0.881, verified by hand) clears MATCH_THRESHOLD, but sim_lean (~0.913) is
        // higher, so this must fall through to OTHER rather than SUJOOD -- exactly the
        // real-world "leaning forward to rise from the middle tashahhud" false sajda
        // this guard exists for (see m2-03's story notes).
        val result = matcher.classify(window(x = 0.9054, y = -0.3426, z = 0.0491, variance = 0.001))

        assertEquals(Posture.OTHER, result.posture)
    }

    @Test
    fun `without a lean centroid, the same lean-shaped window is no longer blocked -- the accepted m7-02 gap`() {
        // Same profile and window as the previous test, but leanCentroid absent (a real
        // calibrated-user profile shape per m7-02: the wizard never elicits a lean
        // capture). Documents, executably, the exact residual regression this leaves --
        // a real tashahhud-lean false sajda is no longer caught for calibrated users --
        // rather than leaving it as a claim in a doc comment nobody re-verifies.
        val profileWithoutLean = profile.copy(leanCentroid = null)
        val matcherWithoutLean = CalibrationMatcher(profileWithoutLean)

        val result = matcherWithoutLean.classify(window(x = 0.9054, y = -0.3426, z = 0.0491, variance = 0.001))

        assertEquals(Posture.SUJOOD, result.posture)
    }

    private fun window(
        x: Double,
        y: Double,
        z: Double,
        variance: Double,
    ): WindowFeatures =
        WindowFeatures(
            windowStartNanos = 0L,
            windowEndNanos = 500_000_000L,
            meanGravity = GravityVector(0L, x, y, z),
            variance = variance,
        )
}
