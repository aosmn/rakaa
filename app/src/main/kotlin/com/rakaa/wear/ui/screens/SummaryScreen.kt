package com.rakaa.wear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.wear.compose.material.Text

/**
 * Rakaa count, sajda count, duration (m3-03 AC5) — the numbers
 * [com.rakaa.wear.session.SessionViewModel.endSession] captured.
 */
@Composable
fun SummaryScreen(
    rakaaCount: Int,
    sajdaCount: Int,
    durationSeconds: Long,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = "$rakaaCount rakaa")
        Text(text = "$sajdaCount sajda")
        Text(text = formatDuration(durationSeconds))
    }
}

private fun formatDuration(totalSeconds: Long): String {
    val minutes = totalSeconds / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return "%d:%02d".format(minutes, seconds)
}

private const val SECONDS_PER_MINUTE = 60L
