package com.rakaa.wear.tile

import com.rakaa.wear.detection.PrayerType
import java.time.LocalTime

/**
 * A simple time-of-day heuristic for the quick-start tile's (m5-05)
 * pre-selected prayer -- fixed, location-independent hour windows, not real
 * solar/prayer-time calculation (`DESIGN-WEAROS.md` §5: full prayer-times
 * integration is explicitly post-1.0). Deliberately a pure function of a
 * given [LocalTime] rather than reading the wall clock itself, so it's
 * plain-JUnit-testable with no Android/Robolectric dependency.
 *
 * Contiguous, gap-free windows covering the full day, roughly centered on
 * each prayer's typical local start time:
 * - 00:00–05:00 -> ISHA (previous night's window continuing past midnight)
 * - 05:00–12:00 -> FAJR
 * - 12:00–15:30 -> DHUHR
 * - 15:30–18:00 -> ASR
 * - 18:00–19:30 -> MAGHRIB
 * - 19:30–24:00 -> ISHA
 */
fun inferLikelyPrayerType(time: LocalTime): PrayerType =
    when {
        time < FAJR_START -> PrayerType.ISHA
        time < DHUHR_START -> PrayerType.FAJR
        time < ASR_START -> PrayerType.DHUHR
        time < MAGHRIB_START -> PrayerType.ASR
        time < ISHA_START -> PrayerType.MAGHRIB
        else -> PrayerType.ISHA
    }

// LocalTime.parse (a String literal), not LocalTime.of(hour, minute) (two
// magic-number ints per line) -- also just reads directly as the same HH:mm
// this doc comment above already states each window in.
private val FAJR_START: LocalTime = LocalTime.parse("05:00")
private val DHUHR_START: LocalTime = LocalTime.parse("12:00")
private val ASR_START: LocalTime = LocalTime.parse("15:30")
private val MAGHRIB_START: LocalTime = LocalTime.parse("18:00")
private val ISHA_START: LocalTime = LocalTime.parse("19:30")
