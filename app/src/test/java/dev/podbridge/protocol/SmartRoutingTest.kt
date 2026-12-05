package dev.podbridge.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartRoutingTest {
    @Test fun hijackRequestHasDocumentedLayout() {
        val p = SmartRouting.hijackRequest("AA:BB:CC:DD:EE:FF")
        // header + opcode, then MAC reversed
        assertArrayEquals(Aap.hex("04 00 04 00 10 00 FF EE DD CC BB AA 62 00 01 E5 4A"), p.copyOfRange(0, 17))
        // 4-byte header + 106-byte body (opcode included in the documented 108 total)
        assertEquals(4 + 2 + 106, p.size)
        assertEquals(0xA5.toByte(), p.last())
        assertTrue(String(p, Charsets.ISO_8859_1).contains("audioRoutingSetOwnershipToFalse"))
    }

    @Test fun reverseRequestLength() {
        assertEquals(4 + 2 + 97, SmartRouting.reverseRequest("AA:BB:CC:DD:EE:FF").size)
    }

    @Test fun ownershipUsesZeroForRelease() {
        assertArrayEquals(Aap.hex("04 00 04 00 09 00 06 00 00 00 00"), SmartRouting.ownsConnection(false))
        assertArrayEquals(Aap.hex("04 00 04 00 09 00 06 01 00 00 00"), SmartRouting.ownsConnection(true))
    }

    @Test fun parsesConnectedDevicesCapturedFromAirPodsPro3() {
        // Layout as captured from AirPods Pro 3 (address replaced with a dummy): one host connected.
        val hosts = SmartRouting.parseConnectedDevices(Aap.hex("04 00 04 00 2E 00 01 00 01 12 34 56 78 9A BC 01 02"))!!
        assertEquals(listOf(SmartRouting.Host("12:34:56:78:9A:BC", 1, 2)), hosts)
    }

    @Test fun parsesAudioSourceWithReversedMac() {
        val (mac, type) = SmartRouting.parseAudioSource(Aap.hex("04 00 04 00 0E 00 BC 9A 78 56 34 12 02"))!!
        assertEquals("12:34:56:78:9A:BC", mac)
        assertEquals(SmartRouting.AudioType.MEDIA, type)
    }

    @Test fun parsesRoutingResponse() {
        val body = "audioRoutingSetOwnershipToFalse btName iPad".toByteArray(Charsets.ISO_8859_1)
        val p = Aap.hex("04 00 04 00 11 00 06 05 04 03 02 01") + body
        val m = SmartRouting.parseRoutingResponse(p)!!
        assertEquals("01:02:03:04:05:06", m.senderMac)
        assertEquals("iPad", m.deviceType)
        assertTrue(m.ownershipToFalse)
    }
}
