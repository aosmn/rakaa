package com.rakaa.wear.settings

import androidx.datastore.core.DataStore
import com.rakaa.wear.data.RakaaFeedbackModeProto
import com.rakaa.wear.data.SettingsProto
import com.rakaa.wear.data.copy
import com.rakaa.wear.haptics.HapticsSettings
import com.rakaa.wear.haptics.RakaaFeedbackMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists and resolves [AppSettings] (m5-03). `SettingsProto`'s own zero/
 * unset values (see that `.proto` file's doc comment) get resolved to real
 * defaults here, in exactly one place -- every reader (this class's own
 * [settings]/[currentSettings], `SessionService`, a future `m5-07`) always
 * sees concrete values, never has to know the persistence-layer convention
 * for "never set."
 */
@Singleton
class SettingsRepository
    @Inject
    constructor(
        private val store: DataStore<SettingsProto>,
    ) {
        val settings: Flow<AppSettings> = store.data.map { it.toAppSettings() }

        suspend fun currentSettings(): AppSettings = store.data.first().toAppSettings()

        suspend fun setRakaaFeedbackMode(mode: RakaaFeedbackMode) {
            store.updateData { it.copy { rakaaFeedbackMode = mode.toProto() } }
        }

        suspend fun setSajdaTickEnabled(enabled: Boolean) {
            store.updateData { it.copy { sajdaTickEnabled = enabled } }
        }

        suspend fun setInactivityTimeoutMinutes(minutes: Int) {
            store.updateData { it.copy { inactivityTimeoutMinutes = minutes } }
        }

        suspend fun setAmbientDimGray(gray: Int) {
            store.updateData { it.copy { ambientNumeralDimGray = gray } }
        }

        private fun SettingsProto.toAppSettings() =
            AppSettings(
                haptics =
                    HapticsSettings(
                        rakaaFeedbackMode = rakaaFeedbackMode.toDomain(),
                        sajdaTickEnabled = sajdaTickEnabled,
                    ),
                inactivityTimeoutMinutes =
                    inactivityTimeoutMinutes.takeIf { it > 0 } ?: AppSettings.DEFAULT_INACTIVITY_TIMEOUT_MINUTES,
                ambientDimGray = ambientNumeralDimGray.takeIf { it > 0 } ?: AppSettings.DEFAULT_AMBIENT_DIM_GRAY,
            )

        private fun RakaaFeedbackMode.toProto(): RakaaFeedbackModeProto =
            when (this) {
                RakaaFeedbackMode.Off -> RakaaFeedbackModeProto.RAKAA_FEEDBACK_MODE_OFF
                RakaaFeedbackMode.Count -> RakaaFeedbackModeProto.RAKAA_FEEDBACK_MODE_COUNT
                RakaaFeedbackMode.FinalCue -> RakaaFeedbackModeProto.RAKAA_FEEDBACK_MODE_FINAL_CUE
            }

        private fun RakaaFeedbackModeProto.toDomain(): RakaaFeedbackMode =
            when (this) {
                RakaaFeedbackModeProto.RAKAA_FEEDBACK_MODE_OFF -> RakaaFeedbackMode.Off
                RakaaFeedbackModeProto.RAKAA_FEEDBACK_MODE_COUNT -> RakaaFeedbackMode.Count
                RakaaFeedbackModeProto.RAKAA_FEEDBACK_MODE_FINAL_CUE -> RakaaFeedbackMode.FinalCue
                // A corrupted/future-version proto with an unrecognized enum value --
                // fails safely to the real default (off) rather than crashing.
                RakaaFeedbackModeProto.UNRECOGNIZED -> RakaaFeedbackMode.Off
            }
    }
