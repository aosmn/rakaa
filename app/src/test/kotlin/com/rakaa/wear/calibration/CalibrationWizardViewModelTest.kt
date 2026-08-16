package com.rakaa.wear.calibration

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.rakaa.wear.data.CalibrationProfileProto
import com.rakaa.wear.data.CalibrationProfileSerializer
import com.rakaa.wear.detection.CalibrationSample
import com.rakaa.wear.detection.Orientation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.ArrayDeque

/**
 * [FakeCalibrationSampleCapturer] stands in for real sensor hardware entirely
 * (zero Android/Robolectric dependency), so this class's actual retry/
 * averaging/save state-machine logic is under real, deterministic test — the
 * same `InterruptionFilterAccess`/`VibratorAccess`-fake pattern this codebase
 * already uses elsewhere. [CalibrationRepository] itself is real, backed by a
 * temp-file DataStore (no mocks), the same pattern `DndControllerTest` and
 * `CalibrationRepositoryTest` already established.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CalibrationWizardViewModelTest {
    private lateinit var dataStore: DataStore<CalibrationProfileProto>
    private lateinit var repository: CalibrationRepository
    private lateinit var capturer: FakeCalibrationSampleCapturer

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val file = File.createTempFile("calibration_wizard_test", ".pb")
        file.deleteOnExit()
        dataStore = DataStoreFactory.create(serializer = CalibrationProfileSerializer, produceFile = { file })
        repository = CalibrationRepository(dataStore)
        capturer = FakeCalibrationSampleCapturer()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = CalibrationWizardViewModel(capturer, repository)

    @Test
    fun `starts on SUJOOD_1, ready to capture`() {
        val vm = viewModel()

        assertEquals(CalibrationStage.SUJOOD_1, vm.state.value.stage)
        assertEquals(CapturePhase.Ready, vm.state.value.phase)
    }

    @Test
    fun `a clean sujood capture advances from SUJOOD_1 to SUJOOD_2`() =
        runTest {
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0)))
            val vm = viewModel()

            vm.onStartTapped()?.join()

            assertEquals(CalibrationStage.SUJOOD_2, vm.state.value.stage)
            assertEquals(CapturePhase.Ready, vm.state.value.phase)
        }

    @Test
    fun `a noisy sujood capture stays on the same stage with a TooNoisy prompt`() =
        runTest {
            capturer.enqueue(noisy(Orientation(1.0, 0.0, 0.0)))
            val vm = viewModel()

            vm.onStartTapped()?.join()

            assertEquals(CalibrationStage.SUJOOD_1, vm.state.value.stage)
            assertEquals(CapturePhase.TooNoisy, vm.state.value.phase)
        }

    @Test
    fun `retrying after a noisy capture succeeds and advances normally`() =
        runTest {
            capturer.enqueue(noisy(Orientation(1.0, 0.0, 0.0)))
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0)))
            val vm = viewModel()

            vm.onStartTapped()?.join() // noisy, stays on SUJOOD_1
            vm.onStartTapped()?.join() // retry, clean

            assertEquals(CalibrationStage.SUJOOD_2, vm.state.value.stage)
        }

    @Test
    fun `the full wizard averages both sujood centroids and saves the profile`() =
        runTest {
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0))) // sujood 1
            capturer.enqueue(clean(Orientation(0.0, 1.0, 0.0))) // sujood 2
            capturer.enqueue(clean(Orientation(0.0, 0.0, 1.0))) // ruku
            val vm = viewModel()

            vm.onStartTapped()?.join() // SUJOOD_1 -> SUJOOD_2
            vm.onStartTapped()?.join() // SUJOOD_2 -> RUKU
            vm.onStartTapped()?.join() // RUKU -> SAVING -> DONE

            assertEquals(CalibrationStage.DONE, vm.state.value.stage)
            val saved = requireNotNull(repository.loadProfile())
            assertEquals(Orientation(0.5, 0.5, 0.0), saved.sujoodCentroid)
            assertEquals(Orientation(0.0, 0.0, 1.0), saved.rukuCentroid)
        }

    @Test
    fun `a noisy ruku capture is not gated the same way -- AC only requires a quality check for sujood`() =
        runTest {
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0))) // sujood 1
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0))) // sujood 2
            capturer.enqueue(noisy(Orientation(0.0, 0.0, 1.0))) // ruku, noisy -- still accepted
            val vm = viewModel()

            vm.onStartTapped()?.join()
            vm.onStartTapped()?.join()
            vm.onStartTapped()?.join()

            assertEquals(CalibrationStage.DONE, vm.state.value.stage)
        }

    // No test for the "already capturing" double-tap guard: FakeCalibrationSampleCapturer
    // never actually suspends, and under UnconfinedTestDispatcher a launched coroutine with
    // no real suspension point runs to completion before onStartTapped() even returns -- so
    // there's no reliable window to observe an overlapping second call in. The guard itself
    // (guarding a single Boolean-ish phase check) is simple enough to review directly rather
    // than build a CompletableDeferred-based fake just to exercise it.

    private fun clean(orientation: Orientation) = CalibrationSample(centroid = orientation, variance = 0.001)

    private fun noisy(orientation: Orientation) = CalibrationSample(centroid = orientation, variance = 1.0)
}

/** Returns queued samples in order; throws (loudly, not silently) if asked for more than were enqueued. */
private class FakeCalibrationSampleCapturer : CalibrationSampleCapturer {
    private val queue = ArrayDeque<CalibrationSample>()

    fun enqueue(sample: CalibrationSample) {
        queue.add(sample)
    }

    override suspend fun capture(): CalibrationSample =
        queue.poll() ?: error("FakeCalibrationSampleCapturer.capture() called with nothing enqueued")
}
