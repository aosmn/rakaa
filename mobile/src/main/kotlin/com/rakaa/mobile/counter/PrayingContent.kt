package com.rakaa.mobile.counter

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.rakaa.mobile.R
import com.rakaa.mobile.ui.labelRes
import com.rakaa.mobile.ui.theme.CounterColors
import com.rakaa.wear.detection.light.CounterProgress

/*
 * The screens shown while praying (m8-05), on pure black, laid out as in
 * qadaa-native: white text dimmed to 60% as one layer, the count kept low on
 * the screen and nothing in the top quarter, where the light sensor sits
 * under the forehead. The numerals keep their size whatever the font scale,
 * so the count stays readable from the mat (about 19 mm at 160sp).
 */

/** The countdown: the prayer is the biggest text, so a wrong tap is easy to spot and Cancel. */
@Composable
fun CountdownContent(
    stage: CounterStage.Countdown,
    onCancel: () -> Unit,
) {
    val counted = stage.counted
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .background(CounterColors.Black)
                .safeDrawingPadding()
                .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val name = stringResource(counted.prayer.labelRes)
            WhiteText(pluralStringResource(R.plurals.prayer_and_rakaa, counted.rakaat, name, counted.rakaat), 28.sp)
            WhiteText(stringResource(R.string.starting_in), 20.sp, alpha = COUNTDOWN_ALPHA)
            WhiteText("${stage.secondsLeft}", fixedSp(COUNTDOWN_NUMBER_SP), alpha = COUNTDOWN_ALPHA)
            WhiteText(stringResource(R.string.step_back), 20.sp, alpha = COUNTDOWN_ALPHA)
            WhiteText(stringResource(R.string.placement_short), 20.sp, alpha = COUNTDOWN_ALPHA)
            WhiteText(stringResource(R.string.measuring_room), 16.sp, alpha = COUNTDOWN_ALPHA)
            WhiteText(stringResource(R.string.to_stop), 16.sp, alpha = COUNTDOWN_ALPHA)
        }
        OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.cancel), fontSize = 18.sp)
        }
    }
}

/** Counting: no controls, touches do nothing. Back opens "End counting?". */
@Composable
fun CountingContent(
    stage: CounterStage.Counting,
    onKeepCounting: () -> Unit,
    onEnd: () -> Unit,
) {
    val counted = stage.counted
    val progress = stage.progress
    val name = stringResource(counted.prayer.labelRes)
    val description =
        stringResource(R.string.counting_description, name, progress.rakaa, counted.rakaat, progress.sujoodInRakaa)
    CountLayout(description, onClick = null) {
        WhiteText(stringResource(R.string.counting_label, name), 24.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            WhiteText("${progress.rakaa}", fixedSp(RAKAA_NUMBER_SP))
            WhiteText(
                stringResource(R.string.rakaa_of, counted.rakaat),
                fixedSp(LARGE_SP),
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
        SujoodDots(progress)
        WhiteText(stringResource(R.string.sujood_of_two, progress.sujoodInRakaa), 32.sp)
    }
    if (stage.confirmingEnd) {
        AlertDialog(
            onDismissRequest = onKeepCounting,
            title = { Text(stringResource(R.string.end_counting_title)) },
            text = { Text(stringResource(R.string.end_counting_text)) },
            // The safe choice is the prominent one.
            confirmButton = {
                FilledTonalButton(
                    onClick = onKeepCounting,
                ) { Text(stringResource(R.string.keep_counting)) }
            },
            dismissButton = { TextButton(onClick = onEnd) { Text(stringResource(R.string.end)) } },
        )
    }
}

/** The last sujood was counted. Still prayer (the final sitting), so just as dim; a tap moves on after salam. */
@Composable
fun CountCompleteContent(
    stage: CounterStage.CountComplete,
    onTap: () -> Unit,
) {
    val name = stringResource(stage.counted.prayer.labelRes)
    CountLayout(stringResource(R.string.count_complete_description, name), onClick = onTap) {
        WhiteText(name, 24.sp)
        WhiteText(
            stringResource(R.string.count_complete),
            fixedSp(LARGE_SP),
            modifier = Modifier.padding(vertical = 24.dp),
        )
        SujoodDots(CounterProgress(stage.counted.maxSujood, stage.counted.rakaat))
        Spacer(Modifier.size(32.dp))
        WhiteText(stringResource(R.string.tap_to_continue), 20.sp)
    }
}

@Composable
private fun CountLayout(
    description: String,
    onClick: (() -> Unit)?,
    content: @Composable () -> Unit,
) {
    val tap = if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(CounterColors.Black)
                .then(tap)
                .clearAndSetSemantics { contentDescription = description },
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(start = 24.dp, end = 24.dp, bottom = 24.dp)
                    .graphicsLayer { alpha = COUNT_ALPHA }, // dimmed as one layer
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Bottom,
        ) { content() }
    }
}

@Composable
private fun SujoodDots(progress: CounterProgress) {
    Row(horizontalArrangement = Arrangement.spacedBy(32.dp), modifier = Modifier.padding(vertical = 24.dp)) {
        repeat(2) { i ->
            val filled = i < progress.sujoodInRakaa
            Box(
                Modifier
                    .size(56.dp)
                    .border(2.dp, if (filled) Color.White else Color.White.copy(alpha = DOT_RING_ALPHA), CircleShape)
                    .background(if (filled) Color.White else Color.Transparent, CircleShape),
            )
        }
    }
}

@Composable
private fun WhiteText(
    text: String,
    size: TextUnit,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
) = Text(
    text,
    color = Color.White.copy(alpha = alpha),
    fontSize = size,
    // In proportion to the size, or wrapped large text overlaps (the theme's line height is for body text).
    lineHeight = size * LINE_HEIGHT,
    textAlign = TextAlign.Center,
    modifier = modifier,
)

/** A size that ignores the user's font scale, like React Native's `maxFontSizeMultiplier={1}`. */
@Composable
@ReadOnlyComposable
private fun fixedSp(size: Int): TextUnit = (size / LocalDensity.current.fontScale).sp

private const val RAKAA_NUMBER_SP = 160
private const val LARGE_SP = 54
private const val COUNTDOWN_NUMBER_SP = 80
private const val LINE_HEIGHT = 1.2f
private const val COUNT_ALPHA = 0.6f
private const val COUNTDOWN_ALPHA = 0.6f
private const val DOT_RING_ALPHA = 0.67f
