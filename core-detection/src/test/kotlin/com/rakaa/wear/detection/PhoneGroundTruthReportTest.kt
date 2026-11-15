package com.rakaa.wear.detection

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * m7-12's report: for every committed trace that has a phone spell log
 * (`<traceId>_phone_spells.csv`), where the watch pipeline agrees and
 * disagrees with the phone, under both the golden profile and the user's
 * wizard profile. Diagnostic, not a gate: it prints and doesn't assert
 * accuracy (the phone can be wrong too). Read the output with
 * `./gradlew :core-detection:test --tests '*PhoneGroundTruthReportTest*' -i`.
 */
class PhoneGroundTruthReportTest {
    @Test
    fun `report every trace recorded with the phone`() =
        runTest {
            val traces = tracesWithPhoneSpells()
            if (traces.isEmpty()) println("m7-12: no trace has a phone spell log yet")
            traces.forEach { traceId ->
                val log = checkNotNull(loadPhoneSpells(traceId))
                val anchor = loadTraceAnchor(traceId)
                assertNotNull("$traceId has a phone log but no wall-clock anchor (recorded before m7-12?)", anchor)
                val samples = loadTrace("${traceId}_accel.csv")
                val prayerType = loadTracePrayerType("${traceId}_metadata.csv")
                val fixes = loadPhoneFixes(traceId)
                val phone = log.sujoodOn(checkNotNull(anchor), fixes)
                val stopped = log.stoppedOn(anchor)
                PROFILES.forEach { (name, profile) ->
                    val sajdas =
                        runTimedPipeline(samples, prayerType, profile())
                            .filter { it.event is PrayerEvent.SajdaDetected }
                            .map { it.atNanos }
                    println("m7-12 $traceId (${log.prayer}, ${log.rakaat} rakaat), $name profile:")
                    if (fixes.isNotEmpty()) {
                        println(
                            "  (phone counts $fixes marked not sujood in ${traceId}_phone_fixes.csv)",
                        )
                    }
                    print(
                        compareWithPhone(
                            phone,
                            sajdas,
                            phoneStoppedAtNanos = stopped,
                        ).report(samples.first().timestampNanos),
                    )
                }
                if (loadGyro(traceId).isNotEmpty()) {
                    // m7-15: the same trace with the gyro move signature feeding the state machine.
                    println(
                        "m7-12 $traceId (${log.prayer}, ${log.rakaat} rakaat), wizard profile + gyro move signature:",
                    )
                    val wizard = loadWizardProfile("wizard_20260822.csv")
                    print(scoreAgainstPhone(traceId, wizard, withGyro = true).report(samples.first().timestampNanos))
                }
            }
        }

    private companion object {
        val PROFILES: List<Pair<String, suspend () -> CalibrationProfile>> =
            listOf(
                "golden" to { buildGoldenCalibrationProfile() },
                "wizard 2026-08-22" to { loadWizardProfile("wizard_20260822.csv") },
            )
    }
}
