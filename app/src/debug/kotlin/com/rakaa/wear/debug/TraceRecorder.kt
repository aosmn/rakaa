package com.rakaa.wear.debug

import android.content.Context
import android.os.SystemClock
import com.rakaa.wear.detection.AccelSample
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

        fun startRecording(metadata: TraceMetadata) {
            accelSamples.clear()
            currentMetadata = metadata
            wallAnchorMillis = System.currentTimeMillis()
            elapsedAnchorNanos = SystemClock.elapsedRealtimeNanos()
            _sampleCount.value = 0
            _isRecording.value = true
        }

        fun addSample(sample: AccelSample) {
            accelSamples += sample
            _sampleCount.value = accelSamples.size
        }

        /** Discards the in-progress recording without writing any files — for false starts/mistakes. */
        fun cancelRecording() {
            accelSamples.clear()
            currentMetadata = null
            _sampleCount.value = 0
            _isRecording.value = false
        }

        fun stopRecording(): TraceFiles {
            val metadata = requireNotNull(currentMetadata) { "stopRecording() called with no recording in progress" }
            _isRecording.value = false

            val traceId = SimpleDateFormat(TRACE_ID_PATTERN, Locale.US).format(Date())
            val dir = File(context.getExternalFilesDir(null), TRACES_DIR_NAME).apply { mkdirs() }

            val accelCsv = File(dir, "${traceId}_accel.csv")
            accelCsv.bufferedWriter().use { writer ->
                writer.appendLine("timestampNanos,x,y,z")
                accelSamples.forEach { writer.appendLine("${it.timestampNanos},${it.x},${it.y},${it.z}") }
            }

            val metadataCsv = File(dir, "${traceId}_metadata.csv")
            metadataCsv.bufferedWriter().use { writer ->
                writer.appendLine("key,value")
                writer.appendLine("wrist,${metadata.wrist}")
                writer.appendLine("strapFit,${metadata.strapFit}")
                writer.appendLine("prayerType,${metadata.prayerType}")
                writer.appendLine("expectedRakaat,${metadata.prayerType.expectedRakaat ?: "unspecified"}")
                writer.appendLine("wallClockAnchorMs,$wallAnchorMillis")
                writer.appendLine("elapsedAnchorNanos,$elapsedAnchorNanos")
            }

            return TraceFiles(
                accelCsv = accelCsv,
                metadataCsv = metadataCsv,
                sampleCount = accelSamples.size,
            )
        }

        companion object {
            private const val TRACES_DIR_NAME = "traces"

            // Includes milliseconds: two recordings saved within the same second
            // (e.g. a false start immediately redone) would otherwise collide and
            // silently overwrite each other's files.
            private const val TRACE_ID_PATTERN = "yyyyMMdd_HHmmss_SSS"
        }
    }
