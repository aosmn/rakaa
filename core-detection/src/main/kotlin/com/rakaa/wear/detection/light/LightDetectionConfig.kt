package com.rakaa.wear.detection.light

/**
 * Tuning for the phone's light-sensor counter. Every default is the value
 * qadaa-native's hand-tested counter uses (`src/features/LightSensor.js`), so
 * the port counts exactly as that one did. [sensitivityPercent] and
 * [minSujoodMillis] are the user's Advanced settings; the rest are fixed.
 */
data class LightDetectionConfig(
    /** A reading is dark below this share of the room's light, in percent. */
    val sensitivityPercent: Int = DEFAULT_SENSITIVITY_PERCENT,
    /** A dark spell shorter than this isn't a sujood (a passing hand). */
    val minSujoodMillis: Long = DEFAULT_MIN_SUJOOD_MILLIS,
    /** LS-26: learn from rakaa 1 how dark a sujood gets, and filter shallower spells after it. */
    val learnFirstRakaa: Boolean = false,
) {
    init {
        require(sensitivityPercent in SENSITIVITY_RANGE) {
            "sensitivity $sensitivityPercent% outside $SENSITIVITY_RANGE"
        }
        require(minSujoodMillis in MIN_SUJOOD_RANGE_MILLIS) {
            "min sujood ${minSujoodMillis}ms outside $MIN_SUJOOD_RANGE_MILLIS"
        }
    }

    internal val sensitivity: Double get() = sensitivityPercent / PERCENT

    companion object {
        private const val PERCENT = 100.0
        const val DEFAULT_SENSITIVITY_PERCENT = 40
        val SENSITIVITY_RANGE = 20..60
        const val DEFAULT_MIN_SUJOOD_MILLIS = 800L
        val MIN_SUJOOD_RANGE_MILLIS = 500L..2_000L

        /** Below this the room is too dark to tell a sujood from the room's own light. */
        const val MIN_ROOM_LUX = 10.0

        /** Dark again this soon after the light returned is the same sujood, not a new one. */
        const val FLICKER_MILLIS = 200L

        /** Seconds between tapping a prayer and counting; the room is measured meanwhile. */
        const val COUNTDOWN_SECONDS = 5

        /** How often [LightSujoodDetector.onTick] should run: Android reports the light only when it changes. */
        const val CHECK_MILLIS = 2_000L

        // LS-26: rakaa 1's sujood darker than REFERENCE_MAX set the reference;
        // the cut-off from rakaa 2 is never stricter than DEEP_FLOOR.
        internal const val REFERENCE_MAX = 0.25
        internal const val DEEP_FLOOR = 0.1

        // LS-27: the room rises after holding RISE_MILLIS (not a flash) and
        // falls only to the brightest light reading of the last ROOM_WINDOW_MILLIS.
        internal const val RISE_MILLIS = 2_000L
        internal const val ROOM_WINDOW_MILLIS = 60_000L

        // LS-27: a dark spell steady for STUCK_MILLIS and far brighter than a
        // sujood is the room getting darker (a light switched off).
        internal const val STUCK_MILLIS = 60_000L
        internal const val STUCK_STEADY = 1.5 // brightest / dimmest of the steady readings
        internal const val STUCK_REF_TIMES = 3.0 // steady readings >= 3x the LS-26 reference...
        internal const val STUCK_ROOM_SHARE = 0.1 // ...or, without one, >= 10% of the room
        internal const val STUCK_MIN_SHARE = 0.1 // the floor is never below this share...
        internal const val STUCK_BELOW_DARK = 0.8 // ...and stays below the darkness threshold

        /** Readings older than this are dropped from a spell (bounded memory). */
        internal const val SPELL_KEEP_MILLIS = 5 * STUCK_MILLIS
    }
}
