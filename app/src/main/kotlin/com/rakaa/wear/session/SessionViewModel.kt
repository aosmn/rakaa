package com.rakaa.wear.session

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.rakaa.wear.detection.Clock
import com.rakaa.wear.detection.PrayerType
import com.rakaa.wear.navigation.ARG_PRAYER_TYPE
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import kotlin.math.max

/** The final numbers Summary shows — captured once, at [SessionViewModel.endSession]. */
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
 */
@HiltViewModel
class SessionViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val sessionRepository: SessionRepository,
        private val clock: Clock,
        @ApplicationContext private val context: Context,
    ) : ViewModel() {
        val state: StateFlow<SessionState> = sessionRepository.state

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
        }

        /**
         * Captures the final counts *before* stopping the service — [SessionService.onDestroy]
         * resets [SessionRepository] back to [SessionState.NotRunning], so those numbers must be
         * read here, not re-derived from the repository afterward.
         */
        fun endSession(): SessionSummary {
            val summary =
                when (val current = state.value) {
                    is SessionState.Running -> {
                        val durationNanos = clock.nowNanos() - current.startedAtElapsedRealtimeNanos
                        SessionSummary(
                            rakaaCount = current.rakaaCount,
                            sajdaCount = current.sajdaCount,
                            durationSeconds = max(0L, durationNanos / NANOS_PER_SECOND),
                        )
                    }
                    SessionState.NotRunning -> SessionSummary(rakaaCount = 0, sajdaCount = 0, durationSeconds = 0L)
                }
            context.stopService(Intent(context, SessionService::class.java))
            return summary
        }

        private companion object {
            const val NANOS_PER_SECOND = 1_000_000_000L
        }
    }
