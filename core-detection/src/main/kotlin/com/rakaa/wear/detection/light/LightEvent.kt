package com.rakaa.wear.detection.light

/**
 * What [LightSujoodDetector] observed. The phone app reacts to these: the
 * count display, haptics and the after-count note.
 */
sealed interface LightEvent {
    /** A dark spell counted as a sujood. [count] is the total this prayer, 1-based. */
    data class SujoodCounted(
        val count: Int,
    ) : LightEvent

    /** A dark spell that ended without counting. [darkestShare] is its darkest reading as a share of the room. */
    data class SpellRejected(
        val durationMillis: Long,
        val darkestShare: Double,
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

enum class RejectReason { CountFull, TooShort, NotDarkEnough }

enum class RoomChangeReason { Brighter, Dimmer, SteadyDarkSpell }
