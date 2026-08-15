package com.rakaa.wear.debug

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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
                onLabel = viewModel::label,
                onStop = viewModel::stopAndSave,
            )
        RecordingPhase.SAVED ->
            SavedContent(
                uiState = uiState,
                onDone = onDone,
            )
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
    onLabel: () -> Unit,
    onStop: () -> Unit,
) {
    ScalingLazyColumn(modifier = Modifier.fillMaxSize()) {
        item { Text(text = "${uiState.sampleCount} samples · ${uiState.labelCount} labels") }
        item {
            Chip(
                onClick = onLabel,
                label = { Text(text = "Label sajda") },
                colors = ChipDefaults.primaryChipColors(),
            )
        }
        item {
            Chip(
                onClick = onStop,
                label = { Text(text = "Stop & save") },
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
            item { Text(text = "${files.sampleCount} samples, ${files.labelCount} labels") }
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
