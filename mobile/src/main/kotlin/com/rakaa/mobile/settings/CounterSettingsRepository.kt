package com.rakaa.mobile.settings

import androidx.datastore.core.DataStore
import com.rakaa.wear.data.CounterSettingsProto
import com.rakaa.wear.data.CounterVibrationProto
import com.rakaa.wear.data.counterSettingsProto
import com.rakaa.wear.detection.light.CounterPrayer
import com.rakaa.wear.detection.light.LightDetectionConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists [CounterSettings] (m8-06). Unset and out-of-range stored values
 * resolve to the defaults here, in one place, as qadaa-native's `clamp` does,
 * so every reader sees valid values. Every write suspends until it's stored,
 * and stores the resolved values in full.
 */
@Singleton
class CounterSettingsRepository
    @Inject
    constructor(
        private val store: DataStore<CounterSettingsProto>,
    ) {
        val settings: Flow<CounterSettings> = store.data.map { it.toDomain() }

        suspend fun current(): CounterSettings = settings.first()

        /** Applies [change] atomically, so two quick changes can't overwrite each other. */
        suspend fun update(change: (CounterSettings) -> CounterSettings) {
            store.updateData { change(it.toDomain()).toProto() }
        }

        /** "Reset to defaults": the Advanced settings only; setup choices and the tip flag stay. */
        suspend fun resetAdvanced() =
            update { CounterSettings(travelling = it.travelling, otherRakaat = it.otherRakaat, tipSeen = it.tipSeen) }

        private fun CounterSettingsProto.toDomain(): CounterSettings {
            val defaults = CounterSettings()
            return CounterSettings(
                sensitivityPercent =
                    sensitivityPercent.takeIf { it in LightDetectionConfig.SENSITIVITY_RANGE }
                        ?: defaults.sensitivityPercent,
                minSujoodMillis =
                    minSujoodMillis.takeIf { it in LightDetectionConfig.MIN_SUJOOD_RANGE_MILLIS }
                        ?: defaults.minSujoodMillis,
                learnFirstRakaa = learnFirstRakaa,
                vibration = vibration.toDomain(),
                dimScreen = if (hasDimScreen()) dimScreen else defaults.dimScreen,
                travelling = travelling,
                otherRakaat = otherRakaat.takeIf { it in CounterPrayer.Other.rakaatOptions } ?: defaults.otherRakaat,
                tipSeen = tipSeen,
            )
        }

        private fun CounterSettings.toProto() =
            counterSettingsProto {
                sensitivityPercent = this@toProto.sensitivityPercent
                minSujoodMillis = this@toProto.minSujoodMillis
                learnFirstRakaa = this@toProto.learnFirstRakaa
                vibration = this@toProto.vibration.toProto()
                dimScreen = this@toProto.dimScreen
                travelling = this@toProto.travelling
                otherRakaat = this@toProto.otherRakaat
                tipSeen = this@toProto.tipSeen
            }

        private fun CounterVibration.toProto(): CounterVibrationProto =
            when (this) {
                CounterVibration.Off -> CounterVibrationProto.COUNTER_VIBRATION_OFF
                CounterVibration.AtEnd -> CounterVibrationProto.COUNTER_VIBRATION_AT_END
                CounterVibration.EachSujood -> CounterVibrationProto.COUNTER_VIBRATION_EACH_SUJOOD
            }

        private fun CounterVibrationProto.toDomain(): CounterVibration =
            when (this) {
                CounterVibrationProto.COUNTER_VIBRATION_OFF -> CounterVibration.Off
                CounterVibrationProto.COUNTER_VIBRATION_AT_END -> CounterVibration.AtEnd
                CounterVibrationProto.COUNTER_VIBRATION_EACH_SUJOOD -> CounterVibration.EachSujood
                // A corrupt or future-version value fails safe to the default (off).
                CounterVibrationProto.UNRECOGNIZED -> CounterVibration.Off
            }
    }
