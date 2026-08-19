package com.rakaa.wear.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

/**
 * Backs the History screen (m5-04) -- a thin read-only wrapper over
 * [HistoryRepository.sessions]. Eagerly, matching [com.rakaa.wear.settings.SettingsViewModel.settings]
 * / [com.rakaa.wear.session.SessionViewModel.ambientDimGray]'s own established choice for a
 * small, rarely-visited DataStore-backed screen -- costs nothing meaningful
 * to stay subscribed for this ViewModel's whole lifetime.
 */
@HiltViewModel
class HistoryViewModel
    @Inject
    constructor(
        historyRepository: HistoryRepository,
    ) : ViewModel() {
        val sessions: StateFlow<List<PrayerSession>> =
            historyRepository.sessions.stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = emptyList(),
            )
    }
