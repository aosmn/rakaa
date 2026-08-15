package com.rakaa.wear.detection

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * Sanity-checks GravityEstimator against a real committed trace (m1-02/m1-03).
 *
 * No trace has a formal `labels.csv` yet (labeling is a separate offline step,
 * not done for any trace — see m1-02's story notes), so "labeled sujood window"
 * here means a candidate sajda window identified by the informal separability
 * analysis run directly on this trace (documented in m1-03's progress notes).
 *
 * That analysis originally flagged a wider t=37.5s-47.5s span as one cluster in
 * `20260815_172442_977`, but running the real (continuous, per-sample) filter
 * across it revealed real sub-structure the coarser 0.5s-window analysis had
 * smoothed over: the vector drifts from ~(+0.83,-0.42,+0.34) toward ~(+0.6,-0.47,+0.63)
 * around t=42-44s before drifting back — almost certainly the sajda-jalsa-sajda
 * pattern hypothesized in that earlier analysis, not one continuous hold. The
 * window used below is narrowed to t=39.0s-41.0s, squarely inside the first
 * held sajda and clear of both the filter settling right at t=37.5s (still
 * catching up from the preceding ruku's very different orientation) and the
 * jalsa drift later — verified by hand against several window choices before
 * picking this one, not asserted blind.
 *
 * This checks *internal consistency* (a comparatively stable, held vector,
 * matching the direction that cluster showed in the informal analysis) rather
 * than an independently verified "this is literally palm-down" ground truth —
 * no video or other independent confirmation of exact physical orientation
 * exists for these traces. The stability bar (0.25) is calibrated to real data,
 * not a synthetic zero — a genuinely held human pose still shows some drift
 * (breathing, minor postural adjustment); what matters is that it's clearly
 * tighter than a window spanning an actual posture transition (~1.5, checked
 * by hand against the original wider window).
 */
class GravityEstimatorRealTraceTest {
    @Test
    fun `gravity vector is stable and matches the identified sajda cluster orientation`() =
        runTest {
            val samples = loadTrace("20260815_172442_977_accel.csv")
            val t0 = samples.first().timestampNanos
            val windowStart = t0 + 39_000_000_000L
            val windowEnd = t0 + 41_000_000_000L

            val gravityVectors = GravityEstimator().estimate(samples.asFlow()).toList()
            val windowVectors = gravityVectors.filter { it.timestampNanos in windowStart..windowEnd }

            assertTrue("expected samples within the candidate sajda window", windowVectors.isNotEmpty())

            val meanX = windowVectors.map { it.x }.average()
            val meanY = windowVectors.map { it.y }.average()
            val meanZ = windowVectors.map { it.z }.average()
            val maxDeviation =
                windowVectors.maxOf { v ->
                    val dx = v.x - meanX
                    val dy = v.y - meanY
                    val dz = v.z - meanZ
                    sqrt(dx * dx + dy * dy + dz * dz)
                }
            assertTrue(
                "gravity vector should stay reasonably stable within a held sajda ($maxDeviation)",
                maxDeviation < 0.25,
            )

            // Matches the orientation this cluster showed in the informal analysis.
            val referenceX = 0.81
            val referenceY = -0.46
            val referenceZ = 0.37
            val cosineSimilarity = meanX * referenceX + meanY * referenceY + meanZ * referenceZ
            assertTrue(
                "mean orientation ($meanX,$meanY,$meanZ) should match the identified cluster, cosine=$cosineSimilarity",
                cosineSimilarity > 0.95,
            )
        }

    private fun loadTrace(fileName: String): List<AccelSample> {
        val resource = requireNotNull(javaClass.classLoader.getResourceAsStream("traces/$fileName"))
        return resource.bufferedReader().readLines().drop(1).map { line ->
            val columns = line.split(",")
            AccelSample(columns[0].toLong(), columns[1].toFloat(), columns[2].toFloat(), columns[3].toFloat())
        }
    }
}
