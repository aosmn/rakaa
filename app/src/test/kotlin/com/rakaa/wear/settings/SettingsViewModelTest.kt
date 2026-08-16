package com.rakaa.wear.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.lifecycle.viewModelScope
import com.rakaa.wear.data.SettingsProto
import com.rakaa.wear.data.SettingsSerializer
import com.rakaa.wear.haptics.RakaaFeedbackMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * A real, temp-file-backed [SettingsRepository] (no mocks), the same pattern
 * `CalibrationWizardViewModelTest` already established for a ViewModel over
 * a real DataStore-backed repository.
 *
 * Two real, empirically-confirmed hazards fixed here, not assumed away:
 *
 * 1. Every assertion awaits the real, eventually-consistent outcome via
 *    `vm.settings.first { predicate }`, rather than firing a cycle call and
 *    immediately peeking `vm.settings.value`. `Job.join()` on a cycle call's
 *    own returned `Job` only guarantees `SettingsRepository`'s suspend
 *    function returned; it says nothing about whether *this ViewModel's own
 *    separate* `stateIn` collector coroutine has already processed the
 *    corresponding upstream re-emission by that exact moment -- two
 *    different coroutines reacting to the same real (non-test-dispatcher)
 *    DataStore I/O. An earlier version relied on `.join()` + an immediate
 *    `.value` read and failed intermittently across repeated runs.
 * 2. `tearDown()` cancels each test's `vm.viewModelScope` explicitly.
 *    `SettingsViewModel.settings` uses `SharingStarted.Eagerly`, an
 *    *ongoing* background collector -- nothing here ever calls
 *    `ViewModel.onCleared()` (there's no real Android ViewModelStore in a
 *    plain unit test), so without this, every test method's ViewModel leaks
 *    a still-running collector past the end of its own test. Confirmed the
 *    hard way: without this cleanup, later tests (in this class *and* in
 *    `SettingsRepositoryTest`, run in the same JVM fork) intermittently
 *    failed with `UncaughtExceptionsBeforeTest` / stale-Main-dispatcher
 *    exceptions clearly originating from a *different*, already-finished
 *    test's dangling coroutine -- the same class of cross-test-class
 *    `kotlinx-coroutines-test` scoping gap this project's own
 *    `SessionViewModelTest` already documented finding once before, just a
 *    new root cause (a genuine leak, not a pre-existing async failure).
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private lateinit var dataStore: DataStore<SettingsProto>
    private lateinit var repository: SettingsRepository
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var vm: SettingsViewModel

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val file = File.createTempFile("settings_viewmodel_test", ".pb")
        file.deleteOnExit()
        dataStoreScope = CoroutineScope(SupervisorJob())
        dataStore =
            DataStoreFactory.create(serializer = SettingsSerializer, scope = dataStoreScope, produceFile = { file })
        repository = SettingsRepository(dataStore)
        vm = SettingsViewModel(repository)
    }

    @After
    fun tearDown() {
        vm.viewModelScope.cancel()
        dataStoreScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `starts reflecting today's real defaults`() {
        assertEquals(RakaaFeedbackMode.Off, vm.settings.value.haptics.rakaaFeedbackMode)
        assertFalse(vm.settings.value.haptics.sajdaTickEnabled)
        assertEquals(AppSettings.DEFAULT_INACTIVITY_TIMEOUT_MINUTES, vm.settings.value.inactivityTimeoutMinutes)
        assertEquals(AppSettings.DEFAULT_AMBIENT_DIM_GRAY, vm.settings.value.ambientDimGray)
    }

    @Test
    fun `cycleRakaaFeedbackMode goes Off then Count then FinalCue then back to Off`() =
        runTest {
            vm.cycleRakaaFeedbackMode()
            assertEquals(RakaaFeedbackMode.Count, vm.awaitRakaaFeedbackMode())

            vm.cycleRakaaFeedbackMode()
            assertEquals(RakaaFeedbackMode.FinalCue, vm.awaitRakaaFeedbackMode())

            vm.cycleRakaaFeedbackMode()
            assertEquals(RakaaFeedbackMode.Off, vm.awaitRakaaFeedbackMode())
        }

    @Test
    fun `toggleSajdaTick flips and persists`() =
        runTest {
            vm.toggleSajdaTick()
            assertEquals(true, vm.awaitSajdaTickEnabled())

            vm.toggleSajdaTick()
            assertEquals(false, vm.awaitSajdaTickEnabled())
        }

    @Test
    fun `cycleInactivityTimeout cycles through the preset list and wraps`() =
        runTest {
            val seen = mutableListOf(vm.settings.value.inactivityTimeoutMinutes)
            repeat(4) {
                vm.cycleInactivityTimeout()
                seen += vm.settings.first { it.inactivityTimeoutMinutes != seen.last() }.inactivityTimeoutMinutes
            }

            assertEquals(listOf(5, 10, 15, 2, 5), seen)
        }

    @Test
    fun `cycleAmbientDimness cycles through the preset list and wraps`() =
        runTest {
            val seen = mutableListOf(vm.settings.value.ambientDimGray)
            repeat(3) {
                vm.cycleAmbientDimness()
                seen += vm.settings.first { it.ambientDimGray != seen.last() }.ambientDimGray
            }

            assertEquals(listOf(0x66, 0x99, 0x33, 0x66), seen)
        }

    private suspend fun SettingsViewModel.awaitRakaaFeedbackMode(): RakaaFeedbackMode {
        val before = settings.value.haptics.rakaaFeedbackMode
        return settings.first { it.haptics.rakaaFeedbackMode != before }.haptics.rakaaFeedbackMode
    }

    private suspend fun SettingsViewModel.awaitSajdaTickEnabled(): Boolean {
        val before = settings.value.haptics.sajdaTickEnabled
        return settings.first { it.haptics.sajdaTickEnabled != before }.haptics.sajdaTickEnabled
    }
}
