package com.rakaa.wear.detection

enum class Posture { SUJOOD, RUKU_LIKE, OTHER }

data class PostureClassification(
    val posture: Posture,
    val confidence: Double,
)

/**
 * (features) → Posture + confidence, per PLAN.md A4 — v1 is CalibrationMatcher,
 * v2 swaps in behind this same interface.
 */
fun interface PostureClassifier {
    fun classify(features: WindowFeatures): PostureClassification
}
