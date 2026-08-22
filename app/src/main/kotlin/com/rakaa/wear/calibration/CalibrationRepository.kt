package com.rakaa.wear.calibration

import androidx.datastore.core.DataStore
import com.rakaa.wear.data.CalibrationProfileProto
import com.rakaa.wear.data.OrientationProto
import com.rakaa.wear.data.calibrationProfileProto
import com.rakaa.wear.data.orientationProto
import com.rakaa.wear.detection.CalibrationProfile
import com.rakaa.wear.detection.Orientation
import com.rakaa.wear.detection.defaultCalibrationProfile
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists the onboarding calibration wizard's (m5-01, jalsa capture added by
 * m7-02) result and reassembles a real, usable [CalibrationProfile] from it for
 * [com.rakaa.wear.session.SessionService].
 *
 * m7-02: every centroid a loaded profile carries now comes from the *same*
 * wizard session — [CalibrationProfile.sujoodCentroid], [CalibrationProfile.rukuCentroid],
 * and [CalibrationProfile.jalsaCentroid] are all user-specific; no default centroid is
 * ever mixed in. This replaces an earlier design (m7-01 and before) that filled
 * jalsa/lean in from [defaultCalibrationProfile] regardless of calibration state —
 * abandoned after `m7-01`'s on-device addendum found that comparing a fresh capture
 * against a *different* wearing session's centroid is unreliable on a device where
 * watch fit can drift (every posture's reading shifts together, so a stale
 * cross-session reference can land right on top of a live one). [CalibrationProfile.leanCentroid]
 * stays `null` for every user profile instead — the wizard has no instruction that
 * elicits a transitional lean the way it elicits a held posture, so there's no
 * same-session capture to use in its place; see `core-detection`'s `CalibrationMatcher`
 * for the residual risk that leaves.
 *
 * [stillnessVarianceThreshold][CalibrationProfile.stillnessVarianceThreshold] is the one field still
 * always taken from [defaultCalibrationProfile], unaffected by this story: a ~2s
 * practice hold's own variance is a fine quality-check signal for the wizard's retry
 * prompt, but re-deriving a new safety-critical runtime threshold from it would be a
 * real regression risk — see [com.rakaa.wear.detection.captureCalibrationSample]'s own doc comment.
 */
@Singleton
class CalibrationRepository
    @Inject
    constructor(
        private val store: DataStore<CalibrationProfileProto>,
    ) {
        /**
         * `null` means "no usable calibration, fall back to [defaultCalibrationProfile]
         * wholesale" — true both for a device that's never been calibrated
         * (`recordedAtEpochMillis == 0`) and, as of m7-02, for an old-format profile
         * that predates jalsa capture (`recordedAtEpochMillis != 0` but no
         * `jalsaCentroid`, detectable via proto3's message-field presence). The second
         * case is a deliberate decision, not an oversight: a profile without its own
         * jalsa reference can't support the wizard's same-session separation checks,
         * and — per `m7-01`'s addendum — silently patching the gap with a different
         * session's jalsa centroid caused real problems worse than just asking the
         * user to recalibrate. Prompting re-onboarding is the honest fix.
         */
        suspend fun loadProfile(): CalibrationProfile? {
            val proto = store.data.first()
            if (proto.recordedAtEpochMillis == 0L || !proto.hasJalsaCentroid()) return null
            return CalibrationProfile(
                sujoodCentroid = proto.sujoodCentroid.toOrientation(),
                rukuCentroid = proto.rukuCentroid.toOrientation(),
                jalsaCentroid = proto.jalsaCentroid.toOrientation(),
                leanCentroid = null,
                stillnessVarianceThreshold = defaultCalibrationProfile.stillnessVarianceThreshold,
            )
        }

        suspend fun saveProfile(
            sujoodCentroid: Orientation,
            rukuCentroid: Orientation,
            jalsaCentroid: Orientation,
        ) {
            store.updateData {
                calibrationProfileProto {
                    this.sujoodCentroid = sujoodCentroid.toProto()
                    this.rukuCentroid = rukuCentroid.toProto()
                    this.jalsaCentroid = jalsaCentroid.toProto()
                    recordedAtEpochMillis = System.currentTimeMillis()
                }
            }
        }

        private fun Orientation.toProto() =
            orientationProto {
                x = this@toProto.x
                y = this@toProto.y
                z = this@toProto.z
            }

        private fun OrientationProto.toOrientation() = Orientation(x, y, z)
    }
