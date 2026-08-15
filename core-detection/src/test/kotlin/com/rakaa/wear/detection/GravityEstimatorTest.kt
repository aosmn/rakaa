package com.rakaa.wear.detection

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class GravityEstimatorTest {
    private val estimator = GravityEstimator()

    @Test
    fun `converges to a normalized static orientation held flat`() =
        runTest {
            val samples = constantSamples(x = 0f, y = 0f, z = 9.8f, count = 100)

            val result = estimator.estimate(samples.asFlow()).last()

            assertVectorCloseTo(result, 0.0, 0.0, 1.0)
        }

    @Test
    fun `converges to a normalized static orientation held on its side`() =
        runTest {
            // Proves the filter tracks whatever direction it's given, not a hardcoded axis.
            val samples = constantSamples(x = 9.8f, y = 0f, z = 0f, count = 100)

            val result = estimator.estimate(samples.asFlow()).last()

            assertVectorCloseTo(result, 1.0, 0.0, 0.0)
        }

    @Test
    fun `filtered output has far less variance than the noisy raw input`() =
        runTest {
            val random = Random(seed = 42)
            val noisy =
                constantSamples(x = 0f, y = 0f, z = 9.8f, count = 200).map { sample ->
                    sample.copy(
                        x = sample.x + random.nextFloat() * 4f - 2f,
                        y = sample.y + random.nextFloat() * 4f - 2f,
                        z = sample.z + random.nextFloat() * 4f - 2f,
                    )
                }

            val filtered = estimator.estimate(noisy.asFlow()).toList()

            // Settled portion only — the filter needs a few time constants to catch up.
            val settled = filtered.drop(filtered.size / 2)
            val meanX = settled.map { it.x }.average()
            val varianceX = settled.map { (it.x - meanX) * (it.x - meanX) }.average()

            assertTrue("filtered x variance ($varianceX) should be small", varianceX < 0.01)
            assertVectorCloseTo(settled.last(), 0.0, 0.0, 1.0, tolerance = 0.15)
        }

    @Test
    fun `a large time gap lets the filter jump close to the new orientation immediately`() =
        runTest {
            val flat = constantSamples(x = 0f, y = 0f, z = 9.8f, count = 50)
            val sixtySecondGapNanos = 60_000_000_000L
            val onSideAfterGap = AccelSample(flat.last().timestampNanos + sixtySecondGapNanos, 9.8f, 0f, 0f)
            val samples = flat + onSideAfterGap

            val result = estimator.estimate(samples.asFlow()).last()

            // 60s gap vs a 0.3s time constant: alpha ~= 0.005, so the old state's
            // contribution is small enough that the default tight tolerance holds
            // (verified by hand: old-state residual works out to ~0.005 on z).
            assertVectorCloseTo(result, 1.0, 0.0, 0.0)
        }

    @Test
    fun `all-zero samples normalize to the zero vector instead of dividing by zero`() =
        runTest {
            val samples = constantSamples(x = 0f, y = 0f, z = 0f, count = 5)

            val result = estimator.estimate(samples.asFlow()).last()

            assertEquals(0.0, result.x, 0.0)
            assertEquals(0.0, result.y, 0.0)
            assertEquals(0.0, result.z, 0.0)
        }

    private fun constantSamples(
        x: Float,
        y: Float,
        z: Float,
        count: Int,
    ): List<AccelSample> =
        (0 until count).map { i ->
            AccelSample(i * SAMPLE_PERIOD_NANOS, x, y, z)
        }

    private fun assertVectorCloseTo(
        vector: GravityVector,
        x: Double,
        y: Double,
        z: Double,
        tolerance: Double = 0.02,
    ) {
        assertTrue("x=${vector.x} not close to $x", abs(vector.x - x) < tolerance)
        assertTrue("y=${vector.y} not close to $y", abs(vector.y - y) < tolerance)
        assertTrue("z=${vector.z} not close to $z", abs(vector.z - z) < tolerance)
    }

    private companion object {
        const val SAMPLE_PERIOD_NANOS = 20_000_000L // 50 Hz
    }
}
