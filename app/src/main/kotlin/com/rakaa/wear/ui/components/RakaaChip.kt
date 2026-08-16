package com.rakaa.wear.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text

/** Every [RakaaChip] on a given screen uses this width unless told otherwise, so they line up. */
val RakaaChipWidth: Dp = 140.dp

/**
 * The app's one chip style — black fill, gold outline/text, a fixed narrow
 * width, centered label — originally built for `StartScreen`'s prayer picker
 * and nav list, extracted here so every other screen (`OnboardingScreen`
 * included) shares the exact same look instead of re-deriving it. Colors come
 * from [MaterialTheme.colors.primary] (`RakaaTheme`'s gold, itself read from
 * the app icon), not a separate literal, so "the icon's yellow" stays defined
 * in exactly one place.
 */
@Composable
fun RakaaChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.width(RakaaChipWidth),
) {
    Chip(
        onClick = onClick,
        label = { Text(text = text, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        colors = ChipDefaults.chipColors(backgroundColor = Color.Black, contentColor = MaterialTheme.colors.primary),
        border = ChipDefaults.outlinedChipBorder(borderColor = MaterialTheme.colors.primary),
        modifier = modifier,
    )
}
