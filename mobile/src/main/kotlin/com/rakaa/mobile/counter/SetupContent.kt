package com.rakaa.mobile.counter

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rakaa.mobile.R
import com.rakaa.mobile.settings.CounterSettings
import com.rakaa.mobile.ui.labelRes
import com.rakaa.wear.detection.light.CounterPrayer

/** The five daily prayers, in tile order. */
private val DAILY =
    listOf(CounterPrayer.Fajr, CounterPrayer.Dhuhr, CounterPrayer.Asr, CounterPrayer.Maghrib, CounterPrayer.Isha)

/** What Setup can do. */
class SetupActions(
    val onStart: (CounterPrayer, Int) -> Unit,
    val onTravelling: (Boolean) -> Unit,
    val onOtherRakaat: (Int) -> Unit,
    val onAdvanced: () -> Unit,
    val onHistory: () -> Unit,
)

/**
 * Setup (m8-05): one tap on a prayer starts its countdown (the countdown's Cancel
 * undoes a wrong tap). The tiles wait for DND access, the light sensor, and the
 * remembered choices (Travelling, Other's rakaat).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupContent(
    state: SetupState,
    actions: SetupActions,
) {
    if (!state.hasSensor) return MessageContent(R.string.no_sensor)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.setup_title)) },
                actions = {
                    IconButton(onClick = actions.onHistory) {
                        Icon(Icons.AutoMirrored.Filled.List, stringResource(R.string.history_title))
                    }
                    IconButton(onClick = actions.onAdvanced) {
                        Icon(Icons.Filled.Settings, stringResource(R.string.advanced_title))
                    }
                },
            )
        },
        bottomBar = {
            Text(
                text = stringResource(R.string.reminder_footer),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(16.dp),
            )
        },
    ) { padding ->
        Column(
            modifier =
                Modifier
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val settings = state.settings
            TravellingRow(settings?.travelling == true, enabled = settings != null, actions.onTravelling)
            if (!state.dndGranted) DndAccessCard()
            if (state.dndFailed) Text(stringResource(R.string.dnd_failed), style = MaterialTheme.typography.bodyLarge)
            if (settings != null) PlacementTip(openAtFirst = !settings.tipSeen)
            Text(
                stringResource(R.string.which_prayer),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            PrayerTiles(settings, state.canStart, actions.onStart)
            OtherRow(settings, state.canStart, actions.onStart, actions.onOtherRakaat)
        }
    }
}

@Composable
private fun TravellingRow(
    travelling: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = travelling, enabled = enabled, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.travelling),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        Switch(checked = travelling, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
private fun PlacementTip(openAtFirst: Boolean) {
    var open by rememberSaveable { mutableStateOf(openAtFirst) }
    Column {
        TextButton(onClick = { open = !open }) { Text(stringResource(R.string.placement_tip_title)) }
        if (open) Text(stringResource(R.string.placement_tip), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun PrayerTiles(
    settings: CounterSettings?,
    enabled: Boolean,
    onStart: (CounterPrayer, Int) -> Unit,
) {
    val travelling = settings?.travelling == true
    val tiles =
        DAILY.map { it to checkNotNull(it.defaultRakaat(travelling)) } +
            CounterPrayer.Witr.rakaatOptions.map { CounterPrayer.Witr to it }
    tiles.chunked(2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { (prayer, rakaat) ->
                PrayerTile(prayer, rakaat, enabled, Modifier.weight(1f)) { onStart(prayer, rakaat) }
            }
            if (row.size == 1) Column(Modifier.weight(1f)) {}
        }
    }
}

@Composable
private fun PrayerTile(
    prayer: CounterPrayer,
    rakaat: Int,
    enabled: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val name = stringResource(prayer.labelRes)
    val rakaaText = pluralStringResource(R.plurals.tile_rakaa, rakaat, rakaat)
    val description = stringResource(R.string.tile_description, name, rakaaText)
    val alpha = if (enabled) 1f else DISABLED_ALPHA
    Card(
        modifier =
            modifier
                .heightIn(min = 64.dp)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                name,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha),
            )
            Text(rakaaText, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
        }
    }
}

@Composable
private fun OtherRow(
    settings: CounterSettings?,
    enabled: Boolean,
    onStart: (CounterPrayer, Int) -> Unit,
    onOtherRakaat: (Int) -> Unit,
) {
    val range = CounterPrayer.Other.rakaatOptions
    val rakaat = settings?.otherRakaat ?: range.first()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.prayer_other),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        OutlinedIconButton(
            onClick = { onOtherRakaat(rakaat - 1) },
            enabled = settings != null && rakaat > range.first(),
        ) {
            // material-icons-core has no minus icon.
            val fewer = stringResource(R.string.other_fewer)
            Text("−", fontSize = 20.sp, modifier = Modifier.semantics { contentDescription = fewer })
        }
        Text("$rakaat", style = MaterialTheme.typography.titleLarge)
        OutlinedIconButton(
            onClick = { onOtherRakaat(rakaat + 1) },
            enabled = settings != null && rakaat < range.last(),
        ) {
            Icon(Icons.Filled.Add, stringResource(R.string.other_more))
        }
    }
    Button(onClick = { onStart(CounterPrayer.Other, rakaat) }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(pluralStringResource(R.plurals.other_start, rakaat, rakaat))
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
                        // Some OEMs have no such page; nothing more to offer.
                    }
                },
            ) { Text(stringResource(R.string.dnd_card_allow)) }
        }
    }
}

/** A full-screen message (no light sensor, too dark), with optional actions. */
@Composable
fun MessageContent(
    message: Int,
    actions: @Composable () -> Unit = {},
) {
    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(stringResource(message), style = MaterialTheme.typography.titleMedium)
            actions()
        }
    }
}

@Composable
fun TooDarkContent(
    onTryAgain: () -> Unit,
    onBack: () -> Unit,
) = MessageContent(R.string.too_dark) {
    Button(onClick = onTryAgain) { Text(stringResource(R.string.try_again)) }
    OutlinedButton(onClick = onBack) { Text(stringResource(R.string.back)) }
}

private const val DISABLED_ALPHA = 0.38f
