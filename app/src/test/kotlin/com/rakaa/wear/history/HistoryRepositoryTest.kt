package com.rakaa.wear.history

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.rakaa.wear.data.HistoryProto
import com.rakaa.wear.data.HistorySerializer
import com.rakaa.wear.detection.PrayerType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * A real [DataStore] backed by a temp file (no Android/Robolectric needed --
 * `DataStoreFactory.create` is plain Kotlin), the same pattern
 * `CalibrationRepositoryTest`/`SettingsRepositoryTest` already established.
 */
class HistoryRepositoryTest {
    private lateinit var dataStore: DataStore<HistoryProto>
    private lateinit var repository: HistoryRepository

    @Before
    fun setUp() {
        val file = File.createTempFile("history_test", ".pb")
        file.deleteOnExit()
        dataStore = DataStoreFactory.create(serializer = HistorySerializer, produceFile = { file })
        repository = HistoryRepository(dataStore)
    }

    @Test
    fun `sessions is empty before anything is ever recorded`() =
        runTest {
            assertTrue(repository.sessions.first().isEmpty())
        }

    @Test
    fun `recordSession round-trips every field exactly`() =
        runTest {
            repository.recordSession(
                prayerType = PrayerType.DHUHR,
                rakaaCount = 4,
                sajdaCount = 8,
                durationSeconds = 312L,
            )

            val session = repository.sessions.first().single()
            assertEquals(PrayerType.DHUHR, session.prayerType)
            assertEquals(4, session.rakaaCount)
            assertEquals(8, session.sajdaCount)
            assertEquals(312L, session.durationSeconds)
            assertTrue(session.endedAtEpochMillis > 0L)
        }

    @Test
    fun `every PrayerType round-trips through the persisted proto`() =
        runTest {
            PrayerType.entries.forEach { prayerType ->
                repository.recordSession(prayerType, rakaaCount = 1, sajdaCount = 2, durationSeconds = 1L)
            }

            val recordedTypes = repository.sessions.first().map { it.prayerType }
            assertEquals(PrayerType.entries.reversed(), recordedTypes)
        }

    @Test
    fun `sessions reads newest-first regardless of recording order`() =
        runTest {
            repository.recordSession(PrayerType.MAGHRIB, rakaaCount = 3, sajdaCount = 6, durationSeconds = 1L)
            repository.recordSession(PrayerType.FAJR, rakaaCount = 2, sajdaCount = 4, durationSeconds = 1L)
            repository.recordSession(PrayerType.DHUHR, rakaaCount = 4, sajdaCount = 8, durationSeconds = 1L)

            val order = repository.sessions.first().map { it.prayerType }
            assertEquals(listOf(PrayerType.DHUHR, PrayerType.FAJR, PrayerType.MAGHRIB), order)
        }

    @Test
    fun `recording past 200 sessions drops the oldest, keeping exactly the last 200`() =
        runTest {
            // rakaaCount doubles as a unique, easy-to-assert-on ordinal marker here.
            repeat(205) { index ->
                repository.recordSession(PrayerType.OPEN, rakaaCount = index + 1, sajdaCount = 0, durationSeconds = 0L)
            }

            val sessions = repository.sessions.first()
            assertEquals(200, sessions.size)
            assertEquals(205, sessions.first().rakaaCount) // newest
            assertEquals(6, sessions.last().rakaaCount) // oldest retained -- 1..5 evicted
        }
}
