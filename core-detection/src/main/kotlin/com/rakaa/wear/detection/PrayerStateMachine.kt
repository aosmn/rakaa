package com.rakaa.wear.detection

/**
 * Turns a stream of [Posture] classifications into [PrayerEvent]s. Safety-critical: a wrong
 * count directly contradicts the product's purpose, so every rule below is a deliberate
 * timing decision, not an incidental default.
 *
 * - A sujood hold must last >= [sustainedSujoodNanos] before it's confirmed as a sajda —
 *   filters out brief posture noise from ever registering as a full prostration.
 * - If posture flickers away from `SUJOOD` and back within < [jalsaGapNanos] of a *confirmed*
 *   sajda's end, it's treated as the same physical sajda continuing (a classification
 *   hiccup, not a real stand-sit-down), so it doesn't confirm a second sajda.
 * - Two confirmed sajdas pair into one [PrayerEvent.RakaaCompleted]; a sajda beyond a
 *   completed pair (sahw, tilawah) still fires [PrayerEvent.SajdaDetected] as ordinal 1 of
 *   the next pair — it just increments the raw count, exactly as the story requires, with
 *   no error/correction event.
 * - [PrayerEvent.InactivityTimeout] fires once, [inactivityTimeoutNanos] after the last
 *   confirmed sajda (or session start, if none yet) — matches `DESIGN-WEAROS.md` §"no sajda
 *   for N minutes (default 5)"; a long qiyam recitation between sajdas is normal and must
 *   not trip this.
 *
 * Called once per classified window (~every 0.5 s from [WindowFeatureExtractor], so the
 * timeout is checked as a side effect of ordinary posture calls — no separate ticker needed).
 */
class PrayerStateMachine(
    private val clock: Clock,
    private val prayerType: PrayerType,
    private val sustainedSujoodNanos: Long = DEFAULT_SUSTAINED_SUJOOD_NANOS,
    private val jalsaGapNanos: Long = DEFAULT_JALSA_GAP_NANOS,
    private val inactivityTimeoutNanos: Long = DEFAULT_INACTIVITY_TIMEOUT_NANOS,
) {
    private var sujoodRunStartNanos: Long? = null
    private var sujoodRunConfirmed = false
    private var lastConfirmedSajdaEndNanos: Long? = null
    private var sajdasInCurrentPair = 0
    private var rakaaCount = 0
    private var lastSajdaNanos = clock.nowNanos()
    private var timeoutFired = false
    private var prayerCompleted = false

    fun onPostureClassified(posture: Posture): List<PrayerEvent> {
        val now = clock.nowNanos()
        val events = mutableListOf<PrayerEvent>()

        if (!timeoutFired && now - lastSajdaNanos >= inactivityTimeoutNanos) {
            events += PrayerEvent.InactivityTimeout
            timeoutFired = true
        }

        if (posture == Posture.SUJOOD) {
            handleSujood(now, events)
        } else {
            handleNonSujood(now)
        }

        return events
    }

    private fun handleSujood(
        now: Long,
        events: MutableList<PrayerEvent>,
    ) {
        if (sujoodRunStartNanos == null) {
            val gapSinceLastSajda = lastConfirmedSajdaEndNanos?.let { now - it }
            sujoodRunStartNanos = now
            sujoodRunConfirmed = gapSinceLastSajda != null && gapSinceLastSajda < jalsaGapNanos
        }

        val runStart = sujoodRunStartNanos ?: return
        if (!sujoodRunConfirmed && now - runStart >= sustainedSujoodNanos) {
            confirmSajda(now, events)
        }
    }

    private fun confirmSajda(
        now: Long,
        events: MutableList<PrayerEvent>,
    ) {
        sujoodRunConfirmed = true
        lastSajdaNanos = now
        sajdasInCurrentPair += 1
        events += PrayerEvent.SajdaDetected(ordinalInRakaa = sajdasInCurrentPair)

        if (sajdasInCurrentPair >= 2) {
            rakaaCount += 1
            sajdasInCurrentPair = 0
            events += PrayerEvent.RakaaCompleted(rakaaCount)

            val expected = prayerType.expectedRakaat
            if (!prayerCompleted && expected != null && rakaaCount >= expected) {
                prayerCompleted = true
                events += PrayerEvent.PrayerCompleted(rakaaCount)
            }
        }
    }

    private fun handleNonSujood(now: Long) {
        if (sujoodRunStartNanos != null) {
            if (sujoodRunConfirmed) {
                lastConfirmedSajdaEndNanos = now
            }
            sujoodRunStartNanos = null
            sujoodRunConfirmed = false
        }
    }

    companion object {
        const val DEFAULT_SUSTAINED_SUJOOD_NANOS = 800_000_000L
        const val DEFAULT_JALSA_GAP_NANOS = 500_000_000L
        const val DEFAULT_INACTIVITY_TIMEOUT_NANOS = 5 * 60 * 1_000_000_000L
    }
}
