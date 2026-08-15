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
    ) : SessionState
}
