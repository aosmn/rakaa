package com.rakaa.wear.haptics

/**
 * `DESIGN-WEAROS.md` §2's rakaa-count and final-rakaa-cue modes are explicitly
 * mutually exclusive ("both counting the same event differently would be
 * confusing") — modeled as one sealed choice rather than two independent
 * booleans, so the invalid "both on" state isn't representable at all, not
 * just runtime-validated against.
 */
sealed interface RakaaFeedbackMode {
    data object Off : RakaaFeedbackMode

    data object Count : RakaaFeedbackMode

    data object FinalCue : RakaaFeedbackMode
}

/**
 * [HapticsController]'s inputs (m4-05 AC4). Per `DESIGN-WEAROS.md` §2 ("opt-in,
 * off by default"), the real default for both toggles is off — this class's
 * own no-arg default. Persisted and made user-changeable via
 * [com.rakaa.wear.settings.SettingsRepository] (m5-03); `SessionService` reads
 * a resolved [com.rakaa.wear.settings.AppSettings.haptics] fresh per session,
 * not this class's default directly.
 */
data class HapticsSettings(
    val rakaaFeedbackMode: RakaaFeedbackMode = RakaaFeedbackMode.Off,
    val sajdaTickEnabled: Boolean = false,
)
