package com.rakaa.wear.session

import android.app.Notification
import android.app.Service
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.rakaa.wear.MainActivity
import com.rakaa.wear.detection.PrayerType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowPowerManager

/**
 * Covers the Android-lifecycle behavior that's genuinely verifiable under
 * Robolectric without a real accelerometer (per m1-01/m1-02's established
 * finding: Robolectric's shadow SensorManager has no sensor to simulate real
 * events from): foreground promotion, wake-lock acquire/release, and that
 * `onStartCommand` handles a bare, a valid, and an invalid intent without
 * crashing (the actual pipeline collection fails asynchronously in that last
 * case — logged, not thrown synchronously — which is exactly what these tests
 * prove doesn't take the service down with it).
 *
 * Verifying `onStartCommand`'s effect on [SessionRepository]'s *state* (not
 * just "did it crash") would need a test-only Hilt component regeneration
 * (`hilt-android-testing`'s `@HiltAndroidTest`), which this project doesn't
 * have set up — a plain `@EntryPoint` declared in `src/test` can't be
 * implemented by the production Hilt component, which is generated from
 * `main` sources only (confirmed by trying it: a `ClassCastException` at the
 * component boundary, not a stub to work around). That specific wiring
 * (`onStartCommand` calls `sessionRepository.startSession(...)`
 * synchronously, `onDestroy` calls `endSession()`) is thin glue, reviewed
 * directly rather than separately integration-tested — the same bar
 * [SessionRepository]'s own state-transition logic (fully covered by
 * [SessionRepositoryTest], no Android dependency at all) and
 * [com.rakaa.wear.debug.TraceRecordingService]'s equivalent glue (untested,
 * verified on-device per m1-02's notes) are already held to.
 */
@RunWith(RobolectricTestRunner::class)
class SessionServiceTest {
    @Test
    fun `onCreate promotes the service to foreground with an ongoing notification`() {
        val controller = Robolectric.buildService(SessionService::class.java).create()

        val shadowService = shadowOf(controller.get())
        val notification = shadowService.lastForegroundNotification

        assertNotNull(notification)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
    }

    @Test
    fun `onCreate builds a notification whose touch target returns to MainActivity`() {
        // m4-03: the piece genuinely checkable without a real device -- whether
        // the OS actually surfaces this as a recoverable Ongoing Activity
        // indicator, and whether MainActivity lands on the right screen once
        // reopened, both need one (see this story's notes).
        val controller = Robolectric.buildService(SessionService::class.java).create()

        val shadowService = shadowOf(controller.get())
        val notification = shadowService.lastForegroundNotification
        val shadowPendingIntent = shadowOf(notification.contentIntent)

        assertEquals(MainActivity::class.java.name, shadowPendingIntent.savedIntent.component?.className)
    }

    @Test
    fun `onCreate acquires a partial wake lock`() {
        Robolectric.buildService(SessionService::class.java).create()

        val wakeLock = ShadowPowerManager.getLatestWakeLock()

        assertNotNull(wakeLock)
        assertTrue(wakeLock.isHeld)
    }

    @Test
    fun `onDestroy releases the wake lock`() {
        val controller = Robolectric.buildService(SessionService::class.java).create()

        controller.destroy()

        val wakeLock = ShadowPowerManager.getLatestWakeLock()
        assertTrue(!wakeLock.isHeld)
    }

    @Test
    @Config(sdk = [33])
    fun `onCreate still promotes the service to foreground on API 33, below the health-type threshold`() {
        val controller = Robolectric.buildService(SessionService::class.java).create()

        val shadowService = shadowOf(controller.get())
        val notification = shadowService.lastForegroundNotification

        // Confirms the plain (non-health-typed) startForeground branch also
        // succeeds -- the health-type call is API 34+ only and would throw at
        // this simulated SDK level if the gating logic were wrong.
        assertNotNull(notification)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
    }

    @Test
    fun `onStartCommand with a bare intent (no prayer type extra) does not crash and returns START_STICKY`() {
        val result = startedService().onStartCommand(sessionIntent(), 0, 1)

        assertEquals(Service.START_STICKY, result)
    }

    @Test
    fun `onStartCommand with an explicit prayer type extra does not crash and returns START_STICKY`() {
        val intent = sessionIntent().putExtra(SessionService.EXTRA_PRAYER_TYPE, PrayerType.DHUHR.name)

        val result = startedService().onStartCommand(intent, 0, 1)

        assertEquals(Service.START_STICKY, result)
    }

    @Test
    fun `onStartCommand with an unrecognized prayer type extra does not crash`() {
        val intent = sessionIntent().putExtra(SessionService.EXTRA_PRAYER_TYPE, "not_a_real_prayer_type")

        val result = startedService().onStartCommand(intent, 0, 1)

        assertEquals(Service.START_STICKY, result)
    }

    private fun startedService(): SessionService = Robolectric.buildService(SessionService::class.java).create().get()

    private fun sessionIntent(): Intent {
        val context = ApplicationProvider.getApplicationContext<Context>()
        return Intent(context, SessionService::class.java)
    }
}
