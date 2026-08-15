package com.rakaa.wear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.Text
import com.rakaa.wear.session.SessionState
import com.rakaa.wear.session.SessionViewModel

/**
 * Interactive-only (m3-03 AC2/AC3) — touch is not yet consumed/ignored and
 * there's no ambient-mode handling; both are m4-01/m4-02.
 */
@Composable
fun SessionScreen(
    onSessionEnded: (rakaaCount: Int, sajdaCount: Int, durationSeconds: Long) -> Unit,
    viewModel: SessionViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val running = state as? SessionState.Running

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "${running?.rakaaCount ?: 0}")
        Text(text = "rakaa")
        Chip(
            onClick = {
                val summary = viewModel.endSession()
                onSessionEnded(summary.rakaaCount, summary.sajdaCount, summary.durationSeconds)
            },
            label = { Text(text = "End session") },
            colors = ChipDefaults.primaryChipColors(),
        )
    }
}
