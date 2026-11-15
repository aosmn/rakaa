package com.rakaa.mobile.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * One dark theme for the whole app, so it can be used in a dark room without
 * glare. Mirrors qadaa-native's `counterTheme` (`src/utils/theme.js` and
 * `colors.js`): deep navy surfaces, orange for buttons and highlights (navy
 * text on orange is 6.7:1), body text at 70% white. The countdown and counting
 * screens draw on pure [CounterColors.Black] instead.
 */
@Suppress("MagicNumber") // a fixed palette of hex colour literals
object CounterColors {
    val NavyDeep = Color(0xFF0E1A33)
    val NavyRaised = Color(0xFF2B4373)
    val Navy = Color(0xFF1C3059)
    val Orange = Color(0xFFF5A962)
    val OnSurface = Color(0xB3FFFFFF)
    val Black = Color(0xFF000000)

    // Card and dialog surfaces, qadaa-native's elevation levels 1-3.
    val Level1 = Color(0xFF15244A)
    val Level3 = Color(0xFF22386A)
}
