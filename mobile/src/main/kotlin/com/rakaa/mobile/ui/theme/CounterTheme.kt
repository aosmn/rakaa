package com.rakaa.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val CounterColorScheme =
    darkColorScheme(
        background = CounterColors.NavyDeep,
        onBackground = CounterColors.OnSurface,
        surface = CounterColors.NavyDeep,
        onSurface = CounterColors.OnSurface,
        primary = CounterColors.Orange,
        onPrimary = CounterColors.Navy,
        secondaryContainer = CounterColors.NavyRaised,
        onSecondaryContainer = Color.White,
        surfaceContainerLow = CounterColors.Level1,
        surfaceContainer = CounterColors.Navy,
        surfaceContainerHigh = CounterColors.Level3,
        // Filled cards (the DND card): qadaa-native's card navy, not M3's grey.
        surfaceContainerHighest = CounterColors.Level1,
        outline = CounterColors.NavyRaised,
    )

/** The app's one dark theme; see [CounterColors]. */
@Composable
fun CounterTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = CounterColorScheme, content = content)
}
