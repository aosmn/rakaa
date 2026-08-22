package com.rakaa.wear.haptics

import com.rakaa.wear.detection.PrayerEvent
import com.rakaa.wear.detection.PrayerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HapticsControllerTest {
    private val vibrator = FakeVibratorAccess()

    private fun controller(
        settings: HapticsSettings,
        prayerType: PrayerType = PrayerType.DHUHR,
    ) = HapticsController(vibrator, settings, prayerType)

    // --- Sajda tick ---

    @Test
    fun `sajda tick fires immediately on the first sajda of a rakaa when enabled`() {
        val controller = controller(HapticsSettings(sajdaTickEnabled = true))

        controller.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 1))

        assertEquals(1, vibrator.calls.size)
        assertEquals(listOf(40L), vibrator.calls.single().timingsMillis)
    }

    @Test
    fun `sajda tick does not fire on the second sajda of a rakaa`() {
        val controller = controller(HapticsSettings(sajdaTickEnabled = true))

        controller.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 2))

        assertTrue(vibrator.calls.isEmpty())
    }

    @Test
    fun `sajda tick does not fire when disabled`() {
        val controller = controller(HapticsSettings(sajdaTickEnabled = false))

        controller.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 1))

        assertTrue(vibrator.calls.isEmpty())
    }

    // --- Rakaa count mode ---

    @Test
    fun `rakaa count mode plays N taps immediately, same as the sajda tick`() {
        val controller = controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.Count))

        controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 2))

        val call = vibrator.calls.single()
        // 2 taps, 160ms each (amplitude control available), separated by one 350ms silent gap.
        assertEquals(listOf(160L, 350L, 160L), call.timingsMillis)
        assertEquals(listOf(220, 0, 220), call.amplitudes)
    }

    @Test
    fun `rakaa count mode lengthens the tap duration when amplitude control is unavailable`() {
        vibrator.hasAmplitudeControl = false
        val controller = controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.Count))

        controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))

        assertEquals(listOf(200L), vibrator.calls.single().timingsMillis)
    }

    @Test
    fun `rakaa count mode does nothing in open mode`() {
        val controller =
            controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.Count), PrayerType.OPEN)

        controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))

        assertTrue(vibrator.calls.isEmpty())
    }

    @Test
    fun `rakaa count mode stays silent for an anomalous rakaaCount beyond the expected total`() {
        // DHUHR expects 4 -- a 5th pairing (e.g. a known-benign trailing extra
        // sajda, per m2-03's addendum) must not replay rakaa 4's own pattern.
        val controller = controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.Count))

        controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 5))

        assertTrue(vibrator.calls.isEmpty())
    }

    @Test
    fun `mode Off plays nothing on RakaaCompleted`() {
        val controller = controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.Off))

        controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))

        assertTrue(vibrator.calls.isEmpty())
    }

    // --- Final-rakaa cue mode ---

    @Test
    fun `final-rakaa cue fires exactly one tap at the start of the last expected rakaa`() {
        // DHUHR expects 4 -- "start of the last rakaa" is when rakaa 3 completes.
        val controller = controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.FinalCue))

        controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 3))

        assertEquals(listOf(160L), vibrator.calls.single().timingsMillis)
    }

    @Test
    fun `final-rakaa cue does not fire on other rakaa completions`() {
        val controller = controller(HapticsSettings(rakaaFeedbackMode = RakaaFeedbackMode.FinalCue))

        controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))
        controller.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 2))

        assertTrue(vibrator.calls.isEmpty())
    }

    // --- Other events ---

    @Test
    fun `PrayerCompleted and InactivityTimeout are no-ops`() {
        val controller = controller(HapticsSettings(RakaaFeedbackMode.Count, sajdaTickEnabled = true))

        controller.onEvent(PrayerEvent.PrayerCompleted(rakaaCount = 4))
        controller.onEvent(PrayerEvent.InactivityTimeout)

        assertTrue(vibrator.calls.isEmpty())
    }
}
