package com.rakaa.wear.detection.light

import com.rakaa.wear.detection.light.SpellLog.LoggedSpell
import org.junit.Assert.assertEquals
import org.junit.Test

class SpellLogCsvTest {
    private val log =
        SpellLog(
            prayer = CounterPrayer.Maghrib,
            rakaat = 3,
            config = LightDetectionConfig(sensitivityPercent = 35, minSujoodMillis = 900, learnFirstRakaa = true),
            roomLux = 120.5,
            startedAtWallMillis = 1_763_200_000_000,
            ending = SpellLog.Ending.Complete,
            spells =
                listOf(
                    LoggedSpell(1_763_200_010_000, 1_763_200_012_000, 0.04, count = 1),
                    LoggedSpell(1_763_200_013_000, 1_763_200_013_300, 0.2, reason = RejectReason.TooShort),
                    LoggedSpell(1_763_200_014_000, 1_763_200_016_100, 0.05, count = 2),
                ),
        )

    @Test
    fun `a log survives writing and reading back`() {
        assertEquals(log, SpellLogCsv.parse(SpellLogCsv.write(log)))
    }

    @Test
    fun `the written form is readable as plain CSV`() {
        val lines = SpellLogCsv.write(log).lines()
        assertEquals("key,value", lines.first())
        assertEquals("prayer,Maghrib", lines[1])
        val spells = lines.dropWhile { it.isNotEmpty() }.drop(1)
        assertEquals("kind,startWallMs,endWallMs,darkestShare,detail", spells[0])
        assertEquals("sujood,1763200010000,1763200012000,0.04,1", spells[1])
        assertEquals("rejected,1763200013000,1763200013300,0.2,TooShort", spells[2])
    }

    @Test
    fun `only counted spells are sujood`() {
        assertEquals(listOf(1, 2), log.counted.map { it.count })
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a spell can't be both counted and rejected`() {
        LoggedSpell(0, 1, 0.1, count = 1, reason = RejectReason.TooShort)
    }
}
