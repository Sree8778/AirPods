package dev.podbridge.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class HeadGestureDetectorTest {
    // 1° ≈ 32000/180 raw units
    private fun raw(deg: Double) = (deg * 32000 / 180).toInt()

    /**
     * Feeds an oscillation of the given amplitude on pitch or yaw at 50 Hz: [cycles] full
     * cycles at [hz], then the head held still for the rest of [totalMillis].
     */
    private fun run(
        d: HeadGestureDetector, pitchAmp: Double, yawAmp: Double,
        hz: Double = 2.5, cycles: Double = 3.0, totalMillis: Long = 2000,
    ): HeadGestureDetector.Gesture? {
        var result: HeadGestureDetector.Gesture? = null
        val moveMillis = cycles / hz * 1000
        for (i in 0 until (totalMillis / 20).toInt()) {
            val t = i * 20L
            val phase = if (t <= moveMillis) sin(2 * PI * hz * t / 1000.0) else 0.0
            val pitch = pitchAmp * phase
            val yaw = yawAmp * phase
            // pitch = (o2+o3)/2, yaw = (o2-o3)/2  =>  o2 = pitch+yaw, o3 = pitch-yaw
            val g = d.onSample(raw(pitch + yaw), raw(pitch - yaw), t)
            if (g != null && result == null) result = g
        }
        return result
    }

    @Test fun detectsNod() = assertEquals(HeadGestureDetector.Gesture.NOD, run(HeadGestureDetector(), 15.0, 1.0))

    @Test fun detectsShake() = assertEquals(HeadGestureDetector.Gesture.SHAKE, run(HeadGestureDetector(), 1.0, 18.0))

    @Test fun ignoresSmallMovements() = assertNull(run(HeadGestureDetector(), 2.0, 2.0))

    @Test fun ignoresDiagonalMovement() = assertNull(run(HeadGestureDetector(), 12.0, 12.0))

    @Test fun ignoresSingleDip() = assertNull(run(HeadGestureDetector(), 15.0, 1.0, cycles = 1.0))

    @Test fun ignoresSmallNods() = assertNull(run(HeadGestureDetector(), 4.5, 0.5))

    @Test fun ignoresWalkingBob() = assertNull(run(HeadGestureDetector(), 4.0, 1.0, hz = 2.0, cycles = 6.0, totalMillis = 4000))

    @Test fun ignoresLookingDown() {
        val d = HeadGestureDetector()
        var result: HeadGestureDetector.Gesture? = null
        for (i in 0 until 100) {
            val t = i * 20L
            val pitch = -30.0 * minOf(1.0, t / 1000.0)
            d.onSample(raw(pitch), raw(pitch), t)?.let { result = it }
        }
        assertNull(result)
    }

    @Test fun ignoresLookingAround() {
        // Turn left, then right, at a relaxed pace: one slow sweep, not a shake.
        assertNull(run(HeadGestureDetector(), 0.5, 35.0, hz = 0.5, cycles = 1.0, totalMillis = 3000))
    }
}
