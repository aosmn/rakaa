package com.rakaa.wear.detection

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach

/**
 * Composes the full detection chain end to end (`PLAN.md` §3 pipeline diagram):
 * raw accelerometer samples -> gravity vector -> windowed features -> posture
 * classification -> prayer events. The one seam every consumer (`SessionService`,
 * golden-trace tests) goes through, rather than re-assembling the 4 stages by hand.
 *
 * [PrayerStateMachine]'s [Clock] is driven by each window's own timestamp, not
 * real wall-clock time — correct for both offline replay of a pre-recorded trace
 * (there's no "now" to read) and for live sessions under batched sensor mode
 * (`PLAN.md` A7): a window's timestamp reflects when its samples were actually
 * captured, which is what the state machine's timing rules must judge sustained
 * holds and jalsa gaps against, not whenever a batched burst happens to be
 * delivered for processing.
 *
 * [classifier] is a stateless dependency; [prayerType] seeds an internally-owned
 * [PrayerStateMachine]. Unlike [GravityEstimator]/[WindowFeatureExtractor], a
 * single [DetectionPipeline] instance is meant for exactly one session's worth of
 * samples, not concurrent reuse — matching [PrayerStateMachine]'s own contract.
 *
 * [inactivityTimeoutNanos] defaults to [PrayerStateMachine.DEFAULT_INACTIVITY_TIMEOUT_NANOS]
 * (matching every existing caller's behavior unchanged) but is a real
 * constructor parameter, not baked in, so `SessionService` (m5-03) can pass a
 * user-configured value straight through without this class needing to know
 * anything about where that value came from.
 *
 * [onWindowClassified] is an optional diagnostic hook, invoked once per
 * processed window with its own timestamp and the classifier's raw output —
 * a no-op by default, so every existing caller (golden-trace tests included)
 * is unaffected. Added after a real, otherwise-undiagnosable field report
 * (a false extra sajda during live use, with zero way to reconstruct what
 * the classifier actually saw at the time): `SessionService` is the intended
 * consumer, logging this in debug builds only.
 */
typealias WindowClassifiedListener = (windowStartNanos: Long, classification: PostureClassification) -> Unit

class DetectionPipeline(
    private val classifier: PostureClassifier,
    private val prayerType: PrayerType,
    private val gravityEstimator: GravityEstimator = GravityEstimator(),
    private val windowFeatureExtractor: WindowFeatureExtractor = WindowFeatureExtractor(),
    private val inactivityTimeoutNanos: Long = PrayerStateMachine.DEFAULT_INACTIVITY_TIMEOUT_NANOS,
    private val onWindowClassified: WindowClassifiedListener = { _, _ -> },
) {
    /**
     * [gyro] (m7-15): the session's gyroscope readings, time-ordered. When present, each
     * wrist move's signature ([MoveSignatureTracker]) also feeds the state machine
     * ([PrayerStateMachine.onMove]); when empty (every trace before m7-14, and live
     * sessions today), the pipeline behaves exactly as before.
     */
    fun process(
        samples: Flow<AccelSample>,
        gyro: List<GyroSample> = emptyList(),
    ): Flow<PrayerEvent> =
        flow {
            var currentWindowNanos = 0L
            // Constructed lazily, on the first window, not eagerly here: PrayerStateMachine
            // captures clock.nowNanos() once at construction (as its inactivity-timeout
            // baseline) — building it before currentWindowNanos holds a real timestamp
            // would seed that baseline at 0, which is far enough in the past to make the
            // very first window spuriously fire InactivityTimeout.
            var stateMachine: PrayerStateMachine? = null

            val tracker = gyro.takeIf { it.isNotEmpty() }?.let(::MoveSignatureTracker)
            val moves = ArrayDeque<WristMove>()
            val tracked =
                if (tracker ==
                    null
                ) {
                    samples
                } else {
                    samples.onEach { s -> tracker.onAccel(s)?.let(moves::addLast) }
                }
            val gravityVectors = gravityEstimator.estimate(tracked)
            val windows = windowFeatureExtractor.extract(gravityVectors)
            windows.collect { window ->
                currentWindowNanos = window.windowStartNanos
                val machine =
                    stateMachine ?: PrayerStateMachine(
                        clock = Clock { currentWindowNanos },
                        prayerType = prayerType,
                        inactivityTimeoutNanos = inactivityTimeoutNanos,
                    ).also { stateMachine = it }
                // Moves recognised among this window's samples, before it's classified.
                while (moves.isNotEmpty()) {
                    moves.removeFirst().let { machine.onMove(it.atNanos, it.verticalMeters) }.forEach { emit(it) }
                }
                val classification = classifier.classify(window)
                onWindowClassified(window.windowStartNanos, classification)
                machine.onPostureClassified(classification.posture, classification.confidence).forEach { event ->
                    emit(event)
                }
            }
        }
}
