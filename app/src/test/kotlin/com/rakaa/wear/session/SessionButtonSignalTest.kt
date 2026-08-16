package com.rakaa.wear.session

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Zero Android/Robolectric dependency -- deliberately isolated from
 * `SessionServiceTest`/`SessionViewModelTest`'s Robolectric environment,
 * which was found to make an unrelated `runTest`-based test here flaky (see
 * `SessionViewModelTest`'s own doc comment for the full story). This is also
 * where [SessionViewModel.triggerManualEnd]'s real behavior is verified --
 * that method is a one-line delegation to [SessionButtonSignal.onButtonPressed],
 * so testing the signal itself covers it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionButtonSignalTest {
    @Test
    fun `onButtonPressed delivers to a subscriber already collecting`() =
        runTest {
            val signal = SessionButtonSignal()
            var received = false
            // replay = 0 by design (m4-04) -- subscribe before triggering,
            // matching how SessionService's real collector always starts
            // before any button press could conceivably happen.
            val job = launch { signal.presses.collect { received = true } }
            runCurrent()

            signal.onButtonPressed()
            runCurrent()

            assertTrue(received)
            job.cancel()
        }

    @Test
    fun `a press before anyone subscribes is not replayed to a later subscriber`() =
        runTest {
            val signal = SessionButtonSignal()

            signal.onButtonPressed()

            var received = false
            val job = launch { signal.presses.collect { received = true } }
            runCurrent()

            assertFalse("a stale press must not be replayed into a not-yet-existing session", received)
            job.cancel()
        }
}
