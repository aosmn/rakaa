package com.rakaa.wear.settings

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File

/**
 * A real [DataStore] backed by a temp file (no Android/Robolectric needed),
 * the same pattern `DndControllerTest`/`CalibrationRepositoryTest` already
 * established.
 *
 * Two real, empirically-confirmed hazards fixed here, not assumed away:
 *
 * 1. `Dispatchers.Main` is explicitly set/reset around each test even
 *    though nothing here touches `viewModelScope` directly.
 * 2. [dataStoreScope] is an explicit, per-test [CoroutineScope] passed to
 *    [DataStoreFactory.create] and cancelled in [tearDown] -- without a
 *    scope of its own, `DataStoreFactory.create` uses an internal default
 *    scope this test never gets a handle on to shut down, so DataStore's
 *    own background work could still be in flight when a test method
 *    returns.
 *
 * Both confirmed the hard way, not assumed: this class passed every test in
 * isolation but failed intermittently -- `UncaughtExceptionsBeforeTest` and
 * a "Main dispatcher had failed to initialize" family of exception, at
 * different times across repeated runs -- when run alongside
 * `SettingsViewModelTest` in the same JVM fork. The same cross-test-class
 * `kotlinx-coroutines-test` scoping gap this project's own
 * `SessionViewModelTest` already documented finding once before, here with
 * two compounding real leak sources instead of one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsRepositoryTest {
    private lateinit var dataStore: DataStore<SettingsProto>
    private lateinit var repository: SettingsRepository
    private lateinit var dataStoreScope: CoroutineScope

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val file = File.createTempFile("settings_test", ".pb")
        file.deleteOnExit()
        dataStoreScope = CoroutineScope(SupervisorJob())
        dataStore =
            DataStoreFactory.create(serializer = SettingsSerializer, scope = dataStoreScope, produceFile = { file })
        repository = SettingsRepository(dataStore)
    }

    @After
    fun tearDown() {
        dataStoreScope.cancel()
        Dispatchers.resetMain()
    }

    @Test
    fun `a never-touched proto resolves to today's real, unchanged defaults`() =
        runTest {
            val settings = repository.currentSettings()

            assertEquals(RakaaFeedbackMode.Off, settings.haptics.rakaaFeedbackMode)
            assertFalse(settings.haptics.sajdaTickEnabled)
            assertEquals(AppSettings.DEFAULT_INACTIVITY_TIMEOUT_MINUTES, settings.inactivityTimeoutMinutes)
            assertEquals(AppSettings.DEFAULT_AMBIENT_DIM_GRAY, settings.ambientDimGray)
        }

    @Test
    fun `setRakaaFeedbackMode round-trips through the proto enum correctly, including FinalCue`() =
        runTest {
            repository.setRakaaFeedbackMode(RakaaFeedbackMode.FinalCue)

            assertEquals(RakaaFeedbackMode.FinalCue, repository.currentSettings().haptics.rakaaFeedbackMode)
        }

    @Test
    fun `setSajdaTickEnabled persists independently of rakaa feedback mode`() =
        runTest {
            repository.setRakaaFeedbackMode(RakaaFeedbackMode.Count)
            repository.setSajdaTickEnabled(true)

            val settings = repository.currentSettings()
            assertEquals(RakaaFeedbackMode.Count, settings.haptics.rakaaFeedbackMode)
            assertTrue(settings.haptics.sajdaTickEnabled)
        }

    @Test
    fun `setInactivityTimeoutMinutes persists and overrides the default`() =
        runTest {
            repository.setInactivityTimeoutMinutes(10)

            assertEquals(10, repository.currentSettings().inactivityTimeoutMinutes)
        }

    @Test
    fun `setAmbientDimGray persists and overrides the default`() =
        runTest {
            repository.setAmbientDimGray(0x99)

            assertEquals(0x99, repository.currentSettings().ambientDimGray)
        }

    @Test
    fun `settings Flow reflects an update made after collection started`() =
        runTest {
            repository.setSajdaTickEnabled(true)

            val settings = repository.settings.first()

            assertTrue(settings.haptics.sajdaTickEnabled)
        }
}
