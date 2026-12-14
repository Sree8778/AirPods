package dev.podbridge.protocol

import kotlin.math.abs

/**
 * Detects a nod ("yes") or a head shake ("no") from AirPods head-tracking samples.
 *
 * Orientation channels o2/o3 combine into pitch and yaw (same mixing the community docs use):
 *   pitch = (o2 + o3) / 2,  yaw = (o2 - o3) / 2,  scaled so 32000 ≈ 180°.
 * Within a sliding window we count how many times each axis swings across its midpoint
 * (with hysteresis). Only a deliberate gesture counts: a nod needs down-up-down (≥3 swings,
 * counting the move away from rest) of at least ~12° on pitch with little yaw, a shake the
 * reverse. A single glance down and back, looking around, or walking do not trigger it.
 */
class HeadGestureDetector(
    private val windowMillis: Long = 1600,
    private val minRangeDegrees: Float = 12f,
    private val minSwings: Int = 3,
    private val dominance: Float = 2.0f,
    private val cooldownMillis: Long = 2000,
) {
    enum class Gesture { NOD, SHAKE }

    data class Angles(val pitch: Float, val yaw: Float)

    private data class Sample(val t: Long, val pitch: Float, val yaw: Float)

    private val samples = ArrayDeque<Sample>()
    private var cooldownUntil = 0L

    var lastAngles: Angles = Angles(0f, 0f)
        private set

    fun reset() {
        samples.clear()
        cooldownUntil = 0L
    }

    fun onSample(o2: Int, o3: Int, timeMillis: Long): Gesture? {
        if (abs(o2) > 32000 || abs(o3) > 32000) return null
        val pitch = (o2 + o3) / 2f / 32000f * 180f
        val yaw = (o2 - o3) / 2f / 32000f * 180f
        lastAngles = Angles(pitch, yaw)

        samples.addLast(Sample(timeMillis, pitch, yaw))
        while (samples.isNotEmpty() && timeMillis - samples.first().t > windowMillis) samples.removeFirst()
        if (timeMillis < cooldownUntil || samples.size < 6) return null

        val p = oscillation(samples.map { it.pitch })
        val y = oscillation(samples.map { it.yaw })

        val gesture = when {
            p.swings >= minSwings && p.range >= minRangeDegrees && p.range > y.range * dominance -> Gesture.NOD
            y.swings >= minSwings && y.range >= minRangeDegrees && y.range > p.range * dominance -> Gesture.SHAKE
            else -> null
        }
        if (gesture != null) {
            cooldownUntil = timeMillis + cooldownMillis
            samples.clear()
        }
        return gesture
    }

    private data class Osc(val range: Float, val swings: Int)

    private fun oscillation(values: List<Float>): Osc {
        val max = values.max()
        val min = values.min()
        val range = max - min
        val mid = (max + min) / 2f
        val h = range * 0.3f // each swing must travel most of the way
        var state = 0 // -1 below, +1 above
        var swings = 0
        for (v in values) {
            val s = when {
                v > mid + h -> 1
                v < mid - h -> -1
                else -> 0
            }
            if (s != 0 && s != state) {
                if (state != 0) swings++
                state = s
            }
        }
        return Osc(range, swings)
    }
}
