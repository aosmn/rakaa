package com.rakaa.mobile.settings

import com.rakaa.wear.detection.light.CounterPrayer
import com.rakaa.wear.detection.light.LightDetectionConfig

/** Optional haptics, never sound: none, one long pulse at the end, or a tick per sujood too. */
enum class CounterVibration { Off, AtEnd, EachSujood }

/**
 * The phone counter's remembered choices, always resolved to real values by
 * [CounterSettingsRepository]. Defaults match qadaa-native's counter.
 */
data class CounterSettings(
    // Advanced settings; "Reset to defaults" restores these five.
    val sensitivityPercent: Int = LightDetectionConfig.DEFAULT_SENSITIVITY_PERCENT,
    val minSujoodMillis: Long = LightDetectionConfig.DEFAULT_MIN_SUJOOD_MILLIS,
    val learnFirstRakaa: Boolean = false,
    val vibration: CounterVibration = CounterVibration.Off,
    val dimScreen: Boolean = true,
    // Setup choices and first-use state, untouched by a reset.
    val travelling: Boolean = false,
    val otherRakaat: Int = CounterPrayer.Other.rakaatOptions.first(),
    val tipSeen: Boolean = false,
) {
    fun detectionConfig() =
        LightDetectionConfig(
            sensitivityPercent = sensitivityPercent,
            minSujoodMillis = minSujoodMillis,
            learnFirstRakaa = learnFirstRakaa,
        )
}
