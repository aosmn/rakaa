package com.rakaa.wear.calibration

import android.util.Log
import com.rakaa.wear.BuildConfig
import com.rakaa.wear.detection.CalibrationSample
import com.rakaa.wear.detection.captureCalibrationSample
import com.rakaa.wear.detection.cosineSimilarity
import com.rakaa.wear.detection.defaultCalibrationProfile
import com.rakaa.wear.detection.toOrientation
import com.rakaa.wear.sensors.SensorPipeline
import javax.inject.Inject

/**
 * One practice-posture recording, real-hardware-touching side abstracted behind
 * an interface — the same `InterruptionFilterAccess`/`VibratorAccess` shape this
 * codebase already uses for real Android APIs, so [CalibrationWizardViewModel]'s
 * own retry/averaging/save logic can be unit-tested with a fake, without needing
 * Robolectric or a real device.
 */
fun interface CalibrationSampleCapturer {
    suspend fun capture(): CalibrationSample
}

class RealCalibrationSampleCapturer
    @Inject
    constructor(
        private val sensorPipeline: SensorPipeline,
    ) : CalibrationSampleCapturer {
        /**
         * The debug logs (same [BuildConfig.DEBUG]-gated pattern as `SessionService`'s
         * diagnostics) expose the full settle-into-posture timeline of a capture plus a
         * per-capture summary — added for the m7-01 on-device investigation, where
         * genuine sujood captures kept reading jalsa-like and the open questions were
         * whether the captured windows held one posture or caught a still-in-progress
         * descent, and how far each attempt landed from the default reference centroids.
         * (The per-window data answered both: postures were genuinely held and
         * repeatable — the *default centroids themselves* were the stale part; see
         * `m7-01`'s story addendum.)
         *
         * Deliberately still logged against [defaultCalibrationProfile] (not this
         * session's own other captures, which is what m7-02's actual gate now checks
         * against): these numbers are diagnostic context for a human reading logcat, not
         * gate inputs — comparing every capture against one fixed, known-real reference
         * point makes drift across capture *attempts*, sessions, and devices legible in
         * a way that comparing only against whatever else got captured this session
         * wouldn't. `leanCentroid` is nullable on [CalibrationProfile][com.rakaa.wear.detection.CalibrationProfile]
         * (m7-02) but [defaultCalibrationProfile] itself always carries a real one.
         *
         * Logging lives here, not in [CalibrationWizardViewModel], deliberately: this
         * class already wraps real hardware and is never plain-JVM unit-tested, while
         * the ViewModel is — an `android.util.Log` call there breaks its whole test
         * suite.
         */
        override suspend fun capture(): CalibrationSample {
            var windowIndex = 0
            val sample =
                captureCalibrationSample(sensorPipeline.accelSamples()) { window ->
                    windowIndex += 1
                    if (BuildConfig.DEBUG) {
                        val orientation = window.meanGravity.toOrientation()
                        Log.d(
                            LOG_TAG,
                            (
                                "captureWindow i=%d mean=(%.4f, %.4f, %.4f) variance=%.5f " +
                                    "simSujoodDefault=%.4f simJalsaDefault=%.4f"
                            ).format(
                                windowIndex,
                                orientation.x,
                                orientation.y,
                                orientation.z,
                                window.variance,
                                cosineSimilarity(orientation, defaultCalibrationProfile.sujoodCentroid),
                                cosineSimilarity(orientation, defaultCalibrationProfile.jalsaCentroid),
                            ),
                        )
                    }
                }
            if (BuildConfig.DEBUG) {
                val leanSimilarity =
                    defaultCalibrationProfile.leanCentroid?.let { cosineSimilarity(sample.centroid, it) }
                Log.d(
                    LOG_TAG,
                    (
                        "capture centroid=(%.4f, %.4f, %.4f) variance=%.5f " +
                            "simSujoodDefault=%.4f simJalsaDefault=%.4f simLeanDefault=%s"
                    ).format(
                        sample.centroid.x,
                        sample.centroid.y,
                        sample.centroid.z,
                        sample.variance,
                        cosineSimilarity(sample.centroid, defaultCalibrationProfile.sujoodCentroid),
                        cosineSimilarity(sample.centroid, defaultCalibrationProfile.jalsaCentroid),
                        leanSimilarity?.let { "%.4f".format(it) } ?: "n/a",
                    ),
                )
            }
            return sample
        }

        private companion object {
            const val LOG_TAG = "RakaaCalibration"
        }
    }
