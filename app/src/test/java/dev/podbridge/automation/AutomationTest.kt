package dev.podbridge.automation

import dev.podbridge.protocol.ListeningMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class AutomationTest {
    private fun cal() = Calendar.getInstance(TimeZone.getTimeZone("UTC"))

    /** Sat 12 Dec 2026, 21:00 UTC. */
    private val satEvening = cal().apply { set(2026, Calendar.DECEMBER, 12, 21, 0, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis

    private fun at(millis: Long) = cal().apply { timeInMillis = millis }

    @Test fun laterTodayWhenDayMatches() {
        val t = nextFireTime(satEvening, 22, 0, Days.ALL, cal())!!
        val c = at(t)
        assertEquals(12, c.get(Calendar.DAY_OF_MONTH))
        assertEquals(22, c.get(Calendar.HOUR_OF_DAY))
    }

    @Test fun tomorrowWhenTimeAlreadyPassed() {
        val c = at(nextFireTime(satEvening, 7, 30, Days.ALL, cal())!!)
        assertEquals(13, c.get(Calendar.DAY_OF_MONTH))
        assertEquals(7, c.get(Calendar.HOUR_OF_DAY))
        assertEquals(30, c.get(Calendar.MINUTE))
    }

    @Test fun skipsToNextWeekday() {
        // Saturday evening, weekdays only → Monday 14th.
        val c = at(nextFireTime(satEvening, 8, 0, Days.WEEKDAYS, cal())!!)
        assertEquals(14, c.get(Calendar.DAY_OF_MONTH))
        assertEquals(Calendar.MONDAY, c.get(Calendar.DAY_OF_WEEK))
    }

    @Test fun noDaysMeansNever() = assertNull(nextFireTime(satEvening, 8, 0, 0, cal()))

    @Test fun describesRules() {
        val a = Automation(trigger = TriggerType.TIME, hour = 22, minute = 5, days = Days.WEEKENDS, mode = ListeningMode.TRANSPARENCY, volume = 40)
        assertEquals("At 10:05 PM, weekends", a.whenText())
        assertEquals("Transparency, Volume 40%", a.doText())
        assertEquals("Nothing yet", Automation().doText())
    }

    @Test fun parsesModeNamesFromOtherApps() {
        assertEquals(ListeningMode.NOISE_CANCELLATION, ExternalControl.modeFromName("ANC"))
        assertEquals(ListeningMode.ADAPTIVE, ExternalControl.modeFromName(" adaptive "))
        assertNull(ExternalControl.modeFromName("loud"))
    }
}
