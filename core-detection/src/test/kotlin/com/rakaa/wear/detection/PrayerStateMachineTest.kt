package com.rakaa.wear.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerStateMachineTest {
    @Test
    fun `a sujood hold shorter than the sustained threshold never confirms a sajda`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN)

        val events = mutableListOf<PrayerEvent>()
        clock.advanceSeconds(0.3)
        events += sm.onPostureClassified(Posture.SUJOOD)
        clock.advanceSeconds(0.3)
        events += sm.onPostureClassified(Posture.OTHER)

        assertTrue(events.isEmpty())
    }

    @Test
    fun `a sujood hold crossing the sustained threshold confirms exactly one sajda, not one per window`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN)

        val events = mutableListOf<PrayerEvent>()
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=0.5s, run starts here, elapsed 0s
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=1.0s, elapsed 0.5s, below threshold
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=1.5s, elapsed 1.0s, crosses 0.8s
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=2.0s, still holding the same confirmed run

        assertEquals(listOf(PrayerEvent.SajdaDetected(ordinalInRakaa = 1)), events)
    }

    @Test
    fun `a brief flicker below the jalsa gap after a confirmed sajda does not confirm a second sajda`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN)

        val events = mutableListOf<PrayerEvent>()
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=0.5s, run starts here, elapsed 0s
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=1.0s, elapsed 0.5s, below threshold
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=1.5s, elapsed 1.0s, confirms sajda 1
        clock.advanceSeconds(0.2)
        events += sm.onPostureClassified(Posture.OTHER) // t=1.7s, classification hiccup
        clock.advanceSeconds(0.2)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=1.9s, gap since sajda end = 0.2s < 0.5s jalsa gap

        assertEquals(listOf(PrayerEvent.SajdaDetected(ordinalInRakaa = 1)), events)
    }

    @Test
    fun `a real jalsa gap lets the next sujood hold confirm as a distinct paired sajda`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.FAJR)

        val events = mutableListOf<PrayerEvent>()
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=0.5s, run starts here, elapsed 0s
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=1.0s, elapsed 0.5s, below threshold
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=1.5s, elapsed 1.0s, confirms sajda 1
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.OTHER) // t=2.0s, sajda 1 run ends here
        clock.advanceSeconds(0.6)
        events += sm.onPostureClassified(Posture.OTHER) // t=2.6s, still jalsa
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=3.1s, new run, gap since sajda 1 end = 1.1s >= 0.5s
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=3.6s, elapsed 0.5s into new run
        clock.advanceSeconds(0.3)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=3.9s, elapsed 0.8s, confirms sajda 2

        assertEquals(
            listOf(
                PrayerEvent.SajdaDetected(ordinalInRakaa = 1),
                PrayerEvent.SajdaDetected(ordinalInRakaa = 2),
                PrayerEvent.RakaaCompleted(rakaaCount = 1),
            ),
            events,
        )
    }

    @Test
    fun `a full 2-rakaa Fajr prayer fires PrayerCompleted after the second RakaaCompleted`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.FAJR)

        val events = runFullFajrPrayer(sm, clock)

        assertEquals(
            listOf(
                PrayerEvent.SajdaDetected(ordinalInRakaa = 1),
                PrayerEvent.SajdaDetected(ordinalInRakaa = 2),
                PrayerEvent.RakaaCompleted(rakaaCount = 1),
                PrayerEvent.SajdaDetected(ordinalInRakaa = 1),
                PrayerEvent.SajdaDetected(ordinalInRakaa = 2),
                PrayerEvent.RakaaCompleted(rakaaCount = 2),
                PrayerEvent.PrayerCompleted(rakaaCount = 2),
            ),
            events,
        )
    }

    @Test
    fun `sujood as-sahw after the prayer completes still fires SajdaDetected with no error or duplicate completion`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.FAJR)

        val events = runFullFajrPrayer(sm, clock).toMutableList()
        events += hold(sm, clock, Posture.OTHER, steps = 2) // settle after tashahhud
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // sajda as-sahw

        // The raw sajda count simply increments (ordinal 1 of a new, never-paired run) —
        // no error/correction event, matching the story's explicit tolerance for extras.
        assertEquals(PrayerEvent.SajdaDetected(ordinalInRakaa = 1), events.last())
        assertEquals(1, events.count { it is PrayerEvent.PrayerCompleted })
        assertEquals(2, events.count { it is PrayerEvent.RakaaCompleted })
    }

    @Test
    fun `a tilawah sajda before the first real sajda is a documented pairing quirk, not a crash`() {
        // The state machine has no semantic notion of "this sajda doesn't count toward a
        // rakaa" — it pairs whatever two confirmed sajdas come next, in order. A tilawah
        // (recitation) sajda occurring before the first rakaa's real sajda therefore pairs
        // with it, per DESIGN-WEAROS.md's "reported as sensor observations, never
        // judgments." This test documents that behavior rather than hiding it.
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN)

        val events = mutableListOf<PrayerEvent>()
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // tilawah sajda
        events += hold(sm, clock, Posture.OTHER, steps = 2) // stand back up, real gap
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // first real sajda

        assertEquals(
            listOf(
                PrayerEvent.SajdaDetected(ordinalInRakaa = 1),
                PrayerEvent.SajdaDetected(ordinalInRakaa = 2),
                PrayerEvent.RakaaCompleted(rakaaCount = 1),
            ),
            events,
        )
    }

    @Test
    fun `a mid-prayer pause well under the inactivity timeout does not fire it, and counting resumes normally`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN)

        val events = mutableListOf<PrayerEvent>()
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // sajda 1
        events += hold(sm, clock, Posture.OTHER, steps = 240) // 2 minutes of qiyam recitation
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // sajda 2

        assertTrue(events.none { it is PrayerEvent.InactivityTimeout })
        assertEquals(1, events.count { it is PrayerEvent.RakaaCompleted })
    }

    @Test
    fun `no sajda within the configured inactivity window fires InactivityTimeout exactly once`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN, inactivityTimeoutNanos = 2_000_000_000L)

        val events = hold(sm, clock, Posture.OTHER, steps = 6) // 3s of nothing but standing

        assertEquals(1, events.count { it is PrayerEvent.InactivityTimeout })
    }

    @Test
    fun `OPEN prayer type never fires PrayerCompleted no matter how many rakaat accumulate`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN)

        val events = mutableListOf<PrayerEvent>()
        repeat(3) {
            events += hold(sm, clock, Posture.SUJOOD, steps = 3)
            events += hold(sm, clock, Posture.OTHER, steps = 2)
            events += hold(sm, clock, Posture.SUJOOD, steps = 3)
            events += hold(sm, clock, Posture.OTHER, steps = 4)
        }

        assertEquals(3, events.count { it is PrayerEvent.RakaaCompleted })
        assertTrue(events.none { it is PrayerEvent.PrayerCompleted })
    }

    @Test
    fun `a RUKU_LIKE classification cancels an in-progress unconfirmed sujood run without confirming or erroring`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN)

        val events = mutableListOf<PrayerEvent>()
        clock.advanceSeconds(0.3)
        events += sm.onPostureClassified(Posture.SUJOOD)
        clock.advanceSeconds(0.3)
        events += sm.onPostureClassified(Posture.RUKU_LIKE)
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD)
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // elapsed since this fresh run: 0.5s, below threshold

        assertTrue(events.isEmpty())
    }

    /** Two full rakaat, well clear of every timing threshold, ending exactly at Fajr's expected count. */
    private fun runFullFajrPrayer(
        sm: PrayerStateMachine,
        clock: FakeClock,
    ): List<PrayerEvent> {
        val events = mutableListOf<PrayerEvent>()
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // rakaa 1, sajda 1
        events += hold(sm, clock, Posture.OTHER, steps = 2) // jalsa
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // rakaa 1, sajda 2 -> RakaaCompleted(1)
        events += hold(sm, clock, Posture.OTHER, steps = 4) // qiyam + ruku of rakaa 2
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // rakaa 2, sajda 1
        events += hold(sm, clock, Posture.OTHER, steps = 2) // jalsa
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // rakaa 2, sajda 2 -> completes the prayer
        return events
    }

    /** Feeds [posture] for [steps] windows at the real ~0.5s window cadence, collecting every emitted event. */
    private fun hold(
        sm: PrayerStateMachine,
        clock: FakeClock,
        posture: Posture,
        steps: Int,
        stepSeconds: Double = 0.5,
    ): List<PrayerEvent> {
        val events = mutableListOf<PrayerEvent>()
        repeat(steps) {
            clock.advanceSeconds(stepSeconds)
            events += sm.onPostureClassified(posture)
        }
        return events
    }
}
