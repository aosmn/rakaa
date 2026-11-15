package com.rakaa.mobile.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rakaa.mobile.R
import com.rakaa.mobile.ui.BackTopBar
import com.rakaa.mobile.ui.currentLocale
import com.rakaa.mobile.ui.labelRes
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun CounterHistoryScreen(
    onBack: () -> Unit,
    viewModel: CounterHistoryViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    Scaffold(topBar = { BackTopBar(R.string.history_title, onBack) }) { padding ->
        val loaded = state ?: return@Scaffold
        if (loaded.sections.isEmpty()) {
            EmptyHistory(Modifier.padding(padding))
        } else {
            LazyColumn(modifier = Modifier.padding(padding).fillMaxSize()) {
                loaded.sections.forEach { section ->
                    item(key = section.day.toString()) { SectionHeader(section.day, loaded.today) }
                    items(section.entries, key = { it.id }) { HistoryRow(it, loaded.zone) }
                }
                item {
                    OutlinedButton(onClick = { confirmClear = true }, modifier = Modifier.padding(16.dp)) {
                        Text(stringResource(R.string.clear_history))
                    }
                }
            }
        }
    }
    if (confirmClear) {
        ClearHistoryDialog(
            onConfirm = {
                confirmClear = false
                viewModel.clear()
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun EmptyHistory(modifier: Modifier) {
    Column(modifier = modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.history_empty_title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(R.string.history_empty_text), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SectionHeader(
    day: LocalDate,
    today: LocalDate,
) {
    val locale = currentLocale()
    val title =
        when (val t = dayTitle(day, today)) {
            DayTitle.Today -> stringResource(R.string.history_today)
            DayTitle.Yesterday -> stringResource(R.string.history_yesterday)
            is DayTitle.Date -> t.day.format(DateTimeFormatter.ofPattern("EEE d MMM", locale))
        }
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp).semantics { heading() },
    )
}

@Composable
private fun HistoryRow(
    entry: CounterEntry,
    zone: ZoneId,
) {
    val time =
        Instant
            .ofEpochMilli(entry.completedAtEpochMillis)
            .atZone(zone)
            .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    val description =
        pluralStringResource(
            if (entry.corrected) R.plurals.history_entry_description_corrected else R.plurals.history_entry_description,
            entry.detected,
            entry.sujood,
            entry.detected,
            time,
        )
    ListItem(
        headlineContent = {
            val prayer = stringResource(entry.prayer.labelRes)
            Text(pluralStringResource(R.plurals.history_entry_title, entry.rakaat, prayer, entry.rakaat))
        },
        supportingContent = { Text(description) },
    )
}

@Composable
private fun ClearHistoryDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.clear_history_title)) },
        text = { Text(stringResource(R.string.clear_history_text)) },
        // The safe choice is the prominent one, as in qadaa-native.
        dismissButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.clear)) } },
        confirmButton = { FilledTonalButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
