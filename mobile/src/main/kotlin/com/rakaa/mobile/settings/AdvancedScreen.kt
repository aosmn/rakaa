package com.rakaa.mobile.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.rakaa.mobile.R
import com.rakaa.mobile.ui.BackTopBar
import com.rakaa.mobile.ui.currentLocale
import com.rakaa.wear.detection.light.LightDetectionConfig
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val MILLIS_PER_SECOND = 1_000f
private const val MIN_SUJOOD_STEP_MILLIS = 100L

@Composable
fun AdvancedScreen(
    onBack: () -> Unit,
    viewModel: AdvancedViewModel = hiltViewModel(),
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    Scaffold(topBar = { BackTopBar(R.string.advanced_title, onBack) }) { padding ->
        Column(
            modifier =
                Modifier
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Shown once loaded, so loading can't overwrite a change.
            settings?.let { AdvancedControls(it, viewModel) }
            Text(stringResource(R.string.light_stays_on_phone), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun AdvancedControls(
    settings: CounterSettings,
    viewModel: AdvancedViewModel,
) {
    val sensitivity = LightDetectionConfig.SENSITIVITY_RANGE
    StepSlider(
        label = R.string.sensitivity_label,
        value = settings.sensitivityPercent.toFloat(),
        scale =
            SliderScale(
                range = sensitivity.first.toFloat()..sensitivity.last.toFloat(),
                steps = sensitivity.last - sensitivity.first - 1,
                format = { it.roundToInt().toString() },
            ),
        onCommit = { viewModel.setSensitivityPercent(it.roundToInt()) },
    )
    val minSujood = LightDetectionConfig.MIN_SUJOOD_RANGE_MILLIS
    val locale = currentLocale()
    StepSlider(
        label = R.string.min_sujood_label,
        value = settings.minSujoodMillis / MILLIS_PER_SECOND,
        scale =
            SliderScale(
                range = minSujood.first / MILLIS_PER_SECOND..minSujood.last / MILLIS_PER_SECOND,
                steps = ((minSujood.last - minSujood.first) / MIN_SUJOOD_STEP_MILLIS - 1).toInt(),
                format = { String.format(locale, "%.1f", it) },
            ),
        onCommit = { viewModel.setMinSujoodMillis((it * MILLIS_PER_SECOND).roundToLong()) },
    )
    SwitchRow(
        label = R.string.learn_first_rakaa,
        checked = settings.learnFirstRakaa,
        onChange = { viewModel.setLearnFirstRakaa(it) },
    )
    Text(stringResource(R.string.learn_first_rakaa_caption), style = MaterialTheme.typography.bodyMedium)
    Text(stringResource(R.string.vibration_label), style = MaterialTheme.typography.titleSmall)
    VibrationChoice(settings.vibration) { viewModel.setVibration(it) }
    SwitchRow(
        label = R.string.dim_screen,
        checked = settings.dimScreen,
        onChange = { viewModel.setDimScreen(it) },
    )
    OutlinedButton(onClick = { viewModel.resetToDefaults() }) {
        Text(stringResource(R.string.reset_defaults))
    }
}

/** A slider's values: [steps] stops between the ends of [range], each shown with [format]. */
private class SliderScale(
    val range: ClosedFloatingPointRange<Float>,
    val steps: Int,
    val format: (Float) -> String,
)

/** A slider that shows its value while dragging and saves only when released. */
@Composable
private fun StepSlider(
    @StringRes label: Int,
    value: Float,
    scale: SliderScale,
    onCommit: (Float) -> Unit,
) {
    // Keyed on the stored value, so Reset to defaults moves the slider back too.
    var dragged by remember(value) { mutableFloatStateOf(value) }
    Column {
        Text("${stringResource(label)}: ${scale.format(dragged)}", style = MaterialTheme.typography.titleSmall)
        Slider(
            value = dragged,
            onValueChange = { dragged = it },
            onValueChangeFinished = { onCommit(dragged) },
            valueRange = scale.range,
            steps = scale.steps,
            // The label shows the value; dozens of step dots would only clutter the track.
            colors = SliderDefaults.colors(activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        )
    }
}

@Composable
private fun SwitchRow(
    @StringRes label: Int,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun VibrationChoice(
    selected: CounterVibration,
    onSelect: (CounterVibration) -> Unit,
) {
    val options =
        listOf(
            CounterVibration.Off to R.string.vibration_off,
            CounterVibration.AtEnd to R.string.vibration_at_end,
            CounterVibration.EachSujood to R.string.vibration_each_sujood,
        )
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
        options.forEachIndexed { index, (vibration, label) ->
            SegmentedButton(
                selected = vibration == selected,
                onClick = { onSelect(vibration) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
            ) { Text(stringResource(label)) }
        }
    }
}
