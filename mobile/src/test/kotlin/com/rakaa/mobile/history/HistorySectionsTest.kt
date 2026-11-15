package com.rakaa.mobile.history

import com.rakaa.wear.detection.light.CounterPrayer
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class HistorySectionsTest {
    private val zone = ZoneId.of("Asia/Riyadh") // UTC+3, so local and UTC days differ late at night

    private fun entry(
        id: String,
        local: String,
    ) = CounterEntry(
        id = id,
        prayer = CounterPrayer.Isha,
        rakaat = 4,
        sujood = 8,
        detected = 8,
        completedAtEpochMillis =
            LocalDateTime
                .parse(local)
                .atZone(zone)
                .toInstant()
                .toEpochMilli(),
    )

    @Test
    fun `entries are grouped by the local day they finished, newest day first`() {
        val entries =
            listOf(
                entry("c", "2026-11-15T01:30"), // 22:30 UTC the day before
                entry("b", "2026-11-14T23:50"),
                entry("a", "2026-11-14T20:00"),
                entry("z", "2026-10-24T19:00"),
            )
        val sections = historySections(entries, zone)
        assertEquals(
            listOf(LocalDate.of(2026, 11, 15), LocalDate.of(2026, 11, 14), LocalDate.of(2026, 10, 24)),
            sections.map { it.day },
        )
        assertEquals(listOf(listOf("c"), listOf("b", "a"), listOf("z")), sections.map { s -> s.entries.map { it.id } })
    }

    @Test
    fun `no entries, no sections`() {
        assertEquals(emptyList<HistorySection>(), historySections(emptyList(), zone))
    }

    @Test
    fun `days are titled Today, Yesterday, or by date`() {
        val today = LocalDate.of(2026, 11, 15)
        assertEquals(DayTitle.Today, dayTitle(today, today))
        assertEquals(DayTitle.Yesterday, dayTitle(today.minusDays(1), today))
        assertEquals(DayTitle.Date(today.minusDays(2)), dayTitle(today.minusDays(2), today))
    }
}
