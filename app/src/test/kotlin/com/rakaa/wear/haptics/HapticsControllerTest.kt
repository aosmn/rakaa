package com.rakaa.wear.haptics

import com.rakaa.wear.detection.PrayerEvent
import com.rakaa.wear.detection.PrayerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HapticsControllerTest {
    private val vibrator = FakeVibratorAccess()

    private fun controller(
        settings: HapticsSettings,
        prayerType: PrayerType = PrayerType.DHUHR,
        scope: CoroutineScope,
    ) = HapticsController(vibrator, settings, prayerType, scope)

    // --- Sajda tick ---

    @Test
    fun `sajda tick fires immediately on the first sajda of a rakaa when enabled`() =
        runTest {
            val controller = controller(HapticsSettings(sajdaTickEnabled = true), scope = this)

            controller.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 1))

            // No delay() involved for the sajda tick -- true even with zero virtual time elapsed.
            assertEquals(1, vibrator.calls.size)
            assertEquals(listOf(40L), vibrator.calls.single().timingsMillis)
        }

    @Test
    fun `sajda tick does not fire on the second sajda of a rakaa`() =
        runTest {
            val controller = controller(HapticsSettings(sajdaTickEnabled = true), scope = this)

            controller.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 2))

            assertTrue(vibrator.calls.isEmpty())
        }

    @Test
    fun `sajda tick does not fire when disabled`() =
        runTest {
            val controller = controller(HapticsSettings(sajdaTickEnabled = false), scope = this)

            controller.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 1))

            assertTrue(vibrator.calls.isEmpty())
        }

    // --- Rakaa count mode ---

    @Test
    fun `rakaa count mode plays N taps after the rise delay, not before`() =
        runTest {
            val controller =
                controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.Count), scope = this)

            controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 2))
            assertTrue("must not fire before the rise delay elapses", vibrator.calls.isEmpty())

            advanceUntilIdle()

            val call = vibrator.calls.single()
            // 2 taps, 160ms each (amplitude control available), separated by one 350ms silent gap.
            assertEquals(listOf(160L, 350L, 160L), call.timingsMillis)
            assertEquals(listOf(220, 0, 220), call.amplitudes)
        }

    @Test
    fun `rakaa count mode lengthens the tap duration when amplitude control is unavailable`() =
        runTest {
            vibrator.hasAmplitudeControl = false
            val controller =
                controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.Count), scope = this)

            controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))
            advanceUntilIdle()

            assertEquals(listOf(200L), vibrator.calls.single().timingsMillis)
        }

    @Test
    fun `rakaa count mode does nothing in open mode`() =
        runTest {
            val controller =
                controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.Count), PrayerType.OPEN, this)

            controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))
            advanceUntilIdle()

            assertTrue(vibrator.calls.isEmpty())
        }

    @Test
    fun `rakaa count mode stays silent for an anomalous rakaaCount beyond the expected total`() =
        runTest {
            // DHUHR expects 4 -- a 5th pairing (e.g. a known-benign trailing extra
            // sajda, per m2-03's addendum) must not replay rakaa 4's own pattern.
            val controller =
                controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.Count), scope = this)

            controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 5))
            advanceUntilIdle()

            assertTrue(vibrator.calls.isEmpty())
        }

    @Test
    fun `mode Off plays nothing on RakaaCompleted`() =
        runTest {
            val controller = controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.Off), scope = this)

            controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))
            advanceUntilIdle()

            assertTrue(vibrator.calls.isEmpty())
        }

    // --- Final-rakaa cue mode ---

    @Test
    fun `final-rakaa cue fires exactly one tap at the start of the last expected rakaa`() =
        runTest {
            // DHUHR expects 4 -- "start of the last rakaa" is when rakaa 3 completes.
            val controller =
                controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.FinalCue), scope = this)

            controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 3))
            advanceUntilIdle()

            assertEquals(listOf(160L), vibrator.calls.single().timingsMillis)
        }

    @Test
    fun `final-rakaa cue does not fire on other rakaa completions`() =
        runTest {
            val controller =
                controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.FinalCue), scope = this)

            controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))
            controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 2))
            advanceUntilIdle()

            assertTrue(vibrator.calls.isEmpty())
        }

    // --- Other events ---

    @Test
    fun `PrayerCompleted and InactivityTimeout are no-ops`() =
        runTest {
            val controller =
                controller(HapticsSettings(RakaaFeedbackMode.Count, sajdaTickEnabled = true), scope = this)

            controller.onEvent(PrayerEvent.PrayerCompleted(rakaaCount = 4))
            controller.onEvent(PrayerEvent.InactivityTimeout)
            advanceUntilIdle()

            assertTrue(vibrator.calls.isEmpty())
        }
}
