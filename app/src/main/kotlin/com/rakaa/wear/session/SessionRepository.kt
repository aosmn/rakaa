package com.rakaa.wear.session

import com.rakaa.wear.detection.Clock
import com.rakaa.wear.detection.PrayerEvent
import com.rakaa.wear.detection.PrayerType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Singleton source of truth for live session state, per `PLAN.md` §3
 * (`SessionService` "publishes state through a singleton `SessionRepository`,
 * no binding needed"). [SessionService] is the only writer; UI (m3-03) reads
 * [state] reactively. Depends only on [Clock] (a pure `core-detection` type),
 * so this is fully testable without Android/Robolectric.
 */
@Singleton
class SessionRepository
    @Inject
    constructor(
        private val clock: Clock,
    ) {
        private val _state = MutableStateFlow<SessionState>(SessionState.NotRunning)
        val state: StateFlow<SessionState> = _state.asStateFlow()

        fun startSession(prayerType: PrayerType) {
            _state.value =
                SessionState.Running(
                    prayerType = prayerType,
                    rakaaCount = 0,
                    sajdaCount = 0,
                    startedAtElapsedRealtimeNanos = clock.nowNanos(),
                )
        }

        /** No-op if a session isn't running — a late/stray event after [endSession] shouldn't resurrect stale state. */
        fun onEvent(event: PrayerEvent) {
            val current = _state.value as? SessionState.Running ?: return
            _state.value =
                when (event) {
                    is PrayerEvent.SajdaDetected -> current.copy(sajdaCount = current.sajdaCount + 1)
                    is PrayerEvent.RakaaCompleted -> current.copy(rakaaCount = event.rakaaCount)
                    // Deliberately no-ops: PrayerCompleted's count already arrived via
                    // RakaaCompleted; InactivityTimeout is m4-04's session-end concern to
                    // act on, not this repository's.
                    is PrayerEvent.PrayerCompleted -> current
                    PrayerEvent.InactivityTimeout -> current
                }
        }

        fun endSession() {
            _state.value = SessionState.NotRunning
        }
    }
