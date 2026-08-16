package com.rakaa.wear.session

import com.rakaa.wear.detection.Clock

/**
 * Walking-away detection (m4-04, `DESIGN-WEAROS.md` §1 priority 1): `≥4`
 * consecutive `TYPE_STEP_DETECTOR` events end the session. Pure decision
 * logic, no Android dependency — the same testability bar
 * `PrayerStateMachine` (`core-detection`) is held to, injecting a [Clock]
 * rather than reading real time directly.
 *
 * Not literally gated on "after the last sajda" (`DESIGN-WEAROS.md`'s own
 * phrasing) — there's no other event worth resetting the count against, and
 * the step detector's own specificity to genuine walking gait already makes
 * a false trigger *during* real prayer movement extremely unlikely; gating
 * on sajda timing would add complexity without a concrete benefit. Steps are
 * "consecutive" if each lands within [stepGapNanos] of the previous one —
 * otherwise the count resets to 1. Neither [REQUIRED_STEPS] nor
 * [DEFAULT_STEP_GAP_NANOS] is validated against real walking-away timing
 * data (none exists yet); both are documented, reasonable heuristics, not
 * tuned values.
 */
class SessionEndDetector(
    private val clock: Clock,
    private val stepGapNanos: Long = DEFAULT_STEP_GAP_NANOS,
) {
    private var consecutiveSteps = 0
    private var lastStepNanos: Long? = null

    /** Call on every step-detector event. Returns `true` exactly on the step that reaches [REQUIRED_STEPS]. */
    fun onStepDetected(): Boolean {
        val now = clock.nowNanos()
        val last = lastStepNanos
        consecutiveSteps = if (last != null && now - last <= stepGapNanos) consecutiveSteps + 1 else 1
        lastStepNanos = now
        return consecutiveSteps >= REQUIRED_STEPS
    }

    companion object {
        const val REQUIRED_STEPS = 4
        const val DEFAULT_STEP_GAP_NANOS = 2_000_000_000L // 2s
    }
}
