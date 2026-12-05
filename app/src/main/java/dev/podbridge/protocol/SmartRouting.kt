package dev.podbridge.protocol

/**
 * Multi-device "smart routing": how hosts (iPhone, iPad, Mac … and now this phone) take turns
 * owning a pair of AirPods. Layouts follow the community reverse-engineering in the LibrePods docs.
 *
 *  - 0x09/0x06 control: "this host owns the connection" (01) / "doesn't" (00)
 *  - 0x10 SMART_ROUTING: host → other host (relayed by the AirPods), e.g. "Hijackv2" takeover
 *  - 0x11 SMART_ROUTING_RESP: other host → us, e.g. "audioRoutingSetOwnershipToFalse"
 *  - 0x2E CONNECTED_DEVICES: which hosts the AirPods are connected to
 *  - 0x0E AUDIO_SOURCE: which host is currently playing audio (none / call / media)
 */
object SmartRouting {
    const val OP_AUDIO_SOURCE = 0x0E
    const val OP_SMART_ROUTING = 0x10
    const val OP_SMART_ROUTING_RESP = 0x11
    const val OP_CONNECTED_DEVICES = 0x2E
    const val CTL_OWNS_CONNECTION = 0x06

    /** Note: "doesn't own" is 0x00 here, not the usual 0x02. */
    fun ownsConnection(own: Boolean) = Aap.controlCommand(CTL_OWNS_CONNECTION, if (own) 0x01 else 0x00)

    /** Ask [targetMac] (another host) to give up the AirPods to us. */
    fun hijackRequest(targetMac: String): ByteArray = packet(targetMac) {
        bytes(0x62, 0x00, 0x01, 0xE5)
        key("localscore"); bytes(0x30, 0x64)
        key("reason"); key("Hijackv2")
        key("audioRoutingScore"); bytes(0x31, 0x2D, 0x01)
        key("audioRoutingSetOwnershipToFalse"); bytes(0x01)
        key("remotescore"); bytes(0xA5)
    }

    /** "Move back": we were taken over and the user tapped our banner to reclaim the AirPods. */
    fun reverseRequest(targetMac: String): ByteArray = packet(targetMac) {
        bytes(0x59, 0x00, 0x01, 0xE3)
        key("audioRoutingSetOwnershipToFalse"); bytes(0x01)
        key("audioRoutingShowReverseUI"); bytes(0x01)
        key("reason"); key("ReverseBannerTapped")
    }

    data class Host(val mac: String, val info1: Int, val info2: Int)

    enum class AudioType { NONE, CALL, MEDIA, UNKNOWN }

    /** 04 00 04 00 2E 00 ?? ?? | count | count × (MAC[6] in order, info1, info2) */
    fun parseConnectedDevices(p: ByteArray): List<Host>? {
        if (p.size < 9) return null
        val count = p.u(8)
        val hosts = mutableListOf<Host>()
        for (i in 0 until count) {
            val o = 9 + i * 8
            if (o + 8 > p.size) break
            hosts += Host(mac(p, o, reversed = false), p.u(o + 6), p.u(o + 7))
        }
        return hosts
    }

    /** 04 00 04 00 0E 00 | MAC[6] reversed | type (0 none, 1 call, 2 media) */
    fun parseAudioSource(p: ByteArray): Pair<String, AudioType>? {
        if (p.size < 13) return null
        val type = when (p.u(12)) { 0 -> AudioType.NONE; 1 -> AudioType.CALL; 2 -> AudioType.MEDIA; else -> AudioType.UNKNOWN }
        return mac(p, 6, reversed = true) to type
    }

    data class RoutingMessage(val senderMac: String, val deviceType: String?, val ownershipToFalse: Boolean, val reverseTapped: Boolean)

    /** 04 00 04 00 11 00 | sender MAC[6] reversed | key/value blob (ASCII keys) */
    fun parseRoutingResponse(p: ByteArray): RoutingMessage? {
        if (p.size < 12) return null
        val text = String(p, Charsets.ISO_8859_1)
        val type = listOf("iPad", "Mac", "iPhone", "Linux", "Android").firstOrNull { text.contains(it) }
        return RoutingMessage(
            senderMac = mac(p, 6, reversed = true),
            deviceType = type,
            ownershipToFalse = text.contains("SetOwnershipToFalse"),
            reverseTapped = text.contains("ReverseBannerTapped"),
        )
    }

    // ── helpers ──

    private class Builder {
        val out = ArrayList<Byte>()
        fun bytes(vararg b: Int) { b.forEach { out += it.toByte() } }
        /** ASCII key with its type/length prefix byte (0x40 + length). */
        fun key(s: String) { bytes(0x40 + s.length); s.forEach { out += it.code.toByte() } }
    }

    private fun packet(targetMac: String, body: Builder.() -> Unit): ByteArray {
        val b = Builder()
        b.bytes(0x04, 0x00, 0x04, 0x00, OP_SMART_ROUTING, 0x00)
        macBytes(targetMac).reversed().forEach { b.out += it }
        b.body()
        return b.out.toByteArray()
    }

    fun macBytes(mac: String): List<Byte> = mac.split(':').map { it.toInt(16).toByte() }

    private fun mac(p: ByteArray, o: Int, reversed: Boolean): String {
        val parts = (0 until 6).map { "%02X".format(p.u(o + it)) }
        return (if (reversed) parts.reversed() else parts).joinToString(":")
    }

    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xFF
}
