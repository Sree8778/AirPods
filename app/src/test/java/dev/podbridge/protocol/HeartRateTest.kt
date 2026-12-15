package dev.podbridge.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HeartRateTest {
    private val prefix = Aap.hex("04 00 04 00 17 00 00 00 10 00")

    private fun frame(body: ByteArray) = prefix + byteArrayOf(body.size.toByte(), (body.size shr 8).toByte()) + body

    private fun payload(bpm: Int, tail: Triple<Int, Int, Int> = Triple(0x10, 0, 0)) = ByteArray(18).also {
        it[1] = bpm.toByte(); it[15] = tail.first.toByte(); it[16] = tail.second.toByte(); it[17] = tail.third.toByte()
    }

    private fun reading(bpm: Int, service: Int = 19, logType: Long = 1, tail: Triple<Int, Int, Int> = Triple(0x10, 0, 0)) = frame(
        Proto.varint(1, 7) + Proto.varint(2, logType) +
            Proto.bytes(12, Proto.varint(1, service.toLong()) + Proto.bytes(3, payload(bpm, tail)))
    )

    private fun announce(service: Int, name: String) = frame(
        Proto.varint(1, 1) + Proto.bytes(4, Proto.varint(1, service.toLong()) + Proto.bytes(2, name.encodeToByteArray()))
    )

    @Test fun readsHeartRateFromDefaultService() = assertEquals(72, HeartRate.Decoder().feed(reading(72)))

    @Test fun learnsAnnouncedService() {
        val d = HeartRate.Decoder()
        assertNull(d.feed(announce(23, "HeartRateService")))
        assertEquals(23, d.targetService())
        assertTrue(d.serviceAnnounced)
        assertEquals(65, d.feed(reading(65, service = 23)))
        assertNull(d.feed(reading(65, service = 19)))  // the old id no longer counts
    }

    @Test fun neverTargetsHidService() {
        val d = HeartRate.Decoder()
        d.feed(announce(19, "HostLibHID"))
        assertNull(d.targetService())
        assertNull(d.feed(reading(70)))
    }

    @Test fun rejectsImplausibleOrMalformedReadings() {
        val d = HeartRate.Decoder()
        assertNull(d.feed(reading(250)))
        assertNull(d.feed(reading(20)))
        assertNull(d.feed(reading(70, tail = Triple(0x55, 0x55, 0x55))))
        assertNull(d.feed(reading(70, logType = 2)))
        assertNull(d.feed(Aap.hex("04 00 04 00 17 00 00 00 10 00 FF 00 08")))
    }

    @Test fun startAndStopFramesRoundTrip() {
        val start = HeartRate.control(23, 9059, start = true)
        assertTrue(HeartRate.isSensorFrame(start))
        assertEquals(start.size - 12, (start[10].toInt() and 0xFF) or (start[11].toInt() shl 8))
        assertTrue(start.takeLast(5) == listOf<Byte>(0x01, 0x40, 0x42, 0x0F, 0x00))   // 1 000 000 µs
        assertTrue(HeartRate.control(23, 9060, start = false).takeLast(4).all { it == 0.toByte() })
    }

    @Test fun metadataFramesAreNotHeadTracking() {
        assertTrue(HeartRate.isServiceMetadata(announce(23, "HeartRateService")))
        assertFalse(HeartRate.isServiceMetadata(reading(70)))
    }
}
