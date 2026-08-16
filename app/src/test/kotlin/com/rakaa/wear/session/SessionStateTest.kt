package com.rakaa.wear.session

import com.rakaa.wear.detection.PrayerType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [SessionState.Running.sajdasInCurrentRakaa] (m5-07) — a plain, direct
 * proof of the derivation itself, independent of [SessionRepository]'s own
 * event-driven tests, which already exercise it indirectly.
 */
class SessionStateTest {
    @Test
    fun `zero sajdas and zero rakaat is zero`() {
        assertEquals(0, running(rakaaCount = 0, sajdaCount = 0).sajdasInCurrentRakaa)
    }

    @Test
    fun `one sajda into a fresh rakaa is one`() {
        assertEquals(1, running(rakaaCount = 0, sajdaCount = 1).sajdasInCurrentRakaa)
    }

    @Test
    fun `two sajdas confirmed but rakaaCount not yet advanced is two`() {
        // The instant SajdaDetected(ordinal=2) is processed but before the
        // immediately-following RakaaCompleted resets it -- both dots filled,
        // exactly as DESIGN-WEAROS.md describes before the reset.
        assertEquals(2, running(rakaaCount = 0, sajdaCount = 2).sajdasInCurrentRakaa)
    }

    @Test
    fun `resets to zero the instant rakaaCount advances to match`() {
        assertEquals(0, running(rakaaCount = 1, sajdaCount = 2).sajdasInCurrentRakaa)
    }

    @Test
    fun `a trailing extra sajda after the last completed rakaa reads as one`() {
        // m2-03's documented known-benign trailing extra sajda (sahw/tilawah) --
        // an unpaired ordinal-1 sajda beyond a prayer's expected total.
        assertEquals(1, running(rakaaCount = 4, sajdaCount = 9).sajdasInCurrentRakaa)
    }

    private fun running(
        rakaaCount: Int,
        sajdaCount: Int,
    ) = SessionState.Running(
        prayerType = PrayerType.DHUHR,
        rakaaCount = rakaaCount,
        sajdaCount = sajdaCount,
        startedAtElapsedRealtimeNanos = 0L,
    )
}
