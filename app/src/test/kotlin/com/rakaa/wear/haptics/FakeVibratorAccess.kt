package com.rakaa.wear.haptics

/** Records every [vibrate] call verbatim, so tests can assert the exact pattern played. */
class FakeVibratorAccess(
    override var hasAmplitudeControl: Boolean = true,
) : VibratorAccess {
    data class Call(
        val timingsMillis: List<Long>,
        val amplitudes: List<Int>,
    )

    val calls = mutableListOf<Call>()

    override fun vibrate(
        timingsMillis: List<Long>,
        amplitudes: List<Int>,
    ) {
        calls += Call(timingsMillis, amplitudes)
    }
}
