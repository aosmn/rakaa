package com.rakaa.wear.detection

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlin.math.sqrt

/**
 * Low-pass filters raw accelerometer samples into a stable gravity unit vector,
 * isolating slow-changing orientation (gravity) from fast, noisy motion transients
 * — the standard exponential-moving-average approach for gravity isolation from a
 * single accelerometer. The smoothing factor is derived from each sample pair's
 * actual time delta (not a fixed per-sample constant), so the filter's effective
 * cutoff doesn't drift if real sensor timing isn't exactly SensorPipeline's
 * nominal 50 Hz.
 */
class GravityEstimator(
    private val timeConstantSeconds: Double = DEFAULT_TIME_CONSTANT_SECONDS,
) {
    /**
     * Each call returns an independent cold flow with its own filter state, scoped
     * to that collection — so a single [GravityEstimator] instance can be reused
     * (e.g. shared across sessions) without collections cross-contaminating state.
     */
    fun estimate(samples: Flow<AccelSample>): Flow<GravityVector> =
        flow {
            val filter = GravityFilter(timeConstantSeconds)
            samples.collect { sample ->
                val g = filter.update(sample)
                emit(normalize(sample.timestampNanos, g[0], g[1], g[2]))
            }
        }

    private fun normalize(
        timestampNanos: Long,
        x: Double,
        y: Double,
        z: Double,
    ): GravityVector {
        val magnitude = sqrt(x * x + y * y + z * z)
        return if (magnitude > 0) {
            GravityVector(timestampNanos, x / magnitude, y / magnitude, z / magnitude)
        } else {
            GravityVector(timestampNanos, 0.0, 0.0, 0.0)
        }
    }

    companion object {
        const val DEFAULT_TIME_CONSTANT_SECONDS = 0.3
    }
}
