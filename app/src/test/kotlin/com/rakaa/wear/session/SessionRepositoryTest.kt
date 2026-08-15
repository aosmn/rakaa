package com.rakaa.wear.session

import com.rakaa.wear.detection.PrayerEvent
import com.rakaa.wear.detection.PrayerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionRepositoryTest {
    @Test
    fun `starts as NotRunning before any session begins`() {
        val repository = SessionRepository(FakeClock())

        assertEquals(SessionState.NotRunning, repository.state.value)
    }

    @Test
    fun `startSession publishes Running with zeroed counts and the clock's current time`() {
        val clock = FakeClock(nanos = 12_345L)
        val repository = SessionRepository(clock)

        repository.startSession(PrayerType.DHUHR)

        assertEquals(
            SessionState.Running(
                prayerType = PrayerType.DHUHR,
                rakaaCount = 0,
                sajdaCount = 0,
                startedAtElapsedRealtimeNanos = 12_345L,
            ),
            repository.state.value,
        )
    }

    @Test
    fun `SajdaDetected increments the raw sajda count`() {
        val repository = SessionRepository(FakeClock())
        repository.startSession(PrayerType.OPEN)

        repository.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 1))
        repository.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 2))

        val state = repository.state.value as SessionState.Running
        assertEquals(2, state.sajdaCount)
    }

    @Test
    fun `RakaaCompleted sets rakaaCount to the event's cumulative count`() {
        val repository = SessionRepository(FakeClock())
        repository.startSession(PrayerType.OPEN)

        repository.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))
        repository.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 2))

        val state = repository.state.value as SessionState.Running
        assertEquals(2, state.rakaaCount)
    }

    @Test
    fun `PrayerCompleted and InactivityTimeout leave the running state unchanged`() {
        val repository = SessionRepository(FakeClock())
        repository.startSession(PrayerType.FAJR)
        repository.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 2))
        val beforeExtraEvents = repository.state.value

        repository.onEvent(PrayerEvent.PrayerCompleted(rakaaCount = 2))
        repository.onEvent(PrayerEvent.InactivityTimeout)

        assertEquals(beforeExtraEvents, repository.state.value)
    }

    @Test
    fun `endSession resets to NotRunning`() {
        val repository = SessionRepository(FakeClock())
        repository.startSession(PrayerType.OPEN)

        repository.endSession()

        assertEquals(SessionState.NotRunning, repository.state.value)
    }

    @Test
    fun `an event arriving after endSession is ignored, not resurrecting a stale Running state`() {
        val repository = SessionRepository(FakeClock())
        repository.startSession(PrayerType.OPEN)
        repository.endSession()

        repository.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 1))

        assertTrue(repository.state.value is SessionState.NotRunning)
    }
}
