package com.rakaa.wear.history

import com.rakaa.wear.detection.PrayerType

/**
 * One completed session, as shown on the History screen (m5-04). Built by
 * [HistoryRepository] from persisted `PrayerSessionProto` entries -- exactly
 * what a completed session needs to display, nothing a live one
 * (`SessionState.Running`) doesn't already track and hand off at the end.
 */
data class PrayerSession(
    val prayerType: PrayerType,
    val rakaaCount: Int,
    val sajdaCount: Int,
    val durationSeconds: Long,
    val endedAtEpochMillis: Long,
) {
    /**
     * `DESIGN-WEAROS.md` §2's "odd sajda count" / "unmatched posture events"
     * anomaly categories collapse into this single, honestly-derivable check:
     * a completed rakaa always pairs exactly 2 sajdas
     * (`SessionState.Running.sajdasInCurrentRakaa` never exceeds that before
     * a `RakaaCompleted` event fires and resets it), so an odd [sajdaCount]
     * can only mean one sajda was recorded that never got paired into a
     * completed rakaa before the session ended. Surfaced on the History
     * screen (AC4) as a neutral sensor observation, never as a claim the
     * prayer itself was invalid -- an interrupted or early-ended session
     * hitting this is completely normal, not an error.
     */
    val hasUnmatchedSajda: Boolean get() = sajdaCount % 2 != 0
}
