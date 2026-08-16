package com.rakaa.wear.sensors

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.rakaa.wear.detection.AccelSample
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject

/**
 * Wraps the watch's motion sensors as cold [Flow]s: the accelerometer
 * ([accelSamples], the detection pipeline's input) and the step detector
 * ([stepEvents], m4-04's walk-away trigger). Each collection registers a
 * fresh [SensorEventListener] and unregisters on cancellation (via
 * [awaitClose]), so starting and stopping collection across the app/service
 * lifecycle re-registers cleanly instead of leaking a listener or leaving the
 * flow stuck.
 */
class SensorPipeline
    @Inject
    constructor(
        private val sensorManager: SensorManager,
    ) {
        /** @param maxReportLatencyUs batching window; 0 (default) means unbatched, per PLAN.md A7. */
        fun accelSamples(maxReportLatencyUs: Int = UNBATCHED): Flow<AccelSample> =
            callbackFlow {
                val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
                if (sensor == null) {
                    close(IllegalStateException("No accelerometer available on this device"))
                    return@callbackFlow
                }

                val listener =
                    object : SensorEventListener {
                        override fun onSensorChanged(event: SensorEvent) {
                            trySend(
                                AccelSample(
                                    timestampNanos = event.timestamp,
                                    x = event.values[0],
                                    y = event.values[1],
                                    z = event.values[2],
                                ),
                            )
                        }

                        override fun onAccuracyChanged(
                            sensor: Sensor?,
                            accuracy: Int,
                        ) = Unit
                    }

                sensorManager.registerListener(listener, sensor, SAMPLING_PERIOD_US, maxReportLatencyUs)

                awaitClose { sensorManager.unregisterListener(listener) }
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
            callbackFlow {
                val sensor = sensorManager.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR)
                if (sensor == null) {
                    close(IllegalStateException("No step detector available on this device"))
                    return@callbackFlow
                }

                val listener =
                    object : SensorEventListener {
                        override fun onSensorChanged(event: SensorEvent) {
                            trySend(event.timestamp)
                        }

                        override fun onAccuracyChanged(
                            sensor: Sensor?,
                            accuracy: Int,
                        ) = Unit
                    }

                sensorManager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)

                awaitClose { sensorManager.unregisterListener(listener) }
            }

        companion object {
            const val UNBATCHED = 0
            private const val SAMPLE_RATE_HZ = 50
            private const val SAMPLING_PERIOD_US = 1_000_000 / SAMPLE_RATE_HZ
        }
    }
