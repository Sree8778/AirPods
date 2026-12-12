package dev.podbridge.eq

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqModelTest {
    @Test fun presetsHaveTenBandsAndStayInRange() {
        EqPresets.ALL.forEach { p ->
            assertEquals(p.name, EqBands.COUNT, p.gains.size)
            assertTrue(p.name, p.gains.all { it in EqBands.MIN_DB..EqBands.MAX_DB })
        }
        assertEquals(EqPresets.ALL.size, EqPresets.ALL.map { it.id }.toSet().size)
    }

    @Test fun cutoffsAreIncreasingAndBetweenCentres() {
        for (i in 0 until EqBands.COUNT - 1) {
            assertTrue(EqBands.CUTOFFS[i] > EqBands.CENTERS[i])
            assertTrue(EqBands.CUTOFFS[i] < EqBands.CENTERS[i + 1])
        }
    }

    @Test fun flatHearingGivesFlatEq() {
        val g = PersonalEq.fromThresholds(PersonalEq.TEST_FREQS.associateWith { -50f })
        assertTrue(g.all { it == 0f })
    }

    @Test fun weakHighFrequenciesGetBoosted() {
        // Needs 20 dB more at 4–8 kHz than elsewhere.
        val t = mapOf(250 to -50f, 500 to -50f, 1000 to -50f, 2000 to -50f, 4000 to -30f, 8000 to -30f)
        val g = PersonalEq.fromThresholds(t)
        assertEquals(0f, g[5], 0.01f)                 // 1 kHz untouched
        assertEquals(8f, g[8], 0.01f)                 // 8 kHz: half of 20 dB = 10, capped at +8
        assertTrue(g[7] > 0f)                         // 4 kHz boosted
        assertTrue(g.all { it in -3f..8f })
    }

    @Test fun logInterpolationIsMidwayAtGeometricMean() {
        val v = PersonalEq.interpolateLog(listOf(1000f to 0f, 4000f to 4f), 2000f)
        assertEquals(2f, v, 0.01f)
    }
}
