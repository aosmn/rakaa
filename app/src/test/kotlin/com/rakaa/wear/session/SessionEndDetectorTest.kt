package com.rakaa.wear.session

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionEndDetectorTest {
    private val clock = FakeClock(nanos = 0L)
    private val detector = SessionEndDetector(clock)

    private fun stepAt(nanos: Long): Boolean {
        clock.advanceTo(nanos)
        return detector.onStepDetected()
    }

    @Test
    fun `fewer than 4 steps never triggers`() {
        assertFalse(stepAt(0L))
        assertFalse(stepAt(300_000_000L))
        assertFalse(stepAt(600_000_000L))
    }

    @Test
    fun `the 4th consecutive step triggers`() {
        assertFalse(stepAt(0L))
        assertFalse(stepAt(300_000_000L))
        assertFalse(stepAt(600_000_000L))
        assertTrue(stepAt(900_000_000L))
    }

    @Test
    fun `a gap longer than the step-gap threshold resets the count`() {
        assertFalse(stepAt(0L)) // count=1
        assertFalse(stepAt(300_000_000L)) // count=2

        val afterGap = 300_000_000L + SessionEndDetector.DEFAULT_STEP_GAP_NANOS + 1
        assertFalse(stepAt(afterGap)) // gap exceeded -- resets to count=1
        assertFalse(stepAt(afterGap + 300_000_000L)) // count=2
        assertFalse(stepAt(afterGap + 600_000_000L)) // count=3
        assertTrue(stepAt(afterGap + 900_000_000L)) // count=4
    }

    @Test
    fun `a gap exactly at the threshold still counts as consecutive`() {
        val gap = SessionEndDetector.DEFAULT_STEP_GAP_NANOS

        assertFalse(stepAt(0L)) // count=1
        assertFalse(stepAt(gap)) // now - last == gap, the boundary is inclusive -- count=2
        assertFalse(stepAt(gap * 2)) // count=3
        assertTrue(stepAt(gap * 3)) // count=4
    }
}
