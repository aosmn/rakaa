package com.rakaa.wear.detection

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One wrist move between two still periods (m7-15): its net vertical
 * displacement in metres (positive = up, on the watch's own estimate) and when
 * it was recognised, [atNanos], once the next still period had lasted
 * [MoveSignatureTracker.MIN_STILL_NANOS].
 */
data class WristMove(
    val atNanos: Long,
    val verticalMeters: Double,
)

/**
 * Finds the wrist's still periods and the moves between them, and measures
 * each move's vertical displacement with the gyroscope's help (m7-14/m7-15).
 *
 * - **Still:** dynamic acceleration (raw minus [GravityFilter]'s gravity)
 *   below [STILL_THRESHOLD] for at least [MIN_STILL_NANOS].
 * - **Move signature:** world-up is set from the gravity direction just
 *   before the move; the orientation is then tracked through the move with the
 *   gyroscope, each acceleration sample is rotated to world-up with gravity
 *   removed, and the result is double-integrated with velocity forced to zero
 *   at both still ends.
 *
 * A port of `docs/stories/evidence/m7-14/gyro_zupt.py`, whose sign was
 * checked on known 25 cm lifts. On real prayers it separates the move into the
 * sitting between sajdas (−2 to −18 cm) from moves into sujood (+15 to +23):
 * a consistent signature, not a literal hand height.
 *
 * Feed it the trace's gyroscope readings up front ([gyro], time-ordered) and
 * then accelerometer samples in order through [onAccel].
 */
class MoveSignatureTracker(
    private val gyro: List<GyroSample>,
) {
    private val gravity = GravityFilter()
    private val window = ArrayDeque<AccelSample>() // the last still's tail, then the move

    private var stillStartNanos: Long? = null
    private var stillReported = false
    private var moveStartIndex: Int? = null // into [window]: where the current move began
    private var gyroIndex = 0

    /** Folds in one accelerometer sample; returns a move when one has just been recognised. */
    fun onAccel(sample: AccelSample): WristMove? {
        val g = gravity.update(sample)
        val dyn = norm(sample.x - g[0], sample.y - g[1], sample.z - g[2])
        window.addLast(sample)
        return if (dyn < STILL_THRESHOLD) onStillSample(sample) else onMovingSample(sample)
    }

    private fun onStillSample(sample: AccelSample): WristMove? {
        val start = stillStartNanos ?: sample.timestampNanos.also { stillStartNanos = it }
        var move: WristMove? = null
        if (!stillReported && sample.timestampNanos - start >= MIN_STILL_NANOS) {
            // The still is established: the move before it, if any, ended where the still began.
            stillReported = true
            move = moveStartIndex?.let { measure(it, start) }?.let { WristMove(sample.timestampNanos, it) }
            moveStartIndex = null
        }
        if (stillReported) trimToStillTail()
        return move
    }

    private fun onMovingSample(sample: AccelSample): WristMove? {
        if (stillReported && moveStartIndex == null) {
            // A move begins where the established still ended.
            moveStartIndex = window.size - 1
        }
        stillStartNanos = null
        stillReported = false
        if (moveStartIndex == null) trimToStillTail()
        if (sample.timestampNanos - window.first().timestampNanos > MAX_WINDOW_NANOS) abandonMove()
        return null
    }

    /** A move too long to integrate reliably is dropped; tracking resumes at the next still. */
    private fun abandonMove() {
        moveStartIndex = null
        window.clear()
    }

    /** Keeps only the last [PRE_MOVE_NANOS] of samples: the still's tail that sets world-up for the next move. */
    private fun trimToStillTail() {
        val last = window.last().timestampNanos
        while (window.size > 1 && last - window.first().timestampNanos > PRE_MOVE_NANOS) window.removeFirst()
    }

    /** Net vertical displacement of the move from window[[moveStart]] to the sample at [endNanos]. */
    private fun measure(
        moveStart: Int,
        endNanos: Long,
    ): Double? {
        val pre =
            window.take(moveStart + 1).filter {
                window[moveStart].timestampNanos - it.timestampNanos <=
                    PRE_MOVE_NANOS
            }
        val move = window.drop(moveStart).takeWhile { it.timestampNanos <= endNanos }
        val g0 = pre.takeIf { it.isNotEmpty() && move.size >= MIN_MOVE_SAMPLES }?.let(::mean)
        val gMag = g0?.let { norm(it[0], it[1], it[2]) } ?: 0.0
        if (g0 == null || gMag == 0.0) return null
        var r = worldFrame(g0[0] / gMag, g0[1] / gMag, g0[2] / gMag)
        val up = DoubleArray(move.size)
        for (i in move.indices) {
            if (i > 0) r = times(r, rotation(gyroAt(move[i].timestampNanos), seconds(move[i - 1], move[i])))
            val a = move[i]
            up[i] = r[2][0] * a.x + r[2][1] * a.y + r[2][2] * a.z - gMag
        }
        return zeroVelocityDisplacement(move, up)
    }

    /** Double integration (trapezoid) with the velocity's drift removed so it's zero at both still ends. */
    private fun zeroVelocityDisplacement(
        move: List<AccelSample>,
        up: DoubleArray,
    ): Double {
        val v = DoubleArray(move.size)
        for (i in 1 until move.size) v[i] = v[i - 1] + (up[i] + up[i - 1]) / 2 * seconds(move[i - 1], move[i])
        val drift = v.last()
        val n = move.size - 1
        var d = 0.0
        for (i in 1 until move.size) {
            val v0 = v[i - 1] - drift * (i - 1) / n
            val v1 = v[i] - drift * i / n
            d += (v0 + v1) / 2 * seconds(move[i - 1], move[i])
        }
        return d
    }

    /** The gyroscope reading at [nanos], linearly interpolated (it runs at a different rate). */
    private fun gyroAt(nanos: Long): DoubleArray {
        if (gyro.isEmpty()) return DoubleArray(AXES)
        while (gyroIndex + 1 < gyro.size && gyro[gyroIndex + 1].timestampNanos <= nanos) gyroIndex++
        val a = gyro[gyroIndex]
        val b = gyro.getOrNull(gyroIndex + 1) ?: a
        val span = b.timestampNanos - a.timestampNanos
        val f = if (span <= 0 || nanos <= a.timestampNanos) 0.0 else (nanos - a.timestampNanos).toDouble() / span
        return doubleArrayOf(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f, a.z + (b.z - a.z) * f)
    }

    companion object {
        /** Dynamic acceleration below this is still (m/s²), as in m7-13's segmentation. */
        const val STILL_THRESHOLD = 1.0
        const val MIN_STILL_NANOS = 400_000_000L

        /** How much of the preceding still sets world-up for a move. */
        private const val PRE_MOVE_NANOS = 400_000_000L

        /** Longer than this (still tail plus move) and the move isn't integrated. */
        private const val MAX_WINDOW_NANOS = 6_000_000_000L
        private const val MIN_MOVE_SAMPLES = 3

        /** x, y, z. */
        private const val AXES = 3
        private const val NANOS_PER_SECOND = 1e9

        /** Below this rotation angle (rad) a step is treated as no rotation. */
        private const val NO_ROTATION = 1e-12

        private fun mean(samples: List<AccelSample>) =
            doubleArrayOf(
                samples.sumOf { it.x.toDouble() } / samples.size,
                samples.sumOf { it.y.toDouble() } / samples.size,
                samples.sumOf { it.z.toDouble() } / samples.size,
            )

        private fun norm(
            x: Double,
            y: Double,
            z: Double,
        ) = sqrt(x * x + y * y + z * z)

        private fun seconds(
            a: AccelSample,
            b: AccelSample,
        ) = (b.timestampNanos - a.timestampNanos) / NANOS_PER_SECOND

        /** Rows are world x, y, z (z = up) in device coordinates. */
        private fun worldFrame(
            zx: Double,
            zy: Double,
            zz: Double,
        ): Array<DoubleArray> {
            // x = (0,1,0) × z, normalized; y = z × x.
            var xx = zz
            var xy = 0.0
            var xz = -zx
            val xn = norm(xx, xy, xz)
            xx /= xn
            xy /= xn
            xz /= xn
            val yx = zy * xz - zz * xy
            val yy = zz * xx - zx * xz
            val yz = zx * xy - zy * xx
            return arrayOf(doubleArrayOf(xx, xy, xz), doubleArrayOf(yx, yy, yz), doubleArrayOf(zx, zy, zz))
        }

        /** Rodrigues: the rotation by angular speed [w] (rad/s) over [dt] seconds. */
        private fun rotation(
            w: DoubleArray,
            dt: Double,
        ): Array<DoubleArray> {
            val speed = norm(w[0], w[1], w[2])
            val theta = speed * dt
            if (theta < NO_ROTATION) {
                return arrayOf(
                    doubleArrayOf(1.0, 0.0, 0.0),
                    doubleArrayOf(0.0, 1.0, 0.0),
                    doubleArrayOf(0.0, 0.0, 1.0),
                )
            }
            val (kx, ky, kz) = Triple(w[0] / speed, w[1] / speed, w[2] / speed)
            val k = arrayOf(doubleArrayOf(0.0, -kz, ky), doubleArrayOf(kz, 0.0, -kx), doubleArrayOf(-ky, kx, 0.0))
            val k2 = times(k, k)
            val s = sin(theta)
            val c = 1 - cos(theta)
            return Array(AXES) { i ->
                DoubleArray(AXES) { j -> identity(i, j) + s * k[i][j] + c * k2[i][j] }
            }
        }

        private fun identity(
            i: Int,
            j: Int,
        ) = if (i == j) 1.0 else 0.0

        private fun times(
            a: Array<DoubleArray>,
            b: Array<DoubleArray>,
        ) = Array(AXES) { i -> DoubleArray(AXES) { j -> a[i][0] * b[0][j] + a[i][1] * b[1][j] + a[i][2] * b[2][j] } }
    }
}
