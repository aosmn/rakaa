package com.rakaa.mobile.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backs the Advanced settings screen (m8-06). [settings] is null until loaded,
 * so the controls can't show defaults and then jump (qadaa-native shows them
 * only once loaded, for the same reason). Each setter returns its write's job
 * so tests can await it; the UI ignores it.
 */
@HiltViewModel
class AdvancedViewModel
    @Inject
    constructor(
        private val repository: CounterSettingsRepository,
    ) : ViewModel() {
        val settings: StateFlow<CounterSettings?> =
            repository.settings.stateIn(viewModelScope, SharingStarted.Eagerly, initialValue = null)

        fun setSensitivityPercent(percent: Int): Job = update { it.copy(sensitivityPercent = percent) }

        fun setMinSujoodMillis(millis: Long): Job = update { it.copy(minSujoodMillis = millis) }

        fun setLearnFirstRakaa(enabled: Boolean): Job = update { it.copy(learnFirstRakaa = enabled) }

        fun setVibration(vibration: CounterVibration): Job = update { it.copy(vibration = vibration) }

        fun setDimScreen(enabled: Boolean): Job = update { it.copy(dimScreen = enabled) }

        fun resetToDefaults(): Job = viewModelScope.launch { repository.resetAdvanced() }

        private fun update(change: (CounterSettings) -> CounterSettings): Job =
            viewModelScope.launch {
                repository.update(change)
            }
    }
