package com.rakaa.mobile.counter

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject

/** The phone's light sensor: lux readings, which Android sends only when they change. */
interface LightSensor {
    val isAvailable: Boolean

    fun readings(): Flow<Double>
}

/** The counter's clocks, in millis. Elapsed realtime and wall time on a phone, virtual time in tests. */
interface CounterClock {
    /** Monotonic: the detector's timeline. */
    fun nowMillis(): Long

    /** Wall clock: anchors the spell log (m7-12) to the watch trace's timeline. */
    fun wallMillis(): Long
}

/** Optional haptics, never sound: a short tick per sujood and a longer pulse at the end. */
interface CounterHaptics {
    fun sujoodPulse()

    fun endPulse()
}

class AndroidLightSensor
    @Inject
    constructor(
        @param:ApplicationContext context: Context,
    ) : LightSensor {
        private val sensors = context.getSystemService(SensorManager::class.java)
        private val sensor: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_LIGHT)

        override val isAvailable: Boolean get() = sensor != null

        override fun readings(): Flow<Double> =
            callbackFlow {
                val light = checkNotNull(sensor) { "No light sensor" }
                val listener =
                    object : SensorEventListener {
                        override fun onSensorChanged(event: SensorEvent) {
                            trySend(event.values[0].toDouble())
                        }

                        override fun onAccuracyChanged(
                            sensor: Sensor,
                            accuracy: Int,
                        ) = Unit
                    }
                sensors.registerListener(listener, light, SAMPLING_PERIOD_US)
                awaitClose { sensors.unregisterListener(listener) }
            }

        private companion object {
            /** qadaa-native's `LightSensor.setUpdateInterval(100)`. */
            const val SAMPLING_PERIOD_US = 100_000
        }
    }

class ElapsedRealtimeCounterClock
    @Inject
    constructor() : CounterClock {
        override fun nowMillis(): Long = SystemClock.elapsedRealtime()

        override fun wallMillis(): Long = System.currentTimeMillis()
    }

class VibratorHaptics
    @Inject
    constructor(
        @param:ApplicationContext context: Context,
    ) : CounterHaptics {
        private val vibrator: Vibrator =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }

        override fun sujoodPulse() = pulse(SUJOOD_PULSE_MS)

        override fun endPulse() = pulse(END_PULSE_MS)

        private fun pulse(millis: Long) {
            vibrator.vibrate(VibrationEffect.createOneShot(millis, VibrationEffect.DEFAULT_AMPLITUDE))
        }

        private companion object {
            const val SUJOOD_PULSE_MS = 40L
            const val END_PULSE_MS = 300L
        }
    }
