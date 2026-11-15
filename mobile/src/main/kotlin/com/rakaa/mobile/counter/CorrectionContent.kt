package com.rakaa.mobile.counter

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rakaa.mobile.R
import com.rakaa.mobile.ui.labelRes

/**
 * After the count (m8-05): the user can correct it with +/-, saved to the
 * history as it's made. Corrections happen here, after salam, never during
 * prayer. Any touch here means salam is done (DND, keep-awake and dimming end).
 */
@Composable
fun CorrectionContent(
    stage: CounterStage.Correction,
    onTouch: () -> Unit,
    onCorrect: (Int) -> Unit,
    onCountAnother: () -> Unit,
    onDone: () -> Unit,
) {
    val counted = stage.counted
    Surface(
        modifier =
            Modifier.fillMaxSize().pointerInput(Unit) {
                // Watches every touch without consuming it, so the buttons still work.
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial)
                        onTouch()
                    }
                }
            },
    ) {
        Column(
            modifier = Modifier.safeDrawingPadding().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            val name = stringResource(counted.prayer.labelRes)
            Text(stringResource(R.string.count_complete), style = MaterialTheme.typography.headlineSmall)
            Text(
                pluralStringResource(R.plurals.prayer_and_rakaa, counted.rakaat, name, counted.rakaat),
                style = MaterialTheme.typography.bodyLarge,
            )
            if (stage.roomWentDark) {
                Text(
                    stringResource(R.string.room_went_dark),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            CorrectionRow(stage.sujood, counted.maxSujood, onCorrect)
            Text(stringResource(R.string.reminder_footer), style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onCountAnother) { Text(stringResource(R.string.count_another)) }
                OutlinedButton(onClick = onDone) { Text(stringResource(R.string.done)) }
            }
        }
    }
}

@Composable
private fun CorrectionRow(
    sujood: Int,
    maxSujood: Int,
    onCorrect: (Int) -> Unit,
) {
    val ofText = pluralStringResource(R.plurals.of_sujood, maxSujood, maxSujood)
    val asRakaa =
        if (sujood % 2 == 0) {
            pluralStringResource(R.plurals.as_rakaa, sujood / 2, sujood / 2)
        } else {
            pluralStringResource(R.plurals.as_rakaa_and_sujood, sujood / 2, sujood / 2)
        }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        OutlinedIconButton(onClick = { onCorrect(-1) }, enabled = sujood > 0) {
            val remove = stringResource(R.string.remove_sujood)
            Text("−", fontSize = 24.sp, modifier = Modifier.semantics { contentDescription = remove })
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.semantics(mergeDescendants = true) { },
        ) {
            Text("$sujood", fontSize = 32.sp)
            Text(ofText, style = MaterialTheme.typography.bodyMedium)
            Text(asRakaa, style = MaterialTheme.typography.bodyMedium)
        }
        OutlinedIconButton(onClick = { onCorrect(1) }, enabled = sujood < maxSujood) {
            Icon(Icons.Filled.Add, stringResource(R.string.add_sujood))
        }
    }
}
