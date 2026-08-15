package com.rakaa.wear.sensors

import android.content.Context
import android.hardware.SensorManager
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Robolectric's shadow SensorManager has no sensors registered by default,
 * so this exercises the "no accelerometer available" path without needing
 * to fake real SensorEvent delivery — that's covered on real hardware by
 * SensorPipelineInstrumentedTest instead.
 */
@RunWith(RobolectricTestRunner::class)
class SensorPipelineTest {
    @Test
    fun `flow closes with an exception when no accelerometer is present`() =
        runTest {
            val sensorManager =
                ApplicationProvider
                    .getApplicationContext<Context>()
                    .getSystemService(Context.SENSOR_SERVICE) as SensorManager
            val pipeline = SensorPipeline(sensorManager)

            var failed = false
            pipeline
                .accelSamples()
                .catch { failed = true }
                .toList()

            assertTrue(failed)
        }
}
