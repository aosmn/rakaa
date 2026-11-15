package com.rakaa.mobile.setup

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rakaa.mobile.R

/**
 * Placeholder until m8-05 builds the prayer tiles: the header, the DND access
 * card (m8-04), the way to Advanced and History, and the footer.
 */
@Composable
fun SetupScreen(
    onAdvanced: () -> Unit,
    onHistory: () -> Unit,
    viewModel: SetupViewModel = hiltViewModel(),
) {
    val dndGranted by viewModel.dndGranted.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshDndAccess()
        onPauseOrDispose { }
    }
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.safeDrawingPadding().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(R.string.setup_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            if (!dndGranted) DndAccessCard()
            Row {
                TextButton(onClick = onHistory) { Text(stringResource(R.string.history_title)) }
                TextButton(onClick = onAdvanced) { Text(stringResource(R.string.advanced_title)) }
            }
            Text(text = stringResource(R.string.reminder_footer), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Shown until DND access is granted: the counter never counts without silencing the phone. */
@Composable
private fun DndAccessCard() {
    val context = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.dnd_card_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.dnd_card_text), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.dnd_card_needed), style = MaterialTheme.typography.bodyMedium)
            Button(
                onClick = {
                    try {
                        context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    } catch (_: ActivityNotFoundException) {
                        // Some OEMs (the watch's SM-R900, m5-02) have no such page; nothing more to offer.
                    }
                },
            ) { Text(stringResource(R.string.dnd_card_allow)) }
        }
    }
}
