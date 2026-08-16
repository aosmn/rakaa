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
    fun `the 4th step within the window triggers`() {
        assertFalse(stepAt(0L))
        assertFalse(stepAt(300_000_000L))
        assertFalse(stepAt(600_000_000L))
        assertTrue(stepAt(900_000_000L))
    }

    @Test
    fun `a step older than the window no longer counts toward the total`() {
        val window = SessionEndDetector.DEFAULT_WINDOW_NANOS

        assertFalse(stepAt(0L)) // will age out
        assertFalse(stepAt(1_000_000_000L))
        assertFalse(stepAt(2_000_000_000L))
        // The first step (t=0) is now outside the window -- only 3 of the 4
        // steps so far are still within [windowNanos] of "now".
        assertFalse(stepAt(window + 1))
        // A genuine 4th-within-window step is needed to actually trigger.
        assertTrue(stepAt(window + 1_000_000_000L))
    }

    @Test
    fun `real on-device capture -- bursty step-detector delivery still triggers within the window`() {
        // adb shell dumpsys sensorservice, captured during an actual walk-away
        // on the real test device (m4-04 addendum): the Samsung Step Detector
        // fires in bursts, not a steady cadence. Relative offsets from the
        // first event (rounded to whole ms): 0, 94, 655, 4638, 4726, 7760.
        // The original "consecutive steps within 2s" model reset at the ~4s
        // burst gap and never reached 4 -- this is the regression guard that
        // the rolling-window replacement actually fixes it.
        assertFalse(stepAt(0L))
        assertFalse(stepAt(94_000_000L))
        assertFalse(stepAt(655_000_000L))
        assertTrue(stepAt(4_638_000_000L))
    }

    @Test
    fun `steps spread further apart than the window never accumulate toward 4`() {
        val window = SessionEndDetector.DEFAULT_WINDOW_NANOS
        assertFalse(stepAt(0L)) // 1 step
        assertFalse(stepAt(window + 1)) // the first step ages out on arrival -- back down to 1 step
        assertFalse(stepAt(window + 2)) // 2 steps (both still within the window of each other)
    }
}
