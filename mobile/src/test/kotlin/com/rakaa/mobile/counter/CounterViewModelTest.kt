package com.rakaa.mobile.counter

import androidx.lifecycle.viewModelScope
import com.rakaa.mobile.MutableClock
import com.rakaa.mobile.history.CounterHistoryRepository
import com.rakaa.mobile.settings.CounterSettingsRepository
import com.rakaa.mobile.settings.CounterVibration
import com.rakaa.wear.data.CounterHistoryProto
import com.rakaa.wear.data.CounterSettingsProto
import com.rakaa.wear.detection.light.CounterPrayer
import com.rakaa.wear.detection.light.RejectReason
import com.rakaa.wear.detection.light.SpellLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

/**
 * Whole prayers through the real [CounterViewModel], detector and
 * repositories, with a scripted light sensor on virtual time: room 100 lux,
 * a sujood is 5 lux. Covers m8-05's state transitions, DND on and off at the
 * right moments, haptics, history and corrections.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CounterViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val sensor = FakeLightSensor()
    private val dnd = FakeDnd()
    private val haptics = FakeHaptics()
    private val spells = FakeSpellRecorder()
    private val settings = CounterSettingsRepository(InMemoryDataStore(CounterSettingsProto.getDefaultInstance()))
    private val history =
        CounterHistoryRepository(
            InMemoryDataStore(CounterHistoryProto.getDefaultInstance()),
            MutableClock(Instant.parse("2026-11-15T12:00:00Z")),
        )

    /** Virtual time; the wall clock is 2026-11-15 12:00:00 UTC plus it, so both move together. */
    private val clock =
        object : CounterClock {
            override fun nowMillis() = dispatcher.scheduler.currentTime

            override fun wallMillis() = WALL_START + dispatcher.scheduler.currentTime
        }
    private val viewModel by lazy {
        CounterViewModel(sensor, clock, haptics, dnd, settings, history, spells)
    }

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        viewModel.viewModelScope.cancel()
        Dispatchers.resetMain()
    }

    private val stage get() = viewModel.stage.value

    /**
     * Runs [body], then cancels the ViewModel's work: a count still running has
     * a tick loop that never ends, which runTest's final drain would chase forever.
     */
    private fun test(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            body()
            viewModel.viewModelScope.cancel()
        }

    /** Tap a prayer and get through the countdown in a lit room. */
    private fun TestScope.startCounting(
        prayer: CounterPrayer = CounterPrayer.Fajr,
        rakaat: Int = 2,
    ) {
        viewModel.start(prayer, rakaat)
        runCurrent()
        sensor.emit(ROOM)
        advanceTimeBy(COUNTDOWN_MILLIS + 1)
        runCurrent()
    }

    /** One sujood: 1.5 s of shade, then the light back, then a pause before the next. */
    private fun TestScope.sujood() {
        sensor.emit(SHADE)
        advanceTimeBy(1_500)
        sensor.emit(ROOM)
        runCurrent()
        advanceTimeBy(1_000)
    }

    @Test
    fun `a whole 2-rakaat prayer, from tap to after salam`() =
        test {
            viewModel.start(CounterPrayer.Fajr, 2)
            assertEquals("countdown shows at once", 5, (stage as CounterStage.Countdown).secondsLeft)
            assertEquals("DND on from the countdown", listOf(2), dnd.starts)

            runCurrent()
            sensor.emit(ROOM)
            advanceTimeBy(COUNTDOWN_MILLIS + 1)
            runCurrent()
            val counting = stage as CounterStage.Counting
            assertEquals(1 to 0, counting.progress.rakaa to counting.progress.sujoodInRakaa)

            repeat(3) { sujood() }
            assertEquals(2 to 1, (stage as CounterStage.Counting).progress.let { it.rakaa to it.sujoodInRakaa })
            sujood()

            assertTrue(stage is CounterStage.CountComplete)
            assertFalse("the sensor stops at the last sujood", sensor.listening)
            assertTrue("still prayer: the final sitting", dnd.silenced)
            val saved = history.entries.first().single()
            assertEquals(CounterPrayer.Fajr to 4, saved.prayer to saved.detected)

            advanceTimeBy(CounterViewModel.COMPLETE_TIMEOUT_MILLIS + 1)
            runCurrent()
            val correction = stage as CounterStage.Correction
            assertFalse(correction.prayerOver)
            assertTrue("the timeout may land while still sitting", dnd.silenced)

            viewModel.onPrayerOver()
            assertFalse("the first touch after the count ends DND", dnd.silenced)
        }

    @Test
    fun `tapping Count complete moves on and ends DND`() =
        test {
            startCounting()
            repeat(4) { sujood() }
            viewModel.onCountCompleteTapped()
            val correction = stage as CounterStage.Correction
            assertTrue(correction.prayerOver)
            assertEquals(4, correction.sujood)
            assertFalse(dnd.silenced)
            advanceTimeBy(CounterViewModel.COMPLETE_TIMEOUT_MILLIS * 2)
            assertEquals("the timeout was cancelled", correction, stage)
        }

    @Test
    fun `corrections are saved to the history and stay within the prayer`() =
        test {
            startCounting()
            repeat(4) { sujood() }
            viewModel.onCountCompleteTapped()

            viewModel.correct(-1)?.join()
            assertEquals(3, (stage as CounterStage.Correction).sujood)
            assertEquals(
                3 to 4,
                history.entries
                    .first()
                    .single()
                    .let { it.sujood to it.detected },
            )

            repeat(3) { viewModel.correct(+1)?.join() }
            assertEquals("never above the prayer's sujood", 4, (stage as CounterStage.Correction).sujood)
            repeat(6) { viewModel.correct(-1)?.join() }
            assertEquals("never below 0", 0, (stage as CounterStage.Correction).sujood)
        }

    @Test
    fun `too dark after the countdown - no count, DND off, and Try again starts over`() =
        test {
            viewModel.start(CounterPrayer.Maghrib, 3)
            runCurrent()
            sensor.emit(5.0)
            advanceTimeBy(COUNTDOWN_MILLIS + 1)
            runCurrent()
            assertEquals(CounterStage.TooDark(CountedPrayer(CounterPrayer.Maghrib, 3)), stage)
            assertFalse(dnd.silenced)
            assertFalse(sensor.listening)

            viewModel.again()
            assertTrue(stage is CounterStage.Countdown)
            assertEquals(listOf(3, 3), dnd.starts)
        }

    @Test
    fun `no reading at all during the countdown is too dark too`() =
        test {
            viewModel.start(CounterPrayer.Fajr, 2)
            advanceTimeBy(COUNTDOWN_MILLIS + 1)
            runCurrent()
            assertTrue(stage is CounterStage.TooDark)
        }

    @Test
    fun `without DND access the count never starts and the card comes back`() =
        test {
            dnd.granted = false
            viewModel.start(CounterPrayer.Fajr, 2)
            runCurrent()
            assertEquals(CounterStage.Setup, stage)
            assertFalse(viewModel.setup.first { it.settings != null }.dndGranted)
        }

    @Test
    fun `if DND fails to switch on, setup says so and nothing counts`() =
        test {
            dnd.failure = IllegalStateException("boom")
            viewModel.start(CounterPrayer.Fajr, 2)
            runCurrent()
            assertEquals(CounterStage.Setup, stage)
            assertTrue(viewModel.setup.first { it.settings != null }.dndFailed)
        }

    @Test
    fun `Back during the countdown cancels it`() =
        test {
            viewModel.start(CounterPrayer.Fajr, 2)
            runCurrent()
            assertTrue(viewModel.onBack())
            assertEquals(CounterStage.Setup, stage)
            assertFalse(dnd.silenced)
            runCurrent()
            assertFalse(sensor.listening)
        }

    @Test
    fun `Back while counting asks first, and counting carries on meanwhile`() =
        test {
            startCounting()
            sujood()
            viewModel.onBack()
            assertTrue((stage as CounterStage.Counting).confirmingEnd)
            sujood()
            val counting = stage as CounterStage.Counting
            assertTrue("the dialog stays open", counting.confirmingEnd)
            assertEquals(2, counting.progress.sujoodCounted)

            viewModel.keepCounting()
            assertFalse((stage as CounterStage.Counting).confirmingEnd)

            viewModel.onBack()
            viewModel.endSession()
            assertEquals(CounterStage.Setup, stage)
            assertFalse(dnd.silenced)
            runCurrent()
            assertFalse(sensor.listening)
            assertTrue("an ended count isn't saved", history.entries.first().isEmpty())
        }

    @Test
    fun `Back on Setup is left to the system, which closes the app`() =
        test {
            assertFalse(viewModel.onBack())
        }

    @Test
    fun `Count another restarts the same prayer from its countdown`() =
        test {
            startCounting(CounterPrayer.Witr, 1)
            repeat(2) { sujood() }
            viewModel.onCountCompleteTapped()
            viewModel.again()
            assertEquals(CountedPrayer(CounterPrayer.Witr, 1), (stage as CounterStage.Countdown).counted)
        }

    @Test
    fun `vibration Each sujood ticks every sujood but the last, which gets the end pulse`() =
        test {
            settings.update { it.copy(vibration = CounterVibration.EachSujood) }
            startCounting()
            repeat(4) { sujood() }
            assertEquals(3 to 1, haptics.sujoodPulses to haptics.endPulses)
        }

    @Test
    fun `vibration At the end gives only the end pulse, and Off gives none`() =
        test {
            settings.update { it.copy(vibration = CounterVibration.AtEnd) }
            startCounting()
            repeat(4) { sujood() }
            assertEquals(0 to 1, haptics.sujoodPulses to haptics.endPulses)

            viewModel.endSession()
            settings.update { it.copy(vibration = CounterVibration.Off) }
            startCounting()
            repeat(4) { sujood() }
            assertEquals(0 to 1, haptics.sujoodPulses to haptics.endPulses)
        }

    @Test
    fun `the first count marks the placement tip as seen`() =
        test {
            startCounting()
            assertTrue(settings.current().tipSeen)
        }

    @Test
    fun `the Advanced settings shape the count - a stricter shortest sujood ignores short ones`() =
        test {
            settings.update { it.copy(minSujoodMillis = 2_000) }
            startCounting()
            sujood() // 1.5 s: too short now
            assertEquals(0, (stage as CounterStage.Counting).progress.sujoodCounted)
        }

    @Test
    fun `setup waits for the settings, DND access and a light sensor before tiles can start`() =
        test {
            assertFalse("not before the settings have loaded", viewModel.setup.value.canStart)
            runCurrent()
            assertTrue(viewModel.setup.value.canStart)
            dnd.granted = false
            viewModel.refreshDndAccess()
            runCurrent()
            assertFalse(viewModel.setup.value.canStart)
        }

    @Test
    fun `a phone without a light sensor can't start`() =
        test {
            sensor.isAvailable = false
            runCurrent()
            assertFalse(viewModel.setup.value.hasSensor)
            assertFalse(viewModel.setup.value.canStart)
        }

    @Test
    fun `travelling and Other's rakaat are remembered`() =
        test {
            viewModel.setTravelling(true).join()
            viewModel.setOtherRakaat(6).join()
            val s = settings.current()
            assertTrue(s.travelling)
            assertEquals(6, s.otherRakaat)
        }

    @Test
    fun `a room that went dark during the count is noted after it`() =
        test {
            viewModel.start(CounterPrayer.Witr, 1)
            runCurrent()
            sensor.emit(12.0) // a dim room
            advanceTimeBy(COUNTDOWN_MILLIS + 1)
            runCurrent()
            sensor.emit(8.0) // dimmer still, and it stays: below 10 lux once a minute has passed
            advanceTimeBy(61_000)
            sensor.emit(8.0)
            runCurrent()
            repeat(2) {
                sensor.emit(1.0)
                advanceTimeBy(1_500)
                sensor.emit(8.0)
                runCurrent()
                advanceTimeBy(1_000)
            }
            assertTrue((stage as CounterStage.CountComplete).roomWentDark)
            viewModel.onCountCompleteTapped()
            assertTrue((stage as CounterStage.Correction).roomWentDark)
        }

    @Test
    fun `a finished count saves every spell in wall-clock time, rejected ones too`() =
        test {
            startCounting()
            sensor.emit(SHADE) // a passing hand: too short
            advanceTimeBy(300)
            sensor.emit(ROOM)
            runCurrent()
            advanceTimeBy(1_000)
            val firstShadeAt = currentTime
            repeat(4) { sujood() }
            runCurrent()

            val log = spells.saved.single()
            assertEquals(SpellLog.Ending.Complete, log.ending)
            assertEquals(CounterPrayer.Fajr to 2, log.prayer to log.rakaat)
            assertEquals(ROOM, log.roomLux, 0.0)
            assertEquals(listOf(1, 2, 3, 4), log.counted.map { it.count })
            assertEquals(RejectReason.TooShort, log.spells.first().reason)
            val first = log.counted.first()
            // The detector's times, mapped onto the wall clock: shade, then light back 1.5 s later.
            val expected = WALL_START + firstShadeAt to WALL_START + firstShadeAt + 1_500
            assertEquals(expected, first.startWallMillis to first.endWallMillis)
        }

    @Test
    fun `a count ended early is saved as ended, and a too-dark start saves nothing`() =
        test {
            startCounting()
            sujood()
            viewModel.onBack()
            viewModel.endSession()
            runCurrent()
            assertEquals(SpellLog.Ending.Ended, spells.saved.single().ending)
            assertEquals(
                1,
                spells.saved
                    .single()
                    .counted.size,
            )

            viewModel.start(CounterPrayer.Fajr, 2)
            runCurrent()
            sensor.emit(3.0)
            advanceTimeBy(COUNTDOWN_MILLIS + 1)
            runCurrent()
            assertEquals(1, spells.saved.size)
        }

    @Test
    fun `correcting with nothing to correct does nothing`() =
        test {
            assertNull(viewModel.correct(1))
            assertEquals(CounterStage.Setup, stage)
        }

    private companion object {
        const val ROOM = 100.0
        const val SHADE = 5.0
        const val COUNTDOWN_MILLIS = 5_000L
        val WALL_START: Long = Instant.parse("2026-11-15T12:00:00Z").toEpochMilli()
    }
}
