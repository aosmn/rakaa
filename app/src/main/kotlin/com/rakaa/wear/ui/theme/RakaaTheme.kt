package com.rakaa.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material.Colors
import androidx.wear.compose.material.MaterialTheme

/**
 * Derived directly from the app icon (`ic_launcher_foreground`/`_background`
 * in `colors.xml`: warm gold crescent on near-black), not a separate palette
 * invented for in-app UI — before this, screens used Wear Compose Material's
 * unthemed defaults (a generic blue), which didn't match the icon at all.
 *
 * [ChipDefaults.primaryChipColors]/[ChipDefaults.secondaryChipColors] both
 * read from these values automatically (they resolve `MaterialTheme.colors`
 * at call time), so applying this theme is what makes every `Chip` in the
 * app pick up the icon's gold/near-black look without touching each call
 * site's `colors =` argument individually.
 */
@Suppress("MagicNumber") // A fixed palette of hex color literals, not a series of arbitrary numbers.
private val RakaaColors =
    Colors(
        primary = Color(0xFFE8C782),
        primaryVariant = Color(0xFFC9A968),
        onPrimary = Color(0xFF0A0A0C),
        secondary = Color(0xFF2A2A2E),
        secondaryVariant = Color(0xFF3A3A3E),
        onSecondary = Color(0xFFE5E5E5),
        background = Color(0xFF0A0A0C),
        onBackground = Color(0xFFE5E5E5),
        surface = Color(0xFF1C1C1E),
        onSurface = Color(0xFFE5E5E5),
    )

/** Wraps the whole app once, in `MainActivity`'s `setContent` — see [RakaaColors]'s doc comment for why. */
@Composable
fun RakaaTheme(content: @Composable () -> Unit) {
    MaterialTheme(colors = RakaaColors, content = content)
}
