package com.rakaa.wear.dnd

import android.app.NotificationManager
import android.content.Context
import androidx.datastore.core.DataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rakaa.wear.data.DndStateSerializer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * The crash-mid-session scenario m3-02's AC6 calls for, against the real
 * `NotificationManager` and a real on-disk DataStore file (not fakes): a
 * session sets DND and persists the pending-restore flag, then "dies" (no
 * `endSession()` call, standing in for a process kill) — a *fresh*
 * `DndController` reading that same file, as a next app launch would,
 * must still restore the exact original filter via `reconcileOnAppStart`.
 *
 * Requires notification policy access already granted on the test device
 * (Settings > special app access > Do Not Disturb access — this permission
 * can't be granted programmatically, per `PLAN.md`'s "special access" note,
 * m5-02 handles the deep-link flow). Skips itself via [assumeTrue] if that
 * access isn't present, rather than failing a run with no way to grant it.
 */
@RunWith(AndroidJUnit4::class)
class DndControllerInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val notificationManager = context.getSystemService(NotificationManager::class.java)
    private val filterAccess = RealInterruptionFilterAccess(context)

    @Test
    fun a_session_that_never_calls_endSession_is_restored_by_reconcileOnAppStart(): Unit =
        runBlocking {
            assumeTrue(
                "requires notification policy access granted manually in device Settings",
                notificationManager.isNotificationPolicyAccessGranted,
            )

            val originalFilter = notificationManager.currentInterruptionFilter
            val file = File(context.filesDir, "datastore/dnd_state_instrumented_test.pb")
            file.delete()

            try {
                val sessionController = DndController(filterAccess, dndStateStore(file))
                sessionController.startSession()
                assertEquals(
                    NotificationManager.INTERRUPTION_FILTER_NONE,
                    notificationManager.currentInterruptionFilter,
                )

                // No endSession() call here -- simulates the process dying mid-session.
                // A fresh DndController + DataStore instance, reading the same file, is
                // what a real next app launch's reconciliation would construct.
                val nextLaunchController = DndController(filterAccess, dndStateStore(file))
                nextLaunchController.reconcileOnAppStart()

                assertEquals(originalFilter, notificationManager.currentInterruptionFilter)
            } finally {
                notificationManager.setInterruptionFilter(originalFilter)
                file.delete()
            }
        }

    private fun dndStateStore(file: File) =
        DataStoreFactory.create(serializer = DndStateSerializer, produceFile = { file })
}
