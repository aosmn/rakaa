package com.rakaa.wear.detection

/** A static 3D reference direction — unlike [GravityVector], not tied to any point in time. */
data class Orientation(
    val x: Double,
    val y: Double,
    val z: Double,
)

/** Drops the time component — e.g. when building a [CalibrationProfile] centroid from a recorded window's mean. */
fun GravityVector.toOrientation(): Orientation = Orientation(x, y, z)

/**
 * A user's recorded calibration reference for [CalibrationMatcher], per PLAN.md A3/A4 —
 * no hardcoded per-user data. Produced by the onboarding calibration wizard (m5-01,
 * not yet built); in the meantime, tests build one directly from real trace data.
 */
data class CalibrationProfile(
    val sujoodCentroid: Orientation,
    val rukuCentroid: Orientation,
    val jalsaCentroid: Orientation,
    val leanCentroid: Orientation,
    val stillnessVarianceThreshold: Double,
)
