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
 * Cosine similarity between two unit-ish 3D directions — the one comparison
 * primitive every orientation match in this module reduces to: [CalibrationMatcher]
 * classifying a live window against a [CalibrationProfile]'s centroids, and the
 * onboarding wizard (`CalibrationWizardViewModel`, m7-01) sanity-checking a fresh
 * capture against those same centroids *before* it's ever saved as one. One
 * implementation, reused both places, rather than two copies of the same three-line
 * dot product silently drifting apart.
 */
fun cosineSimilarity(
    a: Orientation,
    b: Orientation,
): Double = a.x * b.x + a.y * b.y + a.z * b.z

/**
 * A user's recorded calibration reference for [CalibrationMatcher], per PLAN.md A3/A4 —
 * no hardcoded per-user data. Produced by the onboarding calibration wizard
 * (m5-01/m7-02); in the meantime, tests build one directly from real trace data.
 *
 * [leanCentroid] is nullable (m7-02): unlike the other three, it can't be elicited by
 * a simple "hold this pose" wizard instruction (m2-03's negative example was derived
 * from a real transitional rise-from-tashahhud motion), so a user profile may
 * legitimately have none. [CalibrationMatcher] treats a missing lean negative as
 * simply absent from the check, not as a crash or a silent substitute — see its own
 * doc comment for the residual risk that leaves for calibrated users, and `m7-01`'s
 * addendum for why borrowing a *different* session's lean centroid turned out to be
 * worse than having none (cross-session absolute orientations aren't reliable on a
 * device where watch fit can drift between wearings).
 */
data class CalibrationProfile(
    val sujoodCentroid: Orientation,
    val rukuCentroid: Orientation,
    val jalsaCentroid: Orientation,
    val leanCentroid: Orientation?,
    val stillnessVarianceThreshold: Double,
)
