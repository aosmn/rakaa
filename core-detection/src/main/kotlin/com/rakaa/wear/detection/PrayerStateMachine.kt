package com.rakaa.wear.detection

/**
 * Turns a stream of [Posture] classifications into [PrayerEvent]s. Safety-critical: a wrong
 * count directly contradicts the product's purpose, so every rule below is a deliberate
 * timing decision, not an incidental default.
 *
 * - A sujood hold must last >= [sustainedSujoodNanos] before it's confirmed as a sajda —
 *   filters out brief posture noise from ever registering as a full prostration.
 * - A single `OTHER`-classified window mid-hold, less than [sujoodFlickerToleranceNanos]
 *   since the last real `SUJOOD` sample, doesn't reset the accumulated hold time — see
 *   the m4-04-era addendum on the real on-device finding this exists to fix:
 *   `OTHER` means "no confident posture," not a decisive contrary signal, and real live
 *   classifier output flickers to it for a single window even mid-genuine-hold far more
 *   than offline golden-trace replay ever exercised. `RUKU_LIKE` is a genuine, decisive
 *   alternate posture and still resets the run immediately, with no tolerance — unchanged.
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
    private val sujoodFlickerToleranceNanos: Long = DEFAULT_SUJOOD_FLICKER_TOLERANCE_NANOS,
) {
    private var sujoodRunStartNanos: Long? = null
    private var sujoodRunConfirmed = false
    private var lastSujoodSampleNanos: Long? = null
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

        when (posture) {
            Posture.SUJOOD -> handleSujood(now, events)
            Posture.OTHER -> handleOther(now)
            Posture.RUKU_LIKE -> handleRukuLike(now)
        }

        return events
    }

    /**
     * No staleness/expiry check of its own, deliberately: [handleOther] is the *sole*
     * authority on when a run has gone stale (killing it via [endSujoodRun] once
     * [sujoodFlickerToleranceNanos] is exceeded). Every window is classified as exactly
     * one of `SUJOOD`/`OTHER`/`RUKU_LIKE`, so between any two `SUJOOD` windows every
     * intervening window already passed through [handleOther] or [handleRukuLike] — if
     * [sujoodRunStartNanos] is still non-null here, the run is guaranteed still fresh.
     * (An earlier version re-checked staleness here too, against [lastSujoodSampleNanos]
     * — redundant, and actively wrong: [lastSujoodSampleNanos] only advances on real
     * `SUJOOD` samples, so a *tolerated* `OTHER` window in between made this second
     * check see a gap [handleOther] had already correctly decided to forgive, forcing a
     * false reset mid-hold. A real live capture caught this producing a false rakaa —
     * see [PrayerStateMachineTest]'s dedicated regression case.)
     */
    private fun handleSujood(
        now: Long,
        events: MutableList<PrayerEvent>,
    ) {
        if (sujoodRunStartNanos == null) {
            val gapSinceLastSajda = lastConfirmedSajdaEndNanos?.let { now - it }
            sujoodRunStartNanos = now
            sujoodRunConfirmed = gapSinceLastSajda != null && gapSinceLastSajda < jalsaGapNanos
        }
        lastSujoodSampleNanos = now
        maybeConfirm(now, events)
    }

    /**
     * `OTHER` is ambiguous ("no confident posture"), not a decisive signal that the person
     * really stood up — tolerated for up to [sujoodFlickerToleranceNanos] since the last real
     * `SUJOOD` sample before the run is actually ended, unlike [handleRukuLike]. Deliberately
     * does *not* call [maybeConfirm] here, even while tolerated: confirmation still strictly
     * requires an actual `SUJOOD`-classified window, matching the original design contract —
     * this only buys the run continuity across one ambiguous window, not a second way to
     * confirm. (An earlier version also confirmed from here; it re-paired a real trailing
     * post-prayer sajda one window early on some golden traces and missed it on others —
     * the exact-window a confirmation lands on turns out to matter for those already-fragile,
     * hand-verified trailing-sajda cases, so this stays conservative.)
     */
    private fun handleOther(now: Long) {
        val runStart = sujoodRunStartNanos ?: return
        val lastRealSample = lastSujoodSampleNanos ?: runStart
        if (now - lastRealSample >= sujoodFlickerToleranceNanos) {
            endSujoodRun(lastRealSample)
        }
    }

    /** A genuine, decisive alternate posture — always ends an in-progress run immediately, no tolerance. */
    private fun handleRukuLike(now: Long) {
        if (sujoodRunStartNanos != null) {
            endSujoodRun(now)
        }
    }

    private fun maybeConfirm(
        now: Long,
        events: MutableList<PrayerEvent>,
    ) {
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

    private fun endSujoodRun(endNanos: Long) {
        if (sujoodRunConfirmed) {
            lastConfirmedSajdaEndNanos = endNanos
        }
        sujoodRunStartNanos = null
        sujoodRunConfirmed = false
        lastSujoodSampleNanos = null
    }

    companion object {
        const val DEFAULT_SUSTAINED_SUJOOD_NANOS = 800_000_000L
        const val DEFAULT_JALSA_GAP_NANOS = 500_000_000L
        const val DEFAULT_INACTIVITY_TIMEOUT_NANOS = 5 * 60 * 1_000_000_000L

        // Bridges exactly one flickered window at the real ~0.5s live window cadence
        // (observed jitter up to ~530ms) without also bridging two consecutive
        // non-SUJOOD windows (~1000ms+), which is much more likely a real stand-up.
        const val DEFAULT_SUJOOD_FLICKER_TOLERANCE_NANOS = 700_000_000L
    }
}
