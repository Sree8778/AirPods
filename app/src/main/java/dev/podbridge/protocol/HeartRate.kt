/*
 * PodBridge — heart rate from AirPods Pro 3.
 *
 * Protocol knowledge from LibrePods' experimental heart-rate work
 * (github.com/librepods-org/librepods, pull request 702, GPL-3.0) and the RTBuddy probe it is based on
 * (github.com/tomppi/airpods_rtbuddy_v37_probe). Reimplemented here; see THIRD_PARTY_NOTICES.md.
 */
package dev.podbridge.protocol

import dev.podbridge.protocol.Aap.hex

/**
 * Heart rate travels in "RTBuddy" sensor frames: AAP opcode 0x17 with descriptor 00 00 10 00, a
 * little-endian length, then a protobuf message. Head tracking uses the same opcode.
 *
 * Start sequence (as validated on AirPods Pro 3):
 * 1. Open AAP services 0 and 4 with protocol version 3 and announce capabilities.
 * 2. Wait for the frame that names "HeartRateService" and gives its service id (19 if never sent).
 * 3. Turn on the heart-rate monitor setting (control 0x30).
 * 4. Ask that service for one reading per second; readings then arrive about every second.
 */
object HeartRate {
    val CONNECT_SERVICE_0 = hex("00 00 00 00 01 00 03 00 00 00 00 00 00 00 00 00")
    val CAPABILITIES_SERVICE_0 = hex("04 00 00 00 01 00 00")
    val CONNECT_SERVICE_4 = hex("00 00 04 00 01 00 03 00 00 00 00 00 00 00 00 00")
    val CAPABILITIES_SERVICE_4 = hex("04 00 04 00 01 00 00")

    /** Control id of the heart-rate monitor setting (1 on, 2 off). */
    const val CONTROL_HRM = 0x30
    const val LEGACY_SERVICE = 19
    const val MIN_BPM = 30
    const val MAX_BPM = 220

    private val FRAME_PREFIX = hex("04 00 04 00 17 00 00 00 10 00")
    private const val HEADER = 12
    private val SERVICE_MARKER = "HeartRateService".encodeToByteArray()
    private val NOT_HEART_MARKER = "HostLibHID".encodeToByteArray()

    /** A heart-rate request: interval 1 s to start, 0 to stop. */
    fun control(serviceId: Int, sequence: Int, start: Boolean): ByteArray {
        val interval = if (start) 1_000_000 else 0
        val setting = byteArrayOf(0x01) + le32(interval)
        val command = Proto.varint(1, serviceId.toLong()) + Proto.varint(2, 2) + Proto.bytes(3, setting)
        val body = Proto.varint(1, sequence.toLong()) + Proto.bytes(8, command)
        return FRAME_PREFIX + byteArrayOf((body.size and 0xFF).toByte(), (body.size shr 8).toByte()) + body
    }

    /** True for RTBuddy frames that carry heart-rate service metadata (never head-tracking data). */
    fun isServiceMetadata(packet: ByteArray): Boolean =
        isSensorFrame(packet) && (packet.contains(SERVICE_MARKER) || packet.contains(NOT_HEART_MARKER))

    fun isSensorFrame(packet: ByteArray): Boolean =
        packet.size >= HEADER && FRAME_PREFIX.indices.all { packet[it] == FRAME_PREFIX[it] }

    /**
     * Decodes heart-rate frames for one connection. Keeps the service id the AirPods announce and
     * applies strict checks so start-up and control frames are never read as a pulse.
     */
    class Decoder {
        @Volatile var serviceId: Int? = null
            private set
        @Volatile var serviceAnnounced = false
            private set
        private val notHeart = mutableSetOf<Int>()

        fun reset() { serviceId = null; serviceAnnounced = false; notHeart.clear() }

        /** Service to ask for readings: the announced one, else the usual id 19. */
        fun targetService(): Int? = serviceId ?: LEGACY_SERVICE.takeUnless { it in notHeart }

        /** Returns the heart rate in this frame, or null. Also learns the service id. */
        fun feed(packet: ByteArray): Int? {
            if (!isSensorFrame(packet)) return null
            val length = (packet[10].toInt() and 0xFF) or ((packet[11].toInt() and 0xFF) shl 8)
            if (HEADER + length > packet.size) return null
            val end = HEADER + length
            val top = Proto.parse(packet, HEADER, end) ?: return null
            val metadata = learnServices(packet, top)
            val logType = top.varint(2)?.toInt()
            var bpm: Int? = null
            for (f in top.fields) {
                if (f.wire != Proto.LEN || f.number !in COMMAND_FIELDS || (f.start to f.end) in metadata) continue
                bpm = findReading(packet, f.start, f.end, 0)
                if (bpm != null) break
            }
            return bpm?.takeIf { logType == 1 || logType == 3 }
        }

        private fun learnServices(data: ByteArray, top: Proto.Message): Set<Pair<Int, Int>> {
            val records = mutableSetOf<Pair<Int, Int>>()
            for (f in top.fields) {
                if (f.wire != Proto.LEN) continue
                val record = Proto.parse(data, f.start, f.end) ?: continue
                val id = record.varint(1)?.toInt() ?: continue
                val meta = record.fields.filter { it.number == 2 && it.wire == Proto.LEN }
                if (meta.isEmpty()) continue
                val isHeart = meta.any { data.contains(SERVICE_MARKER, it.start, it.end) }
                val isOther = meta.any { data.contains(NOT_HEART_MARKER, it.start, it.end) }
                if (isHeart || isOther) records += f.start to f.end
                if (isOther) { notHeart += id; if (serviceId == id) serviceId = null }
                else if (isHeart) { serviceId = id; serviceAnnounced = true }
            }
            return records
        }

        private fun isHeartService(id: Int) = serviceId?.let { it == id } ?: (id == LEGACY_SERVICE && id !in notHeart)

        private fun findReading(data: ByteArray, start: Int, end: Int, depth: Int): Int? {
            if (depth > 3) return null
            val msg = Proto.parse(data, start, end) ?: return null
            val service = msg.varint(1)?.toInt()
            if (service != null && isHeartService(service)) {
                for (f in msg.fields) if (f.number == 3 && f.wire == Proto.LEN) {
                    payloadBpm(data, f.start, f.end, 0)?.let { return it }
                }
            }
            for (f in msg.fields) if (f.wire == Proto.LEN) findReading(data, f.start, f.end, depth + 1)?.let { return it }
            return null
        }

        /** The 18-byte reading: BPM at offset 1, a known status trailer at offset 15. */
        private fun payloadBpm(data: ByteArray, start: Int, end: Int, depth: Int): Int? {
            if (end - start == 18) {
                val bpm = data[start + 1].toInt() and 0xFF
                val tail = Triple(data[start + 15], data[start + 16], data[start + 17])
                if (bpm in MIN_BPM..MAX_BPM && tail in KNOWN_TAILS) return bpm
            }
            if (depth >= 3) return null
            val wrapper = Proto.parse(data, start, end) ?: return null
            for (f in wrapper.fields) if (f.wire == Proto.LEN) payloadBpm(data, f.start, f.end, depth + 1)?.let { return it }
            return null
        }
    }

    private val COMMAND_FIELDS = setOf(5, 7, 8, 9, 12)
    // Seen with one or both buds taking part in the measurement.
    private val KNOWN_TAILS = setOf(
        Triple(0x10, 0x00, 0x00), Triple(0x10, 0x00, 0x80), Triple(0x20, 0x00, 0x00),
        Triple(0x20, 0x80, 0x00), Triple(0x20, 0x02, 0x80), Triple(0x20, 0x82, 0x80),
    ).map { (a, b, c) -> Triple(a.toByte(), b.toByte(), c.toByte()) }.toSet()

    private fun le32(v: Int) = byteArrayOf(v.toByte(), (v shr 8).toByte(), (v shr 16).toByte(), (v shr 24).toByte())

    private fun ByteArray.contains(needle: ByteArray, start: Int = 0, end: Int = size): Boolean {
        if (end - start < needle.size) return false
        for (i in start..end - needle.size) if (needle.indices.all { this[i + it] == needle[it] }) return true
        return false
    }
}

/** Just enough protobuf to read and write RTBuddy frames, with strict bounds. */
internal object Proto {
    const val VARINT = 0
    const val LEN = 2

    class Field(val number: Int, val wire: Int, val value: Long, val start: Int, val end: Int)
    class Message(val fields: List<Field>) {
        fun varint(n: Int): Long? = fields.firstOrNull { it.number == n && it.wire == VARINT }?.value
    }

    fun parse(d: ByteArray, start: Int, end: Int): Message? {
        if (start < 0 || end > d.size || start > end) return null
        val fields = ArrayList<Field>()
        var i = start
        while (i < end) {
            if (fields.size >= 96) return null
            val (key, a) = readVarint(d, i, end) ?: return null
            i = a
            val number = (key ushr 3).toInt()
            if (number <= 0 || number > 4096) return null
            when ((key and 7).toInt()) {
                VARINT -> { val (v, b) = readVarint(d, i, end) ?: return null; fields += Field(number, VARINT, v, i, b); i = b }
                LEN -> {
                    val (len, b) = readVarint(d, i, end) ?: return null
                    if (len > end - b) return null
                    val e = b + len.toInt()
                    fields += Field(number, LEN, len, b, e); i = e
                }
                1 -> { if (end - i < 8) return null; fields += Field(number, 1, 0, i, i + 8); i += 8 }
                5 -> { if (end - i < 4) return null; fields += Field(number, 5, 0, i, i + 4); i += 4 }
                else -> return null
            }
        }
        return Message(fields)
    }

    private fun readVarint(d: ByteArray, start: Int, end: Int): Pair<Long, Int>? {
        var v = 0L; var shift = 0; var i = start
        while (i < end && shift < 64) {
            val b = d[i++].toInt() and 0xFF
            v = v or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return v to i
            shift += 7
        }
        return null
    }

    fun varint(field: Int, v: Long) = encode((field shl 3).toLong()) + encode(v)
    fun bytes(field: Int, v: ByteArray) = encode(((field shl 3) or 2).toLong()) + encode(v.size.toLong()) + v

    private fun encode(value: Long): ByteArray {
        var r = value; val out = ArrayList<Byte>()
        do { var b = (r and 0x7F).toInt(); r = r ushr 7; if (r != 0L) b = b or 0x80; out += b.toByte() } while (r != 0L)
        return out.toByteArray()
    }
}
