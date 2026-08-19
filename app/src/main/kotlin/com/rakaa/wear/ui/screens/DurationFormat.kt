package com.rakaa.wear.ui.screens

/** `m:ss` — shared by `SummaryScreen` (m3-03) and `HistoryScreen` (m5-04), same duration format both places. */
internal fun formatDuration(totalSeconds: Long): String {
    val minutes = totalSeconds / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return "%d:%02d".format(minutes, seconds)
}

private const val SECONDS_PER_MINUTE = 60L
