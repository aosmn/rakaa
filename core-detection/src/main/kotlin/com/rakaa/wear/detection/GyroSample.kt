package com.rakaa.wear.detection

/** One gyroscope reading: angular speed around each axis, in rad/s, matching the raw sensor convention (m7-14). */
data class GyroSample(
    val timestampNanos: Long,
    val x: Float,
    val y: Float,
    val z: Float,
)
