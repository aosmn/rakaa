package com.rakaa.wear.calibration

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rakaa.wear.detection.Orientation
import com.rakaa.wear.detection.cosineSimilarity
import com.rakaa.wear.detection.defaultCalibrationProfile
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Which practice posture the wizard is currently on. m7-02: JALSA captured
 * first, deliberately — it's the reference every later stage's capture-quality
 * gate checks against, so it has to exist before a sujood-like-jalsa or
 * ruku-like-jalsa capture could ever be caught. See this class's own doc
 * comment for the full rationale.
 */
enum class CalibrationStage { JALSA, SUJOOD_1, SUJOOD_2, RUKU, SAVING, DONE }

/**
 * Where the current [CalibrationStage] is within its own capture cycle. Only
 * meaningful for the four practice stages.
 */
sealed interface CapturePhase {
    data object Ready : CapturePhase

    data object Capturing : CapturePhase

    /**
     * Every practice stage now gates on stillness (m7-02 extended this from
     * sujood-only to include JALSA too — a noisy jalsa capture would corrupt
     * the very reference later stages check against). [CalibrationWizardViewModel.onStartTapped]
     * re-does the *same* stage on retry, not the next one.
     */
    data object TooNoisy : CapturePhase

    /**
     * m7-01: the capture was still enough (didn't fail [TooNoisy]'s check) but its
     * *orientation* reads too close to another same-session capture from this wizard
     * run — a real, confirmed field failure mode: a "sujood" capture landing close
     * enough to jalsa that a saved profile built from it would miscount live prayer.
     * m7-02 changed *what* it's compared against (the user's own same-session jalsa
     * capture, never a borrowed default) but not this shape: same
     * re-do-the-same-stage retry as [TooNoisy], just a different, orientation-specific
     * reason.
     */
    data class PostureMismatch(
        val reason: PostureMismatchReason,
    ) : CapturePhase
}

/** Which same-session capture a rejected capture read as too close to, for [CapturePhase.PostureMismatch]'s copy. */
enum class PostureMismatchReason { JALSA_LIKE, SUJOOD_LIKE }

data class CalibrationWizardUiState(
    val stage: CalibrationStage = CalibrationStage.JALSA,
    val phase: CapturePhase = CapturePhase.Ready,
)

/**
 * Onboarding calibration wizard (m5-01, jalsa capture + relative gate added by
 * m7-02): one practice jalsa hold, two practice sujood holds averaged into one
 * stable centroid, then one practice ruku — see [CalibrationRepository]'s own doc
 * comment for exactly what gets persisted. [CalibrationSampleCapturer] abstracts
 * the real sensor capture so this class's actual state-machine logic
 * (retry-on-noisy, retry-on-mismatch, two-sample averaging, save-then-finish) is
 * unit-testable with a fake, without needing a real device.
 *
 * m7-02 rescope, from real on-device evidence (`m7-01`'s addendum): every capture
 * also runs a posture-quality gate (see [sujoodMismatch]/[rukuMismatch]) before
 * it's accepted, checked against **this same wizard session's own captures** —
 * never a different session's centroid. The original (m7-01) version of this gate
 * compared against [defaultCalibrationProfile]'s jalsa centroid, which on-device
 * verification the same day showed rejecting *genuine, properly-held*
 * prostrations: the user's real sujood had drifted to read 0.991 against a jalsa
 * centroid recorded five days earlier under different watch fit, while their
 * actual same-session sujood/jalsa separation was never in question. Cross-session
 * absolute orientations are unreliable on this device — a modest wrist-rotation
 * shift moves every posture's reading together — so the gate now only ever
 * compares vectors captured in the same session, which is immune to that drift by
 * construction.
 *
 * [POSTURE_MISMATCH_THRESHOLD] stays at the same 0.95 m7-01 chose, now applied to
 * same-session pairs: the [defaultCalibrationProfile] itself is a legitimate
 * same-session reference for that number (its sujood/ruku/jalsa all come from one
 * real Dhuhr trace — only `leanCentroid` is a separate trace) and its own
 * sujood-vs-jalsa similarity is ~0.885, comfortably under 0.95 — real separated
 * postures are expected to pass.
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

        private var jalsaCentroid: Orientation? = null
        private var firstSujoodCentroid: Orientation? = null

        /**
         * The wizard's only user-initiated action: "Start" on a fresh stage, or
         * "Retry" after [CapturePhase.TooNoisy]/[CapturePhase.PostureMismatch] — both
         * just re-run the current stage's capture. A no-op while already
         * [CapturePhase.Capturing], so a double-tap can't start two overlapping
         * captures. Returns the launched [Job] (ignored by the real UI) purely so
         * tests can `.join()` it — [CalibrationRepository.saveProfile] does real
         * DataStore I/O on its own dispatcher, which a fire-and-forget `launch` a
         * test never awaits could otherwise race past.
         */
        fun onStartTapped(): Job? {
            val isCapturing = _state.value.phase is CapturePhase.Capturing
            val isDone = _state.value.stage == CalibrationStage.DONE
            if (isCapturing || isDone) return null

            return viewModelScope.launch {
                _state.update { it.copy(phase = CapturePhase.Capturing) }
                val sample = capturer.capture()

                when (_state.value.stage) {
                    CalibrationStage.JALSA -> onJalsaCaptured(sample.centroid, sample.variance)
                    CalibrationStage.SUJOOD_1 -> onSujoodCaptured(sample.centroid, sample.variance, isFirst = true)
                    CalibrationStage.SUJOOD_2 -> onSujoodCaptured(sample.centroid, sample.variance, isFirst = false)
                    CalibrationStage.RUKU -> onRukuCaptured(sample.centroid)
                    CalibrationStage.SAVING, CalibrationStage.DONE -> Unit
                }
            }
        }

        private fun onJalsaCaptured(
            centroid: Orientation,
            variance: Double,
        ) {
            if (variance > defaultCalibrationProfile.stillnessVarianceThreshold) {
                _state.update { it.copy(phase = CapturePhase.TooNoisy) }
                return
            }

            // No mismatch check here: JALSA is the first capture of the session, so
            // there's nothing yet to compare it against -- it *becomes* the reference
            // every later stage's gate checks. Its own stillness gate above is this
            // stage's whole quality bar.
            jalsaCentroid = centroid
            _state.update { CalibrationWizardUiState(stage = CalibrationStage.SUJOOD_1) }
        }

        private fun onSujoodCaptured(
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

            val jalsa = requireNotNull(jalsaCentroid) { "SUJOOD reached with no jalsa centroid recorded" }
            if (sujoodMismatch(centroid, jalsa)) {
                _state.update { it.copy(phase = CapturePhase.PostureMismatch(PostureMismatchReason.JALSA_LIKE)) }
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
            val sujood =
                requireNotNull(firstSujoodCentroid) { "RUKU reached with no averaged sujood centroid recorded" }
            val jalsa = requireNotNull(jalsaCentroid) { "RUKU reached with no jalsa centroid recorded" }

            val mismatch = rukuMismatch(centroid, sujoodCentroid = sujood, jalsaCentroid = jalsa)
            if (mismatch != null) {
                _state.update { it.copy(phase = CapturePhase.PostureMismatch(mismatch)) }
                return
            }

            _state.update { it.copy(stage = CalibrationStage.SAVING) }

            calibrationRepository.saveProfile(sujoodCentroid = sujood, rukuCentroid = centroid, jalsaCentroid = jalsa)

            _state.update { CalibrationWizardUiState(stage = CalibrationStage.DONE) }
        }

        /**
         * A "sujood" capture that reads too close to this same session's own jalsa
         * capture — the one negative example available to check against by this point
         * (no lean capture exists to compare against either; see this class's own doc
         * comment for why that's an accepted gap, not an oversight).
         */
        private fun sujoodMismatch(
            centroid: Orientation,
            jalsaCentroid: Orientation,
        ): Boolean = cosineSimilarity(centroid, jalsaCentroid) >= POSTURE_MISMATCH_THRESHOLD

        /**
         * Symmetric protection for the ruku capture: checked against this session's
         * own just-averaged sujood centroid and its own jalsa capture. Picks whichever
         * is the *stronger* match when both happen to clear the threshold, mirroring
         * [CalibrationMatcher][com.rakaa.wear.detection.CalibrationMatcher]'s own
         * dominance logic rather than an arbitrary check order.
         */
        private fun rukuMismatch(
            centroid: Orientation,
            sujoodCentroid: Orientation,
            jalsaCentroid: Orientation,
        ): PostureMismatchReason? {
            val sujoodSimilarity = cosineSimilarity(centroid, sujoodCentroid)
            val jalsaSimilarity = cosineSimilarity(centroid, jalsaCentroid)
            return when {
                sujoodSimilarity < POSTURE_MISMATCH_THRESHOLD && jalsaSimilarity < POSTURE_MISMATCH_THRESHOLD -> null
                sujoodSimilarity >= jalsaSimilarity -> PostureMismatchReason.SUJOOD_LIKE
                else -> PostureMismatchReason.JALSA_LIKE
            }
        }

        private fun Orientation.average(other: Orientation) =
            Orientation(x = (x + other.x) / 2, y = (y + other.y) / 2, z = (z + other.z) / 2)

        companion object {
            /**
             * See this class's own doc comment for the full rationale: unchanged from
             * m7-01's value, now applied to same-session capture pairs instead of a
             * capture against a possibly-stale default centroid.
             */
            const val POSTURE_MISMATCH_THRESHOLD = 0.95
        }
    }
