package dev.podbridge.battery

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import java.util.Calendar
import kotlin.math.roundToInt

/** One battery report while the AirPods were connected. Levels are percent, -1 = unknown. */
data class BatterySample(
    val time: Long,
    val left: Int, val right: Int, val case: Int,
    val leftCharging: Boolean, val rightCharging: Boolean,
    val inEar: Int,
)

data class BudHealth(
    /** Listening hours analysed and percent used during them. */
    val hours: Double,
    val percentUsed: Int,
    /** Projected listening time from 100 %, hours. Null until enough data. */
    val fullChargeHours: Double?,
    /** Estimated capacity vs. a new battery, percent (0–100). Null until enough data. */
    val healthPercent: Int?,
)

data class HealthReport(
    val left: BudHealth,
    val right: BudHealth,
    val ratedHours: Double,
    /** Equivalent full charge cycles seen (sum of drops ÷ 100, averaged over both buds). */
    val cycles: Double,
    /** Average drain in %/hour for each of the last 7 days (oldest first), null when no use that day. */
    val dailyDrain: List<Double?>,
    val minHoursNeeded: Double,
)

/**
 * Battery health estimate from real use. Pairs of consecutive samples in the same listening stretch
 * (≤ 15 min apart, buds in ear, not charging, level not rising) give drain; drain per hour projects a
 * full-charge listening time, which is compared with the model's rated time. It's an estimate: ANC,
 * volume and calls change the drain, so it's averaged over hours of use.
 */
object BatteryAnalysis {
    const val MIN_HOURS = 2.0
    private const val MAX_GAP_MS = 15 * 60_000L

    /** Apple's rated listening time on one charge, by model. */
    fun ratedHours(modelName: String?): Double = when {
        modelName == null -> 6.0
        modelName.contains("Pro 3") -> 8.0
        modelName.contains("Pro 2") -> 6.0
        modelName.contains("Pro") -> 4.5
        modelName.contains("AirPods 4") -> 5.0
        modelName.contains("3rd") -> 6.0
        else -> 5.0
    }

    fun analyse(samples: List<BatterySample>, modelName: String?, now: Long = System.currentTimeMillis(), cal: Calendar = Calendar.getInstance()): HealthReport {
        val rated = ratedHours(modelName)
        val sorted = samples.sortedBy { it.time }
        fun bud(level: (BatterySample) -> Int, charging: (BatterySample) -> Boolean): BudHealth {
            var ms = 0L
            var used = 0
            for (k in 0 until sorted.size - 1) {
                val a = sorted[k]; val b = sorted[k + 1]
                val dt = b.time - a.time
                val la = level(a); val lb = level(b)
                if (dt <= 0 || dt > MAX_GAP_MS || la < 0 || lb < 0) continue
                if (charging(a) || charging(b) || a.inEar == 0 || lb > la) continue
                ms += dt
                used += la - lb
            }
            val hours = ms / 3_600_000.0
            val enough = hours >= MIN_HOURS && used >= 10
            val full = if (enough) 100.0 / (used / hours) else null
            val health = full?.let { (it / rated * 100).roundToInt().coerceIn(0, 100) }
            return BudHealth(hours, used, full, health)
        }
        val left = bud({ it.left }, { it.leftCharging })
        val right = bud({ it.right }, { it.rightCharging })

        // Cycles: every drop counts (in ear or not), averaged over the two buds.
        fun drops(level: (BatterySample) -> Int): Int {
            var d = 0
            for (k in 0 until sorted.size - 1) {
                val la = level(sorted[k]); val lb = level(sorted[k + 1])
                if (la >= 0 && lb in 0 until la) d += la - lb
            }
            return d
        }
        val cycles = (drops { it.left } + drops { it.right }) / 2.0 / 100.0

        // Daily average drain (both buds), last 7 days.
        val daily = (6 downTo 0).map { back ->
            cal.timeInMillis = now
            cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
            cal.add(Calendar.DAY_OF_YEAR, -back)
            val start = cal.timeInMillis
            cal.add(Calendar.DAY_OF_YEAR, 1)
            val end = cal.timeInMillis
            val day = sorted.filter { it.time in start until end }
            var ms = 0L; var used = 0
            for (k in 0 until day.size - 1) {
                val a = day[k]; val b = day[k + 1]; val dt = b.time - a.time
                if (dt <= 0 || dt > MAX_GAP_MS || a.inEar == 0 || a.leftCharging || a.rightCharging) continue
                val da = listOf(a.left - b.left, a.right - b.right).filter { it >= 0 && a.left >= 0 && b.left >= 0 }.average()
                if (da.isNaN()) continue
                ms += dt; used += da.roundToInt()
            }
            if (ms < 10 * 60_000L) null else used / (ms / 3_600_000.0)
        }
        return HealthReport(left, right, rated, cycles, daily, MIN_HOURS)
    }
}

/** Battery samples per pair of AirPods (last 60 days, capped), persisted on the phone. */
class BatteryHistory private constructor(context: Context, address: String?) {
    private val sp = context.getSharedPreferences(dev.podbridge.data.Profiles.prefsName("battery_history", address), Context.MODE_PRIVATE)
    private val _samples = MutableStateFlow(read())
    val samples: StateFlow<List<BatterySample>> = _samples

    fun record(s: BatterySample) {
        val list = _samples.value
        val last = list.lastOrNull()
        // Only store real changes (or a heartbeat every 10 min) to keep the history small.
        if (last != null && last.left == s.left && last.right == s.right && last.case == s.case &&
            last.inEar == s.inEar && last.leftCharging == s.leftCharging && last.rightCharging == s.rightCharging &&
            s.time - last.time < 10 * 60_000L
        ) return
        val cutoff = s.time - 60L * 24 * 3_600_000
        val next = (list.filter { it.time >= cutoff } + s).takeLast(MAX)
        _samples.value = next
        sp.edit().putString(KEY, encode(next)).apply()
    }

    fun clear() {
        _samples.value = emptyList()
        sp.edit().remove(KEY).apply()
    }

    private fun encode(list: List<BatterySample>): String = JSONArray().apply {
        list.forEach { s ->
            put(JSONArray().put(s.time).put(s.left).put(s.right).put(s.case)
                .put(if (s.leftCharging) 1 else 0).put(if (s.rightCharging) 1 else 0).put(s.inEar))
        }
    }.toString()

    private fun read(): List<BatterySample> = try {
        val arr = JSONArray(sp.getString(KEY, "[]"))
        (0 until arr.length()).map { i ->
            val a = arr.getJSONArray(i)
            BatterySample(a.getLong(0), a.getInt(1), a.getInt(2), a.getInt(3), a.getInt(4) == 1, a.getInt(5) == 1, a.getInt(6))
        }
    } catch (_: Exception) { emptyList() }

    companion object {
        private const val KEY = "samples"
        private const val MAX = 6000
        private val instances = java.util.concurrent.ConcurrentHashMap<String, BatteryHistory>()

        /** Battery history for the current pair of AirPods (see Profiles). */
        fun get(context: Context): BatteryHistory {
            dev.podbridge.data.Profiles.init(context)
            val address = dev.podbridge.data.Profiles.current.value
            return instances.getOrPut(address ?: "") { BatteryHistory(context.applicationContext, address) }
        }
    }
}
