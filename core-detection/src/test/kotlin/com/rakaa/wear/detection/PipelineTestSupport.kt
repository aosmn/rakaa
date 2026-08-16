package com.rakaa.wear.detection

import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.toList

private const val CALIBRATION_TRACE = "20260815_172442_977_accel.csv" // Dhuhr

// Maghrib, RIGHT/LOOSE -- the middle-tashahhud lean isn't present in the
// original Dhuhr calibration trace, so this centroid comes from the trace
// where it was actually found and confirmed (m2-03's story notes).
private const val LEAN_TRACE = "20260815_211142_643_accel.csv"

/**
 * The one [CalibrationProfile] that exists until the onboarding calibration
 * wizard (m5-01) is built — calibrated from real windows in the Dhuhr trace
 * (plus [LEAN_TRACE] for [CalibrationProfile.leanCentroid], see above).
 * Shared by [CalibrationMatcherRealTraceTest] and [GoldenTraceTest] so this
 * (and the specific window boundaries) exists in exactly one place. See
 * m2-03's story notes for why these particular windows were chosen and the
 * real similarity numbers that justify them.
 */
suspend fun buildGoldenCalibrationProfile(): CalibrationProfile {
    val sujoodWindow = combinedFeatures(CALIBRATION_TRACE, 39.0, 41.0)
    val rukuWindow = combinedFeatures(CALIBRATION_TRACE, 33.6, 34.3)
    val jalsaWindow = combinedFeatures(CALIBRATION_TRACE, 154.0, 155.0)
    val leanWindow = combinedFeatures(LEAN_TRACE, 153.5, 155.0)
    return CalibrationProfile(
        sujoodCentroid = sujoodWindow.meanGravity.toOrientation(),
        rukuCentroid = rukuWindow.meanGravity.toOrientation(),
        jalsaCentroid = jalsaWindow.meanGravity.toOrientation(),
        leanCentroid = leanWindow.meanGravity.toOrientation(),
        stillnessVarianceThreshold = 0.01,
    )
}

/**
 * Runs the real production [DetectionPipeline] over a committed trace — the
 * direct, end-to-end proof of what the production pipeline actually does with
 * real sensor data, not just isolated windows in isolation. Used by both
 * [CalibrationMatcherRealTraceTest] and [GoldenTraceTest], so the same class
 * `SessionService` (m3-01) uses in production is what's under test here too,
 * not a second hand-assembled copy of the 4-stage composition.
 */
suspend fun runFullPipeline(
    fileName: String,
    prayerType: PrayerType,
    profile: CalibrationProfile,
): List<PrayerEvent> {
    val matcher = CalibrationMatcher(profile)
    val samples = loadTrace(fileName)
    val pipeline = DetectionPipeline(matcher, prayerType)
    return pipeline.process(samples.asFlow()).toList()
}

/**
 * Runs the real `GravityEstimator` -> `WindowFeatureExtractor` pipeline over a
 * trace and averages every 0.5s window's features within [startSeconds,
 * endSeconds) into one combined feature set — reusing the already-tested
 * production stages rather than re-deriving mean/variance math a third time.
 */
suspend fun combinedFeatures(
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
