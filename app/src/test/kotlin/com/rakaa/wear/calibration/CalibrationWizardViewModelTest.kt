package com.rakaa.wear.calibration

import androidx.datastore.core.DataStore
import androidx.datastore.core.DataStoreFactory
import com.rakaa.wear.data.CalibrationProfileProto
import com.rakaa.wear.data.CalibrationProfileSerializer
import com.rakaa.wear.detection.CalibrationSample
import com.rakaa.wear.detection.Orientation
import com.rakaa.wear.detection.defaultCalibrationProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
 *
 * m7-02: the wizard now always starts with a JALSA capture, so every test below
 * that reaches SUJOOD/RUKU enqueues one jalsa sample first, even where the jalsa
 * value itself isn't the point of the test.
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
    fun `starts on JALSA, ready to capture`() {
        val vm = viewModel()

        assertEquals(CalibrationStage.JALSA, vm.state.value.stage)
        assertEquals(CapturePhase.Ready, vm.state.value.phase)
    }

    @Test
    fun `a clean jalsa capture advances from JALSA to SUJOOD_1`() =
        runTest {
            capturer.enqueue(clean(Orientation(0.0, 0.0, 1.0)))
            val vm = viewModel()

            vm.onStartTapped()?.join()

            assertEquals(CalibrationStage.SUJOOD_1, vm.state.value.stage)
            assertEquals(CapturePhase.Ready, vm.state.value.phase)
        }

    @Test
    fun `a noisy jalsa capture stays on JALSA with a TooNoisy prompt`() =
        runTest {
            capturer.enqueue(noisy(Orientation(0.0, 0.0, 1.0)))
            val vm = viewModel()

            vm.onStartTapped()?.join()

            assertEquals(CalibrationStage.JALSA, vm.state.value.stage)
            assertEquals(CapturePhase.TooNoisy, vm.state.value.phase)
        }

    @Test
    fun `a clean sujood capture advances from SUJOOD_1 to SUJOOD_2`() =
        runTest {
            capturer.enqueue(clean(jalsa)) // JALSA -> SUJOOD_1
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0)))
            val vm = viewModel()

            vm.onStartTapped()?.join()
            vm.onStartTapped()?.join()

            assertEquals(CalibrationStage.SUJOOD_2, vm.state.value.stage)
            assertEquals(CapturePhase.Ready, vm.state.value.phase)
        }

    @Test
    fun `a noisy sujood capture stays on the same stage with a TooNoisy prompt`() =
        runTest {
            capturer.enqueue(clean(jalsa))
            capturer.enqueue(noisy(Orientation(1.0, 0.0, 0.0)))
            val vm = viewModel()

            vm.onStartTapped()?.join()
            vm.onStartTapped()?.join()

            assertEquals(CalibrationStage.SUJOOD_1, vm.state.value.stage)
            assertEquals(CapturePhase.TooNoisy, vm.state.value.phase)
        }

    @Test
    fun `retrying after a noisy capture succeeds and advances normally`() =
        runTest {
            capturer.enqueue(clean(jalsa))
            capturer.enqueue(noisy(Orientation(1.0, 0.0, 0.0)))
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0)))
            val vm = viewModel()

            vm.onStartTapped()?.join() // JALSA -> SUJOOD_1
            vm.onStartTapped()?.join() // noisy, stays on SUJOOD_1
            vm.onStartTapped()?.join() // retry, clean

            assertEquals(CalibrationStage.SUJOOD_2, vm.state.value.stage)
        }

    @Test
    fun `the full wizard averages both sujood centroids and saves jalsa, sujood, and ruku`() =
        runTest {
            capturer.enqueue(clean(Orientation(0.0, 0.0, 1.0))) // jalsa
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0))) // sujood 1
            capturer.enqueue(clean(Orientation(0.0, 1.0, 0.0))) // sujood 2
            capturer.enqueue(clean(Orientation(-1.0, 0.0, 0.0))) // ruku
            val vm = viewModel()

            vm.onStartTapped()?.join() // JALSA -> SUJOOD_1
            vm.onStartTapped()?.join() // SUJOOD_1 -> SUJOOD_2
            vm.onStartTapped()?.join() // SUJOOD_2 -> RUKU
            vm.onStartTapped()?.join() // RUKU -> SAVING -> DONE

            assertEquals(CalibrationStage.DONE, vm.state.value.stage)
            val saved = requireNotNull(repository.loadProfile())
            assertEquals(Orientation(0.5, 0.5, 0.0), saved.sujoodCentroid)
            assertEquals(Orientation(-1.0, 0.0, 0.0), saved.rukuCentroid)
            assertEquals(Orientation(0.0, 0.0, 1.0), saved.jalsaCentroid)
            assertNull(saved.leanCentroid)
        }

    @Test
    fun `a sujood capture that reads as this session's own jalsa is rejected with a JALSA_LIKE mismatch`() =
        runTest {
            // The jalsa captured earlier *in this same session*, replayed verbatim as a
            // "sujood" attempt -- maximally jalsa-like (similarity 1.0 to itself), so this
            // must be rejected regardless of the exact threshold chosen.
            capturer.enqueue(clean(jalsa))
            capturer.enqueue(clean(jalsa))
            val vm = viewModel()

            vm.onStartTapped()?.join() // JALSA -> SUJOOD_1
            vm.onStartTapped()?.join() // sujood attempt rejected, stays on SUJOOD_1

            assertEquals(CalibrationStage.SUJOOD_1, vm.state.value.stage)
            assertEquals(CapturePhase.PostureMismatch(PostureMismatchReason.JALSA_LIKE), vm.state.value.phase)
        }

    @Test
    fun `retrying after a posture-mismatch capture succeeds and advances normally`() =
        runTest {
            capturer.enqueue(clean(jalsa))
            capturer.enqueue(clean(jalsa)) // mismatch, stays on SUJOOD_1
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0))) // retry, genuinely sujood-shaped
            val vm = viewModel()

            vm.onStartTapped()?.join() // JALSA -> SUJOOD_1
            vm.onStartTapped()?.join() // mismatch
            vm.onStartTapped()?.join() // retry succeeds

            assertEquals(CalibrationStage.SUJOOD_2, vm.state.value.stage)
            assertEquals(CapturePhase.Ready, vm.state.value.phase)
        }

    @Test
    fun `a ruku capture that reads as this session's own sujood is rejected with a SUJOOD_LIKE mismatch`() =
        runTest {
            val sujood = Orientation(1.0, 0.0, 0.0)
            capturer.enqueue(clean(jalsa))
            capturer.enqueue(clean(sujood)) // sujood 1
            capturer.enqueue(clean(sujood)) // sujood 2 -- averaged centroid is exactly `sujood`
            capturer.enqueue(clean(sujood)) // ruku capture, identical to the just-captured sujood centroid
            val vm = viewModel()

            vm.onStartTapped()?.join() // JALSA -> SUJOOD_1
            vm.onStartTapped()?.join() // SUJOOD_1 -> SUJOOD_2
            vm.onStartTapped()?.join() // SUJOOD_2 -> RUKU
            vm.onStartTapped()?.join() // RUKU capture rejected, stays on RUKU

            assertEquals(CalibrationStage.RUKU, vm.state.value.stage)
            assertEquals(CapturePhase.PostureMismatch(PostureMismatchReason.SUJOOD_LIKE), vm.state.value.phase)
        }

    @Test
    fun `a ruku capture that reads as this session's own jalsa is rejected with a JALSA_LIKE mismatch`() =
        runTest {
            capturer.enqueue(clean(jalsa))
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0))) // sujood 1
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0))) // sujood 2
            capturer.enqueue(clean(jalsa)) // ruku capture, reads as this session's own jalsa
            val vm = viewModel()

            vm.onStartTapped()?.join()
            vm.onStartTapped()?.join()
            vm.onStartTapped()?.join()
            vm.onStartTapped()?.join()

            assertEquals(CalibrationStage.RUKU, vm.state.value.stage)
            assertEquals(CapturePhase.PostureMismatch(PostureMismatchReason.JALSA_LIKE), vm.state.value.phase)
        }

    @Test
    fun `regression -- the real field-captured bad sujood centroid is rejected (m7-01 AC5)`() =
        runTest {
            // The real bad wizard capture pulled and hand-decoded from a live paired
            // watch's calibration_profile.pb (2026-08-20), confirmed to have caused a real
            // phantom rakaa. m7-01 caught this by comparing against a *borrowed default*
            // jalsa centroid; m7-02 replaced that with a same-session capture, so this
            // regression case now supplies that old default value *as this session's own
            // jalsa capture* -- confirming the new relative gate still catches the exact
            // real failure the absolute one did, in the one scenario where they'd agree.
            val realBadSujoodCapture = Orientation(0.5482511487954218, -0.5518118346774803, 0.6196738131360595)
            capturer.enqueue(clean(defaultCalibrationProfile.jalsaCentroid))
            capturer.enqueue(clean(realBadSujoodCapture))
            val vm = viewModel()

            vm.onStartTapped()?.join() // JALSA -> SUJOOD_1
            vm.onStartTapped()?.join() // sujood attempt rejected

            assertEquals(CalibrationStage.SUJOOD_1, vm.state.value.stage)
            assertEquals(CapturePhase.PostureMismatch(PostureMismatchReason.JALSA_LIKE), vm.state.value.phase)
        }

    @Test
    fun `regression -- the real 2026-08-15 same-session sujood-jalsa separation passes (m7-02 AC)`() =
        runTest {
            // defaultCalibrationProfile's sujood/ruku/jalsa all come from one real Dhuhr
            // trace (m2-03's story notes) -- a legitimate same-session reference pair, unlike
            // the cross-session comparisons m7-01's addendum found unreliable. Their real
            // similarity (~0.877, unnormalized dot product) is comfortably under the 0.95
            // threshold, so a wizard session that happens to reproduce this real separation
            // must not be rejected.
            capturer.enqueue(clean(defaultCalibrationProfile.jalsaCentroid))
            capturer.enqueue(clean(defaultCalibrationProfile.sujoodCentroid))
            val vm = viewModel()

            vm.onStartTapped()?.join() // JALSA -> SUJOOD_1
            vm.onStartTapped()?.join() // sujood attempt accepted

            assertEquals(CalibrationStage.SUJOOD_2, vm.state.value.stage)
            assertEquals(CapturePhase.Ready, vm.state.value.phase)
        }

    @Test
    fun `a noisy ruku capture is not stillness-gated -- only JALSA and SUJOOD require it`() =
        runTest {
            capturer.enqueue(clean(jalsa))
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0))) // sujood 1
            capturer.enqueue(clean(Orientation(1.0, 0.0, 0.0))) // sujood 2
            capturer.enqueue(noisy(Orientation(-1.0, 0.0, 0.0))) // ruku, noisy -- still accepted
            val vm = viewModel()

            vm.onStartTapped()?.join()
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

    private val jalsa = Orientation(0.0, 0.0, 1.0)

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
