package com.rakaa.wear.detection

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Buckets a [GravityVector] stream into fixed, non-overlapping time windows and
 * emits one [WindowFeatures] per completed window — the mean orientation held
 * during it, and how much the vector wandered (motion variance), which is what
 * downstream posture classification actually operates on instead of raw
 * per-sample noise.
 *
 * A window is only emitted once a sample arrives past its boundary, proving it's
 * genuinely complete — never on stream completion, since a live sensor stream
 * has no "final" boundary crossing and a trailing partial window's stats would
 * be based on less data than a real window, which could mislead a classifier.
 */
class WindowFeatureExtractor(
    private val windowDurationSeconds: Double = DEFAULT_WINDOW_DURATION_SECONDS,
) {
    /** Each call returns an independent cold flow with its own windowing state, scoped to that collection. */
    fun extract(gravityVectors: Flow<GravityVector>): Flow<WindowFeatures> =
        flow {
            val windowDurationNanos = (windowDurationSeconds * NANOS_PER_SECOND).toLong()
            var windowStart: Long? = null
            val buffer = mutableListOf<GravityVector>()

            gravityVectors.collect { vector ->
                val start = windowStart
                if (start == null) {
                    windowStart = vector.timestampNanos
                    buffer.add(vector)
                    return@collect
                }

                val windowEnd = start + windowDurationNanos
                if (vector.timestampNanos < windowEnd) {
                    buffer.add(vector)
                } else {
                    emit(computeFeatures(start, windowEnd, buffer))
                    buffer.clear()

                    // Skip any empty windows a sensor gap left behind, landing on
                    // whichever boundary actually contains this sample.
                    var nextStart = windowEnd
                    while (nextStart + windowDurationNanos <= vector.timestampNanos) {
                        nextStart += windowDurationNanos
                    }
                    windowStart = nextStart
                    buffer.add(vector)
                }
            }
        }

    private fun computeFeatures(
        windowStartNanos: Long,
        windowEndNanos: Long,
        samples: List<GravityVector>,
    ): WindowFeatures {
        val meanX = samples.map { it.x }.average()
        val meanY = samples.map { it.y }.average()
        val meanZ = samples.map { it.z }.average()
        val variance =
            samples
                .map { v ->
                    val dx = v.x - meanX
                    val dy = v.y - meanY
                    val dz = v.z - meanZ
                    dx * dx + dy * dy + dz * dz
                }.average()

        return WindowFeatures(
            windowStartNanos = windowStartNanos,
            windowEndNanos = windowEndNanos,
            meanGravity = GravityVector(windowStartNanos, meanX, meanY, meanZ),
            variance = variance,
        )
    }

    companion object {
        const val DEFAULT_WINDOW_DURATION_SECONDS = 0.5
        private const val NANOS_PER_SECOND = 1e9
    }
}
