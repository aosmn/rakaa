package com.rakaa.mobile.counter

import android.content.Context
import android.util.Log
import com.rakaa.mobile.BuildConfig
import com.rakaa.wear.detection.light.DarkSpell
import com.rakaa.wear.detection.light.LightDetectionConfig
import com.rakaa.wear.detection.light.LightEvent
import com.rakaa.wear.detection.light.RejectReason
import com.rakaa.wear.detection.light.SpellLog
import com.rakaa.wear.detection.light.SpellLogCsv
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/** Keeps a finished count's spell log (m7-12): ground truth for a watch trace recorded during the same prayer. */
interface SpellRecorder {
    suspend fun save(log: SpellLog)
}

/**
 * Collects one count's dark spells in wall-clock time. The detector runs on
 * the monotonic [CounterClock]; one pair of readings taken together at the
 * start ([wallAnchorMillis], [detectorAnchorMillis]) maps its times to the wall
 * clock, which the watch's trace is anchored to as well.
 */
class SpellLogBuilder(
    private val counted: CountedPrayer,
    private val config: LightDetectionConfig,
    private val roomLux: Double,
    private val wallAnchorMillis: Long,
    private val detectorAnchorMillis: Long,
) {
    private val spells = mutableListOf<SpellLog.LoggedSpell>()

    fun add(event: LightEvent) {
        when (event) {
            is LightEvent.SujoodCounted -> spells += logged(event.spell, count = event.count)
            is LightEvent.SpellRejected -> spells += logged(event.spell, reason = event.reason)
            else -> Unit
        }
    }

    fun build(ending: SpellLog.Ending) =
        SpellLog(counted.prayer, counted.rakaat, config, roomLux, wallAnchorMillis, ending, spells.toList())

    private fun logged(
        spell: DarkSpell,
        count: Int? = null,
        reason: RejectReason? = null,
    ) = SpellLog.LoggedSpell(wall(spell.startMillis), wall(spell.endMillis), spell.darkestShare, count, reason)

    private fun wall(detectorMillis: Long) = wallAnchorMillis + (detectorMillis - detectorAnchorMillis)
}

/**
 * Writes each spell log to `files/spells/<started>_spells.csv` in the app's
 * external files dir (`adb pull /sdcard/Android/data/com.rakaa/files/spells/`),
 * like the watch's TraceRecorder. Debug builds only: release builds keep no
 * light readings at all.
 */
class FileSpellRecorder
    @Inject
    constructor(
        @param:ApplicationContext private val context: Context,
    ) : SpellRecorder {
        override suspend fun save(log: SpellLog) {
            if (!BuildConfig.DEBUG) return
            withContext(Dispatchers.IO) {
                try {
                    val dir = File(context.getExternalFilesDir(null), DIR).apply { mkdirs() }
                    val name = SimpleDateFormat(NAME_PATTERN, Locale.US).format(Date(log.startedAtWallMillis))
                    File(dir, "${name}_spells.csv").writeText(SpellLogCsv.write(log))
                } catch (e: IOException) {
                    Log.w(TAG, "Couldn't save the spell log", e)
                }
            }
        }

        private companion object {
            const val TAG = "RakaaSpells"
            const val DIR = "spells"
            const val NAME_PATTERN = "yyyyMMdd_HHmmss_SSS"
        }
    }
