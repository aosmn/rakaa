package com.rakaa.wear.session

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rakaa.wear.detection.Clock
import com.rakaa.wear.detection.PrayerType
import com.rakaa.wear.history.HistoryRepository
import com.rakaa.wear.navigation.ARG_PRAYER_TYPE
import com.rakaa.wear.settings.AppSettings
import com.rakaa.wear.settings.SettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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
 *
 * Plain constructor injection, one dependency per real collaborator (m5-04
 * added [HistoryRepository]) -- no grouping DTO invented just to dodge
 * detekt's `LongParameterList`, suppressed below instead.
 */
@HiltViewModel
@Suppress("LongParameterList")
class SessionViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val sessionRepository: SessionRepository,
        private val clock: Clock,
        private val sessionButtonSignal: SessionButtonSignal,
        settingsRepository: SettingsRepository,
        private val historyRepository: HistoryRepository,
        @ApplicationContext private val context: Context,
    ) : ViewModel() {
        val state: StateFlow<SessionState> = sessionRepository.state

        /**
         * m5-07: the ambient numeral/dots' dimness, read from the persisted
         * setting instead of a hardcoded color. Eagerly, not WhileSubscribed,
         * for the same reason `SettingsViewModel.settings` already is
         * (see that class's doc comment) -- though this one's only ever read
         * for display, not to compute a "next" value, Eagerly is still the
         * simpler, already-proven-safe choice here over re-deriving whether
         * WhileSubscribed's subscriber-gated startup is actually fine for a
         * screen that's always collecting (it likely is, but this avoids
         * re-litigating a hazard this codebase already found and fixed once).
         */
        val ambientDimGray: StateFlow<Int> =
            settingsRepository.settings
                .map { it.ambientDimGray }
                .stateIn(
                    scope = viewModelScope,
                    started = SharingStarted.Eagerly,
                    initialValue = AppSettings.DEFAULT_AMBIENT_DIM_GRAY,
                )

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
         * lifetime -- not expected in practice, just safe. That same "never
         * actually ran" case is also why history is only ever recorded here,
         * not for every [lastKnownRunning] there's real numbers for.
         *
         * `suspend`, and the history write below is a plain awaited call, not
         * `viewModelScope.launch` -- confirmed the hard way, not assumed: an
         * earlier fire-and-forget `viewModelScope.launch` version lost the
         * write on a real device every time, because `SessionScreen`'s own
         * caller immediately follows this call with a nav-args-driven
         * `navigate()` to Summary that pops Session off the back stack,
         * clearing this ViewModel and cancelling `viewModelScope` -- often
         * before the launched DataStore write had actually completed. Calling
         * `historyRepository.recordSession` directly here instead runs it on
         * `SessionScreen`'s own `LaunchedEffect` coroutine (the actual
         * caller), which isn't torn down until *after* this function returns
         * and the caller's own subsequent `onSessionEnded`/`navigate()` runs
         * -- the write is guaranteed to finish before the ViewModel that
         * could cancel it ever gets cleared.
         */
        suspend fun buildEndedSummary(): SessionSummary {
            val running =
                lastKnownRunning
                    ?: return SessionSummary(rakaaCount = 0, sajdaCount = 0, durationSeconds = 0L)
            val durationNanos = clock.nowNanos() - running.startedAtElapsedRealtimeNanos
            val summary =
                SessionSummary(
                    rakaaCount = running.rakaaCount,
                    sajdaCount = running.sajdaCount,
                    durationSeconds = max(0L, durationNanos / NANOS_PER_SECOND),
                )
            historyRepository.recordSession(
                prayerType = running.prayerType,
                rakaaCount = summary.rakaaCount,
                sajdaCount = summary.sajdaCount,
                durationSeconds = summary.durationSeconds,
            )
            return summary
        }

        private companion object {
            const val NANOS_PER_SECOND = 1_000_000_000L
        }
    }
