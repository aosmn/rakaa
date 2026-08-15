package com.rakaa.wear.detection

class FakeClock(
    private var nanos: Long = 0L,
) : Clock {
    override fun nowNanos(): Long = nanos

    fun advanceSeconds(seconds: Double) {
        nanos += (seconds * 1_000_000_000L).toLong()
    }
}
