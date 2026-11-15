package com.rakaa.mobile.setup

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.rakaa.mobile.R

/** Placeholder until m8-05 builds the prayer tiles: the header, the way to Advanced and History, and the footer. */
@Composable
fun SetupScreen(
    onAdvanced: () -> Unit,
    onHistory: () -> Unit,
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.safeDrawingPadding().padding(16.dp)) {
            Text(
                text = stringResource(R.string.setup_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.semantics { heading() },
            )
            Row {
                TextButton(onClick = onHistory) { Text(stringResource(R.string.history_title)) }
                TextButton(onClick = onAdvanced) { Text(stringResource(R.string.advanced_title)) }
            }
            Text(
                text = stringResource(R.string.reminder_footer),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(top = 16.dp),
            )
        }
    }
}
