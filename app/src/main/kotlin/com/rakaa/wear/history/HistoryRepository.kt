package com.rakaa.wear.history

import androidx.datastore.core.DataStore
import com.rakaa.wear.data.HistoryProto
import com.rakaa.wear.data.PrayerSessionProto
import com.rakaa.wear.data.PrayerTypeProto
import com.rakaa.wear.data.copy
import com.rakaa.wear.data.prayerSessionProto
import com.rakaa.wear.detection.PrayerType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persists completed sessions as a ring buffer of the last [MAX_SESSIONS]
 * (m5-04, `PLAN.md` §3 core-data `HistoryProto` -- "no Room needed at this
 * size"). `SessionViewModel.buildEndedSummary` is the sole writer, called
 * exactly once per real session end (mirrors `SessionRepository`'s own
 * single-writer discipline).
 */
@Singleton
class HistoryRepository
    @Inject
    constructor(
        private val store: DataStore<HistoryProto>,
    ) {
        /** Newest-first, for direct display -- the proto itself stores oldest-first (append order). */
        val sessions: Flow<List<PrayerSession>> =
            store.data.map { proto -> proto.sessionsList.map { it.toDomain() }.asReversed() }

        suspend fun recordSession(
            prayerType: PrayerType,
            rakaaCount: Int,
            sajdaCount: Int,
            durationSeconds: Long,
        ) {
            store.updateData {
                it.copy {
                    // `sessions` here resolves to this DSL scope's own repeated-field
                    // property (shadowing the class-level `sessions` Flow above) --
                    // deliberate, standard Kotlin nearest-scope resolution, not a bug.
                    sessions.add(
                        prayerSessionProto {
                            this.prayerType = prayerType.toProto()
                            this.rakaaCount = rakaaCount
                            this.sajdaCount = sajdaCount
                            this.durationSeconds = durationSeconds
                            endedAtEpochMillis = System.currentTimeMillis()
                        },
                    )
                    // protobuf-kotlin's DslList only generates add/addAll/set/clear for
                    // repeated fields, no removeAt -- trim by rebuilding from a plain
                    // list instead. One entry is added per call, so this can only ever
                    // be one entry over the cap, never more.
                    if (sessions.size > MAX_SESSIONS) {
                        val trimmed = sessions.toList().takeLast(MAX_SESSIONS)
                        sessions.clear()
                        sessions.addAll(trimmed)
                    }
                }
            }
        }

        private fun PrayerSessionProto.toDomain() =
            PrayerSession(
                prayerType = prayerType.toDomain(),
                rakaaCount = rakaaCount,
                sajdaCount = sajdaCount,
                durationSeconds = durationSeconds,
                endedAtEpochMillis = endedAtEpochMillis,
            )

        private fun PrayerType.toProto(): PrayerTypeProto =
            when (this) {
                PrayerType.FAJR -> PrayerTypeProto.PRAYER_TYPE_FAJR
                PrayerType.DHUHR -> PrayerTypeProto.PRAYER_TYPE_DHUHR
                PrayerType.ASR -> PrayerTypeProto.PRAYER_TYPE_ASR
                PrayerType.MAGHRIB -> PrayerTypeProto.PRAYER_TYPE_MAGHRIB
                PrayerType.ISHA -> PrayerTypeProto.PRAYER_TYPE_ISHA
                PrayerType.OPEN -> PrayerTypeProto.PRAYER_TYPE_OPEN
                PrayerType.TARAWEEH -> PrayerTypeProto.PRAYER_TYPE_TARAWEEH
            }

        private fun PrayerTypeProto.toDomain(): PrayerType =
            when (this) {
                PrayerTypeProto.PRAYER_TYPE_FAJR -> PrayerType.FAJR
                PrayerTypeProto.PRAYER_TYPE_DHUHR -> PrayerType.DHUHR
                PrayerTypeProto.PRAYER_TYPE_ASR -> PrayerType.ASR
                PrayerTypeProto.PRAYER_TYPE_MAGHRIB -> PrayerType.MAGHRIB
                PrayerTypeProto.PRAYER_TYPE_ISHA -> PrayerType.ISHA
                PrayerTypeProto.PRAYER_TYPE_OPEN -> PrayerType.OPEN
                PrayerTypeProto.PRAYER_TYPE_TARAWEEH -> PrayerType.TARAWEEH
                // A corrupted/future-version proto with an unrecognized enum value --
                // fails safely to OPEN rather than crashing, same posture
                // SettingsRepository's own RakaaFeedbackModeProto mapping takes.
                PrayerTypeProto.PRAYER_TYPE_UNSPECIFIED, PrayerTypeProto.UNRECOGNIZED -> PrayerType.OPEN
            }

        private companion object {
            const val MAX_SESSIONS = 200
        }
    }
