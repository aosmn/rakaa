package com.rakaa.wear.debug

import androidx.test.core.app.ApplicationProvider
import com.rakaa.wear.detection.AccelSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class TraceRecorderTest {
    private lateinit var recorder: TraceRecorder

    @Before
    fun setUp() {
        recorder = TraceRecorder(ApplicationProvider.getApplicationContext())
    }

    @Test
    fun `writeTrace exports accel samples, labels, and metadata to matching CSV files`() {
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0.1f, y = 0.2f, z = 9.8f))
        recorder.addSample(AccelSample(timestampNanos = 2_000L, x = 0.15f, y = 0.25f, z = 9.7f))
        recorder.addLabel(timestampNanos = 1_500L)

        val files =
            recorder.writeTrace(
                TraceMetadata(wrist = Wrist.LEFT, strapFit = StrapFit.SNUG, prayerType = PrayerType.DHUHR),
            )

        assertEquals(2, files.sampleCount)
        assertEquals(1, files.labelCount)

        val accelLines = files.accelCsv.readLines()
        assertEquals("timestampNanos,x,y,z", accelLines[0])
        assertEquals("1000,0.1,0.2,9.8", accelLines[1])
        assertEquals("2000,0.15,0.25,9.7", accelLines[2])

        val labelLines = files.labelsCsv.readLines()
        assertEquals("timestampNanos,label", labelLines[0])
        assertEquals("1500,SAJDA", labelLines[1])

        val metadataLines = files.metadataCsv.readLines()
        assertTrue(metadataLines.contains("wrist,LEFT"))
        assertTrue(metadataLines.contains("strapFit,SNUG"))
        assertTrue(metadataLines.contains("prayerType,DHUHR"))
        assertTrue(metadataLines.contains("expectedRakaat,4"))
    }

    @Test
    fun `OPEN prayer type exports an unspecified expected rakaat count`() {
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0f, y = 0f, z = 0f))

        val files =
            recorder.writeTrace(TraceMetadata(wrist = Wrist.LEFT, strapFit = StrapFit.SNUG, prayerType = PrayerType.OPEN))

        val metadataLines = files.metadataCsv.readLines()
        assertTrue(metadataLines.contains("prayerType,OPEN"))
        assertTrue(metadataLines.contains("expectedRakaat,unspecified"))
    }

    @Test
    fun `reset clears accumulated samples and labels`() {
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0f, y = 0f, z = 0f))
        recorder.addLabel(timestampNanos = 1_000L)

        recorder.reset()

        assertEquals(0, recorder.sampleCount)
        assertEquals(0, recorder.labelCount)
    }

    @Test
    fun `each writeTrace call produces a distinct set of files`() {
        recorder.addSample(AccelSample(timestampNanos = 1_000L, x = 0f, y = 0f, z = 0f))
        val first = recorder.writeTrace(TraceMetadata(Wrist.LEFT, StrapFit.SNUG, PrayerType.FAJR))

        recorder.reset()
        recorder.addSample(AccelSample(timestampNanos = 2_000L, x = 0f, y = 0f, z = 0f))
        val second = recorder.writeTrace(TraceMetadata(Wrist.RIGHT, StrapFit.LOOSE, PrayerType.ASR))

        assertTrue(first.accelCsv.absolutePath != second.accelCsv.absolutePath)
    }
}
