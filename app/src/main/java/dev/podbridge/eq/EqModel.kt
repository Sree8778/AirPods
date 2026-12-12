package dev.podbridge.eq

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

/** 10-band graphic EQ: ISO octave centres. */
object EqBands {
    val CENTERS = floatArrayOf(31f, 62f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)
    const val COUNT = 10
    const val MIN_DB = -12f
    const val MAX_DB = 12f

    /** DynamicsProcessing bands are defined by their upper cutoff: the geometric midpoint to the next centre. */
    val CUTOFFS: FloatArray = FloatArray(COUNT) { i ->
        if (i == COUNT - 1) 20000f else sqrt(CENTERS[i] * CENTERS[i + 1])
    }

    fun label(i: Int): String = CENTERS[i].let { if (it >= 1000f) "${(it / 1000f).let { k -> if (k % 1f == 0f) k.toInt().toString() else k.toString() }}k" else it.toInt().toString() }
}

data class EqPreset(val id: String, val name: String, val gains: FloatArray)

object EqPresets {
    private fun p(id: String, name: String, vararg g: Float) = EqPreset(id, name, g)

    val ALL = listOf(
        p("flat", "Flat", 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f),
        p("bass_boost", "Bass Boost", 6f, 5.5f, 4.5f, 2.5f, 0.5f, 0f, 0f, 0f, 0f, 0f),
        p("bass_cut", "Bass Reducer", -6f, -5f, -4f, -2f, -0.5f, 0f, 0f, 0f, 0f, 0f),
        p("treble_boost", "Treble Boost", 0f, 0f, 0f, 0f, 0f, 0.5f, 2f, 3.5f, 5f, 6f),
        p("treble_cut", "Treble Reducer", 0f, 0f, 0f, 0f, 0f, -0.5f, -2f, -3.5f, -5f, -6f),
        p("vocal", "Vocal Booster", -2f, -1.5f, -1f, 0.5f, 2.5f, 3.5f, 3f, 1.5f, 0f, -1f),
        p("spoken", "Podcast", -4f, -3f, -1.5f, 0f, 2f, 3f, 3f, 1.5f, 0f, -2f),
        p("acoustic", "Acoustic", 3f, 3f, 2.5f, 1f, 1.5f, 1.5f, 2.5f, 3f, 2.5f, 1.5f),
        p("electronic", "Electronic", 4.5f, 4f, 1f, 0f, -2f, 1.5f, 0.5f, 1f, 4f, 4.5f),
        p("hiphop", "Hip-Hop", 5f, 4.5f, 1.5f, 3f, -1f, -1f, 1f, -0.5f, 1.5f, 3f),
        p("rock", "Rock", 4.5f, 3.5f, 2.5f, 1f, -0.5f, -1f, 0.5f, 2.5f, 3.5f, 4.5f),
        p("jazz", "Jazz", 3.5f, 2.5f, 1f, 2f, -1.5f, -1.5f, 0f, 1f, 2.5f, 3.5f),
        p("classical", "Classical", 4f, 3f, 2.5f, 2f, -1.5f, -1.5f, 0f, 2f, 3f, 3.5f),
        p("late_night", "Late Night", 3f, 2.5f, 1.5f, 0f, -1f, -1f, 0f, 1f, 2f, 2.5f),
    )

    fun byId(id: String) = ALL.firstOrNull { it.id == id }

    const val CUSTOM = "custom"
    const val PERSONAL = "personal"
}

/**
 * Personal EQ from a listening test. For each ear we measure the quietest level (dBFS) at which each
 * test frequency is heard. Frequencies you hear less well than your own median get a gentle boost
 * (half-gain rule), ones you hear better get a slight cut, then the curve is interpolated (on a log
 * frequency axis) onto the 10 EQ bands and clamped to a comfortable range.
 */
object PersonalEq {
    val TEST_FREQS = intArrayOf(250, 500, 1000, 2000, 4000, 8000)
    private const val MAX_BOOST = 8f
    private const val MAX_CUT = -3f

    fun fromThresholds(thresholdsDbfs: Map<Int, Float>): FloatArray {
        if (thresholdsDbfs.isEmpty()) return FloatArray(EqBands.COUNT)
        val sorted = thresholdsDbfs.values.sorted()
        val median = if (sorted.size % 2 == 1) sorted[sorted.size / 2] else (sorted[sorted.size / 2 - 1] + sorted[sorted.size / 2]) / 2f
        // Higher threshold = needed it louder = hear it less = boost it.
        val points = thresholdsDbfs.entries.sortedBy { it.key }.map { (f, t) ->
            f.toFloat() to ((t - median) * 0.5f).coerceIn(MAX_CUT, MAX_BOOST)
        }
        return FloatArray(EqBands.COUNT) { i ->
            val g = interpolateLog(points, EqBands.CENTERS[i])
            // Below the lowest test tone, fade the correction out rather than extrapolate.
            val fade = if (EqBands.CENTERS[i] < points.first().first) 0.5f else 1f
            round1((g * fade).coerceIn(MAX_CUT, MAX_BOOST))
        }
    }

    internal fun interpolateLog(points: List<Pair<Float, Float>>, f: Float): Float {
        if (f <= points.first().first) return points.first().second
        if (f >= points.last().first) return points.last().second
        for (k in 0 until points.size - 1) {
            val (f0, g0) = points[k]
            val (f1, g1) = points[k + 1]
            if (f in f0..f1) {
                val t = (ln(f) - ln(f0)) / (ln(f1) - ln(f0))
                return g0 + (g1 - g0) * t
            }
        }
        return 0f
    }

    private fun round1(x: Float) = (Math.round(x * 10f) / 10f).let { if (abs(it) < 0.05f) 0f else it }
}
