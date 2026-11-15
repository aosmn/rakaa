package com.rakaa.wear.detection

/** Loads a committed real trace (`core-detection/src/test/resources/traces/`) for real-data sanity checks. */
fun loadTrace(fileName: String): List<AccelSample> {
    val resource = requireNotNull(object {}.javaClass.classLoader.getResourceAsStream("traces/$fileName"))
    return resource.bufferedReader().readLines().drop(1).map { line ->
        val columns = line.split(",")
        AccelSample(columns[0].toLong(), columns[1].toFloat(), columns[2].toFloat(), columns[3].toFloat())
    }
}

/**
 * Reads the `prayerType` row from a trace's committed `_metadata.csv` (`key,value` format) —
 * the single source of truth for which prayer a trace represents, so tests don't duplicate
 * that fact as a hardcoded literal that could silently drift from the committed data.
 * `expectedRakaat` isn't parsed separately since [PrayerType.expectedRakaat] already carries it.
 */
fun loadTracePrayerType(fileName: String): PrayerType {
    val resource = requireNotNull(object {}.javaClass.classLoader.getResourceAsStream("traces/$fileName"))
    val prayerTypeValue =
        resource
            .bufferedReader()
            .readLines()
            .drop(1)
            .map { line -> line.split(",") }
            .single { columns -> columns[0] == "prayerType" }[1]
    return PrayerType.valueOf(prayerTypeValue)
}

/**
 * Reads a trace's committed `_expected_events.csv` — the golden, hand-verified
 * event list a correct pipeline run must reproduce exactly (per `m2-05`'s AC1).
 * `RAKAA`/`PRAYER_COMPLETE` values are the cumulative rakaa count; `SAJDA`'s is
 * `ordinalInRakaa`; `TIMEOUT` carries no value in [PrayerEvent.InactivityTimeout].
 */
fun loadExpectedEvents(fileName: String): List<PrayerEvent> {
    val resource = requireNotNull(object {}.javaClass.classLoader.getResourceAsStream("traces/$fileName"))
    return resource.bufferedReader().readLines().drop(1).filter { it.isNotBlank() }.map { line ->
        val (type, value) = line.split(",")
        when (type) {
            "SAJDA" -> PrayerEvent.SajdaDetected(ordinalInRakaa = value.toInt())
            "RAKAA" -> PrayerEvent.RakaaCompleted(rakaaCount = value.toInt())
            "PRAYER_COMPLETE" -> PrayerEvent.PrayerCompleted(rakaaCount = value.toInt())
            "TIMEOUT" -> PrayerEvent.InactivityTimeout
            else -> error("Unknown event type '$type' in golden label file $fileName")
        }
    }
}

/** A trace's barometer readings (m7-14), or empty for traces recorded without them. */
fun loadPressure(traceId: String): List<PressureSample> =
    optionalRows("traces/${traceId}_pressure.csv").map { c -> PressureSample(c[0].toLong(), c[1].toFloat()) }

/** A trace's gyroscope readings (m7-14), or empty for traces recorded without them. */
fun loadGyro(traceId: String): List<GyroSample> =
    optionalRows("traces/${traceId}_gyro.csv").map { c ->
        GyroSample(c[0].toLong(), c[1].toFloat(), c[2].toFloat(), c[3].toFloat())
    }

private fun optionalRows(path: String): List<List<String>> =
    object {}
        .javaClass.classLoader
        .getResourceAsStream(path)
        ?.bufferedReader()
        ?.readLines()
        ?.drop(1)
        ?.filter { it.isNotBlank() }
        ?.map { it.split(",") }
        .orEmpty()
