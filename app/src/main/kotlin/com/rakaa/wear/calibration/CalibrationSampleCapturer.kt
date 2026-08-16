package com.rakaa.wear.calibration

import com.rakaa.wear.detection.CalibrationSample
import com.rakaa.wear.detection.captureCalibrationSample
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
        override suspend fun capture(): CalibrationSample = captureCalibrationSample(sensorPipeline.accelSamples())
    }
