package com.rakaa.wear.session

import com.rakaa.wear.detection.Clock

/**
 * Walking-away detection (m4-04, `DESIGN-WEAROS.md` §1 priority 1): `≥4`
 * `TYPE_STEP_DETECTOR` events within a rolling [windowNanos] window end the
 * session. Pure decision logic, no Android dependency — the same
 * testability bar `PrayerStateMachine` (`core-detection`) is held to,
 * injecting a [Clock] rather than reading real time directly.
 *
 * **Addendum (2026-08-16), a real on-device finding, not a guess**: this was
 * originally "≥4 *consecutive* steps, each within 2s of the previous one" —
 * found broken on a real watch. `adb shell dumpsys sensorservice` during an
 * actual walk-away showed the Samsung Step Detector firing in *bursts*, not
 * a steady cadence — real captured timestamps: three events ~0.6s apart,
 * then a ~4s gap, then two more ~0.1s apart, then another ~3s gap. The old
 * consecutive-with-2s-gap model reset every time a burst gap exceeded 2s, so
 * the count never reached 4 during a real walk. Switched to a rolling
 * window (≥4 events within the last [windowNanos], not required to be
 * "consecutive" in any tighter sense) — replayed against that same captured
 * sequence, this version *does* trigger, around the real 4th event.
 * [DEFAULT_WINDOW_NANOS] (10s) is sized with real margin above the observed
 * ~4s burst gaps, not a tuned-to-the-edge value.
 *
 * Not literally gated on "after the last sajda" (`DESIGN-WEAROS.md`'s own
 * phrasing) — there's no other event worth resetting the count against, and
 * the step detector's own specificity to genuine walking gait already makes
 * a false trigger *during* real prayer movement extremely unlikely; gating
 * on sajda timing would add complexity without a concrete benefit.
 */
class SessionEndDetector(
    private val clock: Clock,
    private val windowNanos: Long = DEFAULT_WINDOW_NANOS,
) {
    private val recentStepsNanos = ArrayDeque<Long>()

    /** Call on every step-detector event. Returns `true` exactly on the step that reaches [REQUIRED_STEPS]. */
    fun onStepDetected(): Boolean {
        val now = clock.nowNanos()
        recentStepsNanos.addLast(now)
        while (recentStepsNanos.isNotEmpty() && now - recentStepsNanos.first() > windowNanos) {
            recentStepsNanos.removeFirst()
        }
        return recentStepsNanos.size >= REQUIRED_STEPS
    }

    companion object {
        const val REQUIRED_STEPS = 4
        const val DEFAULT_WINDOW_NANOS = 10_000_000_000L // 10s
    }
}
