package com.rakaa.wear.detection

/** A unit vector estimating gravity's direction relative to the wrist at a point in time. */
data class GravityVector(
    val timestampNanos: Long,
    val x: Double,
    val y: Double,
    val z: Double,
)
