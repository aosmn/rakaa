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
import com.rakaa.wear.calibration.PostureMismatchReason
import com.rakaa.wear.ui.components.RakaaChip

/**
 * Onboarding calibration wizard (m5-01, jalsa stage added by m7-02): one
 * practice jalsa hold, two practice sujood holds, then one practice ruku —
 * every practice stage's stillness gates and `CalibrationWizardViewModel`'s
 * posture-mismatch gate handle their own "try snugging your strap"/retry
 * prompts. Re-runnable any time from `StartScreen`'s nav list (there's no
 * first-run-only gate here) — the AC's "re-runnable later from Settings" once
 * `m5-03` exists is the same screen, just a second entry point into it, not a
 * separate flow.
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
            // TooNoisy and PostureMismatch both retry the same, current stage -- one Retry chip
            // covers both, same as CalibrationWizardViewModel.onStartTapped() already does.
            state.phase == CapturePhase.TooNoisy || state.phase is CapturePhase.PostureMismatch ->
                RakaaChip(text = "Retry", onClick = { viewModel.onStartTapped() })
            state.phase == CapturePhase.Ready -> RakaaChip(text = "Start", onClick = { viewModel.onStartTapped() })
            // Capturing and Saving: no chip -- nothing for the user to tap mid-capture.
        }
    }
}

internal fun CalibrationWizardUiState.headline(): String =
    when (stage) {
        CalibrationStage.JALSA -> "Practice sitting (jalsa)"
        CalibrationStage.SUJOOD_1 -> "Practice sujood (1 of 2)"
        CalibrationStage.SUJOOD_2 -> "Practice sujood (2 of 2)"
        CalibrationStage.RUKU -> "Practice ruku"
        CalibrationStage.SAVING -> "Saving"
        CalibrationStage.DONE -> "Calibration saved"
    }

/**
 * `internal`, not `private`, so [OnboardingScreenTest] can exercise this
 * state→copy mapping directly (m5-08) -- no Compose/Robolectric needed for
 * plain string logic.
 *
 * m5-08: each stage's `Ready`-phase text now also acknowledges the capture
 * that just landed the wizard there (SUJOOD_2/RUKU/SAVING's own `Ready`/
 * entry state is *only* ever reached right after the previous capture
 * succeeds -- there's no other path into it -- so folding a "Nice, that
 * worked" acknowledgment into that state's own steady-state text needs no
 * new transient UI state of its own; the existing (stage, phase) pair
 * already fully determines it). Found on real on-device use of `m5-01`'s
 * wizard: a successful capture previously jumped straight to the next
 * stage's bare prompt with no acknowledgment anything had registered.
 */
internal fun CalibrationWizardUiState.detail(): String =
    when {
        stage == CalibrationStage.SAVING -> "Nice — ruku captured. Saving your calibration..."
        stage == CalibrationStage.DONE -> "Detection is now tuned to you."
        // Tap Start *first* -- captureCalibrationSample (core-detection) deliberately
        // drops the first ~2s of windows after a capture begins specifically to give
        // time to get into position, then captures the following ~2s. The instruction
        // order below has to match that real mechanism: tapping Start is what starts
        // the ~2s countdown to get into position, not something done after already
        // being down in sujood/ruku, which isn't physically reachable.
        phase == CapturePhase.Capturing -> "Get into position now, then hold..."
        phase == CapturePhase.TooNoisy -> "Too much movement detected. Try snugging your strap, then retry."
        // m7-01: a *still* capture that's still the wrong posture -- distinct copy from
        // TooNoisy above, since "snug your strap" is the wrong advice for a real but
        // mis-posed hold. Checked before the stage-specific Ready copy below, since a
        // PostureMismatch on RUKU must not fall through to RUKU's own "Nice, both
        // sujoods captured" Ready-phase acknowledgment.
        phase is CapturePhase.PostureMismatch -> postureMismatchDetail(stage, phase.reason)
        stage == CalibrationStage.RUKU ->
            "Nice — both sujoods captured. Stand up, then tap Start when you're ready for ruku."
        stage == CalibrationStage.SUJOOD_2 ->
            "Nice — first sujood captured. Stand up, then tap Start when you're ready for the second one."
        stage == CalibrationStage.SUJOOD_1 ->
            "Nice — sitting position captured. Get down into a full prostration, then tap Start when you're ready."
        else -> "Tap Start, then sit as you would between two sajdas."
    }

/**
 * [PostureMismatchReason.SUJOOD_LIKE] only ever fires during [CalibrationStage.RUKU]
 * ([CalibrationWizardViewModel]'s own mismatch checks are the only caller) —
 * [JALSA_LIKE] is the one reason reachable from both a sujood stage and RUKU, so
 * it's the only branch that needs [stage] at all.
 */
private fun postureMismatchDetail(
    stage: CalibrationStage,
    reason: PostureMismatchReason,
): String =
    when (reason) {
        PostureMismatchReason.JALSA_LIKE ->
            if (stage == CalibrationStage.RUKU) {
                "That looked more like a sitting position than a bow. " +
                    "Stand and bend forward with your back flat, then retry."
            } else {
                "That looked more like a sitting position than a prostration. " +
                    "Go all the way down, forehead near the floor, then retry."
            }
        PostureMismatchReason.SUJOOD_LIKE ->
            "That looked more like a prostration than a bow. Keep your back flat, not all the way down, then retry."
    }

private val SectionSpacing = 8.dp
