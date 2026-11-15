package com.rakaa.mobile.dnd

import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * m8-04 on a real Android (the emulator): the app-owned rule really silences
 * the device, lifts when stopped, and leaves the user's own DND as it was.
 * Robolectric fakes NotificationManager, so it can't show any of this,
 * and Android 15+ turned DND rules into Modes.
 */
@RunWith(AndroidJUnit4::class)
class PhoneDndDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val dnd = PhoneDndController(context)

    @Before
    fun grantAccess() {
        shell("cmd notification allow_dnd ${context.packageName}")
        shell("cmd notification set_dnd off")
    }

    @After
    fun cleanUp() {
        dnd.stop()
        shell("cmd notification set_dnd off")
        shell("cmd notification disallow_dnd ${context.packageName}")
    }

    @Test
    fun startSilencesTheDeviceAndStopLiftsIt() {
        dnd.start(rakaat = 2)
        awaitFilter(NotificationManager.INTERRUPTION_FILTER_NONE)
        assertEquals(1, notifications.automaticZenRules.size)

        dnd.stop()
        awaitFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        assertTrue(notifications.automaticZenRules.isEmpty())
    }

    @Test
    fun theUsersOwnDndStaysOnAfterTheCount() {
        // The user's own DND, switched on outside this app (as from quick settings).
        shell("cmd notification set_dnd priority")
        awaitFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)

        val policyBefore = notifications.consolidatedNotificationPolicy
        dnd.start(rakaat = 2)
        // Android merges active DND rules, and the reported filter may stay at the
        // user's Priority; what matters is that the merged policy lets nothing through.
        awaitSilenced()
        dnd.stop()

        awaitFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        assertEquals(policyBefore.priorityCategories, notifications.consolidatedNotificationPolicy.priorityCategories)
    }

    @Test
    fun aRuleLeftByADeadProcessIsRemovedByAFreshController() {
        dnd.start(rakaat = 2)
        awaitFilter(NotificationManager.INTERRUPTION_FILTER_NONE)

        PhoneDndController(context).stop()

        awaitFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
    }

    /** Calls, repeat callers, messages, conversations, reminders and events are all blocked. */
    private fun awaitSilenced() {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (!silenced() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(POLL_MILLIS)
        val policy = notifications.consolidatedNotificationPolicy
        assertTrue(
            "filter=${notifications.currentInterruptionFilter} policy=$policy",
            silenced(),
        )
    }

    private fun silenced(): Boolean {
        if (notifications.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE) return true
        val interrupting =
            NotificationManager.Policy.PRIORITY_CATEGORY_CALLS or
                NotificationManager.Policy.PRIORITY_CATEGORY_REPEAT_CALLERS or
                NotificationManager.Policy.PRIORITY_CATEGORY_MESSAGES or
                NotificationManager.Policy.PRIORITY_CATEGORY_CONVERSATIONS or
                NotificationManager.Policy.PRIORITY_CATEGORY_REMINDERS or
                NotificationManager.Policy.PRIORITY_CATEGORY_EVENTS
        return notifications.consolidatedNotificationPolicy.priorityCategories and interrupting == 0
    }

    /** Zen changes apply asynchronously in the system server. */
    private fun awaitFilter(expected: Int) {
        val deadline = SystemClock.uptimeMillis() + TIMEOUT_MILLIS
        while (notifications.currentInterruptionFilter != expected && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(POLL_MILLIS)
        }
        assertEquals(expected, notifications.currentInterruptionFilter)
    }

    private fun shell(command: String) {
        instrumentation.uiAutomation.executeShellCommand(command).close()
        SystemClock.sleep(POLL_MILLIS)
    }

    private companion object {
        const val TIMEOUT_MILLIS = 3_000L
        const val POLL_MILLIS = 100L
    }
}
