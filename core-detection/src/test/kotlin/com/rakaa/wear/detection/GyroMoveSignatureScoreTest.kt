package com.rakaa.wear.detection

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * m7-15's offline score, locked in: on the 5 prayers recorded with the gyroscope
 * and the phone (m7-14), under the user's wizard profile, the move-signature rules
 * must match more phone sujood than the pipeline without them, with no more extra
 * sajdas, at each of 4 window phases (the first 0, 0.125, 0.25 and 0.375 s dropped).
 *
 * Measured 2026-11-15: without gyro 18/20/19/19 of 28 matched, 5/5/5/3 extra;
 * with it 25/26/25/25, 5/5/5/3 extra.
 */
class GyroMoveSignatureScoreTest {
    @Test
    fun `the move signature matches more phone sujood at every window phase, with no more extras`() =
        runTest {
            val traces = tracesWithPhoneSpells().filter { loadGyro(it).isNotEmpty() }
            assertEquals("the m7-14 gyro + phone traces", GYRO_TRACES, traces.size)
            val profile = loadWizardProfile("wizard_20260822.csv")
            PHASES_NANOS.forEach { drop ->
                val before = traces.map { scoreAgainstPhone(it, profile, withGyro = false, dropNanos = drop) }
                val after = traces.map { scoreAgainstPhone(it, profile, withGyro = true, dropNanos = drop) }
                val matchedBefore = before.sumOf { it.matched.size }
                val matchedAfter = after.sumOf { it.matched.size }
                val extraBefore = before.sumOf { it.watchExtra.size }
                val extraAfter = after.sumOf { it.watchExtra.size }
                val phase = "dropping the first ${drop / 1e9} s"
                println("m7-15 $phase: matched $matchedBefore -> $matchedAfter, extra $extraBefore -> $extraAfter")
                assertTrue("$phase: matched $matchedAfter, want >= $MIN_MATCHED", matchedAfter >= MIN_MATCHED)
                assertTrue("$phase: matched $matchedAfter vs $matchedBefore", matchedAfter > matchedBefore)
                assertTrue("$phase: extra $extraAfter vs $extraBefore", extraAfter <= extraBefore)
            }
        }

    private companion object {
        const val GYRO_TRACES = 5

        /** Of the 28 phone sujood; measured 25-26 per phase. */
        const val MIN_MATCHED = 25
        val PHASES_NANOS = listOf(0L, 125_000_000L, 250_000_000L, 375_000_000L)
    }
}
