package com.rakaa.wear.ui.screens

import com.rakaa.wear.calibration.CalibrationStage
import com.rakaa.wear.calibration.CalibrationWizardUiState
import com.rakaa.wear.calibration.CapturePhase
import com.rakaa.wear.calibration.PostureMismatchReason
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [CalibrationWizardUiState.detail]'s state→copy mapping, plain JUnit (no
 * Compose/Robolectric needed) — m5-08's acknowledgment-of-the-previous-capture
 * text, m7-01's posture-mismatch copy, and m7-02's new JALSA stage, plus
 * regression checks that unrelated states didn't shift.
 */
class OnboardingScreenTest {
    @Test
    fun `JALSA ready has no acknowledgment -- nothing captured yet`() {
        val state = CalibrationWizardUiState(CalibrationStage.JALSA, CapturePhase.Ready)

        assertEquals("Tap Start, then sit as you would between two sajdas.", state.detail())
    }

    @Test
    fun `SUJOOD_1 ready acknowledges the jalsa capture and says what to do next`() {
        val state = CalibrationWizardUiState(CalibrationStage.SUJOOD_1, CapturePhase.Ready)

        assertEquals(
            "Nice — sitting position captured. Get down into a full prostration, then tap Start when you're ready.",
            state.detail(),
        )
    }

    @Test
    fun `SUJOOD_2 ready acknowledges the first sujood and says what to do next`() {
        val state = CalibrationWizardUiState(CalibrationStage.SUJOOD_2, CapturePhase.Ready)

        assertEquals(
            "Nice — first sujood captured. Stand up, then tap Start when you're ready for the second one.",
            state.detail(),
        )
    }

    @Test
    fun `RUKU ready acknowledges both sujoods and says what to do next`() {
        val state = CalibrationWizardUiState(CalibrationStage.RUKU, CapturePhase.Ready)

        assertEquals(
            "Nice — both sujoods captured. Stand up, then tap Start when you're ready for ruku.",
            state.detail(),
        )
    }

    @Test
    fun `SAVING acknowledges the ruku capture`() {
        val state = CalibrationWizardUiState(CalibrationStage.SAVING, CapturePhase.Ready)

        assertEquals("Nice — ruku captured. Saving your calibration...", state.detail())
    }

    @Test
    fun `DONE is unchanged`() {
        val state = CalibrationWizardUiState(CalibrationStage.DONE, CapturePhase.Ready)

        assertEquals("Detection is now tuned to you.", state.detail())
    }

    @Test
    fun `Capturing shows the same get-into-position prompt regardless of stage`() {
        val stages =
            listOf(CalibrationStage.JALSA, CalibrationStage.SUJOOD_1, CalibrationStage.SUJOOD_2, CalibrationStage.RUKU)

        stages.forEach { stage ->
            val state = CalibrationWizardUiState(stage, CapturePhase.Capturing)
            assertEquals("Get into position now, then hold...", state.detail())
        }
    }

    @Test
    fun `TooNoisy keeps its own consistent retry copy regardless of stage`() {
        val stages =
            listOf(CalibrationStage.JALSA, CalibrationStage.SUJOOD_1, CalibrationStage.SUJOOD_2, CalibrationStage.RUKU)

        stages.forEach { stage ->
            val state = CalibrationWizardUiState(stage, CapturePhase.TooNoisy)
            assertEquals(
                "Too much movement detected. Try snugging your strap, then retry.",
                state.detail(),
            )
        }
    }

    @Test
    fun `JALSA_LIKE mismatch during a sujood stage names the sitting-position confusion`() {
        val stages = listOf(CalibrationStage.SUJOOD_1, CalibrationStage.SUJOOD_2)

        stages.forEach { stage ->
            val phase = CapturePhase.PostureMismatch(PostureMismatchReason.JALSA_LIKE)
            val state = CalibrationWizardUiState(stage, phase)
            assertEquals(
                "That looked more like a sitting position than a prostration. " +
                    "Go all the way down, forehead near the floor, then retry.",
                state.detail(),
            )
        }
    }

    @Test
    fun `SUJOOD_LIKE mismatch during RUKU names the prostration confusion, distinct from the sujood-stage copy`() {
        val phase = CapturePhase.PostureMismatch(PostureMismatchReason.SUJOOD_LIKE)
        val state = CalibrationWizardUiState(CalibrationStage.RUKU, phase)

        assertEquals(
            "That looked more like a prostration than a bow. Keep your back flat, not all the way down, then retry.",
            state.detail(),
        )
    }

    @Test
    fun `JALSA_LIKE mismatch during RUKU gets bow-specific copy, distinct from the sujood-stage JALSA_LIKE copy`() {
        val phase = CapturePhase.PostureMismatch(PostureMismatchReason.JALSA_LIKE)
        val state = CalibrationWizardUiState(CalibrationStage.RUKU, phase)

        assertEquals(
            "That looked more like a sitting position than a bow. " +
                "Stand and bend forward with your back flat, then retry.",
            state.detail(),
        )
    }

    @Test
    fun `headline covers every stage, including the new JALSA stage`() {
        assertEquals(
            "Practice sitting (jalsa)",
            CalibrationWizardUiState(CalibrationStage.JALSA, CapturePhase.Ready).headline(),
        )
        assertEquals(
            "Practice sujood (1 of 2)",
            CalibrationWizardUiState(CalibrationStage.SUJOOD_1, CapturePhase.Ready).headline(),
        )
        assertEquals(
            "Practice sujood (2 of 2)",
            CalibrationWizardUiState(CalibrationStage.SUJOOD_2, CapturePhase.Ready).headline(),
        )
        assertEquals("Practice ruku", CalibrationWizardUiState(CalibrationStage.RUKU, CapturePhase.Ready).headline())
        assertEquals("Saving", CalibrationWizardUiState(CalibrationStage.SAVING, CapturePhase.Ready).headline())
        assertEquals(
            "Calibration saved",
            CalibrationWizardUiState(CalibrationStage.DONE, CapturePhase.Ready).headline(),
        )
    }
}
