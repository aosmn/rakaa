package com.rakaa.wear.detection

import com.rakaa.wear.detection.light.CounterPrayer
import com.rakaa.wear.detection.light.LightDetectionConfig
import com.rakaa.wear.detection.light.SpellLog
import com.rakaa.wear.detection.light.SpellLog.LoggedSpell
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** m7-12's comparison tooling, on synthetic data and on a real golden trace. */
class GroundTruthTest {
    private val anchor = TraceAnchor(wallClockAnchorMillis = 1_000_000, elapsedAnchorNanos = 50_000_000_000)

    private fun sujood(
        count: Int,
        startS: Double,
        endS: Double,
    ) = PhoneSujood(count, seconds(startS), seconds(endS))

    private fun seconds(s: Double) = (s * 1_000_000_000).toLong()

    @Test
    fun `wall-clock times map onto the trace's elapsed timeline through the anchor`() {
        assertEquals(50_000_000_000, anchor.toTraceNanos(1_000_000))
        assertEquals(52_500_000_000, anchor.toTraceNanos(1_002_500))
        assertEquals(49_000_000_000, anchor.toTraceNanos(999_000))
    }

    @Test
    fun `a spell log's counted sujood land on the trace timeline, rejected spells don't`() {
        val log =
            SpellLog(
                CounterPrayer.Fajr,
                2,
                LightDetectionConfig(),
                100.0,
                1_000_000,
                SpellLog.Ending.Complete,
                listOf(
                    LoggedSpell(1_010_000, 1_012_000, 0.05, count = 1),
                    LoggedSpell(
                        1_013_000,
                        1_013_300,
                        0.3,
                        reason = com.rakaa.wear.detection.light.RejectReason.TooShort,
                    ),
                ),
            )
        assertEquals(listOf(PhoneSujood(1, 60_000_000_000, 62_000_000_000)), log.sujoodOn(anchor))
    }

    @Test
    fun `each phone sujood takes the watch sajda that landed during it`() {
        val phone = listOf(sujood(1, 10.0, 12.0), sujood(2, 14.0, 16.0))
        val result = compareWithPhone(phone, listOf(seconds(11.0), seconds(15.2)))
        assertEquals(listOf(seconds(11.0), seconds(15.2)), result.matched.map { it.second })
        assertTrue(result.watchMissed.isEmpty())
        assertTrue(result.watchExtra.isEmpty())
    }

    @Test
    fun `a merged pair shows as one phone sujood the watch missed`() {
        // m7-10's failure: two real sujood, but the watch confirmed only one of them.
        val phone = listOf(sujood(1, 10.0, 12.0), sujood(2, 13.5, 15.5))
        val result = compareWithPhone(phone, listOf(seconds(11.0)))
        assertEquals(listOf(phone[1]), result.watchMissed)
    }

    @Test
    fun `a watch sajda with no phone sujood near it is an extra`() {
        val phone = listOf(sujood(1, 10.0, 12.0))
        val result = compareWithPhone(phone, listOf(seconds(11.0), seconds(40.0)))
        assertEquals(listOf(seconds(40.0)), result.watchExtra)
    }

    @Test
    fun `each phone sujood takes the watch sajda nearest its start, not the first in range`() {
        // From a real Fajr (20261115_151412_679): a second watch sajda inside sujood 3
        // mustn't be claimed by sujood 4 when one lands on sujood 4 itself.
        val phone = listOf(sujood(3, 62.4, 64.9), sujood(4, 67.3, 70.3))
        val result = compareWithPhone(phone, listOf(seconds(60.5), seconds(64.5), seconds(70.0)))
        assertEquals(listOf(seconds(60.5), seconds(70.0)), result.matched.map { it.second })
        assertEquals(listOf(seconds(64.5)), result.watchExtra)
    }

    @Test
    fun `watch sajdas after the phone stopped watching are unknown, not extra`() {
        val phone = listOf(sujood(7, 114.0, 117.4), sujood(8, 138.6, 141.3))
        val result =
            compareWithPhone(
                phone,
                listOf(seconds(117.0), seconds(138.0), seconds(143.5)),
                phoneStoppedAtNanos = seconds(141.3),
            )
        assertEquals(2, result.matched.size)
        assertTrue(result.watchExtra.isEmpty())
        assertEquals(listOf(seconds(143.5)), result.afterPhoneStopped)
    }

    @Test
    fun `a human fix drops a phone count that wasn't a sujood`() {
        assertEquals(setOf(5), loadPhoneFixes("20261115_151714_148"))
        val log = checkNotNull(loadPhoneSpells("20261115_151714_148"))
        val anchor = checkNotNull(loadTraceAnchor("20261115_151714_148"))
        assertEquals(listOf(1, 2, 3, 4, 6, 7, 8), log.sujoodOn(anchor, setOf(5)).map { it.count })
        assertEquals(emptySet<Int>(), loadPhoneFixes("20261115_152216_853"))
    }

    @Test
    fun `a watch sajda can't count for two phone sujood`() {
        val phone = listOf(sujood(1, 10.0, 12.0), sujood(2, 12.5, 14.0))
        val result = compareWithPhone(phone, listOf(seconds(12.2)))
        assertEquals(1, result.matched.size)
        assertEquals(1, result.watchMissed.size)
    }

    @Test
    fun `the wizard profile fixture loads as the user's calibration`() {
        val profile = loadWizardProfile("wizard_20260822.csv")
        assertEquals(0.5328371768677236, profile.sujoodCentroid.x, 0.0)
        assertEquals(null, profile.leanCentroid)
    }

    @Test
    fun `traces recorded before m7-14 have no barometer or gyroscope readings`() {
        assertTrue(loadPressure("20261115_152216_853").isEmpty())
        assertTrue(loadGyro("20261115_152216_853").isEmpty())
    }

    @Test
    fun `traces from before m7-12 have no anchor, and none has a phone log yet`() {
        assertEquals(null, loadTraceAnchor("20260815_172442_977"))
        assertEquals(null, loadPhoneSpells("20260815_172442_977"))
    }

    /**
     * End-to-end plumbing on a real golden trace: phone sujood placed around the
     * watch's own sajdas (so they should all match) go through the wall clock and
     * back. Checks event timing and alignment, not the watch's accuracy.
     */
    @Test
    fun `on a real trace, timed events and the anchor line up end to end`() =
        runTest {
            val traceId = "20260815_172442_977" // Dhuhr: 8 sajdas
            val samples = loadTrace("${traceId}_accel.csv")
            val events =
                runTimedPipeline(
                    samples,
                    loadTracePrayerType("${traceId}_metadata.csv"),
                    buildGoldenCalibrationProfile(),
                )
            val sajdas = events.filter { it.event is PrayerEvent.SajdaDetected }.map { it.atNanos }
            assertEquals(8, sajdas.size)
            assertEquals(sajdas, sajdas.sorted())
            assertTrue(sajdas.all { it in samples.first().timestampNanos..samples.last().timestampNanos })

            // A phone log that saw each sujood from 1 s before to 0.5 s after the watch confirmed it.
            val traceAnchor = TraceAnchor(1_763_200_000_000, samples.first().timestampNanos)
            val wall = { nanos: Long ->
                traceAnchor.wallClockAnchorMillis +
                    (nanos - traceAnchor.elapsedAnchorNanos) / 1_000_000
            }
            val log =
                SpellLog(
                    CounterPrayer.Dhuhr,
                    4,
                    LightDetectionConfig(),
                    100.0,
                    traceAnchor.wallClockAnchorMillis,
                    SpellLog.Ending.Complete,
                    sajdas.mapIndexed { i, at -> LoggedSpell(wall(at) - 1_000, wall(at) + 500, 0.05, count = i + 1) },
                )
            val result = compareWithPhone(log.sujoodOn(traceAnchor), sajdas)
            assertEquals(8, result.matched.size)
            assertTrue(result.report(samples.first().timestampNanos).contains("8 matched, 0 missed, 0 extra"))
        }
}
