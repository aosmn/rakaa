package com.rakaa.wear.dnd

import android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS
import android.app.NotificationManager.INTERRUPTION_FILTER_NONE
import android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.rakaa.wear.data.DndState
import com.rakaa.wear.data.DndStateSerializer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * A real [DataStore] backed by a temp file (no Android/Robolectric needed —
 * `DataStoreFactory.create` is plain Kotlin) plus a [FakeInterruptionFilterAccess]
 * standing in for `NotificationManager`, so [DndController]'s actual save/set/
 * restore logic and its DataStore I/O are both under real, not mocked, test.
 */
class DndControllerTest {
    private lateinit var dataStore: DataStore<DndState>
    private lateinit var filterAccess: FakeInterruptionFilterAccess
    private lateinit var controller: DndController

    @Before
    fun setUp() {
        val file = File.createTempFile("dnd_state_test", ".pb")
        file.deleteOnExit()
        dataStore = DataStoreFactory.create(serializer = DndStateSerializer, produceFile = { file })
        filterAccess = FakeInterruptionFilterAccess()
        controller = DndController(filterAccess, dataStore)
    }

    @Test
    fun `startSession does nothing when notification policy access isn't granted`() =
        runTest {
            filterAccess.isAccessGranted = false
            filterAccess.currentFilter = INTERRUPTION_FILTER_PRIORITY

            controller.startSession()

            assertEquals(INTERRUPTION_FILTER_PRIORITY, filterAccess.currentFilter)
            assertFalse(dataStore.data.first().hasPendingRestore)
        }

    @Test
    fun `startSession sets the interruption filter to NONE`() =
        runTest {
            filterAccess.currentFilter = INTERRUPTION_FILTER_PRIORITY

            controller.startSession()

            assertEquals(INTERRUPTION_FILTER_NONE, filterAccess.currentFilter)
        }

    @Test
    fun `the pre-session filter is persisted before DND is set -- a failed set still leaves it usable`() =
        runTest {
            filterAccess.currentFilter = INTERRUPTION_FILTER_PRIORITY
            filterAccess.throwOnSet = true

            runCatching { controller.startSession() }

            val state = dataStore.data.first()
            assertTrue(state.hasPendingRestore)
            assertEquals(INTERRUPTION_FILTER_PRIORITY, state.savedInterruptionFilter)
        }

    @Test
    fun `endSession restores the exact saved filter and clears the pending-restore flag`() =
        runTest {
            filterAccess.currentFilter = INTERRUPTION_FILTER_PRIORITY
            controller.startSession()

            controller.endSession()

            assertEquals(INTERRUPTION_FILTER_PRIORITY, filterAccess.currentFilter)
            assertFalse(dataStore.data.first().hasPendingRestore)
        }

    @Test
    fun `endSession does nothing when there's no pending restore`() =
        runTest {
            filterAccess.currentFilter = INTERRUPTION_FILTER_PRIORITY

            controller.endSession()

            assertEquals(INTERRUPTION_FILTER_PRIORITY, filterAccess.currentFilter)
        }

    @Test
    fun `endSession does nothing when notification policy access isn't granted`() =
        runTest {
            filterAccess.currentFilter = INTERRUPTION_FILTER_PRIORITY
            controller.startSession()
            filterAccess.isAccessGranted = false

            controller.endSession()

            // Still DND (INTERRUPTION_FILTER_NONE), not restored -- access was revoked
            // between session start and end, so acting now would be unauthorized.
            assertEquals(INTERRUPTION_FILTER_NONE, filterAccess.currentFilter)
        }

    @Test
    fun `the pending-restore flag is cleared even if the restore call itself fails`() =
        runTest {
            filterAccess.currentFilter = INTERRUPTION_FILTER_PRIORITY
            controller.startSession()
            filterAccess.throwOnSet = true

            runCatching { controller.endSession() }

            assertFalse(dataStore.data.first().hasPendingRestore)
        }

    @Test
    fun `reconcileOnAppStart restores a filter left pending by a session that never cleanly ended`() =
        runTest {
            filterAccess.currentFilter = INTERRUPTION_FILTER_PRIORITY
            controller.startSession()
            // Simulate the process dying here -- a fresh app start reads the same
            // persisted DataStore, with DND (INTERRUPTION_FILTER_NONE) still active.

            controller.reconcileOnAppStart()

            assertEquals(INTERRUPTION_FILTER_PRIORITY, filterAccess.currentFilter)
            assertFalse(dataStore.data.first().hasPendingRestore)
        }

    @Test
    fun `reconcileOnAppStart does nothing after a session ended cleanly`() =
        runTest {
            filterAccess.currentFilter = INTERRUPTION_FILTER_PRIORITY
            controller.startSession()
            controller.endSession()
            filterAccess.currentFilter = INTERRUPTION_FILTER_ALARMS

            controller.reconcileOnAppStart()

            // Untouched -- no pending restore means reconcile has nothing to do.
            assertEquals(INTERRUPTION_FILTER_ALARMS, filterAccess.currentFilter)
        }

    @Test
    fun `reconcileOnAppStart does nothing when notification policy access isn't granted`() =
        runTest {
            filterAccess.currentFilter = INTERRUPTION_FILTER_PRIORITY
            controller.startSession()
            filterAccess.isAccessGranted = false

            controller.reconcileOnAppStart()

            assertEquals(INTERRUPTION_FILTER_NONE, filterAccess.currentFilter)
            assertTrue(dataStore.data.first().hasPendingRestore)
        }
}
