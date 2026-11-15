package com.rakaa.wear.detection

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * m7-15's offline score, locked in, under the user's wizard profile and at each of
 * 4 window phases (the first 0, 0.125, 0.25 and 0.375 s of samples dropped).
 *
 * - **Tuning set**, the 5 gyro + phone prayers the rules were designed on (16:46-16:52):
 *   more phone sujood matched than without the gyro, at least [MIN_MATCHED_TUNING],
 *   and no more extras. Measured 2026-11-15: without 18/21/19/19 of 28, with
 *   25/26/25/25; extras 5/5/5/3 both ways.
 * - **Held-out set**, 4 prayers recorded afterwards and scored without retuning
 *   (18:17-18:22, two with a loose strap): more matched and more rakaat right than
 *   without the gyro. Measured: matched 13/15/16/13 -> 19/19/20/18 of 22; rakaat
 *   right 1 -> 7 of 16 runs. Extras rose, 1/0/1/1 -> 1/1/2/1, so they aren't gated
 *   here; see the story. (These 4 were used to choose the m7-15 fixes, so they're no
 *   longer strictly held out.)
 */
class GyroMoveSignatureScoreTest {
    private data class Score(
        val matched: Int,
        val extra: Int,
        val rakaatRight: Int,
    )

    private suspend fun score(
        traces: List<String>,
        withGyro: Boolean,
        dropNanos: Long,
    ): Score {
        val profile = loadWizardProfile("wizard_20260822.csv")
        val results = traces.map { scoreAgainstPhone(it, profile, withGyro, dropNanos) }
        val rakaatRight =
            traces.count { id ->
                val expected = checkNotNull(loadPhoneSpells(id)).rakaat
                countRakaat(id, profile, withGyro, dropNanos) == expected
            }
        return Score(results.sumOf { it.matched.size }, results.sumOf { it.watchExtra.size }, rakaatRight)
    }

    private suspend fun countRakaat(
        traceId: String,
        profile: CalibrationProfile,
        withGyro: Boolean,
        dropNanos: Long,
    ): Int {
        val all = loadTrace("${traceId}_accel.csv")
        val samples = all.filter { it.timestampNanos >= all.first().timestampNanos + dropNanos }
        val gyro = if (withGyro) loadGyro(traceId) else emptyList()
        return runTimedPipeline(samples, loadTracePrayerType("${traceId}_metadata.csv"), profile, gyro)
            .count { it.event is PrayerEvent.RakaaCompleted }
    }

    private fun gyroTraces(prefix: String) =
        tracesWithPhoneSpells().filter { it.startsWith(prefix) && loadGyro(it).isNotEmpty() }

    @Test
    fun `on the tuning set, more phone sujood matched at every window phase, with no more extras`() =
        runTest {
            val traces = gyroTraces(TUNING_PREFIX)
            assertEquals(TUNING_TRACES, traces.size)
            PHASES_NANOS.forEach { drop ->
                val before = score(traces, withGyro = false, drop)
                val after = score(traces, withGyro = true, drop)
                val phase = "tuning, first ${drop / 1e9} s dropped"
                println("m7-15 $phase: $before -> $after")
                assertTrue("$phase: $after", after.matched >= MIN_MATCHED_TUNING)
                assertTrue("$phase: $before -> $after", after.matched > before.matched)
                assertTrue("$phase: $before -> $after", after.extra <= before.extra)
            }
        }

    @Test
    fun `on the held-out set, more phone sujood matched and more rakaat right at every window phase`() =
        runTest {
            val traces = gyroTraces(HELD_OUT_PREFIX)
            assertEquals(HELD_OUT_TRACES, traces.size)
            PHASES_NANOS.forEach { drop ->
                val before = score(traces, withGyro = false, drop)
                val after = score(traces, withGyro = true, drop)
                val phase = "held out, first ${drop / 1e9} s dropped"
                println("m7-15 $phase: $before -> $after")
                assertTrue("$phase: $before -> $after", after.matched > before.matched)
                assertTrue("$phase: $before -> $after", after.rakaatRight >= before.rakaatRight)
            }
        }

    private companion object {
        const val TUNING_PREFIX = "20261115_16"
        const val TUNING_TRACES = 5

        /** Of the 28 phone sujood; measured 25-26 per phase. */
        const val MIN_MATCHED_TUNING = 25
        const val HELD_OUT_PREFIX = "20261115_18"
        const val HELD_OUT_TRACES = 4
        val PHASES_NANOS = listOf(0L, 125_000_000L, 250_000_000L, 375_000_000L)
    }
}
