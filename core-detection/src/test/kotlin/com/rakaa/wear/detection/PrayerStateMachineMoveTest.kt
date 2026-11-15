package com.rakaa.wear.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * m7-15: [PrayerStateMachine.onMove], the gyro move signature setting the
 * posture inside a sujood stretch. Windows every 0.5 s, as the pipeline sends them.
 */
class PrayerStateMachineMoveTest {
    private val clock = FakeClock()
    private val sm = PrayerStateMachine(clock, PrayerType.FAJR)
    private val events = mutableListOf<PrayerEvent>()

    private fun windows(
        posture: Posture,
        count: Int,
    ) = repeat(count) {
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(posture)
    }

    private fun move(cm: Int) {
        events += sm.onMove(clock.nowNanos(), cm / 100.0)
    }

    private fun sajdas() = events.filterIsInstance<PrayerEvent.SajdaDetected>().map { it.ordinalInRakaa }

    @Test
    fun `a sit-up move splits one long sujood-like stretch into two sajdas`() {
        windows(Posture.SUJOOD, 4) // first sujood: confirmed
        move(-10) // sat up: the jalsa still reads as sujood
        windows(Posture.SUJOOD, 4) // jalsa: counts nothing
        assertEquals(listOf(1), sajdas())
        move(+18) // into the second sujood
        windows(Posture.SUJOOD, 4)
        assertEquals(listOf(1, 2), sajdas())
        assertTrue(events.contains(PrayerEvent.RakaaCompleted(1)))
    }

    @Test
    fun `without the move signature, the same stretch is one sajda (today's behaviour)`() {
        windows(Posture.SUJOOD, 12)
        assertEquals(listOf(1), sajdas())
    }

    @Test
    fun `the tashahhud, entered with the same downward move, never counts as a sajda`() {
        windows(Posture.SUJOOD, 4)
        move(-10)
        windows(Posture.SUJOOD, 2)
        move(+18)
        windows(Posture.SUJOOD, 4) // second sajda
        move(-8) // into the tashahhud
        windows(Posture.SUJOOD, 20) // a long, still, sujood-like sitting
        assertEquals(listOf(1, 2), sajdas())
    }

    @Test
    fun `standing up after sitting up from the first sajda credits the unseen second one`() {
        windows(Posture.SUJOOD, 4)
        move(-10) // sat up after sajda 1
        windows(Posture.SUJOOD, 2)
        windows(Posture.OTHER, 3) // the second sujood was too restless to register as a move
        move(+80) // stood up
        assertEquals(listOf(1, 2), sajdas())
        assertTrue(events.contains(PrayerEvent.RakaaCompleted(1)))
    }

    @Test
    fun `a second sujood too restless to confirm is credited as the wrist sits up out of it`() {
        windows(Posture.SUJOOD, 4)
        move(-10) // sat up after sajda 1
        windows(Posture.SUJOOD, 2)
        move(+15) // into the second sujood
        // The classifier flickers (as in 182045_418's sujood 4): never 0.8 s of SUJOOD.
        windows(Posture.OTHER, 2)
        windows(Posture.SUJOOD, 1)
        windows(Posture.OTHER, 2)
        assertEquals(listOf(1), sajdas())
        move(-5) // out of it, into the tashahhud: credited here, not at a later stand-up
        assertEquals(listOf(1, 2), sajdas())
        windows(Posture.SUJOOD, 10)
        move(+70) // stood up: nothing more
        assertEquals(listOf(1, 2), sajdas())
    }

    @Test
    fun `after a completed pair, an upward move out of the sitting doesn't start a sujood`() {
        windows(Posture.SUJOOD, 4)
        move(-10)
        windows(Posture.SUJOOD, 2)
        move(+18)
        windows(Posture.SUJOOD, 4) // pair complete
        move(-17) // middle tashahhud
        windows(Posture.SUJOOD, 10)
        move(+12) // shifting in the tashahhud, on the into-sujood cut
        windows(Posture.SUJOOD, 6)
        assertEquals(listOf(1, 2), sajdas())
    }

    @Test
    fun `standing up after a completed pair credits nothing`() {
        windows(Posture.SUJOOD, 4)
        move(-10)
        windows(Posture.SUJOOD, 2)
        move(+18)
        windows(Posture.SUJOOD, 4) // pair complete
        move(-8) // middle tashahhud
        windows(Posture.SUJOOD, 6)
        move(+80) // up for rakaa 3
        assertEquals(listOf(1, 2), sajdas())
    }

    @Test
    fun `a sajda counted mid-descent isn't counted again in the sujood it lands in`() {
        windows(Posture.SUJOOD, 3) // passing a sujood-like angle on the way down: confirmed early
        assertEquals(listOf(1), sajdas())
        windows(Posture.OTHER, 2) // still coming down
        move(-60) // the descent ends 1-2 s after that early count
        windows(Posture.SUJOOD, 6) // the real sujood
        assertEquals(listOf(1), sajdas())
    }

    @Test
    fun `a descent long after the last sajda changes nothing`() {
        windows(Posture.SUJOOD, 4)
        windows(Posture.OTHER, 10) // stood up, 5 s
        move(-60) // down for the next rakaa
        windows(Posture.SUJOOD, 4)
        assertEquals(listOf(1, 2), sajdas())
    }

    @Test
    fun `moves with no sajda in progress, or between the thresholds, change nothing`() {
        move(-10) // nothing confirmed yet
        move(+18)
        windows(Posture.SUJOOD, 4)
        move(+8) // neither a sit-up nor into sujood
        windows(Posture.SUJOOD, 6)
        assertEquals(listOf(1), sajdas())
    }

    @Test
    fun `leaving the sujood-like posture while sitting ends the sitting`() {
        windows(Posture.SUJOOD, 4)
        move(-10)
        windows(Posture.OTHER, 3) // stood up (1.5 s), no stand-up move seen
        windows(Posture.SUJOOD, 4) // a later sujood counts normally
        assertEquals(listOf(1, 2), sajdas())
    }
}
