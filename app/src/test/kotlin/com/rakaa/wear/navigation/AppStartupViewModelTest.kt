package com.rakaa.wear.navigation

import com.rakaa.wear.detection.PrayerType
import com.rakaa.wear.session.FakeClock
import com.rakaa.wear.session.SessionRepository
import org.junit.Assert.assertEquals
import org.junit.Test

/** No Android dependency, matching [SessionRepository]'s own testability bar. */
class AppStartupViewModelTest {
    @Test
    fun `no session running -- starts on Start`() {
        val viewModel = AppStartupViewModel(SessionRepository(FakeClock()))

        assertEquals(RakaaDestination.Start.route, viewModel.startDestination)
    }

    @Test
    fun `a session already running -- starts directly on that prayer's Session route`() {
        val repository = SessionRepository(FakeClock())
        repository.startSession(PrayerType.MAGHRIB)

        val viewModel = AppStartupViewModel(repository)

        assertEquals(sessionRoute(PrayerType.MAGHRIB), viewModel.startDestination)
    }
}
