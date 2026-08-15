package com.rakaa.wear.debug

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Text

@Composable
fun TraceRecorderScreen(
    onDone: () -> Unit,
    viewModel: TraceRecorderViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    // Wear OS hands the display to the watch face after a period of no touch —
    // harmless for the recording itself (TraceRecordingService keeps collecting
    // regardless, see its doc comment), but confusing for a tester watching the
    // sample count. Keeping the screen on while actively recording avoids both
    // the display timing out and the resulting watch-face takeover.
    KeepScreenOn(enabled = uiState.phase == RecordingPhase.RECORDING)

    when (uiState.phase) {
        RecordingPhase.IDLE ->
            IdleContent(
                uiState = uiState,
                onWristSelected = viewModel::selectWrist,
                onStrapFitSelected = viewModel::selectStrapFit,
                onPrayerTypeCycled = viewModel::cyclePrayerType,
                onStart = viewModel::startRecording,
            )
        RecordingPhase.RECORDING ->
            RecordingContent(
                uiState = uiState,
                onStop = viewModel::stopAndSave,
                onCancel = viewModel::cancelRecording,
            )
        RecordingPhase.SAVED ->
            SavedContent(
                uiState = uiState,
                onDone = onDone,
            )
    }
}

@Composable
private fun KeepScreenOn(enabled: Boolean) {
    val view = LocalView.current
    DisposableEffect(enabled) {
        view.keepScreenOn = enabled
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
private fun IdleContent(
    uiState: TraceRecorderUiState,
    onWristSelected: (Wrist) -> Unit,
    onStrapFitSelected: (StrapFit) -> Unit,
    onPrayerTypeCycled: () -> Unit,
    onStart: () -> Unit,
) {
    ScalingLazyColumn(modifier = Modifier.fillMaxSize()) {
        item { Text(text = "Trace Recorder") }
        item {
            Chip(
                onClick = onPrayerTypeCycled,
                label = { Text(text = "Prayer: ${uiState.prayerType}") },
                colors = ChipDefaults.secondaryChipColors(),
            )
        }
        item {
            Chip(
                onClick = {
                    onWristSelected(if (uiState.wrist == Wrist.LEFT) Wrist.RIGHT else Wrist.LEFT)
                },
                label = { Text(text = "Wrist: ${uiState.wrist}") },
                colors = ChipDefaults.secondaryChipColors(),
            )
        }
        item {
            Chip(
                onClick = {
                    onStrapFitSelected(if (uiState.strapFit == StrapFit.SNUG) StrapFit.LOOSE else StrapFit.SNUG)
                },
                label = { Text(text = "Strap: ${uiState.strapFit}") },
                colors = ChipDefaults.secondaryChipColors(),
            )
        }
        item {
            Chip(
                onClick = onStart,
                label = { Text(text = "Start recording") },
                colors = ChipDefaults.primaryChipColors(),
            )
        }
    }
}

@Composable
private fun RecordingContent(
    uiState: TraceRecorderUiState,
    onStop: () -> Unit,
    onCancel: () -> Unit,
) {
    ScalingLazyColumn(modifier = Modifier.fillMaxSize()) {
        item { Text(text = "${uiState.sampleCount} samples") }
        item {
            Chip(
                onClick = onStop,
                label = { Text(text = "Stop & save") },
                colors = ChipDefaults.primaryChipColors(),
            )
        }
        item {
            // Secondary styling and placed below Stop & save so it isn't the
            // default/easy tap target — this discards data, Stop & save doesn't.
            Chip(
                onClick = onCancel,
                label = { Text(text = "Cancel") },
                colors = ChipDefaults.secondaryChipColors(),
            )
        }
    }
}

@Composable
private fun SavedContent(
    uiState: TraceRecorderUiState,
    onDone: () -> Unit,
) {
    ScalingLazyColumn(modifier = Modifier.fillMaxSize()) {
        item { Text(text = "Saved") }
        uiState.savedFiles?.let { files ->
            item { Text(text = "${files.sampleCount} samples") }
        }
        item {
            Chip(
                onClick = onDone,
                label = { Text(text = "Done") },
                colors = ChipDefaults.primaryChipColors(),
            )
        }
    }
}
