package dev.podbridge.battery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryAnalysisTest {
    private val start = 1_800_000_000_000L
    private val min = 60_000L

    /** Samples every 10 min while in ear, draining [perHour] %/h from 100 %. */
    private fun session(hours: Int, perHour: Double, startAt: Long = start, inEar: Int = 2): List<BatterySample> =
        (0..hours * 6).map { i ->
            val lvl = (100 - perHour * i / 6.0).toInt()
            BatterySample(startAt + i * 10 * min, lvl, lvl, 80, false, false, inEar)
        }

    @Test fun newBatteryMatchesRatedTime() {
        // AirPods Pro 3 rated 8 h → 12.5 %/h.
        val r = BatteryAnalysis.analyse(session(4, 12.5), "AirPods Pro 3", now = start + 5 * 60 * min)
        assertEquals(8.0, r.ratedHours, 0.0)
        val h = r.left.healthPercent!!
        assertTrue("health was $h", h in 95..100)
    }

    @Test fun wornBatteryShowsLowerHealth() {
        // Drains 20 %/h → 5 h of 8 h ≈ 62 %.
        val r = BatteryAnalysis.analyse(session(3, 20.0), "AirPods Pro 3", now = start + 4 * 60 * min)
        assertEquals(5.0, r.left.fullChargeHours!!, 0.4)
        assertTrue(r.left.healthPercent!! in 58..66)
    }

    @Test fun notEnoughDataGivesNoEstimate() {
        val r = BatteryAnalysis.analyse(session(1, 12.5), "AirPods Pro 3", now = start + 2 * 60 * min)
        assertNull(r.left.healthPercent)
        assertTrue(r.left.hours < BatteryAnalysis.MIN_HOURS)
    }

    @Test fun ignoresChargingAndOutOfEarStretches() {
        val charging = session(3, 12.5).map { it.copy(leftCharging = true, rightCharging = true) }
        val outOfEar = session(3, 30.0, startAt = start + 10 * 60 * min, inEar = 0)
        val r = BatteryAnalysis.analyse(charging + outOfEar, "AirPods Pro 3", now = start + 15 * 60 * min)
        assertEquals(0.0, r.left.hours, 0.0)
        assertNull(r.left.healthPercent)
    }

    @Test fun countsCycles() {
        // Two sessions each using ~50 % → about 1 cycle.
        val a = session(4, 12.5)
        val b = session(4, 12.5, startAt = start + 24 * 60 * min)
        val r = BatteryAnalysis.analyse(a + b, "AirPods Pro 3", now = start + 30 * 60 * min)
        assertEquals(1.0, r.cycles, 0.1)
    }

    @Test fun ratedHoursByModel() {
        assertEquals(6.0, BatteryAnalysis.ratedHours("AirPods Pro 2"), 0.0)
        assertEquals(4.5, BatteryAnalysis.ratedHours("AirPods Pro"), 0.0)
    }
}
