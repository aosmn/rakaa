package com.rakaa.mobile.history

import com.rakaa.wear.detection.light.CounterPrayer

/**
 * One count that reached Count complete. [detected] is what the phone counted;
 * [sujood] is what the user corrected it to afterwards (equal when uncorrected).
 */
data class CounterEntry(
    val id: String,
    val prayer: CounterPrayer,
    val rakaat: Int,
    val sujood: Int,
    val detected: Int,
    val completedAtEpochMillis: Long,
) {
    val corrected: Boolean get() = sujood != detected
}
