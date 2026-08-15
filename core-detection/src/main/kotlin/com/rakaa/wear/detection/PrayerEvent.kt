package com.rakaa.wear.detection

/** Output of [PrayerStateMachine] — pure event objects, no side effects. */
sealed interface PrayerEvent {
    /**
     * A single confirmed sajda. [ordinalInRakaa] is 1 or 2 within its pair;
     * an unpaired extra sajda (sahw, tilawah) is always 1.
     */
    data class SajdaDetected(
        val ordinalInRakaa: Int,
    ) : PrayerEvent

    /** Two paired sajdas confirmed. [rakaaCount] is the cumulative count so far this session. */
    data class RakaaCompleted(
        val rakaaCount: Int,
    ) : PrayerEvent

    /** [PrayerType.expectedRakaat] reached — never fires for `OPEN`/`TARAWEEH`. */
    data class PrayerCompleted(
        val rakaaCount: Int,
    ) : PrayerEvent

    /** No sajda observed for the configured inactivity window; fires once per session. */
    data object InactivityTimeout : PrayerEvent
}
