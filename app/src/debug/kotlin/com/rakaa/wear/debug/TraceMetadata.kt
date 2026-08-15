package com.rakaa.wear.debug

enum class Wrist { LEFT, RIGHT }

enum class StrapFit { SNUG, LOOSE }

/** @param expectedRakaat null for OPEN (nafl/taraweeh) — no fixed count to check labels against. */
enum class PrayerType(
    val expectedRakaat: Int?,
) {
    FAJR(2),
    DHUHR(4),
    ASR(4),
    MAGHRIB(3),
    ISHA(4),
    OPEN(null),
}

data class TraceMetadata(
    val wrist: Wrist,
    val strapFit: StrapFit,
    val prayerType: PrayerType,
)
