package com.rakaa.mobile.dnd

/**
 * Silences the phone while a count runs (m8-04): from the countdown until the
 * user's first touch after the count. The counter never counts without it,
 * since a call lighting up or buzzing under the forehead is exactly what it's for.
 */
interface PhoneDnd {
    fun isAccessGranted(): Boolean

    /**
     * Silences the phone for a prayer of [rakaat], ending on its own after
     * [safetyMinutes] even if the app dies. Replaces any silence left from an
     * earlier count. Throws [NoDndAccessException] without access, and rolls
     * back anything half-done if it fails.
     */
    fun start(rakaat: Int)

    /** Ends the silence. Safe to call any time, including when nothing is silenced. */
    fun stop()

    companion object {
        /** About 3 minutes per rakaa, plus time for a long dua afterwards (qadaa-native's `dndSafetyMinutes`). */
        fun safetyMinutes(rakaat: Int): Int = rakaat * MINUTES_PER_RAKAA + EXTRA_MINUTES

        private const val MINUTES_PER_RAKAA = 3
        private const val EXTRA_MINUTES = 10
    }
}

class NoDndAccessException : IllegalStateException("Do Not Disturb access isn't granted")
