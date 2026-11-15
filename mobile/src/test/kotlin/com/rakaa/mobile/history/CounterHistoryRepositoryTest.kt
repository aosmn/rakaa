package com.rakaa.mobile.history

import com.rakaa.mobile.DataStoreRule
import com.rakaa.mobile.MutableClock
import com.rakaa.wear.data.CounterHistorySerializer
import com.rakaa.wear.detection.light.CounterPrayer
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Duration
import java.time.Instant

class CounterHistoryRepositoryTest {
    @get:Rule
    val stores = DataStoreRule()

    private val clock = MutableClock(Instant.parse("2026-11-15T12:00:00Z"))
    private val repository = CounterHistoryRepository(stores.create(CounterHistorySerializer), clock)

    private suspend fun entries() = repository.entries.first()

    @Test
    fun `a completed count is saved with its prayer, rakaat, count and time`() =
        runTest {
            val id = repository.add(CounterPrayer.Maghrib, rakaat = 3, detected = 6)
            assertEquals(
                listOf(CounterEntry(id, CounterPrayer.Maghrib, 3, sujood = 6, detected = 6, clock.millis())),
                entries(),
            )
            assertFalse(entries().single().corrected)
        }

    @Test
    fun `entries read newest first`() =
        runTest {
            repository.add(CounterPrayer.Fajr, 2, 4)
            clock.instant += Duration.ofHours(1)
            repository.add(CounterPrayer.Dhuhr, 4, 8)
            assertEquals(listOf(CounterPrayer.Dhuhr, CounterPrayer.Fajr), entries().map { it.prayer })
        }

    @Test
    fun `a correction updates only that entry and keeps what was detected`() =
        runTest {
            val first = repository.add(CounterPrayer.Asr, 4, 8)
            repository.add(CounterPrayer.Isha, 4, 8)
            repository.correct(first, sujood = 7)
            val byId = entries().associateBy { it.id }
            assertEquals(7, byId.getValue(first).sujood)
            assertEquals(8, byId.getValue(first).detected)
            assertTrue(byId.getValue(first).corrected)
            assertEquals(1, entries().count { it.corrected })
        }

    @Test
    fun `correcting an entry that's gone changes nothing`() =
        runTest {
            repository.add(CounterPrayer.Fajr, 2, 4)
            val before = entries()
            repository.correct("missing", sujood = 1)
            assertEquals(before, entries())
        }

    @Test
    fun `entries older than 90 days are dropped on read and on the next write`() =
        runTest {
            repository.add(CounterPrayer.Fajr, 2, 4)
            clock.instant += Duration.ofDays(90)
            assertEquals("exactly 90 days old is kept", 1, entries().size)
            clock.instant += Duration.ofMinutes(1)
            assertTrue(entries().isEmpty())
            repository.add(CounterPrayer.Dhuhr, 4, 8)
            clock.instant -= Duration.ofDays(100) // even rewinding the clock can't bring it back: it's gone
            assertEquals(listOf(CounterPrayer.Dhuhr), repository.entries.first().map { it.prayer })
        }

    @Test
    fun `a save and a quick correction right after can't race`() =
        runTest {
            val id = repository.add(CounterPrayer.Isha, 4, 8)
            listOf(
                async { repository.correct(id, 7) },
                async { repository.add(CounterPrayer.Witr, 3, 6) },
            ).awaitAll()
            assertEquals(2, entries().size)
            assertEquals(7, entries().single { it.id == id }.sujood)
        }

    @Test
    fun `clear empties the history`() =
        runTest {
            repository.add(CounterPrayer.Fajr, 2, 4)
            repository.clear()
            assertTrue(entries().isEmpty())
        }
}
