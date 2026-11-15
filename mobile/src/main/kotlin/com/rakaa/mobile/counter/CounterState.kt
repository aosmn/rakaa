package com.rakaa.mobile.counter

import com.rakaa.wear.detection.light.CounterPrayer
import com.rakaa.wear.detection.light.CounterProgress

/** The prayer being counted: which one, and how many rakaat. */
data class CountedPrayer(
    val prayer: CounterPrayer,
    val rakaat: Int,
) {
    val maxSujood: Int get() = rakaat * 2
}

/**
 * Where the counter is (m8-05), following qadaa-native's flow
 * (`docs/prayer-counter-2026-10.md` §4) without logging or Full day:
 * Setup → Countdown → (TooDark | Counting) → CountComplete → Correction → Setup.
 */
sealed interface CounterStage {
    data object Setup : CounterStage

    /** DND is on and the room is being measured. */
    data class Countdown(
        val counted: CountedPrayer,
        val secondsLeft: Int,
    ) : CounterStage

    data class TooDark(
        val counted: CountedPrayer,
    ) : CounterStage

    data class Counting(
        val counted: CountedPrayer,
        val progress: CounterProgress,
        /** Back was pressed: "End counting?" is showing. Counting carries on underneath. */
        val confirmingEnd: Boolean = false,
    ) : CounterStage

    /** The last sujood was counted. Still prayer: the final sitting and salam come after it. */
    data class CountComplete(
        val counted: CountedPrayer,
        val roomWentDark: Boolean,
    ) : CounterStage

    /**
     * After the count: the user can correct it with +/-. [prayerOver] turns true at the
     * first touch or when the app leaves the screen; until then this may be showing on the
     * timeout while the user is still sitting, so DND, keep-awake and dimming stay on.
     */
    data class Correction(
        val counted: CountedPrayer,
        val sujood: Int,
        val roomWentDark: Boolean,
        val prayerOver: Boolean,
    ) : CounterStage
}

/** Whether the user is (or may still be) praying: DND, keep-awake and dimming stay on. */
val CounterStage.inPrayer: Boolean
    get() =
        when (this) {
            is CounterStage.Countdown, is CounterStage.Counting, is CounterStage.CountComplete -> true
            is CounterStage.Correction -> !prayerOver
            CounterStage.Setup, is CounterStage.TooDark -> false
        }

/** Countdown and counting fill the screen in portrait, with nothing to tap. */
val CounterStage.fullScreen: Boolean
    get() = this is CounterStage.Countdown || this is CounterStage.Counting || this is CounterStage.CountComplete
