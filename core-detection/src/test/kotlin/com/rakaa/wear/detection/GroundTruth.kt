package com.rakaa.wear.detection

import com.rakaa.wear.detection.light.SpellLog
import com.rakaa.wear.detection.light.SpellLogCsv
import kotlinx.coroutines.flow.asFlow

/*
 * m7-12: the phone's light-sensor spell log as ground truth for a watch trace
 * recorded during the same prayer. Test-side tooling only, not shipped.
 */

private const val NANOS_PER_MILLI = 1_000_000L
private const val NANOS_PER_SECOND = 1_000_000_000.0

/** Maps wall-clock millis onto a trace's elapsed-realtime nanos, from the anchor TraceRecorder saves at the start. */
data class TraceAnchor(
    val wallClockAnchorMillis: Long,
    val elapsedAnchorNanos: Long,
) {
    fun toTraceNanos(wallMillis: Long): Long =
        elapsedAnchorNanos + (wallMillis - wallClockAnchorMillis) * NANOS_PER_MILLI
}

/** A pipeline event and the start of the window it was emitted on. */
data class TimedEvent(
    val atNanos: Long,
    val event: PrayerEvent,
)

/** A phone sujood on the trace's timeline. */
data class PhoneSujood(
    val count: Int,
    val startNanos: Long,
    val endNanos: Long,
)

/**
 * Where the watch agrees with the phone: each phone sujood matched to the
 * watch sajda that landed during it ([matched]), phone sujood with no watch
 * sajda ([watchMissed]), and watch sajdas no phone sujood explains ([watchExtra]).
 */
data class GroundTruthComparison(
    val matched: List<Pair<PhoneSujood, Long>>,
    val watchMissed: List<PhoneSujood>,
    val watchExtra: List<Long>,
    /** Watch sajdas after the phone stopped watching (it stops at the prayer's last sujood): unknown, not extra. */
    val afterPhoneStopped: List<Long> = emptyList(),
) {
    /** Watch sajda time minus phone sujood start, for matched pairs: a sanity check on clock alignment. */
    val medianLagSeconds: Double?
        get() =
            matched
                .map { (sujood, at) -> (at - sujood.startNanos) / NANOS_PER_SECOND }
                .sorted()
                .let { lags -> if (lags.isEmpty()) null else lags[lags.size / 2] }
}

/**
 * Matches in time order: each phone sujood takes the unmatched watch sajda nearest
 * its start, from [earlyNanos] before it to [lateNanos] after the light returned.
 * Nearest, not first: with a wide early window, a sajda the watch fired late in one
 * sujood would otherwise be claimed by the next one. The
 * watch's sujood starts when the hands reach the ground, before the forehead
 * shades the phone; it confirms partway into the hold; and the two wall clocks
 * can differ by a fraction of a second.
 */
fun compareWithPhone(
    phone: List<PhoneSujood>,
    watchSajdaNanos: List<Long>,
    earlyNanos: Long = DEFAULT_EARLY_NANOS,
    lateNanos: Long = DEFAULT_LATE_NANOS,
    phoneStoppedAtNanos: Long? = null,
): GroundTruthComparison {
    val stop = phoneStoppedAtNanos?.plus(lateNanos)
    val (observed, unobserved) = watchSajdaNanos.sorted().partition { stop == null || it <= stop }
    val unmatched = observed.toMutableList()
    val matched = mutableListOf<Pair<PhoneSujood, Long>>()
    val missed = mutableListOf<PhoneSujood>()
    for (sujood in phone.sortedBy { it.startNanos }) {
        val hit =
            unmatched
                .filter { it in (sujood.startNanos - earlyNanos)..(sujood.endNanos + lateNanos) }
                .minByOrNull { kotlin.math.abs(it - sujood.startNanos) }
        if (hit == null) {
            missed += sujood
        } else {
            unmatched -= hit
            matched += sujood to hit
        }
    }
    return GroundTruthComparison(matched, missed, unmatched, unobserved)
}

// The watch can confirm well before the phone darkens: the hands reach the ground before the
// forehead. Measured on the first combined prayers (2026-11-15): sujood onset 1.5-2 s ahead.
const val DEFAULT_EARLY_NANOS = 3_000_000_000L
const val DEFAULT_LATE_NANOS = 2_000_000_000L

/**
 * The phone's counted sujood, placed on a trace's timeline, minus any counts a
 * human found weren't sujood ([notSujood], from `<traceId>_phone_fixes.csv`).
 */
fun SpellLog.sujoodOn(
    anchor: TraceAnchor,
    notSujood: Set<Int> = emptySet(),
): List<PhoneSujood> =
    counted
        .filter { it.count !in notSujood }
        .map {
            PhoneSujood(
                checkNotNull(it.count),
                anchor.toTraceNanos(it.startWallMillis),
                anchor.toTraceNanos(it.endWallMillis),
            )
        }

/** When the phone stopped watching: the end of its last counted spell, on the trace's timeline. */
fun SpellLog.stoppedOn(anchor: TraceAnchor): Long? = counted.maxOfOrNull { anchor.toTraceNanos(it.endWallMillis) }

/** Runs the real [DetectionPipeline] over [samples], stamping each event with its window's start. */
suspend fun runTimedPipeline(
    samples: List<AccelSample>,
    prayerType: PrayerType,
    profile: CalibrationProfile,
    gyro: List<GyroSample> = emptyList(),
): List<TimedEvent> {
    var windowNanos = 0L
    val pipeline =
        DetectionPipeline(
            CalibrationMatcher(profile),
            prayerType,
            onWindowClassified = { at, _ -> windowNanos = at },
        )
    // process() emits a window's events right after classifying it, so each event is
    // stamped as it arrives; stamping after collecting would give them all the last window.
    val events = mutableListOf<TimedEvent>()
    pipeline.process(samples.asFlow(), gyro).collect { events += TimedEvent(windowNanos, it) }
    return events
}

/**
 * Scores the pipeline on [traceId] against its phone log: replays the trace with the
 * first [dropNanos] of accelerometer samples removed (to shift the window phase, m7-15),
 * with or without the trace's gyroscope ([withGyro]).
 */
suspend fun scoreAgainstPhone(
    traceId: String,
    profile: CalibrationProfile,
    withGyro: Boolean,
    dropNanos: Long = 0,
): GroundTruthComparison {
    val log = checkNotNull(loadPhoneSpells(traceId)) { "$traceId has no phone log" }
    val anchor = checkNotNull(loadTraceAnchor(traceId)) { "$traceId has no wall-clock anchor" }
    val all = loadTrace("${traceId}_accel.csv")
    val samples = all.filter { it.timestampNanos >= all.first().timestampNanos + dropNanos }
    val gyro = if (withGyro) loadGyro(traceId) else emptyList()
    val sajdas =
        runTimedPipeline(samples, loadTracePrayerType("${traceId}_metadata.csv"), profile, gyro)
            .filter { it.event is PrayerEvent.SajdaDetected }
            .map { it.atNanos }
    return compareWithPhone(
        log.sujoodOn(anchor, loadPhoneFixes(traceId)),
        sajdas,
        phoneStoppedAtNanos = log.stoppedOn(anchor),
    )
}

/** A plain-text report: one line per phone sujood, then the watch's extras, times in seconds from the trace start. */
fun GroundTruthComparison.report(traceStartNanos: Long): String =
    buildString {
        fun s(nanos: Long) = "%.1f".format((nanos - traceStartNanos) / NANOS_PER_SECOND)
        val rows = matched.map { it.first to it.second } + watchMissed.map { it to null }
        rows.sortedBy { it.first.startNanos }.forEach { (sujood, at) ->
            val watch = if (at == null) "MISSED by the watch" else "watch sajda at ${s(at)}s"
            appendLine("  phone sujood ${sujood.count}: ${s(sujood.startNanos)}s-${s(sujood.endNanos)}s  ->  $watch")
        }
        watchExtra.forEach { appendLine("  EXTRA watch sajda at ${s(it)}s (no phone sujood)") }
        afterPhoneStopped.forEach {
            appendLine(
                "  watch sajda at ${s(it)}s after the phone stopped watching (unknown)",
            )
        }
        appendLine(
            "  ${matched.size} matched, ${watchMissed.size} missed, ${watchExtra.size} extra" +
                (if (afterPhoneStopped.isEmpty()) "" else ", ${afterPhoneStopped.size} after the phone stopped") +
                (medianLagSeconds?.let { "; median watch lag %.2fs".format(it) } ?: ""),
        )
    }

/** The user's wizard calibration from the watch (`traces/profiles/`); no lean centroid, per m7-02. */
fun loadWizardProfile(name: String): CalibrationProfile {
    val centroids =
        resourceLines("traces/profiles/$name").drop(1).associate { line ->
            val column = line.split(",")
            column[0] to Orientation(column[1].toDouble(), column[2].toDouble(), column[3].toDouble())
        }
    return CalibrationProfile(
        sujoodCentroid = centroids.getValue("sujood"),
        rukuCentroid = centroids.getValue("ruku"),
        jalsaCentroid = centroids.getValue("jalsa"),
        leanCentroid = null,
        stillnessVarianceThreshold = WIZARD_STILLNESS_VARIANCE,
    )
}

private const val WIZARD_STILLNESS_VARIANCE = 0.01

/** The trace's wall-clock anchor, or null for traces recorded before m7-12. */
fun loadTraceAnchor(traceId: String): TraceAnchor? {
    val meta =
        resourceLines("traces/${traceId}_metadata.csv").drop(1).associate { line ->
            line.substringBefore(',') to line.substringAfter(',')
        }
    val wall = meta["wallClockAnchorMs"] ?: return null
    return TraceAnchor(wall.toLong(), meta.getValue("elapsedAnchorNanos").toLong())
}

/** The phone spell log recorded with a trace (`<traceId>_phone_spells.csv`), or null if there isn't one. */
fun loadPhoneSpells(traceId: String): SpellLog? =
    resource("traces/${traceId}_phone_spells.csv")?.bufferedReader()?.readText()?.let(SpellLogCsv::parse)

/**
 * Counts a human marked as not sujood in `<traceId>_phone_fixes.csv`
 * (`count,verdict,note`). The raw spell log stays exactly as the phone wrote it.
 */
fun loadPhoneFixes(traceId: String): Set<Int> =
    resource("traces/${traceId}_phone_fixes.csv")
        ?.bufferedReader()
        ?.readLines()
        ?.drop(1)
        ?.filter { it.isNotBlank() }
        ?.map { line -> line.split(",")[0].toInt() }
        ?.toSet()
        .orEmpty()

/** Trace ids with a committed phone spell log. */
fun tracesWithPhoneSpells(): List<String> {
    val dir = checkNotNull(object {}.javaClass.classLoader.getResource("traces")) { "no traces dir" }
    return java.io
        .File(dir.toURI())
        .list()
        .orEmpty()
        .filter { it.endsWith("_phone_spells.csv") }
        .map { it.removeSuffix("_phone_spells.csv") }
        .sorted()
}

private fun resource(path: String) = object {}.javaClass.classLoader.getResourceAsStream(path)

private fun resourceLines(path: String): List<String> =
    requireNotNull(resource(path)) { "missing resource $path" }.bufferedReader().readLines()
