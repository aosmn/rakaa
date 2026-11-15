package com.rakaa.wear.detection.light

import com.rakaa.wear.detection.light.LightEvent.RoomChanged
import com.rakaa.wear.detection.light.LightEvent.RoomWentDark
import com.rakaa.wear.detection.light.LightEvent.SpellRejected
import com.rakaa.wear.detection.light.LightEvent.SujoodCounted
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Room is 100 lux throughout unless a test changes it; with the default 40%
 * sensitivity, "dark" is below 40 lux.
 */
class LightSujoodDetectorTest {
    private class Prayer(
        config: LightDetectionConfig = LightDetectionConfig(),
        maxSujood: Int = 8,
        roomLux: Double = ROOM,
    ) {
        val detector = LightSujoodDetector(config, maxSujood, roomLux, startMillis = 0)
        val events = mutableListOf<LightEvent>()

        fun at(
            t: Long,
            lux: Double,
        ) {
            events += detector.onReading(t, lux)
        }

        fun tick(t: Long) {
            events += detector.onTick(t)
        }

        /** A dark spell from [start] lasting [millis] at [lux], then the room's light back. */
        fun spell(
            start: Long,
            millis: Long,
            lux: Double = DEEP,
            lightLux: Double = ROOM,
        ) {
            at(start, lux)
            at(start + millis, lightLux)
        }

        fun counted() = events.filterIsInstance<SujoodCounted>().map { it.count }

        fun rejected() = events.filterIsInstance<SpellRejected>().map { it.reason }

        fun countedSpells() = events.filterIsInstance<SujoodCounted>().map { it.spell }
    }

    @Test
    fun `a 2_5s sujood counts once, when the light returns`() {
        val p = Prayer()
        p.at(1_000, DEEP)
        p.at(2_000, 4.0)
        p.tick(2_500)
        p.at(3_000, 6.0)
        assertTrue("nothing counts while still dark", p.counted().isEmpty())
        p.at(3_500, ROOM)
        assertEquals(listOf(1), p.counted())
        assertEquals(1, p.detector.count)
    }

    @Test
    fun `dark again within the flicker window is the same sujood, not a second one`() {
        val p = Prayer()
        p.spell(1_000, 1_000) // counted at 2_000
        p.at(2_150, DEEP) // 150ms later: a flicker
        p.at(3_500, ROOM)
        assertEquals(listOf(1), p.counted())
    }

    @Test
    fun `a short spell that continues after a flicker counts once the merged spell is long enough`() {
        val p = Prayer()
        p.spell(1_000, 500) // 0.5s: too short on its own
        p.at(1_600, DEEP) // flicker: same spell, which started at 1_000
        p.at(2_500, ROOM)
        assertEquals(listOf(RejectReason.TooShort), p.rejected())
        assertEquals(listOf(1), p.counted())
    }

    @Test
    fun `dark again after the flicker window is a new sujood`() {
        val p = Prayer()
        p.spell(1_000, 1_000)
        p.spell(2_300, 1_000)
        assertEquals(listOf(1, 2), p.counted())
    }

    @Test
    fun `a spell shorter than the shortest sujood is rejected, a passing hand`() {
        val p = Prayer()
        p.spell(1_000, 400)
        assertTrue(p.counted().isEmpty())
        assertEquals(listOf(RejectReason.TooShort), p.rejected())
    }

    @Test
    fun `the shortest sujood setting is respected`() {
        val p = Prayer(LightDetectionConfig(minSujoodMillis = 1_500))
        p.spell(1_000, 1_200)
        p.spell(5_000, 1_600)
        assertEquals(listOf(1), p.counted())
        assertEquals(listOf(RejectReason.TooShort), p.rejected())
    }

    @Test
    fun `a reading just above the sensitivity share is not dark`() {
        val p = Prayer(LightDetectionConfig(sensitivityPercent = 30))
        p.spell(1_000, 2_000, lux = 35.0) // dark at 40%, not at 30%
        assertTrue(p.counted().isEmpty())
        assertTrue(p.rejected().isEmpty())
    }

    @Test
    fun `the count stops at the prayer's sujood, so sujood al-sahw isn't counted`() {
        val p = Prayer(maxSujood = 2)
        p.spell(1_000, 1_000)
        p.spell(4_000, 1_000)
        p.spell(8_000, 1_000)
        assertEquals(listOf(1, 2), p.counted())
        assertEquals(listOf(RejectReason.CountFull), p.rejected())
    }

    @Test
    fun `LS-26 - from rakaa 2 a shallow lean shadow isn't counted, but a real sujood is`() {
        val p = Prayer(LightDetectionConfig(learnFirstRakaa = true), maxSujood = 4)
        p.spell(1_000, 1_500) // rakaa 1: share 0.05, the reference
        p.spell(5_000, 1_500)
        // cut-off = max(0.05 + (0.40 - 0.05) / 2, 0.1) = 0.225; the lean reaches only 0.30
        p.spell(10_000, 1_500, lux = LEAN)
        p.spell(15_000, 1_500)
        assertEquals(listOf(1, 2, 3), p.counted())
        assertEquals(listOf(RejectReason.NotDarkEnough), p.rejected())
    }

    @Test
    fun `LS-26 - the same lean counts in rakaa 1, where no sitting comes before it`() {
        val p = Prayer(LightDetectionConfig(learnFirstRakaa = true), maxSujood = 4)
        p.spell(1_000, 1_500, lux = LEAN)
        assertEquals(listOf(1), p.counted())
    }

    @Test
    fun `LS-26 off (the default) counts the lean shadow`() {
        val p = Prayer(maxSujood = 4)
        p.spell(1_000, 1_500)
        p.spell(5_000, 1_500)
        p.spell(10_000, 1_500, lux = LEAN)
        assertEquals(listOf(1, 2, 3), p.counted())
    }

    @Test
    fun `LS-26 doesn't filter a 1-rakaa prayer`() {
        val p = Prayer(LightDetectionConfig(learnFirstRakaa = true), maxSujood = 2)
        p.spell(1_000, 1_500)
        p.spell(5_000, 1_500, lux = LEAN)
        assertEquals(listOf(1, 2), p.counted())
    }

    @Test
    fun `LS-26 without a reference (rakaa 1 too shallow) filters nothing, so the prayer can't stall`() {
        val p = Prayer(LightDetectionConfig(learnFirstRakaa = true), maxSujood = 4)
        p.spell(1_000, 1_500, lux = LEAN) // share 0.30 > REFERENCE_MAX: not a reference
        p.spell(5_000, 1_500, lux = LEAN)
        p.spell(10_000, 1_500, lux = LEAN)
        assertEquals(listOf(1, 2, 3), p.counted())
    }

    @Test
    fun `LS-27 - a flash of brighter light doesn't raise the room`() {
        val p = Prayer()
        p.at(1_000, 500.0) // headlights
        p.at(1_500, ROOM) // back to the old room's light
        p.tick(4_000)
        assertTrue(p.events.none { it is RoomChanged })
        assertEquals(ROOM, p.detector.room, 0.0)
    }

    @Test
    fun `LS-27 - a brighter light that holds becomes the room, and darkness is judged against it`() {
        val p = Prayer()
        p.at(1_000, 500.0)
        p.tick(3_100) // held 2.1s
        assertEquals(listOf(RoomChanged(ROOM, 500.0, RoomChangeReason.Brighter)), p.events)
        p.spell(5_000, 1_000, lux = 150.0, lightLux = 500.0) // dark under 500 lux, not under 100
        assertEquals(listOf(1), p.counted())
    }

    @Test
    fun `LS-27 - the room falls only to the brightest light reading of the last minute, never during a sujood`() {
        val p = Prayer()
        p.at(1_000, 60.0)
        p.spell(10_000, 2_000, lightLux = 60.0)
        assertEquals("a minute hasn't passed", ROOM, p.detector.room, 0.0)
        p.at(62_500, 60.0)
        assertEquals(60.0, p.detector.room, 0.0)
        assertTrue(p.events.contains(RoomChanged(ROOM, 60.0, RoomChangeReason.Dimmer)))
    }

    @Test
    fun `LS-27 - a light switched off becomes the room, and the sujood inside that spell count once`() {
        val p = Prayer()
        p.at(1_000, 20.0) // a lamp goes off: dark against 100 lux, but steady
        p.at(20_000, 2.0) // a sujood inside it
        p.at(22_000, 20.0)
        assertTrue(p.counted().isEmpty())
        p.at(62_000, 20.0) // steady for a minute: the room, not a sujood
        assertEquals(20.0, p.detector.room, 0.0)
        assertTrue(p.events.contains(RoomChanged(ROOM, 20.0, RoomChangeReason.SteadyDarkSpell)))
        assertEquals(listOf(1), p.counted())

        p.spell(70_000, 1_500, lux = 3.0, lightLux = 20.0) // later sujood judged against 20 lux
        assertEquals(listOf(1, 2), p.counted())
        assertFalse(p.detector.roomWentDark)
    }

    @Test
    fun `LS-27 - a sujood counted before a flicker isn't counted again when its spell becomes the room`() {
        val p = Prayer()
        p.spell(1_000, 1_000) // counted at 2_000
        p.at(2_100, 3.0) // a flicker: the same sujood carries on...
        p.at(3_000, 20.0) // ...then a lamp goes off, so the spell never ends
        p.at(65_000, 20.0) // steady for a minute: the room; the replay sees the 3-lux dip
        assertEquals(20.0, p.detector.room, 0.0)
        assertEquals(listOf(1), p.counted())
    }

    @Test
    fun `LS-27 - a room near black for 2 minutes asks for a check after the count, once`() {
        val p = Prayer()
        p.at(1_000, 5.0) // below the stuck floor (10 lux): never taken as the room
        p.tick(60_000)
        assertFalse(p.detector.roomWentDark)
        p.tick(121_000)
        p.tick(123_000)
        assertTrue(p.detector.roomWentDark)
        assertEquals(1, p.events.count { it == RoomWentDark })
        assertTrue(p.counted().isEmpty())
    }

    @Test
    fun `LS-27 - the room dropping below 10 lux asks for a check`() {
        val p = Prayer(roomLux = 12.0)
        p.at(1_000, 8.0) // light, not dark: 8 >= 12 x 0.4
        p.at(62_000, 8.0)
        assertEquals(8.0, p.detector.room, 0.0)
        assertTrue(p.detector.roomWentDark)
    }

    @Test
    fun `counted and rejected spells carry their start, end and darkest share`() {
        val p = Prayer()
        p.spell(1_000, 2_500)
        p.spell(6_000, 300, lux = 20.0)
        assertEquals(listOf(DarkSpell(1_000, 3_500, 0.05)), p.countedSpells())
        val rejected = p.events.filterIsInstance<SpellRejected>().single()
        assertEquals(DarkSpell(6_000, 6_300, 0.2), rejected.spell)
    }

    @Test
    fun `a flicker-merged spell starts where the first part did`() {
        val p = Prayer()
        p.spell(1_000, 500) // too short alone
        p.at(1_600, DEEP) // flicker
        p.at(2_500, ROOM)
        assertEquals(listOf(DarkSpell(1_000, 2_500, 0.05)), p.countedSpells())
    }

    @Test
    fun `a sujood replayed after a light-off keeps its own times`() {
        val p = Prayer()
        p.at(1_000, 20.0)
        p.at(20_000, 2.0)
        p.at(22_000, 20.0)
        p.at(62_000, 20.0)
        assertEquals(listOf(DarkSpell(20_000, 22_000, 0.1)), p.countedSpells())
    }

    private companion object {
        const val ROOM = 100.0
        const val DEEP = 5.0 // a sujood: share 0.05
        const val LEAN = 30.0 // a forward lean: share 0.30, dark but shallow
    }
}
