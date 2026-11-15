package com.rakaa.wear.detection.light

/**
 * The prayers the phone counter offers and their rakaat, as in qadaa-native's
 * `COUNTER_PRAYERS` and `dayRakaa`. Separate from the watch's `PrayerType`:
 * the phone offers Witr and a free "Other" count, and shortens prayers for travel.
 */
enum class CounterPrayer(
    /** The rakaat this prayer can have; the first is the usual one. */
    val rakaatOptions: List<Int>,
    /** Whether the user must choose (Witr: 1 or 3 varies by madhhab, so no default). */
    val noDefault: Boolean = false,
) {
    Fajr(listOf(2)),
    Dhuhr(listOf(4, 2)),
    Asr(listOf(4, 2)),
    Maghrib(listOf(3)),
    Isha(listOf(4, 2)),
    Witr(listOf(1, 3), noDefault = true),
    Other((OTHER_MIN..OTHER_MAX).toList()),
    ;

    /** The rakaat to count by default, or null when the user must choose. Travelling shortens to 2 where allowed. */
    fun defaultRakaat(travelling: Boolean): Int? =
        when {
            travelling && TRAVEL_RAKAAT in rakaatOptions -> TRAVEL_RAKAAT
            noDefault -> null
            else -> rakaatOptions.first()
        }
}

private const val TRAVEL_RAKAAT = 2
private const val OTHER_MIN = 2
private const val OTHER_MAX = 12

/**
 * Where the count stands, as shown while counting: rakaa 1 from takbir until
 * its two sujood are counted, capped at the last rakaa.
 */
data class CounterProgress(
    val sujoodCounted: Int,
    val rakaat: Int,
) {
    init {
        require(rakaat >= 1) { "rakaat must be at least 1" }
        require(sujoodCounted in 0..maxSujood) { "sujoodCounted $sujoodCounted outside 0..$maxSujood" }
    }

    val maxSujood: Int get() = rakaat * 2
    val complete: Boolean get() = sujoodCounted == maxSujood
    val rakaa: Int get() = minOf(sujoodCounted / 2 + 1, rakaat)

    /** Sujood counted in the current rakaa: 0, 1, or 2 once the count is complete. */
    val sujoodInRakaa: Int get() = if (complete) 2 else sujoodCounted - (rakaa - 1) * 2
}
