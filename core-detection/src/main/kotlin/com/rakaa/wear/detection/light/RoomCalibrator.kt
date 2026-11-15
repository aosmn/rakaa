package com.rakaa.wear.detection.light

/**
 * Measures the room's light during the countdown, before counting starts. The
 * room is the brightest reading seen, as in qadaa-native: the user is stepping
 * back from the phone, so dimmer readings are their own shadow.
 */
class RoomCalibrator {
    private var brightest: Double? = null

    fun onReading(lux: Double) {
        brightest = maxOf(brightest ?: 0.0, lux)
    }

    /** The result once the countdown ends. No reading at all is too dark too. */
    fun result(): RoomCalibration {
        val room = brightest
        return if (room == null || room < LightDetectionConfig.MIN_ROOM_LUX) {
            RoomCalibration.TooDark
        } else {
            RoomCalibration.Ready(room)
        }
    }
}

sealed interface RoomCalibration {
    data class Ready(
        val roomLux: Double,
    ) : RoomCalibration

    data object TooDark : RoomCalibration
}
