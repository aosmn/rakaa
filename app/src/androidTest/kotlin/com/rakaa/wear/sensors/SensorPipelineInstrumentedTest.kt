package com.rakaa.wear.sensors

import android.content.Context
import android.hardware.SensorManager
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rakaa.wear.detection.AccelSample
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runs against the real accelerometer on a connected device — Robolectric's
 * shadow sensors don't model hardware timing, so the sample-rate claim (AC4)
 * can only be verified here, not in a JVM unit test.
 */
@RunWith(AndroidJUnit4::class)
class SensorPipelineInstrumentedTest {
    private val sensorManager =
        ApplicationProvider
            .getApplicationContext<Context>()
            .getSystemService(Context.SENSOR_SERVICE) as SensorManager

    @Test
    fun samples_arrive_at_approximately_the_requested_50_hz(): Unit =
        runBlocking {
            val pipeline = SensorPipeline(sensorManager)
            val samples = mutableListOf<AccelSample>()

            withTimeoutOrNull(COLLECTION_WINDOW_MS + TIMEOUT_MARGIN_MS) {
                pipeline.accelSamples().collect { samples += it }
            }

            assertTrue("expected multiple samples, got ${samples.size}", samples.size > 1)

            val elapsedSeconds = (samples.last().timestampNanos - samples.first().timestampNanos) / 1e9
            val achievedHz = (samples.size - 1) / elapsedSeconds
            Log.i(TAG, "achieved ${"%.1f".format(achievedHz)} Hz over ${samples.size} samples")

            assertTrue(
                "achieved $achievedHz Hz, expected within $TOLERANCE_HZ of $TARGET_HZ Hz",
                achievedHz > TARGET_HZ - TOLERANCE_HZ && achievedHz < TARGET_HZ + TOLERANCE_HZ,
            )
        }

    @Test
    fun stopping_and_restarting_collection_still_produces_samples(): Unit =
        runBlocking {
            val pipeline = SensorPipeline(sensorManager)

            val firstBatch = mutableListOf<AccelSample>()
            withTimeoutOrNull(SHORT_WINDOW_MS) { pipeline.accelSamples().collect { firstBatch += it } }

            val secondBatch = mutableListOf<AccelSample>()
            withTimeoutOrNull(SHORT_WINDOW_MS) { pipeline.accelSamples().collect { secondBatch += it } }

            assertTrue("first collection produced no samples", firstBatch.isNotEmpty())
            assertTrue("second collection (after re-register) produced no samples", secondBatch.isNotEmpty())
        }

    companion object {
        private const val TAG = "SensorPipelineTest"
        private const val TARGET_HZ = 50.0
        private const val TOLERANCE_HZ = 15.0
        private const val COLLECTION_WINDOW_MS = 3_000L
        private const val SHORT_WINDOW_MS = 1_000L
        private const val TIMEOUT_MARGIN_MS = 2_000L
    }
}
