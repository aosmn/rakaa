package com.rakaa.wear.tile

import com.rakaa.wear.detection.PrayerType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

/** Plain JUnit, no Android/Robolectric -- [inferLikelyPrayerType] is a pure function of [LocalTime]. */
class TimeOfDayPrayerInferenceTest {
    @Test
    fun `midnight to just before 5am infers ISHA`() {
        assertEquals(PrayerType.ISHA, inferLikelyPrayerType(LocalTime.parse("00:00")))
        assertEquals(PrayerType.ISHA, inferLikelyPrayerType(LocalTime.parse("04:59")))
    }

    @Test
    fun `5am to just before noon infers FAJR`() {
        assertEquals(PrayerType.FAJR, inferLikelyPrayerType(LocalTime.parse("05:00")))
        assertEquals(PrayerType.FAJR, inferLikelyPrayerType(LocalTime.parse("08:30")))
        assertEquals(PrayerType.FAJR, inferLikelyPrayerType(LocalTime.parse("11:59")))
    }

    @Test
    fun `noon to just before 3_30pm infers DHUHR`() {
        assertEquals(PrayerType.DHUHR, inferLikelyPrayerType(LocalTime.parse("12:00")))
        assertEquals(PrayerType.DHUHR, inferLikelyPrayerType(LocalTime.parse("15:29")))
    }

    @Test
    fun `3_30pm to just before 6pm infers ASR`() {
        assertEquals(PrayerType.ASR, inferLikelyPrayerType(LocalTime.parse("15:30")))
        assertEquals(PrayerType.ASR, inferLikelyPrayerType(LocalTime.parse("17:59")))
    }

    @Test
    fun `6pm to just before 7_30pm infers MAGHRIB`() {
        assertEquals(PrayerType.MAGHRIB, inferLikelyPrayerType(LocalTime.parse("18:00")))
        assertEquals(PrayerType.MAGHRIB, inferLikelyPrayerType(LocalTime.parse("19:29")))
    }

    @Test
    fun `7_30pm through end of day infers ISHA`() {
        assertEquals(PrayerType.ISHA, inferLikelyPrayerType(LocalTime.parse("19:30")))
        assertEquals(PrayerType.ISHA, inferLikelyPrayerType(LocalTime.parse("23:59")))
    }
}
