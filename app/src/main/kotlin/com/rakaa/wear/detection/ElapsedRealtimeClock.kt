package com.rakaa.wear.detection

import android.os.SystemClock

/**
 * The real [Clock] the app uses outside `core-detection`'s own test fixtures —
 * currently, `SessionRepository`'s "when did this session start" bookkeeping.
 * [DetectionPipeline] does *not* use this: its internal [PrayerStateMachine] is
 * deliberately clocked off each processed window's own timestamp instead (see
 * [DetectionPipeline]'s doc comment for why). `SystemClock.elapsedRealtimeNanos()`
 * is the same clock base `SensorEvent.timestamp` uses on API 30+ per the Android
 * CDD — confirmed empirically in m1-02's on-device verification — so this stays
 * numerically consistent with those window timestamps rather than introducing a
 * second, independent notion of "now".
 */
class ElapsedRealtimeClock : Clock {
    override fun nowNanos(): Long = SystemClock.elapsedRealtimeNanos()
}
