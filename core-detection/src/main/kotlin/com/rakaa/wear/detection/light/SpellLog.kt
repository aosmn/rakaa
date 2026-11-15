package com.rakaa.wear.detection.light

/**
 * Every dark spell of one phone count, in wall-clock millis (m7-12): the
 * phone's record of when each sujood happened, used as ground truth for a
 * watch trace recorded during the same prayer. Written by the phone app
 * (debug builds only) and read by the comparison tool in this module's tests,
 * through [SpellLogCsv], so both sides share one format.
 */
data class SpellLog(
    val prayer: CounterPrayer,
    val rakaat: Int,
    val config: LightDetectionConfig,
    val roomLux: Double,
    val startedAtWallMillis: Long,
    val ending: Ending,
    val spells: List<LoggedSpell>,
) {
    enum class Ending { Complete, Ended }

    /** A spell the phone counted as sujood ([count] set) or rejected ([reason] set). */
    data class LoggedSpell(
        val startWallMillis: Long,
        val endWallMillis: Long,
        val darkestShare: Double,
        val count: Int? = null,
        val reason: RejectReason? = null,
    ) {
        init {
            require((count == null) != (reason == null)) { "a spell is either counted or rejected" }
        }

        val counted: Boolean get() = count != null
    }

    val counted: List<LoggedSpell> get() = spells.filter { it.counted }
}

/**
 * The spell log as CSV: a `key,value` block, a blank line, then one row per
 * spell (`kind,startWallMs,endWallMs,darkestShare,detail`, where kind is
 * `sujood` with the count as detail, or `rejected` with the reason).
 */
object SpellLogCsv {
    private const val SPELLS_HEADER = "kind,startWallMs,endWallMs,darkestShare,detail"
    private const val COUNTED = "sujood"
    private const val REJECTED = "rejected"
    private const val SHARE = 3
    private const val DETAIL = 4

    fun write(log: SpellLog): String =
        buildString {
            appendLine("key,value")
            appendLine("prayer,${log.prayer}")
            appendLine("rakaat,${log.rakaat}")
            appendLine("sensitivityPercent,${log.config.sensitivityPercent}")
            appendLine("minSujoodMillis,${log.config.minSujoodMillis}")
            appendLine("learnFirstRakaa,${log.config.learnFirstRakaa}")
            appendLine("roomLux,${log.roomLux}")
            appendLine("startedAtWallMs,${log.startedAtWallMillis}")
            appendLine("ending,${log.ending}")
            appendLine()
            appendLine(SPELLS_HEADER)
            log.spells.forEach { s ->
                val kind = if (s.counted) COUNTED else REJECTED
                val detail = s.count?.toString() ?: s.reason
                appendLine("$kind,${s.startWallMillis},${s.endWallMillis},${s.darkestShare},$detail")
            }
        }

    fun parse(text: String): SpellLog {
        val lines = text.lines()
        val split = lines.indexOf("")
        require(split > 0) { "no blank line between the metadata and the spells" }
        val meta =
            lines
                .subList(1, split)
                .associate { line -> line.substringBefore(',') to line.substringAfter(',') }

        fun value(key: String) = requireNotNull(meta[key]) { "missing $key" }
        val spellLines = lines.drop(split + 1)
        require(spellLines.firstOrNull() == SPELLS_HEADER) { "missing spells header" }
        return SpellLog(
            prayer = CounterPrayer.valueOf(value("prayer")),
            rakaat = value("rakaat").toInt(),
            config =
                LightDetectionConfig(
                    sensitivityPercent = value("sensitivityPercent").toInt(),
                    minSujoodMillis = value("minSujoodMillis").toLong(),
                    learnFirstRakaa = value("learnFirstRakaa").toBoolean(),
                ),
            roomLux = value("roomLux").toDouble(),
            startedAtWallMillis = value("startedAtWallMs").toLong(),
            ending = SpellLog.Ending.valueOf(value("ending")),
            spells = spellLines.drop(1).filter { it.isNotBlank() }.map(::parseSpell),
        )
    }

    private fun parseSpell(line: String): SpellLog.LoggedSpell {
        val column = line.split(",")
        val kind = column[0]
        val detail = column[DETAIL]
        return SpellLog.LoggedSpell(
            startWallMillis = column[1].toLong(),
            endWallMillis = column[2].toLong(),
            darkestShare = column[SHARE].toDouble(),
            count = if (kind == COUNTED) detail.toInt() else null,
            reason = if (kind == REJECTED) RejectReason.valueOf(detail) else null,
        )
    }
}
