package com.rakaa.wear.session

import com.rakaa.wear.detection.PrayerType

/** Published by [SessionRepository]; observed by UI (m3-03) with no service binding required, per `PLAN.md` §3. */
sealed interface SessionState {
    data object NotRunning : SessionState

    data class Running(
        val prayerType: PrayerType,
        val rakaaCount: Int,
        val sajdaCount: Int,
        val startedAtElapsedRealtimeNanos: Long,
    ) : SessionState {
        /**
         * Sajdas confirmed within the *current* rakaa pair (0/1/2) — the
         * "first or second sajda?" doubt the ambient dots (m5-07) resolve,
         * distinct from [sajdaCount]'s running session total. Derived, not a
         * separate field this class stores: [sajdaCount] and [rakaaCount]
         * already carry everything needed, and they're kept in exact lockstep
         * by [SessionRepository.onEvent] the same way `PrayerStateMachine`'s
         * own internal `sajdasInCurrentPair` counter is — a completed pair
         * always advances both by the same amount at the same time, so this
         * can never go negative or exceed 2.
         */
        val sajdasInCurrentRakaa: Int
            get() = sajdaCount - rakaaCount * 2
    }
}
