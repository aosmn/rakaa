package com.rakaa.wear.session

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rakaa.wear.detection.Clock
import com.rakaa.wear.detection.PrayerType
import com.rakaa.wear.navigation.ARG_PRAYER_TYPE
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.max

/** The final numbers Summary shows — captured from the last known [SessionState.Running] once a session ends. */
data class SessionSummary(
    val rakaaCount: Int,
    val sajdaCount: Int,
    val durationSeconds: Long,
)

/**
 * Backs the Session screen (m3-03). Starts [SessionService] once, for the
 * prayer type read from navigation args — relies on the service's own
 * `collectJob == null` idempotency guard rather than re-checking
 * [SessionRepository.state] here, so a ViewModel recreation (config change)
 * can't double-start a session.
 *
 * Since m4-02 removed the last on-screen way to end a session by touch, and
 * m4-04's `SessionEndDetector` now stops [SessionService] itself (walk-away,
 * hardware button, or inactivity timeout) rather than this ViewModel doing
 * it, sessions only ever end server-side now. [lastKnownRunning] tracks the
 * running state continuously so [buildEndedSummary] has real numbers to
 * report once [state] has already flipped to [SessionState.NotRunning] and
 * [SessionRepository]'s own values are gone — `SessionScreen`'s job is
 * watching for exactly that transition and calling this at the right moment.
 *
 * [triggerManualEnd] (m4-04 addendum: the on-screen bottom-edge long-press
 * fallback, `PLAN.md` §6 risk 3) reuses the exact same manual-override signal
 * the hardware button already uses — one concept, two possible input sources.
 */
@HiltViewModel
class SessionViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val sessionRepository: SessionRepository,
        private val clock: Clock,
        private val sessionButtonSignal: SessionButtonSignal,
        @ApplicationContext private val context: Context,
    ) : ViewModel() {
        val state: StateFlow<SessionState> = sessionRepository.state

        private var lastKnownRunning: SessionState.Running? = null

        init {
            val prayerType =
                savedStateHandle
                    .get<String>(ARG_PRAYER_TYPE)
                    ?.let { name -> runCatching { PrayerType.valueOf(name) }.getOrNull() }
                    ?: PrayerType.OPEN
            val intent =
                Intent(context, SessionService::class.java)
                    .putExtra(SessionService.EXTRA_PRAYER_TYPE, prayerType.name)
            ContextCompat.startForegroundService(context, intent)

            viewModelScope.launch {
                state.collect { current ->
                    if (current is SessionState.Running) lastKnownRunning = current
                }
            }
        }

        /** The bottom-edge long-press fallback (m4-04 addendum) -- see this class's own doc comment. */
        fun triggerManualEnd() {
            sessionButtonSignal.onButtonPressed()
        }

        /**
         * Zeroed if no session was ever seen running in this ViewModel's
         * lifetime -- not expected in practice, just safe.
         */
        fun buildEndedSummary(): SessionSummary {
            val running =
                lastKnownRunning
                    ?: return SessionSummary(rakaaCount = 0, sajdaCount = 0, durationSeconds = 0L)
            val durationNanos = clock.nowNanos() - running.startedAtElapsedRealtimeNanos
            return SessionSummary(
                rakaaCount = running.rakaaCount,
                sajdaCount = running.sajdaCount,
                durationSeconds = max(0L, durationNanos / NANOS_PER_SECOND),
            )
        }

        private companion object {
            const val NANOS_PER_SECOND = 1_000_000_000L
        }
    }
