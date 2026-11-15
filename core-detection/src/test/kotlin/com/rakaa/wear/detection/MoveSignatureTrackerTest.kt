package com.rakaa.wear.detection

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * m7-15: synthetic still / move / still sequences at 50 Hz with a known
 * vertical displacement. The move's vertical acceleration is one sine period,
 * so velocity is zero at both ends and the net displacement is
 * amplitude × duration² / (2π). Moves last 0.5 s, so 20 cm peaks at about
 * 5 m/s²: sharp enough to clear the still threshold, as real prayer moves do
 * (3–17 m/s² in m7-14's recordings).
 */
class MoveSignatureTrackerTest {
    private val g = 9.81
    private val step = 20_000_000L // 50 Hz

    /**
     * How the device is held: gravity reads along [gravityAxis] at rest, and it
     * turns about its y axis at [turnRadPerSec] during the move.
     */
    private data class Pose(
        val gravityAxis: Int = 2,
        val turnRadPerSec: Double = 0.0,
    )

    /**
     * Builds accel (and gyro) for: [stillBefore] s still, a [moveSeconds] s vertical move of
     * [displacement] metres, then [stillAfter] s still, with the device held as [pose] says.
     */
    private fun scenario(
        displacement: Double,
        moveSeconds: Double = 0.5,
        stillBefore: Double = 1.0,
        stillAfter: Double = 1.0,
        pose: Pose = Pose(),
    ): Pair<List<AccelSample>, List<GyroSample>> {
        val (gravityAxis, turnRadPerSec) = pose
        val amplitude = displacement * 2 * PI / (moveSeconds * moveSeconds)
        val total = stillBefore + moveSeconds + stillAfter
        val accel = mutableListOf<AccelSample>()
        val gyro = mutableListOf<GyroSample>()
        var angle = 0.0 // rotation about the device's y axis so far
        var i = 0
        while (i * step / 1e9 <= total) {
            val t = i * step / 1e9
            val inMove = t > stillBefore && t < stillBefore + moveSeconds
            val upAccel = if (inMove) amplitude * sin(2 * PI * (t - stillBefore) / moveSeconds) else 0.0
            val turning = if (inMove) turnRadPerSec else 0.0
            if (i > 0) angle += turning * step / 1e9
            // World specific force is (0, 0, g + up); express it in the device frame.
            val f = g + upAccel
            val reading = DoubleArray(3)
            if (gravityAxis == 2) {
                // Device rotated by `angle` about y: world z seen in device coords.
                reading[0] = -sin(angle) * f
                reading[2] = cos(angle) * f
            } else {
                reading[gravityAxis] = f
            }
            accel += AccelSample(i * step, reading[0].toFloat(), reading[1].toFloat(), reading[2].toFloat())
            gyro += GyroSample(i * step, 0f, turning.toFloat(), 0f)
            i++
        }
        return accel to gyro
    }

    private fun moves(
        accel: List<AccelSample>,
        gyro: List<GyroSample>,
    ): List<WristMove> {
        val tracker = MoveSignatureTracker(gyro)
        return accel.mapNotNull { tracker.onAccel(it) }
    }

    @Test
    fun `an upward move between two stills measures its displacement`() {
        val (accel, gyro) = scenario(displacement = 0.20)
        val move = moves(accel, gyro).single()
        assertEquals(0.20, move.verticalMeters, 0.02)
    }

    @Test
    fun `a downward move measures negative`() {
        val (accel, gyro) = scenario(displacement = -0.15)
        assertEquals(-0.15, moves(accel, gyro).single().verticalMeters, 0.02)
    }

    @Test
    fun `world up comes from the still before, whatever way the watch faces`() {
        val (accel, gyro) = scenario(displacement = 0.25, pose = Pose(gravityAxis = 0))
        assertEquals(0.25, moves(accel, gyro).single().verticalMeters, 0.02)
    }

    @Test
    fun `the gyroscope keeps up correct while the wrist turns during the move`() {
        val turn = 1.2 // rad/s for 0.5 s: about 34 degrees
        val (accel, gyro) = scenario(displacement = 0.20, pose = Pose(turnRadPerSec = turn))
        assertEquals(0.20, moves(accel, gyro).single().verticalMeters, 0.03)
        // Without the gyro, the turn leaks into "up" and the estimate is off.
        val noGyro = moves(accel, gyro.map { it.copy(y = 0f) }).single().verticalMeters
        assertTrue("turning should matter without the gyro: $noGyro", kotlin.math.abs(noGyro - 0.20) > 0.03)
    }

    @Test
    fun `a move is recognised once the next still has lasted the minimum`() {
        val (accel, gyro) = scenario(displacement = 0.20)
        val move = moves(accel, gyro).single()
        val moveEnd = 1.5 // seconds: 1 s still + 0.5 s move
        val minStill = MoveSignatureTracker.MIN_STILL_NANOS / 1e9
        val at = move.atNanos / 1e9
        // The still starts as the sine tails off, just before the move's nominal end.
        assertTrue("recognised at $at", at in (moveEnd - 0.15 + minStill)..(moveEnd + 0.1 + minStill))
    }

    @Test
    fun `a pause shorter than the minimum still doesn't end a move`() {
        val (first, _) = scenario(displacement = 0.10, stillBefore = 1.0, stillAfter = 0.2)
        val (second, _) = scenario(displacement = 0.10, stillBefore = 0.0, stillAfter = 1.0)
        val offset = first.last().timestampNanos + step
        val accel = first + second.map { it.copy(timestampNanos = it.timestampNanos + offset) }
        val gyro = accel.map { GyroSample(it.timestampNanos, 0f, 0f, 0f) }
        val found = moves(accel, gyro)
        assertEquals(1, found.size)
        assertEquals(0.20, found.single().verticalMeters, 0.03)
    }

    @Test
    fun `nothing is reported while the wrist stays still`() {
        val (accel, gyro) = scenario(displacement = 0.0, moveSeconds = 0.0, stillBefore = 3.0, stillAfter = 0.0)
        assertTrue(moves(accel, gyro).isEmpty())
    }
}
