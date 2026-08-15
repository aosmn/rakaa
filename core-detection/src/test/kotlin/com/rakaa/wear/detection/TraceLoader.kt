package com.rakaa.wear.detection

/** Loads a committed real trace (`core-detection/src/test/resources/traces/`) for real-data sanity checks. */
fun loadTrace(fileName: String): List<AccelSample> {
    val resource = requireNotNull(object {}.javaClass.classLoader.getResourceAsStream("traces/$fileName"))
    return resource.bufferedReader().readLines().drop(1).map { line ->
        val columns = line.split(",")
        AccelSample(columns[0].toLong(), columns[1].toFloat(), columns[2].toFloat(), columns[3].toFloat())
    }
}
