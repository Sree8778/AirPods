package dev.podbridge.protocol

/**
 * Apple Accessory Protocol (AAP) — the private control channel AirPods expose over classic
 * Bluetooth L2CAP, PSM 0x1001. Packet layouts follow the community reverse-engineering
 * (tyalie/AAP-Protocol-Definition, LibrePods docs). Everything here is pure Kotlin so it is unit-testable.
 *
 * General shape of a data packet:  04 00 04 00 | opcode (u16 LE) | payload...
 */
object Aap {
    const val PSM = 0x1001

    val HANDSHAKE = hex("00 00 04 00 01 00 02 00 00 00 00 00 00 00 00 00")

    /** Turns on features AirPods only enable for hosts that ask (Conversational Awareness, Adaptive, ...). */
    val SET_FEATURE_FLAGS = hex("04 00 04 00 4D 00 D7 00 00 00 00 00 00 00")

    /** Subscribes to all notifications (battery, ear detection, setting changes, ...). */
    val REQUEST_NOTIFICATIONS = hex("04 00 04 00 0F 00 FF FF FF FF")

    val START_HEAD_TRACKING = hex("04 00 04 00 17 00 00 00 10 00 10 00 08 A1 02 42 0B 08 0E 10 02 1A 05 01 40 9C 00 00")
    val STOP_HEAD_TRACKING = hex("04 00 04 00 17 00 00 00 10 00 11 00 08 7E 10 02 42 0B 08 4E 10 02 1A 05 01 00 00 00 00")
    /** Alternate variants some firmware responds to instead. */
    val START_HEAD_TRACKING_ALT = hex("04 00 04 00 17 00 00 00 10 00 0F 00 08 73 42 0B 08 10 10 02 1A 05 01 40 9C 00 00")
    val STOP_HEAD_TRACKING_ALT = hex("04 00 04 00 17 00 00 00 10 00 0F 00 08 75 42 0B 08 10 10 02 1A 05 01 00 00 00 00")

    // Opcodes
    const val OP_BATTERY = 0x04
    const val OP_EAR_DETECTION = 0x06
    const val OP_CONTROL = 0x09
    const val OP_HEAD_TRACKING = 0x17
    const val OP_STEM_PRESS = 0x19
    const val OP_RENAME = 0x1A
    const val OP_METADATA = 0x1D
    const val OP_CONVERSATION_AWARENESS = 0x4B

    fun controlCommand(identifier: Int, v1: Int, v2: Int = 0, v3: Int = 0, v4: Int = 0): ByteArray =
        byteArrayOf(0x04, 0x00, 0x04, 0x00, OP_CONTROL.toByte(), 0x00,
            identifier.toByte(), v1.toByte(), v2.toByte(), v3.toByte(), v4.toByte())

    fun setListeningMode(mode: ListeningMode) = controlCommand(Control.LISTENING_MODE, mode.code)

    fun setConversationalAwareness(enabled: Boolean) =
        controlCommand(Control.CONVERSATIONAL_AWARENESS, if (enabled) 0x01 else 0x02)

    /** Which modes a long-press on the stem cycles through. */
    fun setListeningModeCycle(modes: Set<ListeningMode>) =
        controlCommand(Control.LISTENING_MODE_CYCLE, ListeningMode.mask(modes))

    fun rename(name: String): ByteArray {
        val bytes = name.toByteArray(Charsets.UTF_8).take(32).toByteArray()
        return byteArrayOf(0x04, 0x00, 0x04, 0x00, OP_RENAME.toByte(), 0x00, 0x01, bytes.size.toByte(), 0x00) + bytes
    }

    fun parse(packet: ByteArray): AapEvent {
        if (packet.size < 6 || packet.u(0) != 0x04 || packet.u(1) != 0x00) return AapEvent.Unknown(-1, packet)
        val opcode = packet.u(4) or (packet.u(5) shl 8)
        return when (opcode) {
            OP_BATTERY -> parseBattery(packet) ?: AapEvent.Unknown(opcode, packet)
            OP_EAR_DETECTION ->
                if (packet.size >= 8) AapEvent.EarDetection(EarState.of(packet.u(6)), EarState.of(packet.u(7)))
                else AapEvent.Unknown(opcode, packet)
            OP_CONTROL ->
                if (packet.size >= 8) AapEvent.Control(packet.u(6), packet.u(7), if (packet.size >= 9) packet.u(8) else 0)
                else AapEvent.Unknown(opcode, packet)
            OP_CONVERSATION_AWARENESS ->
                if (packet.size >= 10) AapEvent.ConversationActivity(packet.u(9)) else AapEvent.Unknown(opcode, packet)
            OP_HEAD_TRACKING ->
                // Same opcode carries heart-rate service announcements, which can be just as long.
                if (packet.size >= 70 && !HeartRate.isServiceMetadata(packet)) AapEvent.HeadTracking(
                    o1 = packet.s16(43), o2 = packet.s16(45), o3 = packet.s16(47),
                    horizontalAccel = packet.s16(51), verticalAccel = packet.s16(53),
                ) else AapEvent.Unknown(opcode, packet)
            OP_STEM_PRESS ->
                if (packet.size >= 8) AapEvent.StemPress(packet.u(6), packet.u(7)) else AapEvent.Unknown(opcode, packet)
            OP_METADATA -> parseMetadata(packet) ?: AapEvent.Unknown(opcode, packet)
            SmartRouting.OP_CONNECTED_DEVICES ->
                SmartRouting.parseConnectedDevices(packet)?.let { AapEvent.ConnectedHosts(it) } ?: AapEvent.Unknown(opcode, packet)
            SmartRouting.OP_AUDIO_SOURCE ->
                SmartRouting.parseAudioSource(packet)?.let { (mac, type) -> AapEvent.AudioSource(mac, type) } ?: AapEvent.Unknown(opcode, packet)
            SmartRouting.OP_SMART_ROUTING_RESP ->
                SmartRouting.parseRoutingResponse(packet)?.let { AapEvent.Routing(it) } ?: AapEvent.Unknown(opcode, packet)
            else -> AapEvent.Unknown(opcode, packet)
        }
    }

    /** 04 00 04 00 04 00 | count | count × (component, 0x01, level, status, 0x01) */
    private fun parseBattery(p: ByteArray): AapEvent.Battery? {
        if (p.size < 7) return null
        val count = p.u(6)
        if (p.size < 7 + count * 5) return null
        val entries = (0 until count).map { i ->
            val o = 7 + i * 5
            BatteryEntry(
                component = BatteryComponent.of(p.u(o)),
                level = p.u(o + 2),
                status = BatteryStatus.of(p.u(o + 3)),
            )
        }
        return AapEvent.Battery(entries)
    }

    /**
     * 04 00 04 00 1D 00 | binary prefix … 00 | NUL-separated UTF-8 strings.
     * The first string after the prefix is a short binary tag and is skipped; then:
     * name, model number, manufacturer, serial, firmware, firmware 2, hardware revision,
     * updater id, left serial, right serial, …
     */
    private fun parseMetadata(p: ByteArray): AapEvent.Metadata? {
        if (p.size < 8) return null
        var i = 6
        while (i < p.size && p[i].toInt() != 0) i++
        if (i >= p.size) return null
        val strings = p.copyOfRange(i + 1, p.size).toString(Charsets.UTF_8).split('\u0000')
        val fields = strings.drop(1)
        fun f(n: Int) = fields.getOrNull(n)?.takeIf { s -> s.isNotBlank() && s.all { it.code >= 0x20 } }
        return AapEvent.Metadata(
            name = f(0), modelNumber = f(1), manufacturer = f(2), serialNumber = f(3),
            firmware = f(4), firmware2 = f(5), hardwareRevision = f(6),
            leftSerial = f(8), rightSerial = f(9),
        )
    }

    fun hex(s: String): ByteArray =
        s.split(' ').filter { it.isNotBlank() }.map { it.toInt(16).toByte() }.toByteArray()

    fun ByteArray.toHex(): String = joinToString(" ") { "%02X".format(it) }

    private fun ByteArray.u(i: Int): Int = this[i].toInt() and 0xFF
    private fun ByteArray.s16(i: Int): Int = ((this[i + 1].toInt() shl 8) or (this[i].toInt() and 0xFF)).toShort().toInt()
}

/** Identifiers for opcode 0x09 control commands. */
object Control {
    const val MIC_MODE = 0x01
    const val EAR_DETECTION = 0x0A
    const val LISTENING_MODE = 0x0D
    const val CLICK_HOLD_MODE = 0x16          // v1 = right bud, v2 = left bud: 0x01 noise control, 0x05 voice assistant
    const val PRESS_SPEED = 0x17              // 0 default, 1 slower, 2 slowest
    const val PRESS_HOLD_DURATION = 0x18      // 0 default, 1 shorter, 2 shortest
    const val LISTENING_MODE_CYCLE = 0x1A     // bitmask, see ListeningMode.cycleBit
    const val ONE_BUD_ANC = 0x1B              // 1 on, 2 off
    const val CHIME_VOLUME = 0x1F             // 0..100
    const val AUTO_CONNECT = 0x20
    const val VOLUME_SWIPE_INTERVAL = 0x23    // 0 default, 1 longer, 2 longest
    const val VOLUME_SWIPE = 0x25             // 1 on, 2 off
    const val ADAPTIVE_VOLUME = 0x26          // personalised volume: 1 on, 2 off
    const val CONVERSATIONAL_AWARENESS = 0x28 // 1 on, 2 off
    const val ADAPTIVE_STRENGTH = 0x2E        // 0..100
    const val ALLOW_OFF_OPTION = 0x34         // "Off" listening mode allowed: 1 on, 2 off (iOS: Accessibility)
    const val SLEEP_DETECTION = 0x35

    const val CLICK_HOLD_NOISE_CONTROL = 0x01
    const val CLICK_HOLD_ASSISTANT = 0x05
}

enum class ListeningMode(val code: Int, val cycleBit: Int, val label: String) {
    OFF(0x01, 0x01, "Off"),
    NOISE_CANCELLATION(0x02, 0x02, "Noise Cancellation"),
    TRANSPARENCY(0x03, 0x04, "Transparency"),
    ADAPTIVE(0x04, 0x08, "Adaptive");

    companion object {
        fun of(code: Int) = entries.firstOrNull { it.code == code }
        fun mask(modes: Set<ListeningMode>) = modes.fold(0) { acc, m -> acc or m.cycleBit }
        fun fromMask(mask: Int) = entries.filter { mask and it.cycleBit != 0 }.toSet()
    }
}

enum class BatteryComponent(val code: Int) {
    RIGHT(0x02), LEFT(0x04), CASE(0x08), UNKNOWN(-1);
    companion object { fun of(c: Int) = entries.firstOrNull { it.code == c } ?: UNKNOWN }
}

enum class BatteryStatus(val code: Int) {
    CHARGING(0x01), DISCHARGING(0x02), DISCONNECTED(0x04), UNKNOWN(-1);
    companion object { fun of(c: Int) = entries.firstOrNull { it.code == c } ?: UNKNOWN }
}

enum class EarState(val code: Int) {
    IN_EAR(0x00), OUT_OF_EAR(0x01), IN_CASE(0x02), UNKNOWN(-1);
    companion object { fun of(c: Int) = entries.firstOrNull { it.code == c } ?: UNKNOWN }
}

data class BatteryEntry(val component: BatteryComponent, val level: Int, val status: BatteryStatus)

sealed interface AapEvent {
    data class Battery(val entries: List<BatteryEntry>) : AapEvent
    /** Primary = the pod currently acting as the Bluetooth master; secondary = the other one. */
    data class EarDetection(val primary: EarState, val secondary: EarState) : AapEvent
    data class Control(val identifier: Int, val value: Int, val value2: Int = 0) : AapEvent
    /**
     * Conversational Awareness: the AirPods detected you talking. On iPhone the *phone* lowers the
     * volume, so on Android we have to do it ourselves. 1-2 = started speaking, 3 = stopped,
     * 6-9 = returning to normal.
     */
    data class ConversationActivity(val level: Int) : AapEvent
    /** Raw head-orientation sample (signed 16-bit values). */
    data class HeadTracking(val o1: Int, val o2: Int, val o3: Int, val horizontalAccel: Int, val verticalAccel: Int) : AapEvent
    /** type: 5 single, 6 double, 7 triple, 8 long. bud: 1 left, 2 right. */
    data class StemPress(val type: Int, val bud: Int) : AapEvent
    data class Metadata(
        val name: String?, val modelNumber: String?, val manufacturer: String?, val serialNumber: String?,
        val firmware: String?, val firmware2: String?, val hardwareRevision: String?,
        val leftSerial: String?, val rightSerial: String?,
    ) : AapEvent
    /** Hosts the AirPods are currently connected to (this phone included). */
    data class ConnectedHosts(val hosts: List<SmartRouting.Host>) : AapEvent
    /** Which host is playing audio right now. */
    data class AudioSource(val mac: String, val type: SmartRouting.AudioType) : AapEvent
    /** A message from another host, e.g. an iPad taking the AirPods over. */
    data class Routing(val message: SmartRouting.RoutingMessage) : AapEvent
    class Unknown(val opcode: Int, val raw: ByteArray) : AapEvent
}
