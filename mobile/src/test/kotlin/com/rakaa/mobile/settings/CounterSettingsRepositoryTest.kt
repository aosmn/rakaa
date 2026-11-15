package com.rakaa.mobile.settings

import com.rakaa.mobile.DataStoreRule
import com.rakaa.wear.data.CounterSettingsSerializer
import com.rakaa.wear.data.counterSettingsProto
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CounterSettingsRepositoryTest {
    @get:Rule
    val stores = DataStoreRule()

    private val store = stores.create(CounterSettingsSerializer)
    private val repository = CounterSettingsRepository(store)

    @Test
    fun `a fresh install resolves to qadaa-native's defaults`() =
        runTest {
            val s = repository.current()
            assertEquals(CounterSettings(), s)
            assertEquals(40, s.sensitivityPercent)
            assertEquals(800L, s.minSujoodMillis)
            assertFalse(s.learnFirstRakaa)
            assertEquals(CounterVibration.Off, s.vibration)
            assertTrue("dim screen defaults on", s.dimScreen)
            assertEquals(2, s.otherRakaat)
        }

    @Test
    fun `every setting is persisted`() =
        runTest {
            val changed =
                CounterSettings(
                    sensitivityPercent = 25,
                    minSujoodMillis = 1_500,
                    learnFirstRakaa = true,
                    vibration = CounterVibration.EachSujood,
                    dimScreen = false,
                    travelling = true,
                    otherRakaat = 10,
                    tipSeen = true,
                )
            repository.update { changed }
            assertEquals(changed, repository.current())
        }

    @Test
    fun `out-of-range stored values fall back to the defaults`() =
        runTest {
            store.updateData {
                counterSettingsProto {
                    sensitivityPercent = 90
                    minSujoodMillis = 100
                    otherRakaat = 40
                }
            }
            val s = repository.current()
            assertEquals(40, s.sensitivityPercent)
            assertEquals(800L, s.minSujoodMillis)
            assertEquals(2, s.otherRakaat)
        }

    @Test
    fun `quick successive updates both land`() =
        runTest {
            listOf(
                async { repository.update { it.copy(dimScreen = false) } },
                async { repository.update { it.copy(vibration = CounterVibration.AtEnd) } },
            ).awaitAll()
            val s = repository.current()
            assertFalse(s.dimScreen)
            assertEquals(CounterVibration.AtEnd, s.vibration)
        }

    @Test
    fun `reset to defaults restores the Advanced settings but keeps setup choices and the tip flag`() =
        runTest {
            repository.update {
                CounterSettings(
                    sensitivityPercent = 25,
                    minSujoodMillis = 1_500,
                    learnFirstRakaa = true,
                    vibration = CounterVibration.AtEnd,
                    dimScreen = false,
                    travelling = true,
                    otherRakaat = 6,
                    tipSeen = true,
                )
            }

            repository.resetAdvanced()

            assertEquals(CounterSettings(travelling = true, otherRakaat = 6, tipSeen = true), repository.current())
        }

    @Test
    fun `the detection config carries the Advanced settings`() =
        runTest {
            repository.update { it.copy(sensitivityPercent = 30, minSujoodMillis = 1_000, learnFirstRakaa = true) }
            val config = repository.current().detectionConfig()
            assertEquals(30, config.sensitivityPercent)
            assertEquals(1_000L, config.minSujoodMillis)
            assertTrue(config.learnFirstRakaa)
        }
}
