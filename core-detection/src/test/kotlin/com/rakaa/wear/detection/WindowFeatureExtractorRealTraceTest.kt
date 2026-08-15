package com.rakaa.wear.detection

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Extends GravityEstimatorRealTraceTest's real-trace check through the windowing
 * stage: windows inside the known-held sajda core (t=39.0s-41.0s, already
 * verified stable at the per-sample level) should all show low motion variance,
 * and the sajda-to-jalsa transition region (t=41.0s-43.0s, where
 * GravityEstimatorRealTraceTest found the vector actually drifting) should
 * contain at least one window with meaningfully higher variance.
 *
 * Deliberately max-of-held vs max-of-transition, not min-of-transition: verified
 * by hand (a throwaway script computing the exact same per-window boundaries
 * this class produces) that the transition region's first ~1s is still just the
 * tail of the held sajda (variance ~0.0001-0.002) — the real spike is one
 * specific window at t=42.0s (variance ~0.013), consistent with a transition
 * being a brief event surrounded by stillness on both sides, not a uniformly
 * elevated span. A min-based check across that whole range would incorrectly
 * fail despite the real transition being clearly detectable.
 */
class WindowFeatureExtractorRealTraceTest {
    @Test
    fun `held sajda windows show low variance, one transition window shows meaningfully higher variance`() =
        runTest {
            val samples = loadTrace("20260815_172442_977_accel.csv")
            val t0 = samples.first().timestampNanos
            val gravityVectors = GravityEstimator().estimate(samples.asFlow())
            val windows = WindowFeatureExtractor().extract(gravityVectors).toList()

            val heldSajdaWindows =
                windows.filter { it.windowStartNanos in (t0 + 39_000_000_000L) until (t0 + 41_000_000_000L) }
            val transitionWindows =
                windows.filter { it.windowStartNanos in (t0 + 41_000_000_000L) until (t0 + 43_000_000_000L) }

            assertTrue("expected windows inside the held sajda range", heldSajdaWindows.isNotEmpty())
            assertTrue("expected windows inside the transition range", transitionWindows.isNotEmpty())

            val maxHeldVariance = heldSajdaWindows.maxOf { it.variance }
            val maxTransitionVariance = transitionWindows.maxOf { it.variance }

            assertTrue(
                "every held sajda window should have low variance (max=$maxHeldVariance)",
                maxHeldVariance < 0.005,
            )
            assertTrue(
                "at least one transition window should show meaningfully higher variance (max=$maxTransitionVariance)",
                maxTransitionVariance > 0.008,
            )
        }
}
