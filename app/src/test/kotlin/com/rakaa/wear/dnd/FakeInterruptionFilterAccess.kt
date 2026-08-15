package com.rakaa.wear.dnd

/** [throwOnSet] simulates the real OS call itself failing/crashing mid-`setInterruptionFilter`. */
class FakeInterruptionFilterAccess(
    override var isAccessGranted: Boolean = true,
    initialFilter: Int = DEFAULT_FILTER,
) : InterruptionFilterAccess {
    var throwOnSet: Boolean = false

    private var backingFilter: Int = initialFilter

    override var currentFilter: Int
        get() = backingFilter
        set(value) {
            if (throwOnSet) error("Simulated setInterruptionFilter failure")
            backingFilter = value
        }

    companion object {
        const val DEFAULT_FILTER = 1 // NotificationManager.INTERRUPTION_FILTER_ALL
    }
}
