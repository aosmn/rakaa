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
 * [HapticsController]'s inputs (m4-05 AC4). All three toggles default off, per
 * `DESIGN-WEAROS.md` §2 ("opt-in, off by default"). No persistence or Settings
 * UI here — `m5-03`'s Settings screen is what will actually let a user change
 * these; until then, [com.rakaa.wear.session.SessionService] wires a single
 * hardcoded [defaultHapticsSettings] value, the same interim-scaffolding
 * pattern `defaultCalibrationProfile` already established for `m5-01`.
 */
data class HapticsSettings(
    val rakaaFeedbackMode: RakaaFeedbackMode = RakaaFeedbackMode.Off,
    val sajdaTickEnabled: Boolean = false,
)

val defaultHapticsSettings = HapticsSettings()
