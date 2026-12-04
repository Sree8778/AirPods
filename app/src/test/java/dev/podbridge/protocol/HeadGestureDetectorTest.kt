package dev.podbridge.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class HeadGestureDetectorTest {
    // 1° ≈ 32000/180 raw units
    private fun raw(deg: Double) = (deg * 32000 / 180).toInt()

    /** Feeds a ~2.5 Hz oscillation of the given amplitude on pitch or yaw for 1.2 s at 50 Hz. */
    private fun run(d: HeadGestureDetector, pitchAmp: Double, yawAmp: Double): HeadGestureDetector.Gesture? {
        var result: HeadGestureDetector.Gesture? = null
        for (i in 0 until 60) {
            val t = i * 20L
            val phase = sin(2 * PI * 2.5 * t / 1000.0)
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
}
