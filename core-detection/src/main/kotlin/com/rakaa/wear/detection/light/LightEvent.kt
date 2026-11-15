package com.rakaa.wear.detection.light

/**
 * What [LightSujoodDetector] observed. The phone app reacts to these: the
 * count display, haptics and the after-count note.
 */
sealed interface LightEvent {
    /** A dark spell counted as a sujood. [count] is the total this prayer, 1-based. */
    data class SujoodCounted(
        val count: Int,
        val spell: DarkSpell,
    ) : LightEvent

    /** A dark spell that ended without counting. */
    data class SpellRejected(
        val spell: DarkSpell,
        val reason: RejectReason,
    ) : LightEvent

    /** LS-27: the room's light the detector compares against changed. */
    data class RoomChanged(
        val fromLux: Double,
        val toLux: Double,
        val reason: RoomChangeReason,
    ) : LightEvent

    /** LS-27: the room got too dark to trust the count. Emitted at most once per prayer. */
    data object RoomWentDark : LightEvent
}

/**
 * One dark spell, on the detector's clock (the times passed to
 * [LightSujoodDetector.onReading]). [darkestShare] is its darkest reading as a
 * share of the room. Used as ground truth for watch traces (m7-12).
 */
data class DarkSpell(
    val startMillis: Long,
    val endMillis: Long,
    val darkestShare: Double,
) {
    val durationMillis: Long get() = endMillis - startMillis
}

enum class RejectReason { CountFull, TooShort, NotDarkEnough }

enum class RoomChangeReason { Brighter, Dimmer, SteadyDarkSpell }
