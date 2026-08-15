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
 * Wraps the accelerometer as a cold [Flow]. Each collection registers a fresh
 * [SensorEventListener] and unregisters on cancellation (via [awaitClose]), so
 * starting and stopping collection across the app/service lifecycle re-registers
 * cleanly instead of leaking a listener or leaving the flow stuck.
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

        companion object {
            const val UNBATCHED = 0
            private const val SAMPLE_RATE_HZ = 50
            private const val SAMPLING_PERIOD_US = 1_000_000 / SAMPLE_RATE_HZ
        }
    }
