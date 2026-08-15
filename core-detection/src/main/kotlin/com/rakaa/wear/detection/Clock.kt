package com.rakaa.wear.detection

/** Injected time source for [PrayerStateMachine] — no wall-clock dependency, per `PLAN.md` §3. */
fun interface Clock {
    fun nowNanos(): Long
}
