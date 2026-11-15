package com.rakaa.mobile.history

import androidx.datastore.core.DataStore
import com.rakaa.wear.data.CounterEntryProto
import com.rakaa.wear.data.CounterHistoryProto
import com.rakaa.wear.data.CounterPrayerProto
import com.rakaa.wear.data.copy
import com.rakaa.wear.data.counterEntryProto
import com.rakaa.wear.data.counterHistoryProto
import com.rakaa.wear.detection.light.CounterPrayer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.Duration
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The counter history (m8-06): each count that reached Count complete, newest
 * first, kept on this phone for [KEEP_DAYS] days, as in qadaa-native's
 * `prayerCounter.js`. Entries past that are dropped on every read and write.
 *
 * Every write is one atomic `updateData` that the caller awaits, so a save at
 * Count complete and a quick +/- correction right after can't race, and
 * nothing is lost to a scope torn down mid-write (the handoff's m5-04 rule).
 */
@Singleton
class CounterHistoryRepository
    @Inject
    constructor(
        private val store: DataStore<CounterHistoryProto>,
        private val clock: Clock,
    ) {
        val entries: Flow<List<CounterEntry>> =
            store.data.map { proto -> proto.entriesList.filter { it.isKept() }.map { it.toDomain() } }

        /** Saves a just-completed count and returns its id, for corrections. */
        suspend fun add(
            prayer: CounterPrayer,
            rakaat: Int,
            detected: Int,
        ): String {
            val id = UUID.randomUUID().toString()
            val entry =
                counterEntryProto {
                    this.id = id
                    this.prayer = prayer.toProto()
                    this.rakaat = rakaat
                    sujood = detected
                    this.detected = detected
                    completedAtEpochMillis = clock.millis()
                }
            update { listOf(entry) + it }
            return id
        }

        /** Records the user's correction of a count. No-op for an id that's gone (cleared or expired). */
        suspend fun correct(
            id: String,
            sujood: Int,
        ) = update { list -> list.map { if (it.id == id) it.copy { this.sujood = sujood } else it } }

        suspend fun clear() {
            store.updateData { CounterHistoryProto.getDefaultInstance() }
        }

        private suspend fun update(change: (List<CounterEntryProto>) -> List<CounterEntryProto>) {
            store.updateData { proto ->
                counterHistoryProto { entries += change(proto.entriesList.filter { it.isKept() }) }
            }
        }

        private fun CounterEntryProto.isKept() = completedAtEpochMillis >= clock.millis() - KEEP.toMillis()

        private fun CounterEntryProto.toDomain() =
            CounterEntry(
                id = id,
                prayer = prayer.toDomain(),
                rakaat = rakaat,
                sujood = sujood,
                detected = detected,
                completedAtEpochMillis = completedAtEpochMillis,
            )

        private fun CounterPrayer.toProto(): CounterPrayerProto =
            when (this) {
                CounterPrayer.Fajr -> CounterPrayerProto.COUNTER_PRAYER_FAJR
                CounterPrayer.Dhuhr -> CounterPrayerProto.COUNTER_PRAYER_DHUHR
                CounterPrayer.Asr -> CounterPrayerProto.COUNTER_PRAYER_ASR
                CounterPrayer.Maghrib -> CounterPrayerProto.COUNTER_PRAYER_MAGHRIB
                CounterPrayer.Isha -> CounterPrayerProto.COUNTER_PRAYER_ISHA
                CounterPrayer.Witr -> CounterPrayerProto.COUNTER_PRAYER_WITR
                CounterPrayer.Other -> CounterPrayerProto.COUNTER_PRAYER_OTHER
            }

        private fun CounterPrayerProto.toDomain(): CounterPrayer =
            when (this) {
                CounterPrayerProto.COUNTER_PRAYER_FAJR -> CounterPrayer.Fajr
                CounterPrayerProto.COUNTER_PRAYER_DHUHR -> CounterPrayer.Dhuhr
                CounterPrayerProto.COUNTER_PRAYER_ASR -> CounterPrayer.Asr
                CounterPrayerProto.COUNTER_PRAYER_MAGHRIB -> CounterPrayer.Maghrib
                CounterPrayerProto.COUNTER_PRAYER_ISHA -> CounterPrayer.Isha
                CounterPrayerProto.COUNTER_PRAYER_WITR -> CounterPrayer.Witr
                // A corrupt or future-version value shows as Other rather than crashing.
                CounterPrayerProto.COUNTER_PRAYER_OTHER,
                CounterPrayerProto.COUNTER_PRAYER_UNSPECIFIED,
                CounterPrayerProto.UNRECOGNIZED,
                -> CounterPrayer.Other
            }

        companion object {
            const val KEEP_DAYS = 90L
            private val KEEP: Duration = Duration.ofDays(KEEP_DAYS)
        }
    }
