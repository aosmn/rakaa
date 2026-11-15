package com.rakaa.mobile

import androidx.lifecycle.viewModelScope
import com.rakaa.mobile.history.CounterHistoryRepository
import com.rakaa.mobile.history.CounterHistoryViewModel
import com.rakaa.mobile.settings.AdvancedViewModel
import com.rakaa.mobile.settings.CounterSettings
import com.rakaa.mobile.settings.CounterSettingsRepository
import com.rakaa.mobile.settings.CounterVibration
import com.rakaa.wear.data.CounterHistorySerializer
import com.rakaa.wear.data.CounterSettingsSerializer
import com.rakaa.wear.detection.light.CounterPrayer
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Both ViewModels over real temp-file repositories. Assertions await the
 * eventual state (`first { ... }`) rather than peeking `.value` right after a
 * write, and each ViewModel's scope is cancelled after the test: the watch
 * app's `SettingsViewModelTest` documents why both are needed.
 */
class ViewModelsTest {
    @get:Rule
    val stores = DataStoreRule()

    private val clock = MutableClock(Instant.parse("2026-11-15T12:00:00Z"))
    private val settingsRepository = CounterSettingsRepository(stores.create(CounterSettingsSerializer))
    private val historyRepository = CounterHistoryRepository(stores.create(CounterHistorySerializer), clock)
    private val advanced by lazy { AdvancedViewModel(settingsRepository) }
    private val history by lazy { CounterHistoryViewModel(historyRepository, clock) }

    @After
    fun tearDown() {
        advanced.viewModelScope.cancel()
        history.viewModelScope.cancel()
    }

    @Test
    fun `advanced settings load, change, and reset`() =
        runTest {
            assertEquals(CounterSettings(), advanced.settings.filterNotNull().first())

            advanced.setSensitivityPercent(55).join()
            advanced.setMinSujoodMillis(1_300).join()
            advanced.setLearnFirstRakaa(true).join()
            advanced.setVibration(CounterVibration.AtEnd).join()
            advanced.setDimScreen(false).join()
            val changed =
                CounterSettings(
                    sensitivityPercent = 55,
                    minSujoodMillis = 1_300,
                    learnFirstRakaa = true,
                    vibration = CounterVibration.AtEnd,
                    dimScreen = false,
                )
            assertEquals(changed, advanced.settings.first { it == changed })

            advanced.resetToDefaults().join()
            assertEquals(CounterSettings(), advanced.settings.first { it == CounterSettings() })
        }

    @Test
    fun `history groups today's and yesterday's counts, and clears`() =
        runTest {
            historyRepository.add(CounterPrayer.Isha, 4, 8)
            clock.instant += Duration.ofDays(1)
            historyRepository.add(CounterPrayer.Fajr, 2, 4)

            val state = history.state.first { it != null && it.sections.size == 2 }!!
            assertEquals(LocalDate.of(2026, 11, 16), state.today)
            val prayersByDay = state.sections.map { it.entries.single().prayer }
            assertEquals(listOf(CounterPrayer.Fajr, CounterPrayer.Isha), prayersByDay)

            history.clear().join()
            assertEquals(emptyList<Any>(), history.state.first { it?.sections?.isEmpty() == true }!!.sections)
        }
}
