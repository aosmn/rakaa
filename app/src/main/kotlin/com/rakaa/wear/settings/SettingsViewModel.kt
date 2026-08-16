package com.rakaa.wear.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rakaa.wear.haptics.RakaaFeedbackMode
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Backs the Settings screen (m5-03). Every toggle here is "tap to cycle to
 * the next value" — matches this app's existing chip-list idiom
 * (`StartScreen`'s prayer picker, `OnboardingScreen`'s wizard) rather than
 * introducing a new UI control type (slider/checkbox) this codebase doesn't
 * use anywhere else yet.
 */
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val settingsRepository: SettingsRepository,
    ) : ViewModel() {
        // Eagerly, not WhileSubscribed -- the cycle*/toggle* functions below read
        // settings.value directly to compute "next," not just for display. With
        // WhileSubscribed, that upstream collection never even starts until
        // something actually subscribes to this StateFlow (e.g. Compose's
        // collectAsStateWithLifecycle) -- confirmed the hard way, not assumed: an
        // earlier version used WhileSubscribed and every cycle call read back the
        // same stale AppSettings() initial value forever in a plain unit test that
        // never subscribed, silently breaking every cycle-order test. A small,
        // rarely-visited settings store staying subscribed for the ViewModel's
        // whole lifetime costs nothing meaningful either way.
        val settings: StateFlow<AppSettings> =
            settingsRepository.settings.stateIn(
                scope = viewModelScope,
                started = SharingStarted.Eagerly,
                initialValue = AppSettings(),
            )

        // Every cycle*/toggle* function below returns the launched Job (ignored by
        // the real UI) purely so tests can `.join()` it -- SettingsRepository does
        // real DataStore I/O on its own dispatcher, which a fire-and-forget
        // `launch` a test never awaits could otherwise race past, the same
        // reasoning CalibrationWizardViewModel.onStartTapped()'s own doc comment
        // already covers in more detail.

        fun cycleRakaaFeedbackMode(): Job {
            val next =
                settings.value.haptics.rakaaFeedbackMode
                    .next()
            return viewModelScope.launch { settingsRepository.setRakaaFeedbackMode(next) }
        }

        fun toggleSajdaTick(): Job {
            val next = !settings.value.haptics.sajdaTickEnabled
            return viewModelScope.launch { settingsRepository.setSajdaTickEnabled(next) }
        }

        fun cycleInactivityTimeout(): Job {
            val next = settings.value.inactivityTimeoutMinutes.nextTimeoutMinutes()
            return viewModelScope.launch { settingsRepository.setInactivityTimeoutMinutes(next) }
        }

        fun cycleAmbientDimness(): Job {
            val next = settings.value.ambientDimGray.nextDimGray()
            return viewModelScope.launch { settingsRepository.setAmbientDimGray(next) }
        }

        private fun RakaaFeedbackMode.next(): RakaaFeedbackMode =
            when (this) {
                RakaaFeedbackMode.Off -> RakaaFeedbackMode.Count
                RakaaFeedbackMode.Count -> RakaaFeedbackMode.FinalCue
                RakaaFeedbackMode.FinalCue -> RakaaFeedbackMode.Off
            }

        private fun Int.nextTimeoutMinutes(): Int {
            val index = TIMEOUT_PRESETS_MINUTES.indexOf(this)
            val nextIndex = if (index == -1) 0 else (index + 1) % TIMEOUT_PRESETS_MINUTES.size
            return TIMEOUT_PRESETS_MINUTES[nextIndex]
        }

        private fun Int.nextDimGray(): Int {
            val index = DIM_GRAY_PRESETS.indexOf(this)
            val nextIndex = if (index == -1) 0 else (index + 1) % DIM_GRAY_PRESETS.size
            return DIM_GRAY_PRESETS[nextIndex]
        }

        private companion object {
            // DESIGN-WEAROS.md says "default 5" with no other values specified --
            // an undocumented-exact-value choice of a reasonable spread around it,
            // the same posture this codebase already takes for HapticsController's
            // rise-delay and similar unvalidated constants.
            val TIMEOUT_PRESETS_MINUTES = listOf(2, 5, 10, 15)

            // Dim / today's-existing-default / bright. AppSettings.DEFAULT_AMBIENT_DIM_GRAY
            // (0x66) is the middle preset, so "never touched this setting" and
            // "explicitly chose the middle option" are visually identical, deliberately.
            val DIM_GRAY_PRESETS = listOf(0x33, 0x66, 0x99)
        }
    }
