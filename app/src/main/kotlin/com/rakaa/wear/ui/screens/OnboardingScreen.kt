package com.rakaa.wear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Text
import com.rakaa.wear.calibration.CalibrationStage
import com.rakaa.wear.calibration.CalibrationWizardUiState
import com.rakaa.wear.calibration.CalibrationWizardViewModel
import com.rakaa.wear.calibration.CapturePhase
import com.rakaa.wear.ui.components.RakaaChip

/**
 * Onboarding calibration wizard (m5-01): two practice sujood holds (a quality
 * check gates each — `CalibrationWizardViewModel` handles the "try snugging
 * your strap" retry), then one practice ruku. Re-runnable any time from
 * `StartScreen`'s nav list (there's no first-run-only gate here) — the AC's
 * "re-runnable later from Settings" once `m5-03` exists is the same screen,
 * just a second entry point into it, not a separate flow.
 *
 * No countdown/progress UI during a capture — [CalibrationWizardViewModel]'s
 * own capture duration (~4s: warmup + real capture, `captureCalibrationSample`'s
 * doc comment) is short enough that a plain "Hold..." label is enough, matching
 * this app's established minimal-UI posture elsewhere (no numeric session
 * countdown either).
 */
@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: CalibrationWizardViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(SectionSpacing, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = state.headline())
        Text(text = state.detail())

        when {
            state.stage == CalibrationStage.DONE -> RakaaChip(text = "Finish", onClick = onFinished)
            state.phase == CapturePhase.TooNoisy -> RakaaChip(text = "Retry", onClick = { viewModel.onStartTapped() })
            state.phase == CapturePhase.Ready -> RakaaChip(text = "Start", onClick = { viewModel.onStartTapped() })
            // Capturing and Saving: no chip -- nothing for the user to tap mid-capture.
        }
    }
}

private fun CalibrationWizardUiState.headline(): String =
    when (stage) {
        CalibrationStage.SUJOOD_1 -> "Practice sujood (1 of 2)"
        CalibrationStage.SUJOOD_2 -> "Practice sujood (2 of 2)"
        CalibrationStage.RUKU -> "Practice ruku"
        CalibrationStage.SAVING -> "Saving"
        CalibrationStage.DONE -> "Calibration saved"
    }

private fun CalibrationWizardUiState.detail(): String =
    when {
        stage == CalibrationStage.SAVING -> "Just a moment..."
        stage == CalibrationStage.DONE -> "Detection is now tuned to you."
        // Tap Start *first* -- captureCalibrationSample (core-detection) deliberately
        // drops the first ~2s of windows after a capture begins specifically to give
        // time to get into position, then captures the following ~2s. The instruction
        // order below has to match that real mechanism: tapping Start is what starts
        // the ~2s countdown to get into position, not something done after already
        // being down in sujood/ruku, which isn't physically reachable.
        phase == CapturePhase.Capturing -> "Get into position now, then hold..."
        phase == CapturePhase.TooNoisy -> "Too much movement detected. Try snugging your strap, then retry."
        stage == CalibrationStage.RUKU -> "Tap Start, then get into ruku."
        else -> "Tap Start, then get into sujood."
    }

private val SectionSpacing = 8.dp
