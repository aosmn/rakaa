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
 * Persists the onboarding calibration wizard's (m5-01) result and reassembles a
 * real, usable [CalibrationProfile] from it for [com.rakaa.wear.session.SessionService].
 *
 * Only [CalibrationProfile.sujoodCentroid]/[CalibrationProfile.rukuCentroid] are
 * ever user-specific here — [loadProfile] always fills in
 * [CalibrationProfile.jalsaCentroid]/[CalibrationProfile.leanCentroid]/
 * [CalibrationProfile.stillnessVarianceThreshold] from [defaultCalibrationProfile]
 * regardless of calibration state. This is a deliberate scope decision, not an
 * oversight: the wizard's own AC only asks for two practice motions (sujood,
 * ruku), the jalsa/lean negative examples were found and fixed later via real
 * cross-trace investigation (`m2-03`'s addenda) that a first-run wizard has no
 * way to reproduce, and re-deriving a new stillness threshold from a single ~2s
 * practice hold would be a real regression risk on a safety-critical value —
 * see [com.rakaa.wear.detection.captureCalibrationSample]'s own doc comment.
 */
@Singleton
class CalibrationRepository
    @Inject
    constructor(
        private val store: DataStore<CalibrationProfileProto>,
    ) {
        /**
         * `null` sujood/ruku centroids mean "never calibrated" (`recordedAtEpochMillis
         * == 0`) -- callers fall back to [defaultCalibrationProfile] wholesale in that
         * case, not just for the two fields this class never sets.
         */
        suspend fun loadProfile(): CalibrationProfile? {
            val proto = store.data.first()
            if (proto.recordedAtEpochMillis == 0L) return null
            return CalibrationProfile(
                sujoodCentroid = proto.sujoodCentroid.toOrientation(),
                rukuCentroid = proto.rukuCentroid.toOrientation(),
                jalsaCentroid = defaultCalibrationProfile.jalsaCentroid,
                leanCentroid = defaultCalibrationProfile.leanCentroid,
                stillnessVarianceThreshold = defaultCalibrationProfile.stillnessVarianceThreshold,
            )
        }

        suspend fun saveProfile(
            sujoodCentroid: Orientation,
            rukuCentroid: Orientation,
        ) {
            store.updateData {
                calibrationProfileProto {
                    this.sujoodCentroid = sujoodCentroid.toProto()
                    this.rukuCentroid = rukuCentroid.toProto()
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
