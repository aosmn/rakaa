package com.rakaa.wear.detection

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowFeatureExtractorTest {
    private val extractor = WindowFeatureExtractor()

    @Test
    fun `a still window produces low variance and a mean matching the constant orientation`() =
        runTest {
            val vectors = constantVectors(x = 0.8, y = -0.4, z = 0.3, count = 25, extraTrailing = 1)

            val windows = extractor.extract(vectors.asFlow()).toList()

            assertEquals(1, windows.size)
            val window = windows.first()
            assertTrue("variance should be ~0 for a constant signal (${window.variance})", window.variance < 1e-9)
            assertEquals(0.8, window.meanGravity.x, 1e-9)
            assertEquals(-0.4, window.meanGravity.y, 1e-9)
            assertEquals(0.3, window.meanGravity.z, 1e-9)
        }

    @Test
    fun `a rapidly alternating window produces high variance`() =
        runTest {
            // Alternates between two very different orientations every sample,
            // 25 samples (0-480ms) so they all land in one window, then a single
            // trailing sample past the 500ms boundary to close it.
            val alternating =
                (0 until 25).map { i ->
                    val timestampNanos = i * SAMPLE_PERIOD_NANOS
                    if (i % 2 == 0) {
                        GravityVector(timestampNanos, 1.0, 0.0, 0.0)
                    } else {
                        GravityVector(timestampNanos, -1.0, 0.0, 0.0)
                    }
                }
            val vectors = alternating + GravityVector(WINDOW_DURATION_NANOS, 1.0, 0.0, 0.0)

            val windows = extractor.extract(vectors.asFlow()).toList()

            assertEquals(1, windows.size)
            assertTrue(
                "variance should be large for alternating orientation (${windows.first().variance})",
                windows.first().variance > 0.5,
            )
        }

    @Test
    fun `emits one window per completed 0_5s bucket, dropping the trailing partial window`() =
        runTest {
            // 2.4s of samples: closes windows [0,0.5) [0.5,1.0) [1.0,1.5) [1.5,2.0),
            // leaving the trailing [2.0,2.4] partial window unclosed and unemitted.
            val vectors = constantVectors(x = 0.0, y = 0.0, z = 1.0, count = 120, extraTrailing = 0)

            val windows = extractor.extract(vectors.asFlow()).toList()

            assertEquals(4, windows.size)
            assertEquals(0L, windows[0].windowStartNanos)
            assertEquals(500_000_000L, windows[0].windowEndNanos)
            assertEquals(1_500_000_000L, windows[3].windowStartNanos)
            assertEquals(2_000_000_000L, windows[3].windowEndNanos)
        }

    @Test
    fun `a large gap between samples skips empty windows instead of emitting them`() =
        runTest {
            val before = constantVectors(x = 0.0, y = 0.0, z = 1.0, count = 25, extraTrailing = 0) // 0-0.5s
            val tenSecondGapNanos = 10_000_000_000L
            val afterGap =
                constantVectors(x = 1.0, y = 0.0, z = 0.0, count = 25, extraTrailing = 1)
                    .map { it.copy(timestampNanos = it.timestampNanos + tenSecondGapNanos) }
            val vectors = before + afterGap

            val windows = extractor.extract(vectors.asFlow()).toList()

            // Only the pre-gap window and the post-gap window close — nothing
            // fabricated for the ~9.5s of silent windows in between.
            assertEquals(2, windows.size)
            assertEquals(1.0, windows[0].meanGravity.z, 1e-9)
            assertEquals(1.0, windows[1].meanGravity.x, 1e-9)
        }

    private fun constantVectors(
        x: Double,
        y: Double,
        z: Double,
        count: Int,
        extraTrailing: Int,
    ): List<GravityVector> =
        (0 until count + extraTrailing).map { i ->
            GravityVector(i * SAMPLE_PERIOD_NANOS, x, y, z)
        }

    private companion object {
        const val SAMPLE_PERIOD_NANOS = 20_000_000L // 50 Hz
        const val WINDOW_DURATION_NANOS = 500_000_000L
    }
}
