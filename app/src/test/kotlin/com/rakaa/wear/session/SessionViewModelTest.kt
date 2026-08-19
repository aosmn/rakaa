package com.rakaa.wear.session

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.rakaa.wear.data.HistoryProto
import com.rakaa.wear.data.HistorySerializer
import com.rakaa.wear.data.SettingsProto
import com.rakaa.wear.data.SettingsSerializer
import com.rakaa.wear.detection.PrayerEvent
import com.rakaa.wear.detection.PrayerType
import com.rakaa.wear.history.HistoryRepository
import com.rakaa.wear.navigation.ARG_PRAYER_TYPE
import com.rakaa.wear.settings.AppSettings
import com.rakaa.wear.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

/**
 * Robolectric only for [SessionViewModel.init]'s real `startForegroundService` call
 * (needs a real/shadow `Context`) — the rest ([SessionRepository], [FakeClock]) is
 * constructed directly, the same plain-dependency-injection pattern
 * [SessionRepositoryTest] already established, not routed through Hilt.
 *
 * `Dispatchers.Main` is explicitly set/reset around each test (m4-04 addendum):
 * [SessionViewModel.init] now launches a real `viewModelScope.launch` (tracking
 * [SessionViewModel.buildEndedSummary]'s running state), which otherwise runs on
 * the real `Dispatchers.Main` and is never torn down between test methods here
 * (nothing calls `viewModel.onCleared()`). `UnconfinedTestDispatcher` (not
 * `StandardTestDispatcher`) specifically: it still runs coroutines eagerly, like
 * `Dispatchers.Main.immediate` does in production, so the existing tests that
 * rely on `lastKnownRunning` updating synchronously (no `advanceUntilIdle()`
 * calls) keep working unchanged. Genuine hygiene, kept even though it turned
 * out not to be the whole story -- see the addendum below for
 * [SessionViewModel.triggerManualEnd]'s own test, which deliberately lives
 * elsewhere.
 *
 * **Why there's no `runTest`-based test for `triggerManualEnd` here**: tried
 * one first, found it genuinely flaky across the *full* suite (passed alone,
 * failed intermittently only when run alongside other classes). Traced with
 * real repeated runs, not assumed: `SessionServiceTest`'s existing
 * `onStartCommand` tests trigger `SensorPipeline.stepEvents()`/`accelSamples()`
 * failing asynchronously under Robolectric's sensor-less shadow (an
 * already-known, already-accepted pattern from `m3-01`'s own notes) --
 * `kotlinx-coroutines-test`'s uncaught-exception tracking isn't perfectly
 * scoped per test class within the same JVM fork, so that pre-existing,
 * harmless-in-practice async failure was occasionally surfacing as
 * `UncaughtExceptionsBeforeTest` in this file's own, unrelated `runTest` case
 * -- not a bug in `triggerManualEnd` itself. Fixed by testing
 * [SessionButtonSignal] (zero Android/Robolectric dependency) directly and in
 * isolation instead, in its own test file -- avoids the interaction
 * entirely, and is arguably the more correct place for that coverage anyway
 * since `triggerManualEnd()` is a one-line delegation to it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class SessionViewModelTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val clock = FakeClock(nanos = 0L)
    private val sessionRepository = SessionRepository(clock)
    private val sessionButtonSignal = SessionButtonSignal()

    // m5-07: a real, temp-file-backed SettingsRepository -- same pattern
    // SettingsRepositoryTest/SettingsViewModelTest already established,
    // including the explicit dataStoreScope those found is necessary to
    // cancel in tearDown (DataStoreFactory.create's own internal default
    // scope otherwise leaks a still-running coroutine past this test).
    private lateinit var settingsDataStore: DataStore<SettingsProto>
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var settingsDataStoreScope: CoroutineScope

    // m5-04: a real, temp-file-backed HistoryRepository -- same reasoning as
    // settingsDataStore/settingsDataStoreScope above, now that
    // buildEndedSummary() also does real DataStore I/O through this one.
    private lateinit var historyDataStore: DataStore<HistoryProto>
    private lateinit var historyRepository: HistoryRepository
    private lateinit var historyDataStoreScope: CoroutineScope

    // Every SessionViewModel this test class constructs -- cancelled in
    // tearDown (see below for why that's now required, not just tidy).
    private val createdViewModels = mutableListOf<SessionViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val file = File.createTempFile("session_viewmodel_settings_test", ".pb")
        file.deleteOnExit()
        settingsDataStoreScope = CoroutineScope(SupervisorJob())
        settingsDataStore =
            DataStoreFactory.create(
                serializer = SettingsSerializer,
                scope = settingsDataStoreScope,
                produceFile = { file },
            )
        settingsRepository = SettingsRepository(settingsDataStore)

        val historyFile = File.createTempFile("session_viewmodel_history_test", ".pb")
        historyFile.deleteOnExit()
        historyDataStoreScope = CoroutineScope(SupervisorJob())
        historyDataStore =
            DataStoreFactory.create(
                serializer = HistorySerializer,
                scope = historyDataStoreScope,
                produceFile = { historyFile },
            )
        historyRepository = HistoryRepository(historyDataStore)
    }

    /**
     * m5-07: [SessionViewModel.ambientDimGray] added a *real* DataStore-backed
     * collector to this class's `viewModelScope` -- before this story, the
     * only thing a leaked (never-`onCleared()`'d) `viewModelScope` here
     * watched was [sessionRepository]'s own in-memory, never-torn-down
     * `StateFlow`, harmless to leak past a test method's end. Now that
     * leaked collector also watches [settingsRepository], backed by
     * [settingsDataStoreScope] -- which tearDown below cancels -- so an
     * uncancelled `viewModelScope` throws asynchronously once that happens,
     * misattributed to a *later*, unrelated test's `runTest` as
     * `UncaughtExceptionsBeforeTest`. Confirmed the hard way (a real
     * failing run), not assumed: the same cross-test-class
     * `kotlinx-coroutines-test` scoping gap this project's own
     * `SettingsRepositoryTest`/`SettingsViewModelTest` already documented
     * finding, here triggered for the first time in this file because
     * `SessionViewModel` never depended on real async I/O until now.
     */
    @After
    fun tearDown() {
        createdViewModels.forEach { it.viewModelScope.cancel() }
        settingsDataStoreScope.cancel()
        historyDataStoreScope.cancel()
        Dispatchers.resetMain()
    }

    private fun viewModel(prayerTypeExtra: String? = PrayerType.DHUHR.name): SessionViewModel {
        val savedStateHandle =
            if (prayerTypeExtra != null) {
                SavedStateHandle(mapOf(ARG_PRAYER_TYPE to prayerTypeExtra))
            } else {
                SavedStateHandle()
            }
        return SessionViewModel(
            savedStateHandle,
            sessionRepository,
            clock,
            sessionButtonSignal,
            settingsRepository,
            historyRepository,
            context,
        ).also { createdViewModels += it }
    }

    @Test
    fun `init starts SessionService with the prayer type read from navigation args`() {
        viewModel(prayerTypeExtra = PrayerType.MAGHRIB.name)

        val startedIntent = shadowOf(context as android.app.Application).nextStartedService
        assertEquals(SessionService::class.java.name, startedIntent.component?.className)
        assertEquals(PrayerType.MAGHRIB.name, startedIntent.getStringExtra(SessionService.EXTRA_PRAYER_TYPE))
    }

    @Test
    fun `init defaults to OPEN when the prayer type extra is missing`() {
        viewModel(prayerTypeExtra = null)

        val startedIntent = shadowOf(context as android.app.Application).nextStartedService
        assertEquals(PrayerType.OPEN.name, startedIntent.getStringExtra(SessionService.EXTRA_PRAYER_TYPE))
    }

    @Test
    fun `init defaults to OPEN when the prayer type extra is unrecognized`() {
        viewModel(prayerTypeExtra = "not_a_real_prayer_type")

        val startedIntent = shadowOf(context as android.app.Application).nextStartedService
        assertEquals(PrayerType.OPEN.name, startedIntent.getStringExtra(SessionService.EXTRA_PRAYER_TYPE))
    }

    /**
     * `buildEndedSummary` is `suspend` now (m5-04, its own history-write real
     * on-device finding) -- plain `runBlocking`, not `runTest`, per this
     * file's own class doc comment on why `runTest` misattributes
     * `SessionServiceTest`'s unrelated async noise here when run as part of
     * the full suite.
     */
    @Test
    fun `buildEndedSummary captures the last known running counts and duration once the session ends server-side`() =
        runBlocking {
            clock.advanceTo(0L)
            val viewModel = viewModel()
            sessionRepository.startSession(PrayerType.DHUHR)
            sessionRepository.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 1))
            sessionRepository.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 2))
            sessionRepository.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))
            clock.advanceTo(90_000_000_000L) // 90s later
            // m4-04: the session now only ever ends server-side (SessionEndDetector
            // stops SessionService itself) -- simulated here the same way onDestroy()
            // itself resets state, not by calling anything on the ViewModel.
            sessionRepository.endSession()

            val summary = viewModel.buildEndedSummary()

            assertEquals(1, summary.rakaaCount)
            assertEquals(2, summary.sajdaCount)
            assertEquals(90L, summary.durationSeconds)
        }

    @Test
    fun `buildEndedSummary returns a zeroed summary when no session was ever seen running`() =
        runBlocking {
            val viewModel = viewModel()

            val summary = viewModel.buildEndedSummary()

            assertEquals(0, summary.rakaaCount)
            assertEquals(0, summary.sajdaCount)
            assertEquals(0L, summary.durationSeconds)
        }

    /**
     * m5-04: `buildEndedSummary` also records the session to
     * [HistoryRepository] -- a plain awaited call now, not
     * `viewModelScope.launch` (see that function's own doc comment for the
     * real on-device data-loss bug that fix replaced). Still reads back via
     * [HistoryRepository.sessions] rather than trusting the write blindly,
     * as real end-to-end confirmation.
     */
    @Test
    fun `buildEndedSummary records the completed session to history`() {
        runBlocking {
            clock.advanceTo(0L)
            val viewModel = viewModel(prayerTypeExtra = PrayerType.MAGHRIB.name)
            sessionRepository.startSession(PrayerType.MAGHRIB)
            sessionRepository.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 1))
            sessionRepository.onEvent(PrayerEvent.SajdaDetected(ordinalInRakaa = 2))
            sessionRepository.onEvent(PrayerEvent.RakaaCompleted(rakaaCount = 1))
            clock.advanceTo(45_000_000_000L) // 45s later
            sessionRepository.endSession()

            viewModel.buildEndedSummary()

            val recorded = historyRepository.sessions.first { it.isNotEmpty() }.single()
            assertEquals(PrayerType.MAGHRIB, recorded.prayerType)
            assertEquals(1, recorded.rakaaCount)
            assertEquals(2, recorded.sajdaCount)
            assertEquals(45L, recorded.durationSeconds)
        }
    }

    @Test
    fun `buildEndedSummary does not write to history when no session was ever seen running`() {
        runBlocking {
            val viewModel = viewModel()

            viewModel.buildEndedSummary()

            assertTrue(historyRepository.sessions.first().isEmpty())
        }
    }

    @Test
    fun `ambientDimGray starts at the real default when no preference has been set`() {
        val viewModel = viewModel()

        assertEquals(AppSettings.DEFAULT_AMBIENT_DIM_GRAY, viewModel.ambientDimGray.value)
    }

    /**
     * Plain [runBlocking], not `runTest` -- this file's own earlier finding
     * (see the class doc comment's `triggerManualEnd` section) is that
     * `runTest`'s uncaught-exception tracking isn't properly scoped per test
     * class within the same JVM fork, and picks up `SessionServiceTest`'s
     * pre-existing, harmless, already-accepted "No step detector available"
     * async noise as if it were this test's own failure. Confirmed the hard
     * way here too, not assumed: an earlier `runTest` version of this exact
     * test failed with that same misattributed `UncaughtExceptionsBeforeTest`
     * when run as part of the full suite (passed in isolation).
     */
    @Test
    fun `ambientDimGray reflects a persisted preference set before the ViewModel is constructed`() {
        runBlocking {
            settingsRepository.setAmbientDimGray(0x99)
            // Actively await the real, eventually-consistent outcome rather than a
            // .value peek immediately after construction -- the same real hazard
            // (a separate stateIn collector coroutine reacting to the same DataStore
            // I/O) SettingsViewModelTest already found and documented fixing.
            val viewModel = viewModel()

            assertEquals(0x99, viewModel.ambientDimGray.first { it == 0x99 })
        }
    }

    @Test
    fun `a config-change-style recreation does not prevent SessionService's own idempotency from taking effect`() {
        // Two ViewModel instances (standing in for a recreation) both call
        // startForegroundService -- SessionService's own collectJob == null guard
        // (m3-01) is what actually prevents a double session-start, not this
        // ViewModel; this just confirms the ViewModel doesn't try to be clever
        // about it itself.
        viewModel()
        viewModel()

        assertTrue(shadowOf(context as android.app.Application).nextStartedService != null)
    }
}
