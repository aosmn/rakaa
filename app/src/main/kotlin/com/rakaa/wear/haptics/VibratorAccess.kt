package com.rakaa.wear.haptics

/**
 * Abstracts the platform vibrator so [HapticsController]'s pattern-selection
 * logic is unit-testable without Robolectric — the same pattern
 * [com.rakaa.wear.dnd.InterruptionFilterAccess] uses for `NotificationManager`.
 *
 * [vibrate]'s `timingsMillis`/`amplitudes` follow `VibrationEffect.createWaveform`'s
 * own convention: parallel lists, alternating "on" segments (amplitude 1-255)
 * and "off"/silent gaps (amplitude 0).
 */
interface VibratorAccess {
    val hasAmplitudeControl: Boolean

    fun vibrate(
        timingsMillis: List<Long>,
        amplitudes: List<Int>,
    )
}
