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

    /**
     * The real live-counting bug: a real on-device capture during an actual test session
     * showed 293 classified windows but only 1 confirmed sajda in ~146s -- almost every
     * genuine sujood hold was broken by a single `OTHER`-classified window landing right
     * before the sustained threshold, resetting the accumulated hold time to zero. This
     * exact pattern (two real `SUJOOD` windows, a single `OTHER` flicker, then `SUJOOD`
     * again -- the real captured cadence, ~0.5s apart) previously confirmed nothing at
     * all; it must now confirm exactly once.
     */
    @Test
    fun `a single OTHER-classified window mid-hold is tolerated -- the real captured live-counting bug`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN)

        val events = mutableListOf<PrayerEvent>()
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=0.5s, run starts, elapsed 0s
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=1.0s, elapsed 0.5s, below threshold
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.OTHER) // t=1.5s, single-window flicker -- tolerated, not a reset
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=2.0s, elapsed since t=0.5s run start: 1.5s, confirms

        assertEquals(listOf(PrayerEvent.SajdaDetected(ordinalInRakaa = 1)), events)
    }

    @Test
    fun `two consecutive OTHER-classified windows exceed the flicker tolerance and genuinely end the run`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN)

        val events = mutableListOf<PrayerEvent>()
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=0.5s, run starts
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.OTHER) // t=1.0s, gap since last real sample = 0.5s, tolerated
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.OTHER) // t=1.5s, gap = 1.0s >= 0.7s tolerance -- run genuinely ends
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=2.0s, a fresh run, elapsed 0s -- does not confirm

        assertTrue("the old (pre-gap) hold time must not carry over past a real stand-up", events.isEmpty())
    }

    @Test
    fun `confirmation still strictly requires a SUJOOD-classified window, even while a tolerated OTHER gap is open`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN)

        val events = mutableListOf<PrayerEvent>()
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=0.5s, run starts
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=1.0s, elapsed 0.5s
        clock.advanceSeconds(0.5)
        // t=1.5s, elapsed since run start = 1.0s (past the 0.8s threshold), but this window
        // is OTHER, not SUJOOD -- must not confirm from here, tolerated or not.
        events += sm.onPostureClassified(Posture.OTHER)

        assertTrue(events.isEmpty())
    }

    /**
     * The real 2026-08-22 field incident: two real 2-rakaat Fajr prayers, both missing the
     * second sajda of both rakaat. Root-caused from the on-device debug log -- a live jalsa
     * pause between two sajdas produced exactly one `OTHER` window with confidence 0.983
     * (`CalibrationMatcher` decisively identifying jalsa, not ambiguous noise), sandwiched
     * between confidently-`SUJOOD` windows -- and the old flicker tolerance silently bridged
     * it since a single window is well under 0.7s. See `handleOther`'s own doc comment.
     */
    @Test
    fun `a decisive jalsa OTHER window splits a merged double-sajda run -- the 2026-08-22 field incident`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.FAJR)

        val events = mutableListOf<PrayerEvent>()
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // sajda 1a confirms
        clock.advanceSeconds(0.5)
        // The real field value (21:56:06.228, confidence=0.983) -- a single window, well
        // within the old 0.7s flicker tolerance, but decisive per m7-09.
        events += sm.onPostureClassified(Posture.OTHER, confidence = 0.983)
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // sajda 1b, a genuinely fresh hold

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
    fun `an OTHER window at exactly the decisive threshold ends the run immediately, not tolerantly`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.FAJR)

        val events = mutableListOf<PrayerEvent>()
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // sajda 1 confirms
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.OTHER, confidence = 0.97) // exactly at the boundary
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // a genuinely fresh, independently-confirmed sajda 2

        assertEquals(
            listOf(
                PrayerEvent.SajdaDetected(ordinalInRakaa = 1),
                PrayerEvent.SajdaDetected(ordinalInRakaa = 2),
                PrayerEvent.RakaaCompleted(rakaaCount = 1),
            ),
            events,
        )
    }

    /**
     * Regression replay: [DEFAULT_DECISIVE_OTHER_CONFIDENCE] was originally set to 0.85
     * (matching `CalibrationMatcher.MATCH_THRESHOLD` directly), and this exact confidence
     * value (0.9643, the real single-window sensor-noise blip mid-hold in golden trace
     * `20260815_173044_860` @ t=164.0s) is what caught that as unsafe via the golden-trace
     * suite before it shipped -- see [DEFAULT_DECISIVE_OTHER_CONFIDENCE]'s own doc comment
     * for the full story. Comfortably clears 0.85 but must NOT clear the real (0.97) bar.
     */
    @Test
    fun `real sensor-noise confidence from the Asr-trace-2 regression is tolerated, not decisive`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.OPEN)

        val events = mutableListOf<PrayerEvent>()
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=0.5s, run starts
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=1.0s, elapsed 0.5s
        clock.advanceSeconds(0.5)
        // t=1.5s, single-window flicker at the real noise value -- must be tolerated exactly
        // like ordinary ambiguous noise, not end the run. If this were wrongly treated as
        // decisive, the run would end here and the next SUJOOD call would start a brand-new,
        // not-yet-confirmed run instead -- producing no event at all in this timeline, a
        // clearly different (and wrong) outcome from the one asserted below.
        events += sm.onPostureClassified(Posture.OTHER, confidence = 0.9643)
        clock.advanceSeconds(0.5)
        events += sm.onPostureClassified(Posture.SUJOOD) // t=2.0s, elapsed since t=0.5s run start: 1.5s, confirms

        assertEquals(listOf(PrayerEvent.SajdaDetected(ordinalInRakaa = 1)), events)
    }

    /**
     * The real 2026-08-23 field incident (m7-10), replayed: during a real, user-confirmed
     * 2-rakaat prayer, the ordinary rise-and-resettle between rakaa 1's own two sajdas read
     * as `RUKU_LIKE` at 0.987–0.991 for 3 consecutive windows (08:35:32.944–33.942) — a
     * genuine wrist dwell at the captured ruku orientation, not classifier noise (the
     * on-watch profile's ruku and jalsa centroids are 119° apart; verified in m7-10's
     * notes). m7-09's mid-pair reset treated it as a real ruku and wiped the half-pair, so
     * the second sajda re-registered as ordinal 1 and the rakaa was never credited
     * (`rakaa=0 sajda=2`). The identical burst on the pre-m7-09 build paired normally —
     * a direct A/B proving the reset itself caused the loss. This timeline must now pair.
     */
    @Test
    fun `a spurious RUKU_LIKE burst between two sajdas does not break their pairing -- the 2026-08-23 incident`() {
        val clock = FakeClock()
        val sm = PrayerStateMachine(clock, PrayerType.FAJR)

        val events = mutableListOf<PrayerEvent>()
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // sajda 1 confirms
        events += hold(sm, clock, Posture.OTHER, steps = 2) // rising, run ends
        events += hold(sm, clock, Posture.RUKU_LIKE, steps = 3) // the real field burst, mid-transition
        events += hold(sm, clock, Posture.OTHER, steps = 2) // settling back down
        events += hold(sm, clock, Posture.SUJOOD, steps = 3) // sajda 2 -- must complete the pair

        assertEquals(
            listOf(
                PrayerEvent.SajdaDetected(ordinalInRakaa = 1),
                PrayerEvent.SajdaDetected(ordinalInRakaa = 2),
                PrayerEvent.RakaaCompleted(rakaaCount = 1),
            ),
            events,
        )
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
