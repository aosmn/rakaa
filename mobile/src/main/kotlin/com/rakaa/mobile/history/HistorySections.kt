package com.rakaa.mobile.history

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** The entries of one day, newest first. */
data class HistorySection(
    val day: LocalDate,
    val entries: List<CounterEntry>,
)

/** How a section's day is titled: "Today", "Yesterday", or its date ("Sat 24 Oct"). */
sealed interface DayTitle {
    data object Today : DayTitle

    data object Yesterday : DayTitle

    data class Date(
        val day: LocalDate,
    ) : DayTitle
}

/** Groups newest-first [entries] by the local day each count finished. */
fun historySections(
    entries: List<CounterEntry>,
    zone: ZoneId,
): List<HistorySection> =
    entries
        .groupBy { Instant.ofEpochMilli(it.completedAtEpochMillis).atZone(zone).toLocalDate() }
        .map { (day, dayEntries) -> HistorySection(day, dayEntries) }

fun dayTitle(
    day: LocalDate,
    today: LocalDate,
): DayTitle =
    when (day) {
        today -> DayTitle.Today
        today.minusDays(1) -> DayTitle.Yesterday
        else -> DayTitle.Date(day)
    }
