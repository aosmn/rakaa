package com.rakaa.wear.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text
import com.rakaa.wear.history.HistoryViewModel
import com.rakaa.wear.history.PrayerSession
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Session history (m5-04): a simple, non-gamified list of past sessions read
 * from `core-data`'s `HistoryProto` ring buffer (last 200, newest first,
 * `HistoryRepository` handles both). Deliberately no streaks, badges, or any
 * comparative/gamified framing anywhere on this screen (`DESIGN-WEAROS.md`
 * §5 non-goals) -- each row shows only that one session's own numbers, never
 * anything measured against another session.
 */
@Composable
fun HistoryScreen(viewModel: HistoryViewModel = hiltViewModel()) {
    val sessions by viewModel.sessions.collectAsStateWithLifecycle()

    if (sessions.isEmpty()) {
        PlaceholderScreen(title = "No sessions yet")
        return
    }

    ScalingLazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(RowSpacing),
    ) {
        items(sessions) { session -> SessionRow(session) }
    }
}

@Composable
private fun SessionRow(session: PrayerSession) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val duration = formatDuration(session.durationSeconds)
        Text(text = session.prayerType.displayName())
        Text(text = "${session.rakaaCount} rakaa · ${session.sajdaCount} sajda · $duration")
        Text(text = session.endedAtEpochMillis.toTimestampLabel(), style = MaterialTheme.typography.caption2)
        // A sensor observation only -- never a claim about the prayer's own
        // validity (AC4, DESIGN-WEAROS.md §2 "Summary"; see PrayerSession.hasUnmatchedSajda).
        if (session.hasUnmatchedSajda) {
            Text(
                text = "1 sajda recorded outside a completed rakaa",
                style = MaterialTheme.typography.caption2,
            )
        }
    }
}

private val RowSpacing = 12.dp

// A plain fixed pattern rather than a localized DateTimeFormatter style --
// l10n/RTL is m6-03's own scope, not this story's; this just needs to be
// legible on a small round screen for now.
private val TimestampFormat = DateTimeFormatter.ofPattern("MMM d, h:mm a")

private fun Long.toTimestampLabel(): String {
    val zonedTime = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())
    return zonedTime.format(TimestampFormat)
}
