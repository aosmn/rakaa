package com.rakaa.wear.history

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.lifecycle.viewModelScope
import com.rakaa.wear.data.HistoryProto
import com.rakaa.wear.data.HistorySerializer
import com.rakaa.wear.detection.PrayerType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * A real, temp-file-backed [HistoryRepository] (no mocks), the same pattern
 * `SettingsViewModelTest` already established for a ViewModel over a real
 * DataStore-backed repository -- including cancelling both
 * `vm.viewModelScope` and the DataStore's own scope in `tearDown`, the fix
 * that class's doc comment already found necessary to avoid a leaked
 * collector coroutine misattributing a failure to a later, unrelated test in
 * the same JVM fork.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {
    private lateinit var dataStore: DataStore<HistoryProto>
    private lateinit var repository: HistoryRepository
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var vm: HistoryViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val file = File.createTempFile("history_viewmodel_test", ".pb")
        file.deleteOnExit()
        dataStoreScope = CoroutineScope(SupervisorJob())
        dataStore =
            DataStoreFactory.create(serializer = HistorySerializer, scope = dataStoreScope, produceFile = { file })
        repository = HistoryRepository(dataStore)
        vm = HistoryViewModel(repository)
    }

    @After
    fun tearDown() {
        vm.viewModelScope.cancel()
        dataStoreScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `starts empty when nothing has ever been recorded`() {
        assertTrue(vm.sessions.value.isEmpty())
    }

    @Test
    fun `reflects a session recorded before the ViewModel was constructed`() {
        runBlocking {
            repository.recordSession(PrayerType.ISHA, rakaaCount = 4, sajdaCount = 8, durationSeconds = 200L)
            // Actively await the real, eventually-consistent outcome rather than a
            // .value peek immediately after construction -- the same hazard
            // SettingsViewModelTest's own doc comment already documents fixing.
            val freshVm = HistoryViewModel(repository)

            val session = freshVm.sessions.first { it.isNotEmpty() }.single()
            assertEquals(PrayerType.ISHA, session.prayerType)

            freshVm.viewModelScope.cancel()
        }
    }

    @Test
    fun `reflects a session recorded after the ViewModel was constructed`() =
        runTest {
            repository.recordSession(PrayerType.ASR, rakaaCount = 4, sajdaCount = 8, durationSeconds = 150L)

            val session = vm.sessions.first { it.isNotEmpty() }.single()
            assertEquals(PrayerType.ASR, session.prayerType)
        }
}
