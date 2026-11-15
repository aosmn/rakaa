package com.rakaa.mobile.counter

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rakaa.mobile.dnd.NoDndAccessException
import com.rakaa.mobile.dnd.PhoneDnd
import com.rakaa.mobile.history.CounterHistoryRepository
import com.rakaa.mobile.settings.CounterSettings
import com.rakaa.mobile.settings.CounterSettingsRepository
import com.rakaa.mobile.settings.CounterVibration
import com.rakaa.wear.detection.light.CounterPrayer
import com.rakaa.wear.detection.light.CounterProgress
import com.rakaa.wear.detection.light.LightDetectionConfig
import com.rakaa.wear.detection.light.LightEvent
import com.rakaa.wear.detection.light.LightSujoodDetector
import com.rakaa.wear.detection.light.RoomCalibration
import com.rakaa.wear.detection.light.RoomCalibrator
import com.rakaa.wear.detection.light.SpellLog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/** What Setup shows. [settings] is null until loaded; the prayer tiles wait for it. */
data class SetupState(
    val settings: CounterSettings?,
    val dndGranted: Boolean,
    val hasSensor: Boolean,
    /** DND couldn't be switched on although access is granted: say so, and don't count. */
    val dndFailed: Boolean,
) {
    val canStart: Boolean get() = settings != null && dndGranted && hasSensor
}

/**
 * The phone counter (m8-05): one prayer from tapping its tile to after salam.
 * The flow, wording and timings follow qadaa-native's counter
 * (`src/features/LightSensor.js`), without logging or Full day.
 *
 * Every stage change goes through [moveTo], which ends DND whenever the user
 * is no longer praying ([inPrayer]), so no way out of a count can leave the
 * phone silenced.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // one public function per user action on the counter, plus the steps of a count
class CounterViewModel
    @Suppress("LongParameterList") // its injected collaborators; a holder object would only hide them
    @Inject
    constructor(
        private val sensor: LightSensor,
        private val clock: CounterClock,
        private val haptics: CounterHaptics,
        private val dnd: PhoneDnd,
        private val settingsRepository: CounterSettingsRepository,
        private val history: CounterHistoryRepository,
        private val spellRecorder: SpellRecorder,
    ) : ViewModel() {
        private val _stage = MutableStateFlow<CounterStage>(CounterStage.Setup)
        val stage: StateFlow<CounterStage> = _stage.asStateFlow()

        private val dndGranted = MutableStateFlow(dnd.isAccessGranted())
        private val dndFailed = MutableStateFlow(false)

        val setup: StateFlow<SetupState> =
            combine(settingsRepository.settings, dndGranted, dndFailed) { settings, granted, failed ->
                SetupState(settings, granted, sensor.isAvailable, failed)
            }.stateIn(
                viewModelScope,
                SharingStarted.Eagerly,
                SetupState(null, dndGranted.value, sensor.isAvailable, dndFailed = false),
            )

        /** The running count: countdown, counting, and Count complete's timeout. */
        private var session: Job? = null

        /** The history entry of the current count, for corrections. */
        private var historyId: String? = null

        /** The current count's dark spells (m7-12), from counting until it ends. */
        private var spellLog: SpellLogBuilder? = null

        /** Called on resume: the user may be back from the system's DND access page. */
        fun refreshDndAccess() {
            dndGranted.value = dnd.isAccessGranted()
        }

        fun setTravelling(travelling: Boolean): Job =
            viewModelScope.launch { settingsRepository.update { it.copy(travelling = travelling) } }

        fun setOtherRakaat(rakaat: Int): Job =
            viewModelScope.launch {
                settingsRepository.update { it.copy(otherRakaat = rakaat) }
            }

        /** One tap on a prayer: DND on, then the countdown. Never counts without DND. */
        fun start(
            prayer: CounterPrayer,
            rakaat: Int,
        ) {
            val counted = CountedPrayer(prayer, rakaat)
            session?.cancel()
            dndFailed.value = false
            try {
                dnd.start(rakaat)
            } catch (_: NoDndAccessException) {
                dndGranted.value = false // access was revoked: the card comes back
                moveTo(CounterStage.Setup)
                return
            } catch (
                @Suppress("TooGenericExceptionCaught") _: RuntimeException,
            ) {
                dndFailed.value = true
                moveTo(CounterStage.Setup)
                return
            }
            // At once, so the tiles can't be tapped twice while the countdown starts.
            moveTo(CounterStage.Countdown(counted, LightDetectionConfig.COUNTDOWN_SECONDS))
            session = viewModelScope.launch { runCount(counted) }
        }

        /** Android Back: one step towards Setup. Returns false on Setup, so the app can close. */
        fun onBack(): Boolean {
            when (val stage = _stage.value) {
                CounterStage.Setup -> return false
                is CounterStage.Counting -> _stage.value = stage.copy(confirmingEnd = true)
                // Countdown: Cancel. Count complete and after: the count is already saved.
                else -> endSession()
            }
            return true
        }

        fun keepCounting() {
            val stage = _stage.value
            if (stage is CounterStage.Counting) _stage.value = stage.copy(confirmingEnd = false)
        }

        /** Cancel on the countdown, End in "End counting?", Done after the count, Back from Too dark. */
        fun endSession() {
            session?.cancel()
            if (_stage.value is CounterStage.Counting) saveSpellLog(SpellLog.Ending.Ended)
            moveTo(CounterStage.Setup)
        }

        /** "After salam, tap to continue." */
        fun onCountCompleteTapped() {
            val stage = _stage.value as? CounterStage.CountComplete ?: return
            session?.cancel() // the timeout
            moveTo(
                CounterStage.Correction(stage.counted, stage.counted.maxSujood, stage.roomWentDark, prayerOver = true),
            )
        }

        /** Any touch after the count, or leaving the app: salam is done. */
        fun onPrayerOver() {
            val stage = _stage.value
            if (stage is CounterStage.Correction && !stage.prayerOver) moveTo(stage.copy(prayerOver = true))
        }

        /** +/- after the count, saved to the history as it's made. */
        fun correct(delta: Int): Job? {
            val stage = _stage.value as? CounterStage.Correction ?: return null
            val sujood = (stage.sujood + delta).coerceIn(0, stage.counted.maxSujood)
            moveTo(stage.copy(sujood = sujood, prayerOver = true))
            return historyId?.let { id -> viewModelScope.launch { history.correct(id, sujood) } }
        }

        /** Count another / Try again: the same prayer from its countdown. */
        fun again() {
            when (val stage = _stage.value) {
                is CounterStage.Correction -> start(stage.counted.prayer, stage.counted.rakaat)
                is CounterStage.TooDark -> start(stage.counted.prayer, stage.counted.rakaat)
                else -> Unit
            }
        }

        override fun onCleared() {
            if (_stage.value.inPrayer) dnd.stop()
        }

        private fun saveSpellLog(ending: SpellLog.Ending) {
            val log = spellLog?.build(ending) ?: return
            spellLog = null
            // Its own coroutine, so ending the count (which cancels the session) can't cut it short.
            viewModelScope.launch { spellRecorder.save(log) }
        }

        private fun moveTo(next: CounterStage) {
            val wasPraying = _stage.value.inPrayer
            _stage.value = next
            if (wasPraying && !next.inPrayer) dnd.stop()
        }

        private suspend fun runCount(counted: CountedPrayer) {
            settingsRepository.update { it.copy(tipSeen = true) }
            val settings = settingsRepository.current()
            when (val room = measureRoom(counted)) {
                RoomCalibration.TooDark -> moveTo(CounterStage.TooDark(counted))
                is RoomCalibration.Ready -> {
                    val roomWentDark = countSujood(counted, settings, room.roomLux)
                    complete(counted, settings, roomWentDark)
                }
            }
        }

        /** The countdown: the room's light is measured while the user steps back. */
        private suspend fun measureRoom(counted: CountedPrayer): RoomCalibration {
            val calibrator = RoomCalibrator()
            coroutineScope {
                val measuring = launch { sensor.readings().collect(calibrator::onReading) }
                for (seconds in LightDetectionConfig.COUNTDOWN_SECONDS downTo 1) {
                    moveTo(CounterStage.Countdown(counted, seconds))
                    delay(SECOND_MILLIS)
                }
                measuring.cancel()
            }
            return calibrator.result()
        }

        /** Counts until the prayer's last sujood. Returns whether the room went dark meanwhile. */
        private suspend fun countSujood(
            counted: CountedPrayer,
            settings: CounterSettings,
            roomLux: Double,
        ): Boolean {
            val config = settings.detectionConfig()
            val start = clock.nowMillis()
            val detector = LightSujoodDetector(config, counted.maxSujood, roomLux, start)
            val log = SpellLogBuilder(counted, config, roomLux, clock.wallMillis(), start).also { spellLog = it }
            val lastSujood = CompletableDeferred<Unit>()

            fun handle(events: List<LightEvent>) {
                events.forEach(log::add)
                events.filterIsInstance<LightEvent.SujoodCounted>().forEach { event ->
                    onSujood(counted, event.count, settings.vibration)
                    if (event.count == counted.maxSujood) lastSujood.complete(Unit)
                }
            }
            moveTo(CounterStage.Counting(counted, CounterProgress(0, counted.rakaat)))
            coroutineScope {
                val reading = launch { sensor.readings().collect { handle(detector.onReading(clock.nowMillis(), it)) } }
                val ticking =
                    launch {
                        while (isActive) {
                            delay(LightDetectionConfig.CHECK_MILLIS)
                            handle(detector.onTick(clock.nowMillis()))
                        }
                    }
                lastSujood.await() // the last sujood ends the count: the sensor stops
                reading.cancel()
                ticking.cancel()
            }
            return detector.roomWentDark
        }

        private fun onSujood(
            counted: CountedPrayer,
            count: Int,
            vibration: CounterVibration,
        ) {
            val stage = _stage.value as? CounterStage.Counting ?: return
            _stage.value = stage.copy(progress = CounterProgress(count, counted.rakaat))
            // The last sujood gets the longer end pulse instead, so the end can be told apart by feel.
            if (vibration == CounterVibration.EachSujood && count < counted.maxSujood) haptics.sujoodPulse()
        }

        private suspend fun complete(
            counted: CountedPrayer,
            settings: CounterSettings,
            roomWentDark: Boolean,
        ) {
            if (settings.vibration != CounterVibration.Off) haptics.endPulse()
            saveSpellLog(SpellLog.Ending.Complete)
            // Saved before Count complete shows, so a crash still leaves a record
            // and a quick correction always has an entry to update.
            historyId = history.add(counted.prayer, counted.rakaat, detected = counted.maxSujood)
            moveTo(CounterStage.CountComplete(counted, roomWentDark))
            delay(COMPLETE_TIMEOUT_MILLIS)
            moveTo(CounterStage.Correction(counted, counted.maxSujood, roomWentDark, prayerOver = false))
        }

        companion object {
            private const val SECOND_MILLIS = 1_000L

            /** "Count complete" moves on by itself after this if not tapped (qadaa-native's Q19). */
            const val COMPLETE_TIMEOUT_MILLIS = 120_000L
        }
    }
