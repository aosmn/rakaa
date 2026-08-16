package com.rakaa.wear.settings

import com.rakaa.wear.detection.PrayerStateMachine
import com.rakaa.wear.haptics.HapticsSettings

/**
 * The real, resolved settings a session actually uses — always concrete
 * values, never "unset" (that resolution happens once, in
 * [SettingsRepository.currentSettings]/[SettingsRepository.settings], not
 * scattered across every reader). Defaults match exactly what the app
 * already did before this story existed, so a fresh install's behavior is
 * unchanged until a user actually opens Settings and changes something.
 */
data class AppSettings(
    val haptics: HapticsSettings = HapticsSettings(),
    val inactivityTimeoutMinutes: Int = DEFAULT_INACTIVITY_TIMEOUT_MINUTES,
    /**
     * Gray channel (0-255) for the ambient numeral/dots — m5-07's job to
     * actually read this; persisted here regardless, per this story's added
     * scope.
     */
    val ambientDimGray: Int = DEFAULT_AMBIENT_DIM_GRAY,
) {
    companion object {
        // Derived from PrayerStateMachine's own real default rather than a second,
        // independently-drifting literal.
        val DEFAULT_INACTIVITY_TIMEOUT_MINUTES: Int =
            (PrayerStateMachine.DEFAULT_INACTIVITY_TIMEOUT_NANOS / NANOS_PER_MINUTE).toInt()

        // Matches SessionScreen's existing hardcoded AmbientDimColor (0xFF666666) --
        // not re-derived from it (that constant is private, UI-layer, and this is
        // settings-domain code with no reason to depend on a specific screen).
        const val DEFAULT_AMBIENT_DIM_GRAY = 0x66

        private const val NANOS_PER_MINUTE = 60_000_000_000L
    }
}
