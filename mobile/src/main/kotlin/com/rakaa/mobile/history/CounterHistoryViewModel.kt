package com.rakaa.mobile.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class CounterHistoryUiState(
    val today: LocalDate,
    val zone: ZoneId,
    val sections: List<HistorySection>,
)

/** Backs the Counter history screen (m8-06). [state] is null until the history has loaded. */
@HiltViewModel
class CounterHistoryViewModel
    @Inject
    constructor(
        private val repository: CounterHistoryRepository,
        clock: Clock,
    ) : ViewModel() {
        val state: StateFlow<CounterHistoryUiState?> =
            repository.entries
                .map { entries ->
                    CounterHistoryUiState(
                        today = LocalDate.now(clock),
                        zone = clock.zone,
                        sections = historySections(entries, clock.zone),
                    )
                }.stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = null)

        /** Returns the write's job so tests can await it; the UI ignores it. */
        fun clear(): Job = viewModelScope.launch { repository.clear() }
    }
