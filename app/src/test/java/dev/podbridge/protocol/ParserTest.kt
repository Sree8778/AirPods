package dev.podbridge.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProximityParserTest {
    // 07 19 01 | model 14 20 | status 2B (left primary, both in ear) | pods 98 | flags+case 15 | lid 08
    private val leftPrimary = Aap.hex("07 19 01 14 20 2B 98 15 08 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00 00")

    @Test fun parsesBatteryWhenLeftIsPrimary() {
        val p = ProximityParser.parse(leftPrimary, -50)!!
        assertEquals(AirPodsModel.AIRPODS_PRO_2, p.model)
        assertEquals(80, p.leftBattery)   // low nibble when not flipped
        assertEquals(90, p.rightBattery)  // high nibble
        assertEquals(50, p.caseBattery)
        assertTrue(p.leftCharging)        // flag 0x01
        assertFalse(p.rightCharging)
        assertFalse(p.caseCharging)
        assertTrue(p.leftInEar)
        assertTrue(p.rightInEar)
        assertFalse(p.lidOpen)
    }

    @Test fun flipsNibblesWhenRightIsPrimary() {
        val data = leftPrimary.copyOf().also { it[5] = 0x02 } // 0x20 clear => flipped, primary(=right) in ear
        val p = ProximityParser.parse(data, -50)!!
        assertEquals(90, p.leftBattery)
        assertEquals(80, p.rightBattery)
        assertTrue(p.rightCharging)       // 0x01 belongs to the right pod when flipped
        assertTrue(p.rightInEar)
        assertFalse(p.leftInEar)
    }

    @Test fun nibble15MeansUnknown() {
        val data = leftPrimary.copyOf().also { it[6] = 0xF5.toByte() }
        val p = ProximityParser.parse(data, -50)!!
        assertEquals(50, p.leftBattery)
        assertNull(p.rightBattery)
    }

    @Test fun rejectsOtherAppleAdverts() {
        assertNull(ProximityParser.parse(Aap.hex("10 05 01 18 00 00 00 00 00"), -50)) // "Nearby info"
        assertNull(ProximityParser.parse(Aap.hex("07 19"), -50))
    }
}

class AapTest {
    @Test fun buildsListeningModeCommand() {
        assertArrayEquals(Aap.hex("04 00 04 00 09 00 0D 02 00 00 00"), Aap.setListeningMode(ListeningMode.NOISE_CANCELLATION))
        assertArrayEquals(Aap.hex("04 00 04 00 09 00 28 02 00 00 00"), Aap.setConversationalAwareness(false))
        assertArrayEquals(
            Aap.hex("04 00 04 00 09 00 1A 0E 00 00 00"),
            Aap.setListeningModeCycle(setOf(ListeningMode.NOISE_CANCELLATION, ListeningMode.TRANSPARENCY, ListeningMode.ADAPTIVE)),
        )
    }

    @Test fun buildsRename() {
        assertArrayEquals(Aap.hex("04 00 04 00 1A 00 01 03 00 41 42 43"), Aap.rename("ABC"))
    }

    @Test fun parsesBattery() {
        val e = Aap.parse(Aap.hex("04 00 04 00 04 00 03 02 01 64 02 01 04 01 3C 01 01 08 01 1E 02 01")) as AapEvent.Battery
        assertEquals(
            listOf(
                BatteryEntry(BatteryComponent.RIGHT, 100, BatteryStatus.DISCHARGING),
                BatteryEntry(BatteryComponent.LEFT, 60, BatteryStatus.CHARGING),
                BatteryEntry(BatteryComponent.CASE, 30, BatteryStatus.DISCHARGING),
            ),
            e.entries,
        )
    }

    @Test fun parsesEarDetectionControlAndConversation() {
        assertEquals(AapEvent.EarDetection(EarState.IN_EAR, EarState.OUT_OF_EAR), Aap.parse(Aap.hex("04 00 04 00 06 00 00 01")))
        assertEquals(AapEvent.Control(0x0D, 0x03), Aap.parse(Aap.hex("04 00 04 00 09 00 0D 03 00 00 00")))
        assertEquals(AapEvent.ConversationActivity(1), Aap.parse(Aap.hex("04 00 04 00 4B 00 02 00 01 01")))
    }

    @Test fun parsesTwoByteControl() {
        assertEquals(AapEvent.Control(0x16, 0x01, 0x05), Aap.parse(Aap.hex("04 00 04 00 09 00 16 01 05 00 00")))
    }

    @Test fun parsesMetadata() {
        val strings = listOf("\u0004", "My AirPods Pro", "A3063", "Apple Inc.", "SERIAL1", "1.2.3", "1.2.3", "1.0.0", "updater", "LS", "RS")
        val bytes = Aap.hex("04 00 04 00 1D 00 02 FA 00") + strings.joinToString("\u0000", postfix = "\u0000").toByteArray()
        val m = Aap.parse(bytes) as AapEvent.Metadata
        assertEquals("My AirPods Pro", m.name)
        assertEquals("A3063", m.modelNumber)
        assertEquals("SERIAL1", m.serialNumber)
        assertEquals("1.2.3", m.firmware)
        assertEquals("RS", m.rightSerial)
    }

    @Test fun parsesHeadTrackingSample() {
        val p = ByteArray(72).also {
            it[0] = 4; it[2] = 4; it[4] = 0x17
            it[45] = 0x10; it[46] = 0x27          // o2 = 10000
            it[47] = 0xF0.toByte(); it[48] = 0xD8.toByte() // o3 = -10000
        }
        val e = Aap.parse(p) as AapEvent.HeadTracking
        assertEquals(10000, e.o2)
        assertEquals(-10000, e.o3)
    }

    @Test fun truncatedBatteryIsUnknown() {
        assertTrue(Aap.parse(Aap.hex("04 00 04 00 04 00 03 02 01")) is AapEvent.Unknown)
    }
}
