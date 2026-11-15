package com.rakaa.wear.debug

import android.content.Context
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import com.rakaa.wear.detection.AccelSample
import com.rakaa.wear.detection.GyroSample
import com.rakaa.wear.detection.PressureSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class TraceRecorderTest {
    private lateinit var recorder: TraceRecorder

    @Before
    fun setUp() {
        recorder = TraceRecorder(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun `stopRecording exports accumulated samples and start-time metadata to matching CSV files`() {
        recorder.startRecording(
            TraceMetadata(wrist = Wrist.LEFT, strapFit = StrapFit.SNUG, prayerType = PrayerType.DHUHR),
        )
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0.1f, y = 0.2f, z = 9.8f))
        recorder.addSample(AccelSample(timestampNanos = 2_000L, x = 0.15f, y = 0.25f, z = 9.7f))

        val files = recorder.stopRecording()

        assertEquals(2, files.sampleCount)

        val accelLines = files.accelCsv.readLines()
        assertEquals("timestampNanos,x,y,z", accelLines[0])
        assertEquals("1000,0.1,0.2,9.8", accelLines[1])
        assertEquals("2000,0.15,0.25,9.7", accelLines[2])

        val metadataLines = files.metadataCsv.readLines()
        assertTrue(metadataLines.contains("wrist,LEFT"))
        assertTrue(metadataLines.contains("strapFit,SNUG"))
        assertTrue(metadataLines.contains("prayerType,DHUHR"))
        assertTrue(metadataLines.contains("expectedRakaat,4"))
    }

    @Test
    fun `metadata anchors the trace to the wall clock, read at the start (m7-12)`() {
        val wallBefore = System.currentTimeMillis()
        val elapsedAtStart = SystemClock.elapsedRealtimeNanos()
        recorder.startRecording(TraceMetadata(Wrist.RIGHT, StrapFit.SNUG, PrayerType.FAJR))
        val wallAfter = System.currentTimeMillis()
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0f, y = 0f, z = 0f))

        val metadata =
            recorder
                .stopRecording()
                .metadataCsv
                .readLines()
                .associate { it.substringBefore(',') to it.substringAfter(',') }
        assertTrue(metadata.getValue("wallClockAnchorMs").toLong() in wallBefore..wallAfter)
        assertEquals(elapsedAtStart, metadata.getValue("elapsedAnchorNanos").toLong())
    }

    @Test
    fun `barometer and gyroscope samples are written beside the accel file (m7-14)`() {
        recorder.startRecording(TraceMetadata(Wrist.RIGHT, StrapFit.SNUG, PrayerType.FAJR))
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0f, y = 0f, z = 9.8f))
        recorder.addGyro(GyroSample(timestampNanos = 1_100L, x = 0.01f, y = -0.02f, z = 0.5f))
        recorder.addPressure(PressureSample(timestampNanos = 1_200L, hPa = 1012.345f))

        val files = recorder.stopRecording()

        assertEquals(listOf("timestampNanos,x,y,z", "1100,0.01,-0.02,0.5"), checkNotNull(files.gyroCsv).readLines())
        assertEquals(listOf("timestampNanos,hPa", "1200,1012.345"), checkNotNull(files.pressureCsv).readLines())
        assertTrue(files.metadataCsv.readLines().contains("sensors,accel+gyro+pressure"))
        assertTrue(files.gyroCsv!!.name.endsWith("_gyro.csv") && files.pressureCsv!!.name.endsWith("_pressure.csv"))
    }

    @Test
    fun `a watch without a barometer or gyroscope still records accel alone`() {
        recorder.startRecording(TraceMetadata(Wrist.RIGHT, StrapFit.SNUG, PrayerType.FAJR))
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0f, y = 0f, z = 9.8f))

        val files = recorder.stopRecording()

        assertEquals(null, files.pressureCsv)
        assertEquals(null, files.gyroCsv)
        assertTrue(files.metadataCsv.readLines().contains("sensors,accel"))
    }

    @Test
    fun `a new recording doesn't carry the previous one's barometer or gyroscope samples`() {
        recorder.startRecording(TraceMetadata(Wrist.RIGHT, StrapFit.SNUG, PrayerType.FAJR))
        recorder.addGyro(GyroSample(1L, 0f, 0f, 0f))
        recorder.addPressure(PressureSample(1L, 1000f))
        recorder.cancelRecording()
        recorder.startRecording(TraceMetadata(Wrist.RIGHT, StrapFit.SNUG, PrayerType.FAJR))
        recorder.addSample(AccelSample(2L, 0f, 0f, 9.8f))

        val files = recorder.stopRecording()

        assertEquals(null, files.pressureCsv)
        assertEquals(null, files.gyroCsv)
    }

    @Test
    fun `OPEN prayer type exports an unspecified expected rakaat count`() {
        recorder.startRecording(
            TraceMetadata(wrist = Wrist.LEFT, strapFit = StrapFit.SNUG, prayerType = PrayerType.OPEN),
        )
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0f, y = 0f, z = 0f))

        val files = recorder.stopRecording()

        val metadataLines = files.metadataCsv.readLines()
        assertTrue(metadataLines.contains("prayerType,OPEN"))
        assertTrue(metadataLines.contains("expectedRakaat,unspecified"))
    }

    @Test
    fun `each stopRecording call produces a distinct set of files`() {
        recorder.startRecording(TraceMetadata(Wrist.LEFT, StrapFit.SNUG, PrayerType.FAJR))
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0f, y = 0f, z = 0f))
        val first = recorder.stopRecording()

        recorder.startRecording(TraceMetadata(Wrist.RIGHT, StrapFit.LOOSE, PrayerType.ASR))
        recorder.addSample(AccelSample(timestampNanos = 2_000L, x = 0f, y = 0f, z = 0f))
        val second = recorder.stopRecording()

        assertTrue(first.accelCsv.absolutePath != second.accelCsv.absolutePath)
    }

    @Test
    fun `isRecording and sampleCount stay correct after a mid-recording restart of the observer`() {
        // Simulates the exact bug found on-device: the Activity/ViewModel gets
        // recreated (backgrounded, or the process is rebuilt) while a recording is
        // still in progress in the background service. A fresh observer reading
        // TraceRecorder's state — as a new ViewModel's init block does — must see
        // the recording as still active with the real accumulated count, not a
        // reset-looking idle state.
        recorder.startRecording(TraceMetadata(Wrist.LEFT, StrapFit.SNUG, PrayerType.DHUHR))
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0f, y = 0f, z = 0f))
        recorder.addSample(AccelSample(timestampNanos = 2_000L, x = 0f, y = 0f, z = 0f))

        // A brand new observer (standing in for a recreated ViewModel) queries
        // the singleton's current state rather than assuming it starts idle.
        assertTrue(recorder.isRecording.value)
        assertEquals(2, recorder.sampleCount.value)

        // The service keeps adding samples regardless of who's observing.
        recorder.addSample(AccelSample(timestampNanos = 3_000L, x = 0f, y = 0f, z = 0f))
        assertEquals(3, recorder.sampleCount.value)

        val files = recorder.stopRecording()
        assertEquals(3, files.sampleCount)
        assertFalse(recorder.isRecording.value)
    }

    @Test
    fun `cancelRecording discards accumulated samples without writing any files`() {
        recorder.startRecording(TraceMetadata(Wrist.LEFT, StrapFit.SNUG, PrayerType.DHUHR))
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0f, y = 0f, z = 0f))
        recorder.addSample(AccelSample(timestampNanos = 2_000L, x = 0f, y = 0f, z = 0f))

        val tracesDir = File(ApplicationProvider.getApplicationContext<Context>().getExternalFilesDir(null), "traces")
        val filesBefore = tracesDir.listFiles()?.size ?: 0

        recorder.cancelRecording()

        assertFalse(recorder.isRecording.value)
        assertEquals(0, recorder.sampleCount.value)
        assertEquals(filesBefore, tracesDir.listFiles()?.size ?: 0)
    }

    @Test
    fun `a recording started after a cancelled one does not include the cancelled data`() {
        recorder.startRecording(TraceMetadata(Wrist.LEFT, StrapFit.SNUG, PrayerType.FAJR))
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0f, y = 0f, z = 0f))
        recorder.addSample(AccelSample(timestampNanos = 2_000L, x = 0f, y = 0f, z = 0f))
        recorder.cancelRecording()

        recorder.startRecording(TraceMetadata(Wrist.RIGHT, StrapFit.LOOSE, PrayerType.ASR))
        recorder.addSample(AccelSample(timestampNanos = 3_000L, x = 0f, y = 0f, z = 0f))
        val files = recorder.stopRecording()

        assertEquals(1, files.sampleCount)
        val accelLines = files.accelCsv.readLines()
        assertEquals(2, accelLines.size) // header + the one sample from after the cancel
    }
}
