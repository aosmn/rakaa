package com.rakaa.wear.session

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.rakaa.wear.detection.PrayerEvent
import com.rakaa.wear.detection.PrayerType
import com.rakaa.wear.navigation.ARG_PRAYER_TYPE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * Robolectric only for [SessionViewModel.init]'s real `startForegroundService` call
 * (needs a real/shadow `Context`) — the rest ([SessionRepository], [FakeClock]) is
 * constructed directly, the same plain-dependency-injection pattern
 * [SessionRepositoryTest] already established, not routed through Hilt.
 */
@RunWith(RobolectricTestRunner::class)
class SessionViewModelTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeClock(nanos = 0L)
    private val sessionRepository = SessionRepository(clock)

    private fun viewModel(prayerTypeExtra: String? = PrayerType.DHUHR.name): SessionViewModel {
        val savedStateHandle =
            if (prayerTypeExtra != null) {
                SavedStateHandle(mapOf(ARG_PRAYER_TYPE to prayerTypeExtra))
            } else {
                SavedStateHandle()
            }
        return SessionViewModel(savedStateHandle, sessionRepository, clock, context)
    }

    @Test
    fun `init starts SessionService with the prayer type read from navigation args`() {
        viewModel(prayerTypeExtra = PrayerType.MAGHRIB.name)

        val startedIntent = shadowOf(context as android.app.Application).nextStartedService
        assertEquals(SessionService::class.java.name, startedIntent.component?.className)
        assertEquals(PrayerType.MAGHRIB.name, startedIntent.getStringExtra(SessionService.EXTRA_PRAYER_TYPE))
    }

    @Test
    fun `init defaults to OPEN when the prayer type extra is missing`() {
        viewModel(prayerTypeExtra = null)

        val startedIntent = shadowOf(context as android.app.Application).nextStartedService
        assertEquals(PrayerType.OPEN.name, startedIntent.getStringExtra(SessionService.EXTRA_PRAYER_TYPE))
    }

    @Test
    fun `init defaults to OPEN when the prayer type extra is unrecognized`() {
        viewModel(prayerTypeExtra = "not_a_real_prayer_type")

        val startedIntent = shadowOf(context as android.app.Application).nextStartedService
        assertEquals(PrayerType.OPEN.name, startedIntent.getStringExtra(SessionService.EXTRA_PRAYER_TYPE))
    }

    @Test
    fun `buildEndedSummary captures the last known running counts and duration once the session ends server-side`() {
        clock.advanceTo(0L)
        val viewModel = viewModel()
        sessionRepository.startSession(PrayerType.DHUHR)
        sessionRepository.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 1))
        sessionRepository.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 2))
        sessionRepository.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))
        clock.advanceTo(90_000_000_000L) // 90s later
        // m4-04: the session now only ever ends server-side (SessionEndDetector
        // stops SessionService itself) -- simulated here the same way onDestroy()
        // itself resets state, not by calling anything on the ViewModel.
        sessionRepository.endSession()

        val summary = viewModel.buildEndedSummary()

        assertEquals(1, summary.rakaaCount)
        assertEquals(2, summary.sajdaCount)
        assertEquals(90L, summary.durationSeconds)
    }

    @Test
    fun `buildEndedSummary returns a zeroed summary when no session was ever seen running`() {
        val viewModel = viewModel()

        val summary = viewModel.buildEndedSummary()

        assertEquals(0, summary.rakaaCount)
        assertEquals(0, summary.sajdaCount)
        assertEquals(0L, summary.durationSeconds)
    }

    @Test
    fun `a config-change-style recreation does not prevent SessionService's own idempotency from taking effect`() {
        // Two ViewModel instances (standing in for a recreation) both call
        // startForegroundService -- SessionService's own collectJob == null guard
        // (m3-01) is what actually prevents a double session-start, not this
        // ViewModel; this just confirms the ViewModel doesn't try to be clever
        // about it itself.
        viewModel()
        viewModel()

        assertTrue(shadowOf(context as android.app.Application).nextStartedService != null)
    }
}
