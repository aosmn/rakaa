package com.rakaa.wear.detection

/**
 * Aggregated stats for one fixed-width time window of [GravityVector]s: the mean
 * orientation held during the window, and how much the vector wandered within it
 * ("motion variance" — low means still/held, high means actively moving).
 */
data class WindowFeatures(
    val windowStartNanos: Long,
    val windowEndNanos: Long,
    val meanGravity: GravityVector,
    val variance: Double,
)
