package com.rakaa.wear.haptics

import com.rakaa.wear.detection.PrayerEvent
import com.rakaa.wear.detection.PrayerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Three independent, opt-in vibration modes (m4-05, `DESIGN-WEAROS.md` §2):
 * rakaa count, final-rakaa cue (mutually exclusive with each other, see
 * [RakaaFeedbackMode]), and sajda tick (independent toggle). Purely
 * event-driven — no session-spanning state of its own, constructed fresh per
 * session by [com.rakaa.wear.session.SessionService], mirroring
 * [com.rakaa.wear.detection.DetectionPipeline]'s own per-session lifecycle.
 *
 * [scope] is where the rakaa-count/final-cue patterns' delayed playback (see
 * [RISE_DELAY_MILLIS]) runs — injected (not a scope this class owns) so tests
 * can supply a [kotlinx.coroutines.test.TestScope] and fast-forward virtual
 * time rather than waiting on a real delay.
 */
class HapticsController(
    private val vibratorAccess: VibratorAccess,
    private val settings: HapticsSettings,
    private val prayerType: PrayerType,
    private val scope: CoroutineScope,
    private val riseDelayMillis: Long = RISE_DELAY_MILLIS,
) {
    fun onEvent(event: PrayerEvent) {
        when (event) {
            is PrayerEvent.SajdaDetected -> handleSajdaDetected(event)
            is PrayerEvent.RakaaCompleted -> handleRakaaCompleted(event)
            is PrayerEvent.PrayerCompleted, PrayerEvent.InactivityTimeout -> Unit
        }
    }

    /** Fires promptly, during the jalsa itself — no [riseDelayMillis] delay, unlike the rakaa-level modes below. */
    private fun handleSajdaDetected(event: PrayerEvent.SajdaDetected) {
        if (!settings.sajdaTickEnabled || event.ordinalInRakaa != 1) return
        // Duration alone (fixed regardless of amplitude support) stays the
        // differentiator from a rakaa tap -- see rakaaTapDurationMillis()'s doc.
        vibratorAccess.vibrate(
            timingsMillis = listOf(SAJDA_TICK_DURATION_MILLIS),
            amplitudes = listOf(SAJDA_TICK_AMPLITUDE),
        )
    }

    private fun handleRakaaCompleted(event: PrayerEvent.RakaaCompleted) {
        // Open mode: no expected count to cue against -- both rakaa-level modes disabled entirely.
        val expected = prayerType.expectedRakaat ?: return
        // An anomalous extra pair beyond the expected count (e.g. m2-03's documented
        // known-benign trailing extra sajda) would otherwise replay the same pattern a
        // real rakaa N already used -- silence here, not a misleading duplicate.
        if (event.rakaaCount > expected) return

        when (settings.rakaaFeedbackMode) {
            RakaaFeedbackMode.Off -> Unit
            RakaaFeedbackMode.Count -> scheduleRise { playRakaaTaps(event.rakaaCount) }
            RakaaFeedbackMode.FinalCue -> {
                // "the start of the last expected rakaa" -- i.e. right as the
                // second-to-last rakaa completes and the last one begins.
                if (event.rakaaCount == expected - 1) scheduleRise { playRakaaTaps(1) }
            }
        }
    }

    /**
     * `DESIGN-WEAROS.md` §2: "timed to fire as the user rises from the second
     * sajda, so the pattern plays during transition movement rather than
     * during stillness." The pipeline has no distinct "posture left sujood"
     * event to synchronize against precisely (`RakaaCompleted` fires the
     * instant the 0.8s sustained-hold threshold is crossed, typically while
     * still prostrate) -- [riseDelayMillis] is a deliberate, undocumented-exact-
     * value approximation of the gap until the user actually stands, not a
     * motion-synced trigger. Not validated against real rising-motion timing
     * on-device; a known limitation, not a precise guarantee.
     */
    private fun scheduleRise(playPattern: () -> Unit) {
        scope.launch {
            delay(riseDelayMillis)
            playPattern()
        }
    }

    private fun playRakaaTaps(count: Int) {
        val tapDurationMillis = rakaaTapDurationMillis()
        val timings = mutableListOf<Long>()
        val amplitudes = mutableListOf<Int>()
        repeat(count) { index ->
            timings += tapDurationMillis
            amplitudes += RAKAA_TAP_AMPLITUDE
            if (index != count - 1) {
                timings += RAKAA_TAP_GAP_MILLIS
                amplitudes += SILENT_AMPLITUDE
            }
        }
        vibratorAccess.vibrate(timings, amplitudes)
    }

    /**
     * `PLAN.md` §3: falls back to timing-only patterns when `hasAmplitudeControl()`
     * is false -- texture difference then comes from pulse length alone.
     * Amplitude values are still sent either way (harmless — a device
     * without amplitude control just ignores them); only the rakaa tap's own
     * duration lengthens to keep it clearly distinguishable from the fixed
     * 40 ms sajda tick without an amplitude cue to help.
     *
     * [RAKAA_TAP_DURATION_MILLIS] was doubled from an original 80 ms (and
     * [RAKAA_TAP_DURATION_NO_AMPLITUDE_MILLIS] from 120 ms) after real
     * on-device feedback: the faint/short-vs-firm/long texture contrast
     * against the sajda tick was perceptible, but rakaa 1's single tap
     * specifically (same *count* as a sajda tick, only duration/amplitude
     * differ) still read as too close to it. Not a re-derivation from any
     * measurement — the same undocumented-exact-value posture this
     * codebase already takes for [RISE_DELAY_MILLIS] and similar constants.
     */
    private fun rakaaTapDurationMillis(): Long =
        if (vibratorAccess.hasAmplitudeControl) RAKAA_TAP_DURATION_MILLIS else RAKAA_TAP_DURATION_NO_AMPLITUDE_MILLIS

    private companion object {
        const val RISE_DELAY_MILLIS = 1_500L

        const val SAJDA_TICK_DURATION_MILLIS = 40L
        const val SAJDA_TICK_AMPLITUDE = 60

        const val RAKAA_TAP_DURATION_MILLIS = 160L
        const val RAKAA_TAP_DURATION_NO_AMPLITUDE_MILLIS = 200L
        const val RAKAA_TAP_GAP_MILLIS = 350L
        const val RAKAA_TAP_AMPLITUDE = 220

        const val SILENT_AMPLITUDE = 0
    }
}
