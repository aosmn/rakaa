package com.rakaa.mobile.dnd

import android.app.AlarmManager
import android.app.AutomaticZenRule
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/**
 * The real [PhoneDndController] against Robolectric's notification and alarm
 * managers, plus the three backstops (timeout, boot, guard service) through
 * the real Hilt app.
 */
@RunWith(RobolectricTestRunner::class)
class PhoneDndControllerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
    private val dnd = PhoneDndController(context)

    @Before
    fun grantAccess() {
        shadowOf(notifications).setNotificationPolicyAccessGranted(true)
    }

    private fun rules(): Map<String, AutomaticZenRule> = notifications.automaticZenRules

    @Test
    fun `access reflects the system's notification-policy grant`() {
        assertTrue(dnd.isAccessGranted())
        shadowOf(notifications).setNotificationPolicyAccessGranted(false)
        assertFalse(dnd.isAccessGranted())
    }

    @Test(expected = NoDndAccessException::class)
    fun `start without access refuses, so the counter never counts unsilenced`() {
        shadowOf(notifications).setNotificationPolicyAccessGranted(false)
        dnd.start(rakaat = 4)
    }

    @Test
    fun `start adds one enabled total-silence rule, a safety alarm, and the guard service`() {
        val before = SystemClock.elapsedRealtime()
        dnd.start(rakaat = 4)

        val rule = rules().values.single()
        assertEquals(NotificationManager.INTERRUPTION_FILTER_NONE, rule.interruptionFilter)
        assertTrue(rule.isEnabled)
        assertEquals("Prayer counter", rule.name)

        val alarm = alarms.scheduledAlarms.single()
        assertEquals(AlarmManager.ELAPSED_REALTIME_WAKEUP, alarm.type)
        assertEquals(before + 22 * 60_000L, alarm.triggerAtTime) // 4 rakaat x 3 + 10 minutes
        assertTrue(alarm.allowWhileIdle)

        val service = shadowOf(context as android.app.Application).nextStartedService
        assertEquals(DndGuardService::class.java.name, service.component?.className)
    }

    @Test
    fun `a second start replaces the first, never stacking rules`() {
        dnd.start(rakaat = 2)
        dnd.start(rakaat = 3)
        assertEquals(1, rules().size)
        assertEquals(1, alarms.scheduledAlarms.size)
    }

    @Test
    fun `stop removes the rule, cancels the alarm and stops the guard`() {
        dnd.start(rakaat = 2)
        dnd.stop()
        assertTrue(rules().isEmpty())
        assertTrue(alarms.scheduledAlarms.isEmpty())
        val stopped = shadowOf(context as android.app.Application).nextStoppedService
        assertEquals(DndGuardService::class.java.name, stopped.component?.className)
    }

    @Test
    fun `stop removes a rule left by an earlier process, with nothing saved about it`() {
        dnd.start(rakaat = 2)
        PhoneDndController(context).stop() // a fresh controller, as after the process died
        assertTrue(rules().isEmpty())
    }

    @Test
    fun `stop removes only the counter's rule, never another rule this app owns`() {
        val other = notifications.addAutomaticZenRule(rule(Uri.parse("condition://elsewhere")))
        dnd.start(rakaat = 2)
        dnd.stop()
        assertEquals(setOf(other), rules().keys)
    }

    private fun rule(condition: Uri) =
        @Suppress("DEPRECATION")
        AutomaticZenRule(
            "Something else",
            null,
            ComponentName(context, "x"),
            condition,
            null,
            NotificationManager.INTERRUPTION_FILTER_PRIORITY,
            true,
        )

    @Test
    fun `stop with nothing silenced, or without access, is harmless`() {
        dnd.stop()
        shadowOf(notifications).setNotificationPolicyAccessGranted(false)
        dnd.stop()
        shadowOf(notifications).setNotificationPolicyAccessGranted(true) // listing rules needs access
        assertTrue(rules().isEmpty())
    }

    @Test
    fun `the user's own DND filter is never touched`() {
        notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        dnd.start(rakaat = 2)
        dnd.stop()
        assertEquals(NotificationManager.INTERRUPTION_FILTER_PRIORITY, notifications.currentInterruptionFilter)
    }

    @Test
    fun `the safety timeout ends the silence when it fires`() {
        dnd.start(rakaat = 2)
        DndTimeoutReceiver().onReceive(context, Intent())
        assertTrue(rules().isEmpty())
    }

    @Test
    fun `boot clears leftover silence, and other broadcasts don't`() {
        dnd.start(rakaat = 2)
        DndBootReceiver().onReceive(context, Intent("some.other.action"))
        assertEquals(1, rules().size)
        DndBootReceiver().onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertTrue(rules().isEmpty())
    }

    @Test
    fun `swiping the app away ends the silence`() {
        dnd.start(rakaat = 2)
        Robolectric
            .buildService(DndGuardService::class.java)
            .create()
            .get()
            .onTaskRemoved(null)
        assertTrue(rules().isEmpty())
        assertNull(alarms.peekNextScheduledAlarm())
    }

    @Test
    fun `safety minutes allow about 3 per rakaa plus 10`() {
        assertEquals(13, PhoneDnd.safetyMinutes(1))
        assertEquals(22, PhoneDnd.safetyMinutes(4))
        assertEquals(46, PhoneDnd.safetyMinutes(12))
    }
}
