package com.rakaa.wear.detection

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A synthetic, real-data-independent proof of [DetectionPipeline]'s own contract
 * (composing all 4 stages end to end from raw samples to prayer events) — a fast,
 * documentation-grade companion to the real-trace proof already provided by every
 * [GoldenTraceTest] case (which now exercises this exact same class in production
 * form, per `PipelineTestSupport.kt`'s `runFullPipeline`).
 *
 * Reuses [CalibrationMatcherTest]'s exact profile and its already-verified
 * "neither centroid" orientation, rather than inventing new unverified constants.
 */
class DetectionPipelineTest {
    private val profile =
        CalibrationProfile(
            sujoodCentroid = Orientation(0.8, -0.4, 0.4),
            rukuCentroid = Orientation(0.8, 0.1, -0.6),
            jalsaCentroid = Orientation(0.5, -0.5, 0.7),
            leanCentroid = Orientation(0.9, -0.3, -0.1),
            stillnessVarianceThreshold = 0.01,
        )

    @Test
    fun `a sustained held sajda, a real gap, then a second sajda produces SajdaDetected x2 then RakaaCompleted`() =
        runTest {
            // t=0-1480ms: held sujood orientation (3 emitted 0.5s windows once
            // settled; the 3rd window's arrival crosses the 0.8s sustained
            // threshold, confirming sajda 1).
            val heldSajda1 = constantSamples(x = 0.8f, y = -0.4f, z = 0.4f, startMs = 0, endMs = 1480)
            // t=1500-2480ms: a clearly different orientation, long enough to
            // clear the 0.5s jalsa gap and end the first sajda's run.
            val standing = constantSamples(x = 0.1f, y = -0.97f, z = -0.25f, startMs = 1500, endMs = 2480)
            // t=2500-4980ms: held sujood again; a fresh run (gap since sajda 1
            // ended is 1.0s, over the 0.5s threshold). The abrupt orientation
            // step means the filter itself needs ~500ms to settle (0.3s time
            // constant), so the run's *classified* start is the first fully
            // settled window at t=3000ms, not t=2500ms; sajda 2 confirms once
            // 0.8s has elapsed from there (the window starting at 4000ms),
            // which also completes rakaa 1.
            val heldSajda2 = constantSamples(x = 0.8f, y = -0.4f, z = 0.4f, startMs = 2500, endMs = 4980)

            val samples = heldSajda1 + standing + heldSajda2
            val pipeline = DetectionPipeline(CalibrationMatcher(profile), PrayerType.OPEN)

            val events = pipeline.process(samples.asFlow()).toList()

            assertEquals(
                listOf(
                    PrayerEvent.SajdaDetected(ordinalInRakaa = 1),
                    PrayerEvent.SajdaDetected(ordinalInRakaa = 2),
                    PrayerEvent.RakaaCompleted(rakaaCount = 1),
                ),
                events,
            )
        }

    @Test
    fun `a custom inactivityTimeoutNanos is actually honored, not just accepted and ignored`() =
        runTest {
            // 2s of "OTHER" (standing) -- WindowFeatureExtractor only emits a window
            // once a sample arrives *past* its boundary, so this needs to comfortably
            // clear 1500ms to guarantee the window crossing the 1s custom timeout (at
            // t=1000ms) actually gets emitted at all. Crosses a 1s custom timeout but
            // is nowhere near PrayerStateMachine's real 5-minute default, so this only
            // fires InactivityTimeout if the custom value actually took effect.
            val standing = constantSamples(x = 0.1f, y = -0.97f, z = -0.25f, startMs = 0, endMs = 2000)
            val pipeline =
                DetectionPipeline(
                    CalibrationMatcher(profile),
                    PrayerType.OPEN,
                    inactivityTimeoutNanos = 1_000_000_000L,
                )

            val events = pipeline.process(standing.asFlow()).toList()

            assertEquals(listOf(PrayerEvent.InactivityTimeout), events)
        }

    @Test
    fun `onWindowClassified is invoked once per window with the classifier's real output`() =
        runTest {
            // Just past one window boundary (0.5s) -- guarantees exactly one window
            // is emitted, keeping the assertion below unambiguous.
            val heldSajda = constantSamples(x = 0.8f, y = -0.4f, z = 0.4f, startMs = 0, endMs = 520)
            val seen = mutableListOf<Pair<Long, PostureClassification>>()
            val pipeline =
                DetectionPipeline(
                    CalibrationMatcher(profile),
                    PrayerType.OPEN,
                    onWindowClassified = { windowStartNanos, classification ->
                        seen += windowStartNanos to classification
                    },
                )

            pipeline.process(heldSajda.asFlow()).toList()

            assertEquals(1, seen.size)
            assertEquals(0L, seen.single().first)
            assertEquals(Posture.SUJOOD, seen.single().second.posture)
        }

    /**
     * One sample every 20ms (50Hz, matching real sensor cadence) from
     * [startMs] to [endMs], all at the same orientation.
     */
    private fun constantSamples(
        x: Float,
        y: Float,
        z: Float,
        startMs: Int,
        endMs: Int,
    ): List<AccelSample> = (startMs..endMs step SAMPLE_PERIOD_MS).map { ms -> AccelSample(ms * 1_000_000L, x, y, z) }

    private companion object {
        const val SAMPLE_PERIOD_MS = 20
    }
}
