package com.rakaa.wear.session

import com.rakaa.wear.detection.Clock

/**
 * Local to `app`'s tests — `core-detection`'s own `FakeClock` is test-scoped
 * to that module and not shared across module boundaries.
 */
class FakeClock(
    private var nanos: Long = 0L,
) : Clock {
    override fun nowNanos(): Long = nanos

    fun advanceTo(newNanos: Long) {
        nanos = newNanos
    }
}
