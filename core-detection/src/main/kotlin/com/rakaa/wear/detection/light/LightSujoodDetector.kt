package com.rakaa.wear.detection.light

import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.DEEP_FLOOR
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.FLICKER_MILLIS
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.MIN_ROOM_LUX
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.REFERENCE_MAX
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.RISE_MILLIS
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.ROOM_WINDOW_MILLIS
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.SPELL_KEEP_MILLIS
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.STUCK_BELOW_DARK
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.STUCK_MILLIS
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.STUCK_MIN_SHARE
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.STUCK_REF_TIMES
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.STUCK_ROOM_SHARE
import com.rakaa.wear.detection.light.LightDetectionConfig.Companion.STUCK_STEADY

/**
 * Counts sujood from a face-up phone's light sensor: a sujood shades the
 * sensor, and it's counted when the light comes back after a long enough dark
 * spell. A port of qadaa-native's hand-tested counter
 * (`src/features/LightSensor.js`, the counting effect), kept faithful to it:
 *
 * - Dark means below [LightDetectionConfig.sensitivityPercent] of the room.
 * - Dark again within [FLICKER_MILLIS] of the light returning is the same spell.
 * - LS-26 ([LightDetectionConfig.learnFirstRakaa]): rakaa 1's sujood set how
 *   dark a sujood gets this prayer, and from rakaa 2 a shallower spell (a
 *   forward lean rising from tashahhud) isn't counted.
 * - LS-27: the room's light is followed. A brighter room counts after holding
 *   [RISE_MILLIS]; a dimmer one is the brightest light reading of the last
 *   [ROOM_WINDOW_MILLIS], so a sujood never lowers it. A dark spell steady for
 *   [STUCK_MILLIS] and far brighter than a sujood is a light switched off: it
 *   becomes the room, and the sujood inside it are replayed.
 *
 * Time is passed in, never read, so tests drive it. Call [onReading] on every
 * sensor change and [onTick] every [LightDetectionConfig.CHECK_MILLIS] (Android
 * reports the light only when it changes). Both return what they observed.
 *
 * One instance counts one prayer, starting at [startMillis] from [roomLux] as
 * measured by [RoomCalibrator] during the countdown.
 */
@Suppress("TooManyFunctions") // one small function per step of the ported loop, kept 1:1 with the source
class LightSujoodDetector(
    private val config: LightDetectionConfig,
    /** The prayer's sujood: rakaat x 2. Later sujood (sahw) aren't counted. */
    private val maxSujood: Int,
    roomLux: Double,
    startMillis: Long,
) {
    private data class Reading(
        val t: Long,
        val lux: Double,
    )

    private class Rise(
        val t: Long,
        val lux: Double,
    )

    private val sensitivity = config.sensitivity
    private val learning = config.learnFirstRakaa && maxSujood > 2
    private val events = mutableListOf<LightEvent>()

    /** Sujood counted so far. */
    var count = 0
        private set

    /** The room's light currently compared against. */
    var room = roomLux
        private set

    /** Whether the room got too dark to trust the count (shown after it). */
    var roomWentDark = false
        private set

    // The current dark spell, and the one that ended at lightAt (for flickers).
    private var darkSince: Long? = null
    private var counted = false
    private var lightAt: Long? = null
    private var prevDarkSince: Long? = null
    private var darkest = 0.0
    private var prevDarkest = 0.0
    private var spellReadings = ArrayDeque<Reading>()
    private var prevSpellReadings = ArrayDeque<Reading>()
    private var spellMax = 0.0

    // spellReadings before this belong to a sujood already counted.
    private var skipTo = 0

    // LS-26: darkness of counted sujood used as the reference, and the current spell's entry.
    private val references = mutableListOf<Double>()
    private var spellRef: Int? = null

    // LS-27: light readings of the last minute, plus the last one before them, which still holds.
    private val samples = ArrayDeque<Reading>().apply { add(Reading(startMillis, roomLux)) }
    private var held: Double? = null
    private var rise: Rise? = null
    private var lastLux: Double? = null

    init {
        require(maxSujood >= 1) { "maxSujood must be at least 1" }
    }

    fun onReading(
        now: Long,
        lux: Double,
    ): List<LightEvent> {
        lastLux = lux
        confirmRise(now, lux)
        if (dark(lux)) onDark(now, lux) else onLight(now, lux)
        return drain()
    }

    fun onTick(now: Long): List<LightEvent> {
        confirmRise(now)
        checkSpell(now, lastLux)
        return drain()
    }

    private fun drain(): List<LightEvent> = events.toList().also { events.clear() }

    private fun dark(lux: Double) = lux < room * sensitivity

    private fun onDark(
        now: Long,
        lux: Double,
    ) {
        if (darkSince != null) {
            darkest = minOf(darkest, lux)
            spellMax = maxOf(spellMax, lux)
            spellReadings.addLast(Reading(now, lux))
            while (spellReadings.first().t < now - SPELL_KEEP_MILLIS) {
                spellReadings.removeFirst()
                skipTo = maxOf(0, skipTo - 1)
            }
            checkSpell(now, lux)
            return
        }
        val lastLight = lightAt
        if (lastLight != null && now - lastLight < FLICKER_MILLIS) {
            // A flicker: carry on with the previous spell. A counted sujood
            // carries on too, so the LS-27 replay mustn't count it again.
            lightAt = null
            darkSince = prevDarkSince
            darkest = minOf(prevDarkest, lux)
            spellMax = maxOf(spellMax, lux)
            skipTo = if (counted) prevSpellReadings.size else 0
            spellReadings = ArrayDeque(prevSpellReadings).apply { addLast(Reading(now, lux)) }
            return
        }
        darkSince = now
        darkest = lux
        spellMax = lux
        skipTo = 0
        spellReadings = ArrayDeque<Reading>().apply { addLast(Reading(now, lux)) }
        counted = false
        spellRef = null
    }

    private fun onLight(
        now: Long,
        lux: Double,
    ) {
        val since = darkSince
        if (since != null) {
            // The light is back: the sujood ended, if it was long enough (and, with LS-26, dark enough).
            val share = darkest / room
            val ref = spellRef
            if (counted && ref != null) {
                // A counted spell that continued after a flicker keeps its reference at the darkest it reached.
                references[ref] = minOf(references[ref], share)
            }
            if (!counted && countSujood(DarkSpell(since, now, share))) counted = true
            prevDarkSince = since
            prevDarkest = darkest
            prevSpellReadings = spellReadings
            darkSince = null
            lightAt = now
        }
        trackLight(now, lux)
    }

    /** Counts one sujood if it was long and (LS-26) dark enough. Returns whether it counted. */
    private fun countSujood(spell: DarkSpell): Boolean {
        val inRakaa1 = count < 2
        val cut = if (learning && !inRakaa1) cutOff() else null
        val reason =
            when {
                count >= maxSujood -> RejectReason.CountFull
                spell.durationMillis < config.minSujoodMillis -> RejectReason.TooShort
                cut != null && spell.darkestShare > cut -> RejectReason.NotDarkEnough
                else -> null
            }
        if (reason != null) {
            events += LightEvent.SpellRejected(spell, reason)
            return false
        }
        if (learning && (!inRakaa1 || spell.darkestShare <= REFERENCE_MAX)) {
            references += spell.darkestShare
            spellRef = references.lastIndex
        }
        count += 1
        events += LightEvent.SujoodCounted(count, spell)
        return true
    }

    private fun refAverage(): Double? = references.takeIf { it.isNotEmpty() }?.average()

    /**
     * LS-26: the darkness a sujood must reach, or null without a reference:
     * then nothing is filtered, so a prayer can't stall on a strict guess.
     */
    private fun cutOff(): Double? {
        val ref = refAverage() ?: return null
        return maxOf(ref + (sensitivity - ref) / 2, DEEP_FLOOR)
    }

    private fun setRoom(
        lux: Double,
        reason: RoomChangeReason,
    ) {
        events += LightEvent.RoomChanged(room, lux, reason)
        room = lux
        if (room < MIN_ROOM_LUX) markRoomWentDark()
    }

    private fun markRoomWentDark() {
        if (roomWentDark) return
        roomWentDark = true
        events += LightEvent.RoomWentDark
    }

    /**
     * A brighter reading becomes the room once it has held for [RISE_MILLIS].
     * It's confirmed by the next reading of any kind (or the tick), and dropped
     * if a reading back at the old room's light comes first: a flash.
     */
    private fun confirmRise(
        now: Long,
        lux: Double = Double.POSITIVE_INFINITY,
    ) {
        val r = rise ?: return
        if (lux < r.lux * sensitivity && !dark(lux)) {
            rise = null
            return
        }
        if (now - r.t >= RISE_MILLIS) {
            setRoom(maxOf(room, r.lux), RoomChangeReason.Brighter)
            samples.addLast(Reading(now, r.lux))
            rise = null
        }
    }

    private fun trackLight(
        now: Long,
        lux: Double,
    ) {
        if (lux > room) {
            val r = rise
            rise = Rise(r?.t ?: now, maxOf(r?.lux ?: 0.0, lux))
            return
        }
        rise = null
        samples.addLast(Reading(now, lux))
        while (samples.isNotEmpty() && samples.first().t < now - ROOM_WINDOW_MILLIS) {
            held = samples.removeFirst().lux
        }
        val recent = maxOf(held ?: 0.0, samples.maxOfOrNull { it.lux } ?: 0.0)
        if (recent < room) setRoom(recent, RoomChangeReason.Dimmer)
    }

    /** LS-27: how bright a steady reading must be to be the room, not a sujood. */
    private fun stuckFloor(): Double {
        val ref = refAverage()
        val share = if (ref != null) ref * STUCK_REF_TIMES else STUCK_ROOM_SHARE
        return maxOf(
            MIN_ROOM_LUX,
            minOf(maxOf(share, STUCK_MIN_SHARE), STUCK_BELOW_DARK * sensitivity) * room,
        )
    }

    /** Run on dark readings and on the tick, since a steady light sends none. */
    private fun checkSpell(
        now: Long,
        lux: Double?,
    ) {
        val since = darkSince
        if (since == null || lux == null || checkStuck(now, since, lux)) return
        // Dark for 2 minutes and not taken as the room: a long sujood or the
        // room going dark can't be told apart, so ask for a check after the count.
        if (now - since >= 2 * STUCK_MILLIS && spellMax < stuckFloor()) markRoomWentDark()
    }

    /** If the current spell is really the room getting darker, makes it the room and returns true. */
    private fun checkStuck(
        now: Long,
        since: Long,
        lux: Double,
    ): Boolean {
        val level = steadyLevel(now, since, lux) ?: return false
        setRoom(level, RoomChangeReason.SteadyDarkSpell)
        replaySpell(spellReadings.drop(skipTo), continuing = skipTo > 0)
        // The spell ends here, uncounted; its light is the new room.
        darkSince = null
        lightAt = null
        spellReadings = ArrayDeque()
        skipTo = 0
        samples.clear()
        samples.addLast(Reading(now, level))
        held = null
        rise = null
        return true
    }

    /**
     * The steady light level of a spell that's been dark for [STUCK_MILLIS] and
     * is at that level now: for the last minute its readings brighter than a
     * sujood (the floor) varied by at most [STUCK_STEADY]. A near-black spell (a
     * sujood) has no readings above the floor, so it never qualifies.
     */
    private fun steadyLevel(
        now: Long,
        since: Long,
        lux: Double,
    ): Double? {
        val floor = stuckFloor()
        if (now - since < STUCK_MILLIS || lux < floor) return null
        val from = now - STUCK_MILLIS
        val first = spellReadings.indexOfFirst { it.t >= from }
        val inEffect = if (first > 0) first - 1 else 0 // the reading in effect when the minute began
        val steady = spellReadings.drop(inEffect).filter { it.lux >= floor }.map { it.lux }
        val hi = steady.maxOrNull()
        return hi?.takeIf { it <= steady.min() * STUCK_STEADY }
    }

    /**
     * Counts the sujood inside a spell that turned out to be the room getting
     * darker: replays its readings against the new room, with the same flicker
     * merging as live readings. [continuing]: the readings start inside a
     * sujood already counted, which mustn't count again.
     */
    private fun replaySpell(
        readings: List<Reading>,
        continuing: Boolean,
    ) {
        var skipFirst = continuing
        var dip: Dip? = null

        // Deliberate fix over the JS source, which cleared skipFirst on every
        // finish, including the empty one before the first dip, so a counted
        // sujood carried on by a flicker was counted again.
        fun finish(d: Dip) {
            val end = d.end
            if (end != null && !skipFirst) countSujood(DarkSpell(d.start, end, d.darkest / room))
            skipFirst = false
        }
        for (x in readings) {
            val d = dip
            val end = d?.end
            when {
                !dark(x.lux) -> if (d != null && end == null) d.end = x.t
                d != null && end == null -> d.darkest = minOf(d.darkest, x.lux)
                d != null && end != null && x.t - end < FLICKER_MILLIS -> {
                    d.end = null // a flicker: same sujood
                    d.darkest = minOf(d.darkest, x.lux)
                }
                else -> {
                    d?.let(::finish)
                    dip = Dip(x.t, x.lux)
                }
            }
        }
        dip?.let(::finish)
    }

    /** A dip below the new room inside a replayed spell; [end] is null while still dark. */
    private class Dip(
        val start: Long,
        var darkest: Double,
    ) {
        var end: Long? = null
    }
}
