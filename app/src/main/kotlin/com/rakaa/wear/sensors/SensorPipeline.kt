package com.rakaa.wear.sensors

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.rakaa.wear.detection.AccelSample
import com.rakaa.wear.detection.GyroSample
import com.rakaa.wear.detection.PressureSample
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject

/**
 * Wraps the watch's sensors as cold [Flow]s: the accelerometer
 * ([accelSamples], the detection pipeline's input), the step detector
 * ([stepEvents], m4-04's walk-away trigger), and the gyroscope and barometer
 * ([gyroSamples], [pressureSamples]; recorded by TraceRecorder for m7-14). Each
 * collection registers a fresh [SensorEventListener] and unregisters on
 * cancellation (via [awaitClose]), so starting and stopping collection across
 * the app/service lifecycle re-registers cleanly instead of leaking a listener
 * or leaving the flow stuck. A sensor the watch doesn't have closes its flow
 * with an [IllegalStateException].
 */
class SensorPipeline
    @Inject
    constructor(
        private val sensorManager: SensorManager,
    ) {
        /** @param maxReportLatencyUs batching window; 0 (default) means unbatched, per PLAN.md A7. */
        fun accelSamples(maxReportLatencyUs: Int = UNBATCHED): Flow<AccelSample> =
            events(Sensor.TYPE_ACCELEROMETER, "accelerometer", SAMPLING_PERIOD_US, maxReportLatencyUs) { e ->
                AccelSample(e.timestamp, e.values[0], e.values[1], e.values[2])
            }

        /** Angular speed in rad/s at the accelerometer's rate, unbatched. */
        fun gyroSamples(): Flow<GyroSample> =
            events(Sensor.TYPE_GYROSCOPE, "gyroscope", SAMPLING_PERIOD_US, UNBATCHED) { e ->
                GyroSample(e.timestamp, e.values[0], e.values[1], e.values[2])
            }

        /** Air pressure in hPa, as fast as the barometer reports (it may deliver less often than asked). */
        fun pressureSamples(): Flow<PressureSample> =
            events(Sensor.TYPE_PRESSURE, "barometer", PRESSURE_SAMPLING_PERIOD_US, UNBATCHED) { e ->
                PressureSample(e.timestamp, e.values[0])
            }

        /**
         * `TYPE_STEP_DETECTOR` (m4-04): one event per detected step, timestamp only
         * (unlike accel, there's no per-axis payload to carry). Requires
         * `ACTIVITY_RECOGNITION` to actually receive events on API 29+; if it isn't
         * granted, registration itself doesn't fail here -- events from this sensor
         * are just silently never delivered by the platform, the same graceful,
         * no-crash degradation `m5-06`'s opportunistic permission request already
         * relies on elsewhere, not something this method needs to check for itself.
         */
        fun stepEvents(): Flow<Long> =
            events(Sensor.TYPE_STEP_DETECTOR, "step detector", SensorManager.SENSOR_DELAY_NORMAL, UNBATCHED) { e ->
                e.timestamp
            }

        private fun <T> events(
            type: Int,
            name: String,
            samplingPeriodUs: Int,
            maxReportLatencyUs: Int,
            map: (SensorEvent) -> T,
        ): Flow<T> =
            callbackFlow {
                val sensor = sensorManager.getDefaultSensor(type)
                if (sensor == null) {
                    close(IllegalStateException("No $name available on this device"))
                    return@callbackFlow
                }

                val listener =
                    object : SensorEventListener {
                        override fun onSensorChanged(event: SensorEvent) {
                            trySend(map(event))
                        }

                        override fun onAccuracyChanged(
                            sensor: Sensor?,
                            accuracy: Int,
                        ) = Unit
                    }

                sensorManager.registerListener(listener, sensor, samplingPeriodUs, maxReportLatencyUs)

                awaitClose { sensorManager.unregisterListener(listener) }
            }

        companion object {
            const val UNBATCHED = 0
            private const val SAMPLE_RATE_HZ = 50
            private const val SAMPLING_PERIOD_US = 1_000_000 / SAMPLE_RATE_HZ

            // The LPS25H reports up to 25 Hz.
            private const val PRESSURE_SAMPLE_RATE_HZ = 25
            private const val PRESSURE_SAMPLING_PERIOD_US = 1_000_000 / PRESSURE_SAMPLE_RATE_HZ
        }
    }
