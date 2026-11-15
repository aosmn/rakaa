package com.rakaa.wear.detection

/**
 * The low-pass step behind [GravityEstimator]: an exponential moving average
 * of the raw accelerometer with time constant [timeConstantSeconds], so the
 * result is gravity (in m/s², not normalized) with fast motion filtered out.
 * Stateful, one instance per sample stream. Shared with [MoveSignatureTracker],
 * which needs the same gravity estimate to tell moving from still (m7-15).
 */
class GravityFilter(
    private val timeConstantSeconds: Double = GravityEstimator.DEFAULT_TIME_CONSTANT_SECONDS,
) {
    private val g = DoubleArray(AXES)
    private var lastTimestampNanos: Long? = null

    /** Folds in one sample and returns the current gravity estimate (x, y, z). Don't keep the array. */
    fun update(sample: AccelSample): DoubleArray {
        val previous = lastTimestampNanos
        if (previous == null) {
            g[0] = sample.x.toDouble()
            g[1] = sample.y.toDouble()
            g[2] = sample.z.toDouble()
        } else {
            val dtSeconds = (sample.timestampNanos - previous) / NANOS_PER_SECOND
            val alpha = if (dtSeconds <= 0) 1.0 else timeConstantSeconds / (timeConstantSeconds + dtSeconds)
            g[0] = alpha * g[0] + (1 - alpha) * sample.x
            g[1] = alpha * g[1] + (1 - alpha) * sample.y
            g[2] = alpha * g[2] + (1 - alpha) * sample.z
        }
        lastTimestampNanos = sample.timestampNanos
        return g
    }

    private companion object {
        const val AXES = 3 // x, y, z
        const val NANOS_PER_SECOND = 1e9
    }
}
