package com.rakaa.wear.detection

/** One barometer reading, in hPa. About 0.12 hPa per metre of height near sea level (m7-14). */
data class PressureSample(
    val timestampNanos: Long,
    val hPa: Float,
)
