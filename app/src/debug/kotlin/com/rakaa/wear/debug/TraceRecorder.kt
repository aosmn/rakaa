package com.rakaa.wear.debug

import android.content.Context
import android.os.SystemClock
import com.rakaa.wear.detection.AccelSample
import com.rakaa.wear.detection.GyroSample
import com.rakaa.wear.detection.PressureSample
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

data class TraceFiles(
    val accelCsv: File,
    val metadataCsv: File,
    val sampleCount: Int,
    /** m7-14: null when the watch has no barometer, or it sent nothing. */
    val pressureCsv: File? = null,
    /** m7-14: null when the watch has no gyroscope, or it sent nothing. */
    val gyroCsv: File? = null,
)

/**
 * Accumulates one recording session's accelerometer data in memory and writes it
 * to CSV on [stopRecording]. Sajda labels are no longer captured live — tapping a
 * button during actual prayer contradicts the app's own zero-interaction
 * principle, so labeling moved to an offline step performed after the fact from
 * the accel signal plus [TraceMetadata.prayerType] (see m1-02's story notes).
 *
 * Singleton and shared between [TraceRecordingService] (which owns the sensor
 * subscription so recording survives the Activity backgrounding or being frozen —
 * see the service's own doc comment for why that's necessary) and
 * [TraceRecorderViewModel] (which reads [sampleCount]/[isRecording] reactively).
 *
 * [isRecording] and the in-progress [TraceMetadata] are deliberately owned *here*,
 * not by the ViewModel: on a real watch the Activity can get backgrounded and
 * recreated mid-recording (confirmed on-device — the service keeps collecting
 * samples, but a freshly created ViewModel would otherwise have no way to know a
 * recording was already in progress, and would show the idle "Start recording"
 * screen again). Since this class survives that recreation (it's a Hilt singleton,
 * not Activity/ViewModel-scoped), a new ViewModel can always ask it "is a
 * recording already running, and with what metadata" instead of assuming not.
 */
@Singleton
class TraceRecorder
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val accelSamples = mutableListOf<AccelSample>()

        // m7-14: the barometer (height) and gyroscope (rotation) during the same recording.
        private val pressureSamples = mutableListOf<PressureSample>()
        private val gyroSamples = mutableListOf<GyroSample>()
        private var currentMetadata: TraceMetadata? = null

        // m7-12: wall-clock and elapsed-realtime time read together at the start, so the
        // accel timestamps (elapsed-realtime nanos) map onto the wall clock the phone's
        // spell log uses.
        private var wallAnchorMillis = 0L
        private var elapsedAnchorNanos = 0L

        private val _sampleCount = MutableStateFlow(0)
        val sampleCount: StateFlow<Int> = _sampleCount.asStateFlow()

        private val _isRecording = MutableStateFlow(false)
        val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

        @Synchronized
        fun startRecording(metadata: TraceMetadata) {
            accelSamples.clear()
            pressureSamples.clear()
            gyroSamples.clear()
            currentMetadata = metadata
            wallAnchorMillis = System.currentTimeMillis()
            elapsedAnchorNanos = SystemClock.elapsedRealtimeNanos()
            _sampleCount.value = 0
            _isRecording.value = true
        }

        @Synchronized
        fun addSample(sample: AccelSample) {
            accelSamples += sample
            _sampleCount.value = accelSamples.size
        }

        @Synchronized
        fun addPressure(sample: PressureSample) {
            pressureSamples += sample
        }

        @Synchronized
        fun addGyro(sample: GyroSample) {
            gyroSamples += sample
        }

        /** Discards the in-progress recording without writing any files — for false starts/mistakes. */
        @Synchronized
        fun cancelRecording() {
            accelSamples.clear()
            pressureSamples.clear()
            gyroSamples.clear()
            currentMetadata = null
            _sampleCount.value = 0
            _isRecording.value = false
        }

        @Synchronized
        fun stopRecording(): TraceFiles {
            val metadata = requireNotNull(currentMetadata) { "stopRecording() called with no recording in progress" }
            _isRecording.value = false

            val dir = File(context.getExternalFilesDir(null), TRACES_DIR_NAME).apply { mkdirs() }
            val traceId = freeTraceId(dir)

            val accelCsv = File(dir, "${traceId}_accel.csv")
            accelCsv.bufferedWriter().use { writer ->
                writer.appendLine("timestampNanos,x,y,z")
                accelSamples.forEach { writer.appendLine("${it.timestampNanos},${it.x},${it.y},${it.z}") }
            }

            val pressureCsv =
                pressureSamples.takeIf { it.isNotEmpty() }?.let { samples ->
                    File(dir, "${traceId}_pressure.csv").also { file ->
                        file.bufferedWriter().use { writer ->
                            writer.appendLine("timestampNanos,hPa")
                            samples.forEach { writer.appendLine("${it.timestampNanos},${it.hPa}") }
                        }
                    }
                }
            val gyroCsv =
                gyroSamples.takeIf { it.isNotEmpty() }?.let { samples ->
                    File(dir, "${traceId}_gyro.csv").also { file ->
                        file.bufferedWriter().use { writer ->
                            writer.appendLine("timestampNanos,x,y,z")
                            samples.forEach { writer.appendLine("${it.timestampNanos},${it.x},${it.y},${it.z}") }
                        }
                    }
                }
            val sensors =
                listOfNotNull("accel", "gyro".takeIf { gyroCsv != null }, "pressure".takeIf { pressureCsv != null })

            val metadataCsv = File(dir, "${traceId}_metadata.csv")
            metadataCsv.bufferedWriter().use { writer ->
                writer.appendLine("key,value")
                writer.appendLine("wrist,${metadata.wrist}")
                writer.appendLine("strapFit,${metadata.strapFit}")
                writer.appendLine("prayerType,${metadata.prayerType}")
                writer.appendLine("expectedRakaat,${metadata.prayerType.expectedRakaat ?: "unspecified"}")
                writer.appendLine("wallClockAnchorMs,$wallAnchorMillis")
                writer.appendLine("elapsedAnchorNanos,$elapsedAnchorNanos")
                writer.appendLine("sensors,${sensors.joinToString("+")}")
            }

            return TraceFiles(
                accelCsv = accelCsv,
                metadataCsv = metadataCsv,
                sampleCount = accelSamples.size,
                pressureCsv = pressureCsv,
                gyroCsv = gyroCsv,
            )
        }

        /** The stop time as an id, a millisecond later while that one's taken, so a quick redo never overwrites. */
        private fun freeTraceId(dir: File): String {
            val format = SimpleDateFormat(TRACE_ID_PATTERN, Locale.US)
            var millis = System.currentTimeMillis()
            while (File(dir, "${format.format(Date(millis))}_accel.csv").exists()) millis++
            return format.format(Date(millis))
        }

        companion object {
            private const val TRACES_DIR_NAME = "traces"

            // Includes milliseconds: two recordings saved within the same second
            // (e.g. a false start immediately redone) would otherwise collide and
            // silently overwrite each other's files.
            private const val TRACE_ID_PATTERN = "yyyyMMdd_HHmmss_SSS"
        }
    }
