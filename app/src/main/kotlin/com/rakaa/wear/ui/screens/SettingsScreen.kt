package com.rakaa.wear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.material.Text
import com.rakaa.wear.haptics.RakaaFeedbackMode
import com.rakaa.wear.settings.SettingsViewModel
import com.rakaa.wear.ui.components.RakaaChip

/**
 * Settings screen (m5-03): the three haptic toggles from `m4-05`, the
 * inactivity timeout, ambient numeral dimness (`m5-07`'s added scope — this
 * screen persists the choice; `m5-07` is what makes the ambient screen
 * actually read it), and a re-run-calibration entry point into `m5-01`'s
 * wizard. Every row is "tap to cycle to the next value" — no
 * slider/checkbox control exists anywhere else in this app, and a plain
 * chip list matches `StartScreen`/`OnboardingScreen`'s established idiom.
 */
@Composable
fun SettingsScreen(
    onNavigateToCalibration: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()

    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(RowSpacing),
    ) {
        item { Text(text = "Settings") }
        item {
            RakaaChip(
                text = "Feedback: ${settings.haptics.rakaaFeedbackMode.label()}",
                onClick = { viewModel.cycleRakaaFeedbackMode() },
            )
        }
        item {
            RakaaChip(
                text = "Sajda tick: ${if (settings.haptics.sajdaTickEnabled) "On" else "Off"}",
                onClick = { viewModel.toggleSajdaTick() },
            )
        }
        item {
            RakaaChip(
                text = "Timeout: ${settings.inactivityTimeoutMinutes} min",
                onClick = { viewModel.cycleInactivityTimeout() },
            )
        }
        item {
            RakaaChip(
                text = "Dimness: ${settings.ambientDimGray.dimnessLabel()}",
                onClick = { viewModel.cycleAmbientDimness() },
            )
        }
        item { RakaaChip(text = "Re-run calibration", onClick = onNavigateToCalibration) }
    }
}

private fun RakaaFeedbackMode.label(): String =
    when (this) {
        RakaaFeedbackMode.Off -> "Off"
        RakaaFeedbackMode.Count -> "Count"
        RakaaFeedbackMode.FinalCue -> "Final cue"
    }

private fun Int.dimnessLabel(): String =
    when {
        this < DIM_THRESHOLD -> "Dim"
        this > BRIGHT_THRESHOLD -> "Bright"
        else -> "Medium"
    }

private const val DIM_THRESHOLD = 0x66
private const val BRIGHT_THRESHOLD = 0x66

private val RowSpacing = 8.dp
