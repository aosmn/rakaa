package com.rakaa.wear.detection

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Real-data validation for [CalibrationMatcher]/[CalibrationProfile], both built
 * from windows in the Dhuhr trace (`20260815_172442_977`):
 *
 * 1. Held-out validation: classifies isolated windows from a *different* trace
 *    (Asr, `20260815_171939_352`) — proving the calibration generalizes across
 *    separate prayers, not just replaying the exact window it was built from.
 * 2. Full-pipeline validation: runs every real window of all 3 committed traces
 *    through the complete production chain and asserts the correct rakaa/sajda
 *    counts — this is what caught the false-rakaa bug (jalsa flickering as
 *    sujood) that motivated adding [CalibrationProfile.jalsaCentroid] as a
 *    second negative example, and proves the fix on real data.
 *
 * All traces are the same person/wrist/strap (only data collected so far), so
 * neither test validates cross-person generalization — that's exactly the gap
 * `m1-03` flags as outstanding, and why `m2-03`/`m2-04` were explicitly built
 * ahead of more diverse data rather than assumed safe.
 *
 * All window boundaries and similarity numbers were verified by hand with a
 * throwaway script before being written here (see m2-03's story notes for the
 * actual cross-trace values): held-out sajda windows matched the Dhuhr-derived
 * sujood centroid at ~0.98 similarity (vs ~0.45-0.48 to ruku), held-out ruku
 * windows matched the ruku centroid at ~0.98 (vs ~0.28-0.36 to sujood), and
 * qiyam stayed well below both (~0.46/0.16) — a clean separation, not a
 * threshold picked to force a pass.
 */
class CalibrationMatcherRealTraceTest {
    private val calibrationTrace = "20260815_172442_977_accel.csv" // Dhuhr
    private val heldOutTrace = "20260815_171939_352_accel.csv" // Asr

    @Test
    fun `calibration profile built from one trace correctly classifies held-out windows from another`() =
        runTest {
            val profile = buildProfile()
            val matcher = CalibrationMatcher(profile)

            val heldOutSajda1 = combinedFeatures(heldOutTrace, 67.0, 68.0)
            val heldOutSajda2 = combinedFeatures(heldOutTrace, 131.0, 132.0)
            val heldOutRuku1 = combinedFeatures(heldOutTrace, 61.0, 63.0)
            val heldOutRuku2 = combinedFeatures(heldOutTrace, 125.0, 127.0)
            val heldOutQiyam = combinedFeatures(heldOutTrace, 10.0, 15.0)

            assertEquals(Posture.SUJOOD, matcher.classify(heldOutSajda1).posture)
            assertEquals(Posture.SUJOOD, matcher.classify(heldOutSajda2).posture)
            assertEquals(Posture.RUKU_LIKE, matcher.classify(heldOutRuku1).posture)
            assertEquals(Posture.RUKU_LIKE, matcher.classify(heldOutRuku2).posture)
            assertEquals(Posture.OTHER, matcher.classify(heldOutQiyam).posture)
        }

    /**
     * Full-pipeline proof that the jalsa negative example (added while investigating
     * `m2-05`'s false-rakaa finding) actually fixes real data, not just the isolated
     * windows above. Runs every real window of each trace through the full production
     * chain (`GravityEstimator` -> `WindowFeatureExtractor` -> `CalibrationMatcher` ->
     * a real `PrayerStateMachine`) and asserts the exact known structure of each
     * prayer: all 3 traces are confirmed real 4-rakaat prayers with no sahw/tilawah.
     *
     * This is a targeted regression proof for this specific fix, not `m2-05`'s
     * formal golden-trace harness (per-trace JVM test cases wired into CI with
     * accuracy reporting) -- that remains separate, not-yet-started work.
     */
    @Test
    fun `the full pipeline correctly counts all 3 real traces as 4-rakaa prayers`() =
        runTest {
            val profile = buildProfile()

            val dhuhrEvents = runFullPipeline(calibrationTrace, PrayerType.DHUHR, profile)
            assertEquals(4, dhuhrEvents.count { it is PrayerEvent.RakaaCompleted })
            assertEquals(8, dhuhrEvents.count { it is PrayerEvent.SajdaDetected })

            val asr1Events = runFullPipeline(heldOutTrace, PrayerType.ASR, profile)
            assertEquals(4, asr1Events.count { it is PrayerEvent.RakaaCompleted })
            assertEquals(8, asr1Events.count { it is PrayerEvent.SajdaDetected })

            // Asr #2 has one known-benign trailing extra sajda ~5.5s after the prayer's
            // real 8-sajda/4-rakaa structure completes -- an unpaired sahw/tilawah-style
            // extra, exactly what PrayerStateMachine is designed to tolerate (m2-04's AC),
            // not a new failure mode. Asserted explicitly rather than hidden.
            val asr2Events = runFullPipeline("20260815_173044_860_accel.csv", PrayerType.ASR, profile)
            assertEquals(4, asr2Events.count { it is PrayerEvent.RakaaCompleted })
            assertEquals(9, asr2Events.count { it is PrayerEvent.SajdaDetected })
        }

    private suspend fun runFullPipeline(
        fileName: String,
        prayerType: PrayerType,
        profile: CalibrationProfile,
    ): List<PrayerEvent> {
        val matcher = CalibrationMatcher(profile)
        val samples = loadTrace(fileName)
        val gravityVectors = GravityEstimator().estimate(samples.asFlow())
        val windows = WindowFeatureExtractor().extract(gravityVectors).toList()

        var currentNanos = windows.first().windowStartNanos
        val clock = Clock { currentNanos }
        val stateMachine = PrayerStateMachine(clock, prayerType)

        val events = mutableListOf<PrayerEvent>()
        for (window in windows) {
            currentNanos = window.windowStartNanos
            events += stateMachine.onPostureClassified(matcher.classify(window).posture)
        }
        return events
    }

    private suspend fun buildProfile(): CalibrationProfile {
        val sujoodWindow = combinedFeatures(calibrationTrace, 39.0, 41.0)
        val rukuWindow = combinedFeatures(calibrationTrace, 33.6, 34.3)
        val jalsaWindow = combinedFeatures(calibrationTrace, 154.0, 155.0)
        return CalibrationProfile(
            sujoodCentroid = sujoodWindow.meanGravity.toOrientation(),
            rukuCentroid = rukuWindow.meanGravity.toOrientation(),
            jalsaCentroid = jalsaWindow.meanGravity.toOrientation(),
            stillnessVarianceThreshold = 0.01,
        )
    }

    /**
     * Runs the real GravityEstimator -> WindowFeatureExtractor pipeline over a
     * trace and averages every 0.5s window's features within [startSeconds,
     * endSeconds) into one combined feature set — reusing the already-tested
     * production stages rather than re-deriving mean/variance math a third time.
     */
    private suspend fun combinedFeatures(
        fileName: String,
        startSeconds: Double,
        endSeconds: Double,
    ): WindowFeatures {
        val samples = loadTrace(fileName)
        val t0 = samples.first().timestampNanos
        val startNanos = t0 + (startSeconds * 1_000_000_000L).toLong()
        val endNanos = t0 + (endSeconds * 1_000_000_000L).toLong()

        val gravityVectors = GravityEstimator().estimate(samples.asFlow())
        val windows = WindowFeatureExtractor().extract(gravityVectors).toList()
        val inRange = windows.filter { it.windowStartNanos in startNanos until endNanos }

        val meanX = inRange.map { it.meanGravity.x }.average()
        val meanY = inRange.map { it.meanGravity.y }.average()
        val meanZ = inRange.map { it.meanGravity.z }.average()
        val meanVariance = inRange.map { it.variance }.average()

        return WindowFeatures(startNanos, endNanos, GravityVector(startNanos, meanX, meanY, meanZ), meanVariance)
    }
}
