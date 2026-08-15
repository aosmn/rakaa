package com.rakaa.wear.dnd

/**
 * Abstracts `NotificationManager`'s interruption-filter API so [DndController]'s
 * actual save/set/restore logic is unit-testable without Robolectric — the same
 * pattern `core-detection`'s `Clock` uses for [android.os.SystemClock].
 */
interface InterruptionFilterAccess {
    val isAccessGranted: Boolean
    var currentFilter: Int
}
