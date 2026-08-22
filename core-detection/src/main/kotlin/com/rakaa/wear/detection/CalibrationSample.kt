package com.rakaa.wear.detection

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList

/**
 * One practice-posture recording, produced by [captureCalibrationSample] for the
 * onboarding calibration wizard (m5-01). [variance] is a *quality-check* signal
 * for the wizard's own retry prompt — see that function's doc comment for why
 * it's never reused as [CalibrationProfile.stillnessVarianceThreshold].
 */
data class CalibrationSample(
    val centroid: Orientation,
    val variance: Double,
)

/** How many consecutive ~0.5s windows [captureCalibrationSample] waits out before it starts really capturing. */
const val CALIBRATION_WARMUP_WINDOW_COUNT = 4

/** How many consecutive ~0.5s windows [captureCalibrationSample] averages into the final [CalibrationSample]. */
const val CALIBRATION_CAPTURE_WINDOW_COUNT = 4

/**
 * Averages a batch of windows into one [CalibrationSample] — shared by the live
 * capture below and anything replaying committed data (tests, or a future
 * re-derivation from real traces), so there's exactly one averaging
 * implementation, the same reasoning `PipelineTestSupport`'s test-only
 * `combinedFeatures` already established for golden-trace calibration.
 */
fun summarizeCalibrationWindows(windows: List<WindowFeatures>): CalibrationSample {
    require(windows.isNotEmpty()) { "Cannot summarize an empty window list into a CalibrationSample" }
    val meanX = windows.map { it.meanGravity.x }.average()
    val meanY = windows.map { it.meanGravity.y }.average()
    val meanZ = windows.map { it.meanGravity.z }.average()
    val meanVariance = windows.map { it.variance }.average()
    return CalibrationSample(Orientation(meanX, meanY, meanZ), meanVariance)
}

/**
 * Runs the real [GravityEstimator] -> [WindowFeatureExtractor] chain over a live
 * accelerometer stream for the onboarding calibration wizard (m5-01): drops the
 * first [warmupWindowCount] windows, then averages the next [captureWindowCount]
 * into one [CalibrationSample]. One mechanism serves two purposes deliberately —
 * the drop lets [GravityEstimator]'s low-pass filter converge from its
 * zero-initial-state *and* gives the user time to actually settle into the
 * prompted posture after being told to start, rather than needing two separate
 * timers for the same "not ready yet" period.
 *
 * [CalibrationSample.variance] here is a quality-check signal for the wizard's
 * own "try snugging your strap" retry prompt — deliberately never reused as
 * [CalibrationProfile.stillnessVarianceThreshold] for runtime classification.
 * That threshold stays the shared, already cross-trace-validated default
 * (`m2-03`'s real numbers); deriving a new safety-critical threshold from a
 * single ~2s practice hold would be a real regression risk this function
 * doesn't take.
 *
 * [onWindow] sees every window this capture consumes — warmup and captured alike,
 * in order — so a caller can observe the full settle-into-posture timeline, not
 * just the final average. Added for the m7-01 on-device investigation into
 * genuine sujood captures repeatedly reading jalsa-like: whether the captured
 * windows were a *held* posture or a still-settling descent is exactly the
 * question the averaged [CalibrationSample] alone can't answer. Pure-Kotlin
 * callback, no logging here — `core-detection` stays framework-free; the app
 * layer decides what observing means.
 */
suspend fun captureCalibrationSample(
    samples: Flow<AccelSample>,
    warmupWindowCount: Int = CALIBRATION_WARMUP_WINDOW_COUNT,
    captureWindowCount: Int = CALIBRATION_CAPTURE_WINDOW_COUNT,
    onWindow: (WindowFeatures) -> Unit = {},
): CalibrationSample {
    val windows =
        WindowFeatureExtractor()
            .extract(GravityEstimator().estimate(samples))
            .onEach(onWindow)
            .drop(warmupWindowCount)
            .take(captureWindowCount)
            .toList()
    return summarizeCalibrationWindows(windows)
}
