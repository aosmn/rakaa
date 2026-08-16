package com.rakaa.wear.calibration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rakaa.wear.detection.Orientation
import com.rakaa.wear.detection.defaultCalibrationProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Which practice posture the wizard is currently on. */
enum class CalibrationStage { SUJOOD_1, SUJOOD_2, RUKU, SAVING, DONE }

/**
 * Where the current [CalibrationStage] is within its own capture cycle. Only
 * meaningful for the three practice stages.
 */
sealed interface CapturePhase {
    data object Ready : CapturePhase

    data object Capturing : CapturePhase

    /**
     * Sujood-only (AC3) — [CalibrationWizardViewModel.onStartTapped] re-does
     * the *same* stage on retry, not the next one.
     */
    data object TooNoisy : CapturePhase
}

data class CalibrationWizardUiState(
    val stage: CalibrationStage = CalibrationStage.SUJOOD_1,
    val phase: CapturePhase = CapturePhase.Ready,
)

/**
 * Onboarding calibration wizard (m5-01): two practice sujood holds averaged
 * into one stable centroid, then one practice ruku as the negative example —
 * see [CalibrationRepository]'s own doc comment for exactly what gets persisted
 * vs. inherited from [defaultCalibrationProfile]. [CalibrationSampleCapturer]
 * abstracts the real sensor capture so this class's actual state-machine logic
 * (retry-on-noisy, two-sample averaging, save-then-finish) is unit-testable
 * with a fake, without needing a real device.
 */
@HiltViewModel
class CalibrationWizardViewModel
    @Inject
    constructor(
        private val capturer: CalibrationSampleCapturer,
        private val calibrationRepository: CalibrationRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(CalibrationWizardUiState())
        val state: StateFlow<CalibrationWizardUiState> = _state.asStateFlow()

        private var firstSujoodCentroid: Orientation? = null
        private var rukuCentroid: Orientation? = null

        /**
         * The wizard's only user-initiated action: "Start" on a fresh stage, or
         * "Retry" after [CapturePhase.TooNoisy] — both just re-run the current
         * stage's capture. A no-op while already [CapturePhase.Capturing], so a
         * double-tap can't start two overlapping captures. Returns the launched
         * [Job] (ignored by the real UI) purely so tests can `.join()` it —
         * [CalibrationRepository.saveProfile] does real DataStore I/O on its own
         * dispatcher, which a fire-and-forget `launch` a test never awaits could
         * otherwise race past.
         */
        fun onStartTapped(): Job? {
            val isCapturing = _state.value.phase is CapturePhase.Capturing
            val isDone = _state.value.stage == CalibrationStage.DONE
            if (isCapturing || isDone) return null

            return viewModelScope.launch {
                _state.update { it.copy(phase = CapturePhase.Capturing) }
                val sample = capturer.capture()

                when (_state.value.stage) {
                    CalibrationStage.SUJOOD_1 -> onSujoodCaptured(sample.centroid, sample.variance, isFirst = true)
                    CalibrationStage.SUJOOD_2 -> onSujoodCaptured(sample.centroid, sample.variance, isFirst = false)
                    CalibrationStage.RUKU -> onRukuCaptured(sample.centroid)
                    CalibrationStage.SAVING, CalibrationStage.DONE -> Unit
                }
            }
        }

        private suspend fun onSujoodCaptured(
            centroid: Orientation,
            variance: Double,
            isFirst: Boolean,
        ) {
            // Reuses the shared, already cross-trace-validated threshold rather than
            // inventing a second magic number -- see captureCalibrationSample's own
            // doc comment for why this specific value is trustworthy for a gate like
            // this even though it isn't re-derived from the practice hold itself.
            if (variance > defaultCalibrationProfile.stillnessVarianceThreshold) {
                _state.update { it.copy(phase = CapturePhase.TooNoisy) }
                return
            }

            if (isFirst) {
                firstSujoodCentroid = centroid
                _state.update { CalibrationWizardUiState(stage = CalibrationStage.SUJOOD_2) }
            } else {
                val first =
                    requireNotNull(firstSujoodCentroid) { "SUJOOD_2 reached with no first sujood centroid recorded" }
                firstSujoodCentroid = first.average(centroid)
                _state.update { CalibrationWizardUiState(stage = CalibrationStage.RUKU) }
            }
        }

        private suspend fun onRukuCaptured(centroid: Orientation) {
            rukuCentroid = centroid
            _state.update { it.copy(stage = CalibrationStage.SAVING) }

            val sujood =
                requireNotNull(firstSujoodCentroid) { "RUKU reached with no averaged sujood centroid recorded" }
            calibrationRepository.saveProfile(sujoodCentroid = sujood, rukuCentroid = centroid)

            _state.update { CalibrationWizardUiState(stage = CalibrationStage.DONE) }
        }

        private fun Orientation.average(other: Orientation) =
            Orientation(x = (x + other.x) / 2, y = (y + other.y) / 2, z = (z + other.z) / 2)
    }
