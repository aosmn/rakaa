package com.rakaa.wear.debug

import android.content.Context
import com.rakaa.wear.detection.AccelSample
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

data class TraceFiles(
    val accelCsv: File,
    val labelsCsv: File,
    val metadataCsv: File,
    val sampleCount: Int,
    val labelCount: Int,
)

/**
 * Accumulates one recording session in memory and writes it to CSV on [writeTrace],
 * matching the trace format PLAN.md §2 expects under `core-detection/src/test/resources/traces/`
 * (one file each for accel samples, sajda labels, and session metadata). File I/O and
 * label timestamps are the only state here — the sensor subscription itself is owned
 * by the caller (TraceRecorderViewModel), so this class stays trivially unit-testable.
 */
class TraceRecorder
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private val accelSamples = mutableListOf<AccelSample>()
        private val labelTimestampsNanos = mutableListOf<Long>()

        val sampleCount: Int get() = accelSamples.size
        val labelCount: Int get() = labelTimestampsNanos.size

        fun addSample(sample: AccelSample) {
            accelSamples += sample
        }

        /** @param timestampNanos must share the accel stream's clock base (SystemClock.elapsedRealtimeNanos). */
        fun addLabel(timestampNanos: Long) {
            labelTimestampsNanos += timestampNanos
        }

        fun reset() {
            accelSamples.clear()
            labelTimestampsNanos.clear()
        }

        fun writeTrace(metadata: TraceMetadata): TraceFiles {
            val traceId = SimpleDateFormat(TRACE_ID_PATTERN, Locale.US).format(Date())
            val dir = File(context.getExternalFilesDir(null), TRACES_DIR_NAME).apply { mkdirs() }

            val accelCsv = File(dir, "${traceId}_accel.csv")
            accelCsv.bufferedWriter().use { writer ->
                writer.appendLine("timestampNanos,x,y,z")
                accelSamples.forEach { writer.appendLine("${it.timestampNanos},${it.x},${it.y},${it.z}") }
            }

            val labelsCsv = File(dir, "${traceId}_labels.csv")
            labelsCsv.bufferedWriter().use { writer ->
                writer.appendLine("timestampNanos,label")
                labelTimestampsNanos.forEach { writer.appendLine("$it,SAJDA") }
            }

            val metadataCsv = File(dir, "${traceId}_metadata.csv")
            metadataCsv.bufferedWriter().use { writer ->
                writer.appendLine("key,value")
                writer.appendLine("wrist,${metadata.wrist}")
                writer.appendLine("strapFit,${metadata.strapFit}")
                writer.appendLine("prayerType,${metadata.prayerType}")
                writer.appendLine("expectedRakaat,${metadata.prayerType.expectedRakaat ?: "unspecified"}")
            }

            return TraceFiles(
                accelCsv = accelCsv,
                labelsCsv = labelsCsv,
                metadataCsv = metadataCsv,
                sampleCount = accelSamples.size,
                labelCount = labelTimestampsNanos.size,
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
