package com.rakaa.wear.detection

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random

class CalibrationCaptureTest {
    @Test
    fun `captures a centroid close to a held-still orientation`() =
        runTest {
            val samples = constantSamples(x = 9.8f, y = 0f, z = 0f, count = 500) // held on its side

            val sample = captureCalibrationSample(samples.asFlow())

            assertVectorCloseTo(sample.centroid, 1.0, 0.0, 0.0)
        }

    @Test
    fun `a transient orientation right at the start is not reflected in the captured centroid`() =
        runTest {
            // A brief (~0.1s) different orientation right at the very start -- standing
            // in for the moment the wrist is still moving into position when capture
            // technically begins -- followed by a long, cleanly held real orientation.
            // With the default ~2s warmup, both the transient itself and the filter's
            // own convergence time are well clear of the captured windows.
            val duringTransient = constantSamples(x = 0f, y = 0f, z = 9.8f, count = 5) // flat, ~0.1s
            val duringHold = offsetSamples(duringTransient.size, x = 9.8f, y = 0f, z = 0f, count = 495) // on its side

            val sample = captureCalibrationSample((duringTransient + duringHold).asFlow())

            assertVectorCloseTo(sample.centroid, 1.0, 0.0, 0.0)
        }

    @Test
    fun `a noisy hold produces a higher quality-check variance than a clean one`() =
        runTest {
            val random = Random(seed = 7)
            val clean = constantSamples(x = 0f, y = 0f, z = 9.8f, count = 500)
            val noisy =
                clean.map { sample ->
                    sample.copy(
                        x = sample.x + random.nextFloat() * 6f - 3f,
                        y = sample.y + random.nextFloat() * 6f - 3f,
                        z = sample.z + random.nextFloat() * 6f - 3f,
                    )
                }

            val cleanSample = captureCalibrationSample(clean.asFlow())
            val noisySample = captureCalibrationSample(noisy.asFlow())

            assertTrue(
                "noisy variance (${noisySample.variance}) should exceed clean variance (${cleanSample.variance})",
                noisySample.variance > cleanSample.variance,
            )
        }

    @Test
    fun `warmupWindowCount is actually honored, not just accepted and ignored`() =
        runTest {
            // Exactly 2 complete windows -- WindowFeatureExtractor only emits a window once a
            // sample arrives *past* its boundary, so one extra sample past the 1.0s mark is
            // what actually guarantees the second window is emitted at all.
            val samples = constantSamples(x = 0f, y = 0f, z = 9.8f, count = 51)

            // 1 dropped, 1 left to capture -- succeeds.
            captureCalibrationSample(samples.asFlow(), warmupWindowCount = 1, captureWindowCount = 1)

            // Dropping more windows than exist leaves nothing to average.
            var threwOnEmptyResult = false
            try {
                captureCalibrationSample(samples.asFlow(), warmupWindowCount = 3, captureWindowCount = 1)
            } catch (expected: IllegalArgumentException) {
                threwOnEmptyResult = true
            }
            assertTrue("dropping more windows than exist should leave nothing to average", threwOnEmptyResult)
        }

    @Test
    fun `summarizing an empty window list is rejected rather than silently averaging nothing`() {
        assertThrows(IllegalArgumentException::class.java) {
            summarizeCalibrationWindows(emptyList())
        }
    }

    private fun constantSamples(
        x: Float,
        y: Float,
        z: Float,
        count: Int,
    ): List<AccelSample> = offsetSamples(startIndex = 0, x = x, y = y, z = z, count = count)

    /**
     * Same as [constantSamples], but timestamps continue from [startIndex] --
     * for concatenating held postures back to back.
     */
    private fun offsetSamples(
        startIndex: Int,
        x: Float,
        y: Float,
        z: Float,
        count: Int,
    ): List<AccelSample> =
        (0 until count).map { i ->
            AccelSample((startIndex + i) * SAMPLE_PERIOD_NANOS, x, y, z)
        }

    private fun assertVectorCloseTo(
        orientation: Orientation,
        x: Double,
        y: Double,
        z: Double,
        tolerance: Double = 0.02,
    ) {
        assertTrue("x=${orientation.x} not close to $x", abs(orientation.x - x) < tolerance)
        assertTrue("y=${orientation.y} not close to $y", abs(orientation.y - y) < tolerance)
        assertTrue("z=${orientation.z} not close to $z", abs(orientation.z - z) < tolerance)
    }

    private companion object {
        const val SAMPLE_PERIOD_NANOS = 20_000_000L // 50 Hz
    }
}
