package com.rakaa.wear.detection

/** One accelerometer reading. Axis values are in m/s², matching the raw sensor convention. */
data class AccelSample(
    val timestampNanos: Long,
    val x: Float,
    val y: Float,
    val z: Float,
)
