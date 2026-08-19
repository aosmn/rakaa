package com.rakaa.wear.ui.screens

import com.rakaa.wear.calibration.CalibrationStage
import com.rakaa.wear.calibration.CalibrationWizardUiState
import com.rakaa.wear.calibration.CapturePhase
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * m5-08: [CalibrationWizardUiState.detail]'s state→copy mapping, plain JUnit
 * (no Compose/Robolectric needed) -- the acknowledgment-of-the-previous-
 * capture text this story adds to each stage's `Ready`-phase detail, plus a
 * regression check that the surrounding, unchanged states didn't shift.
 */
class OnboardingScreenTest {
    @Test
    fun `SUJOOD_1 ready has no acknowledgment -- nothing captured yet`() {
        val state = CalibrationWizardUiState(CalibrationStage.SUJOOD_1, CapturePhase.Ready)

        assertEquals("Tap Start, then get into sujood.", state.detail())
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
        val stages = listOf(CalibrationStage.SUJOOD_1, CalibrationStage.SUJOOD_2, CalibrationStage.RUKU)

        stages.forEach { stage ->
            val state = CalibrationWizardUiState(stage, CapturePhase.Capturing)
            assertEquals("Get into position now, then hold...", state.detail())
        }
    }

    @Test
    fun `TooNoisy keeps its own consistent retry copy regardless of which sujood stage`() {
        val stages = listOf(CalibrationStage.SUJOOD_1, CalibrationStage.SUJOOD_2)

        stages.forEach { stage ->
            val state = CalibrationWizardUiState(stage, CapturePhase.TooNoisy)
            assertEquals(
                "Too much movement detected. Try snugging your strap, then retry.",
                state.detail(),
            )
        }
    }

    @Test
    fun `headline is unchanged by this story`() {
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
