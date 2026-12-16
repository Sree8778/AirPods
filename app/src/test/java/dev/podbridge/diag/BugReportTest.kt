package dev.podbridge.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URLDecoder

class BugReportTest {
    private fun facts(log: List<String> = emptyList()) = BugReport.Facts(
        appVersion = "0.1.0", phone = "Google Pixel 9", android = "17 (API 37)",
        airPodsModel = "AirPods Pro 3", firmware = "8A356", bluetoothConnected = true,
        controlChannelOpen = true, lastError = null, bleModel = "0x2027",
        controls = mapOf(0x0D to (2 to 0)), log = log,
    )

    @Test fun hidesBluetoothAddresses() {
        assertEquals("Host XX:XX:XX:XX:XX:XX joined", BugReport.redact("Host 4C:2E:5E:A1:0B:FF joined"))
        assertEquals("XX:XX:XX:XX:XX:XX", BugReport.redact("4c-2e-5e-a1-0b-ff"))
    }

    @Test fun hidesOwnerNames() {
        assertEquals("Connected to AirPods Pro", BugReport.redact("Connected to Alex’s AirPods Pro"))
        assertEquals("Audio source: iPad (MEDIA)", BugReport.redact("Audio source: Jamie Lee's iPad (MEDIA)"))
        assertEquals("Moved to MacBook Air", BugReport.redact("Moved to Sam's MacBook Air"))
    }

    @Test fun hidesExactSecretsEmailAndIp() {
        val out = BugReport.redact("Serial GX7ABC12DEF from me@example.com at 192.168.1.20", listOf("GX7ABC12DEF", null, "x"))
        assertEquals("Serial [hidden] from [email] at [ip]", out)
    }

    @Test fun customAirPodsNameBecomesGeneric() {
        assertEquals("Connected to AirPods", BugReport.redact("Connected to Bob AirPods Max", listOf("Bob AirPods Max")))
    }

    @Test fun leavesOrdinaryTextAlone() {
        val line = "AAP 0x09 0D=2,0 · battery 80% · firmware 8A356"
        assertEquals(line, BugReport.redact(line))
    }

    @Test fun reportIncludesFactsAndRedactedLog() {
        val text = BugReport.text(facts(listOf("Connected to Alex's AirPods Pro", "Hosts: 2 connected")), listOf("Alex's AirPods Pro"))
        assertTrue(text.startsWith("EZ Pair 0.1.0\nPhone: Google Pixel 9, Android 17 (API 37)"))
        assertTrue(text.contains("AirPods: AirPods Pro 3, firmware 8A356"))
        assertTrue(text.contains("Settings: 0D=2,0"))
        assertTrue(text.contains("Connected to AirPods"))
        assertFalse(text.contains("Alex"))
    }

    @Test fun issueUrlIsPrefilledAndShortEnough() {
        val log = List(80) { "Event $it from 4C:2E:5E:A1:0B:${"%02X".format(it)} with some extra words to make it long" }
        val url = BugReport.issueUrl(facts(log), emptyList())
        assertTrue(url.startsWith(BugReport.NEW_ISSUE + "?template=bug_report.yml&airpods=AirPods%20Pro%203"))
        assertTrue(url.length <= 7000)
        val decoded = URLDecoder.decode(url, "UTF-8")
        assertTrue(decoded.contains("version=0.1.0"))
        assertTrue(decoded.contains("Event 0 from XX:XX:XX:XX:XX:XX"))
        assertFalse(decoded.contains("4C:2E"))
    }
}
