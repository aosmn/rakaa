package com.rakaa.wear

import android.view.KeyEvent
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * m4-04: the hardware stem button. Same Hilt-under-Robolectric pattern
 * [com.rakaa.wear.session.SessionServiceTest] already established for
 * `@AndroidEntryPoint` components -- `MainActivity`'s real, production
 * `sessionButtonSignal` injection is exercised directly, not a fake.
 *
 * [SessionButtonSignal][com.rakaa.wear.session.SessionButtonSignal] deliberately
 * uses `replay = 0` (a stale press replayed into a brand-new session would
 * end it immediately, which is wrong) -- so these tests subscribe *before*
 * triggering the key event, exactly like `SessionService`'s own real
 * collector does at session start, rather than checking after the fact.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class MainActivityTest {
    private fun activity(): MainActivity = Robolectric.buildActivity(MainActivity::class.java).create().get()

    @Test
    fun `KEYCODE_STEM_1 relays a button press and consumes the event`() =
        runTest {
            val mainActivity = activity()
            var received = false
            val job = launch { mainActivity.sessionButtonSignal.presses.collect { received = true } }
            runCurrent() // let the collector actually start awaiting before the press happens

            val consumed = mainActivity.onKeyDown(KeyEvent.KEYCODE_STEM_1, keyEvent(KeyEvent.KEYCODE_STEM_1))
            runCurrent()

            assertTrue(consumed)
            assertTrue(received)
            job.cancel()
        }

    @Test
    fun `KEYCODE_STEM_2 and KEYCODE_STEM_3 also relay a button press`() =
        runTest {
            val mainActivity = activity()
            var receiveCount = 0
            val job = launch { mainActivity.sessionButtonSignal.presses.collect { receiveCount++ } }
            runCurrent()

            assertTrue(mainActivity.onKeyDown(KeyEvent.KEYCODE_STEM_2, keyEvent(KeyEvent.KEYCODE_STEM_2)))
            runCurrent()
            assertTrue(mainActivity.onKeyDown(KeyEvent.KEYCODE_STEM_3, keyEvent(KeyEvent.KEYCODE_STEM_3)))
            runCurrent()

            assertEquals(2, receiveCount)
            job.cancel()
        }

    @Test
    fun `KEYCODE_STEM_PRIMARY is not intercepted -- it's the reserved power button`() {
        val mainActivity = activity()

        val consumed = mainActivity.onKeyDown(KeyEvent.KEYCODE_STEM_PRIMARY, keyEvent(KeyEvent.KEYCODE_STEM_PRIMARY))

        assertFalse(consumed)
    }

    @Test
    fun `an unrelated key is not intercepted`() {
        val mainActivity = activity()

        val consumed = mainActivity.onKeyDown(KeyEvent.KEYCODE_VOLUME_UP, keyEvent(KeyEvent.KEYCODE_VOLUME_UP))

        assertFalse(consumed)
    }

    @Test
    @Config(sdk = [30])
    fun `a held-down key repeat does not re-trigger`() {
        val mainActivity = activity()
        val repeatEvent = KeyEvent(0L, 0L, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_STEM_1, 1)

        val consumed = mainActivity.onKeyDown(KeyEvent.KEYCODE_STEM_1, repeatEvent)

        assertFalse(consumed)
    }

    private fun keyEvent(keyCode: Int): KeyEvent = KeyEvent(KeyEvent.ACTION_DOWN, keyCode)
}
