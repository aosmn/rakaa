package com.rakaa.wear.navigation

import com.rakaa.wear.detection.PrayerType
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * m5-05: [startDestination]'s three real branches, isolated from
 * `AppStartupViewModel`/Hilt/Compose entirely -- see that function's own doc
 * comment for why it takes plain strings instead of the ViewModel.
 */
class RakaaNavHostTest {
    @Test
    fun `a running session always wins over a tile extra`() {
        val runningDestination = sessionRoute(PrayerType.DHUHR)

        val result = startDestination(runningDestination, tilePrayerTypeExtra = PrayerType.ASR.name)

        assertEquals(runningDestination, result)
    }

    @Test
    fun `a valid tile extra lands on that prayer's session route when nothing is running`() {
        val result = startDestination(RakaaDestination.Start.route, tilePrayerTypeExtra = PrayerType.MAGHRIB.name)

        assertEquals(sessionRoute(PrayerType.MAGHRIB), result)
    }

    @Test
    fun `falls back to Start when nothing is running and there is no tile extra`() {
        val result = startDestination(RakaaDestination.Start.route, tilePrayerTypeExtra = null)

        assertEquals(RakaaDestination.Start.route, result)
    }

    @Test
    fun `falls back to Start when nothing is running and the tile extra is unrecognized`() {
        val result = startDestination(RakaaDestination.Start.route, tilePrayerTypeExtra = "not_a_real_prayer_type")

        assertEquals(RakaaDestination.Start.route, result)
    }
}
