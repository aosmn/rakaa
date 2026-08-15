package com.rakaa.wear.detection

/**
 * @param expectedRakaat null for `OPEN` (nafl, no fixed count) and `TARAWEEH` — full
 * set-of-2 tracking is post-1.0 (`DESIGN-WEAROS.md` §5); until then, taraweeh behaves
 * like `OPEN` and a future UI can derive `set = rakaaCount / 2` from the cumulative count.
 */
enum class PrayerType(
    val expectedRakaat: Int?,
) {
    FAJR(2),
    DHUHR(4),
    ASR(4),
    MAGHRIB(3),
    ISHA(4),
    OPEN(null),
    TARAWEEH(null),
}
