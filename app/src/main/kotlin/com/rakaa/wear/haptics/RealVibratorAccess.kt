package com.rakaa.wear.haptics

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/**
 * The real [VibratorAccess], backed by the platform [Vibrator].
 *
 * `PLAN.md` §3 names `VibratorManager` (the newer, API 31+ way to enumerate
 * possibly-multiple vibrators on a device), but that's not needed here: a
 * watch has exactly one vibrator, and the older [Vibrator] service — available
 * since this project's `minSdk` of 30, one API level below where
 * `VibratorManager` even exists — already gives everything this story needs
 * (`hasAmplitudeControl()`, `createWaveform`). Using it directly avoids an
 * SDK-gated branch that would buy nothing on a single-actuator device.
 */
class RealVibratorAccess
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : VibratorAccess {
        private val vibrator = context.getSystemService(Vibrator::class.java)

        override val hasAmplitudeControl: Boolean
            get() = vibrator.hasAmplitudeControl()

        override fun vibrate(
            timingsMillis: List<Long>,
            amplitudes: List<Int>,
        ) {
            val effect = VibrationEffect.createWaveform(timingsMillis.toLongArray(), amplitudes.toIntArray(), -1)
            vibrator.vibrate(effect)
        }
    }
