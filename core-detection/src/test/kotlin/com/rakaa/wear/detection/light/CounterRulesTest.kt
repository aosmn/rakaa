package com.rakaa.wear.detection.light

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CounterRulesTest {
    @Test
    fun `room calibration takes the brightest countdown reading`() {
        val c = RoomCalibrator()
        listOf(80.0, 120.0, 30.0).forEach(c::onReading)
        assertEquals(RoomCalibration.Ready(120.0), c.result())
    }

    @Test
    fun `room calibration is too dark below 10 lux, or with no reading at all`() {
        assertEquals(RoomCalibration.TooDark, RoomCalibrator().result())
        val c = RoomCalibrator()
        c.onReading(9.5)
        assertEquals(RoomCalibration.TooDark, c.result())
        c.onReading(10.0)
        assertEquals(RoomCalibration.Ready(10.0), c.result())
    }

    @Test
    fun `default rakaat, with travelling shortening only the 4-rakaa prayers`() {
        val expected =
            mapOf(
                CounterPrayer.Fajr to (2 to 2),
                CounterPrayer.Dhuhr to (4 to 2),
                CounterPrayer.Asr to (4 to 2),
                CounterPrayer.Maghrib to (3 to 3),
                CounterPrayer.Isha to (4 to 2),
                CounterPrayer.Other to (2 to 2),
            )
        expected.forEach { (prayer, rakaat) ->
            assertEquals("$prayer at home", rakaat.first, prayer.defaultRakaat(travelling = false))
            assertEquals("$prayer travelling", rakaat.second, prayer.defaultRakaat(travelling = true))
        }
    }

    @Test
    fun `witr has no default, and other ranges 2 to 12`() {
        assertNull(CounterPrayer.Witr.defaultRakaat(travelling = false))
        assertNull(CounterPrayer.Witr.defaultRakaat(travelling = true))
        assertEquals(listOf(1, 3), CounterPrayer.Witr.rakaatOptions)
        assertEquals((2..12).toList(), CounterPrayer.Other.rakaatOptions)
    }

    @Test
    fun `progress reads rakaa 1 from takbir until its two sujood are counted`() {
        val shown = (0..8).map { CounterProgress(it, rakaat = 4).let { p -> p.rakaa to p.sujoodInRakaa } }
        assertEquals(
            listOf(1 to 0, 1 to 1, 2 to 0, 2 to 1, 3 to 0, 3 to 1, 4 to 0, 4 to 1, 4 to 2),
            shown,
        )
    }

    @Test
    fun `progress is complete only at the prayer's last sujood`() {
        assertFalse(CounterProgress(5, rakaat = 3).complete)
        assertTrue(CounterProgress(6, rakaat = 3).complete)
        assertTrue(CounterProgress(2, rakaat = 1).complete)
    }
}
