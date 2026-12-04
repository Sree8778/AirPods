package dev.podbridge.protocol

/**
 * Decoded Apple "proximity pairing" advertisement (type 0x07) broadcast by AirPods.
 *
 * Battery levels in this advert are coarse (steps of 10%) and are null when unknown / disconnected.
 * The control channel (AAP) gives exact values once connected; this is the fallback that works
 * on any phone without any special access.
 */
data class ProximityInfo(
    val modelId: Int,
    val leftBattery: Int?,
    val rightBattery: Int?,
    val caseBattery: Int?,
    val leftCharging: Boolean,
    val rightCharging: Boolean,
    val caseCharging: Boolean,
    val leftInEar: Boolean,
    val rightInEar: Boolean,
    val lidOpen: Boolean,
    val rssi: Int,
) {
    val model: AirPodsModel? get() = AirPodsModel.fromId(modelId)
    val modelName: String get() = model?.displayName ?: "Unknown model 0x%04X".format(modelId)
}

object ProximityParser {
    const val APPLE_COMPANY_ID = 0x004C
    const val TYPE_PROXIMITY_PAIRING = 0x07

    /**
     * @param data manufacturer-specific data for company 0x004C, *without* the 2-byte company id
     *             (which is what [android.bluetooth.le.ScanRecord.getManufacturerSpecificData] returns).
     */
    fun parse(data: ByteArray, rssi: Int): ProximityInfo? {
        if (data.size < 9) return null
        if (data.u(0) != TYPE_PROXIMITY_PAIRING) return null

        val modelId = (data.u(3) shl 8) or data.u(4)
        val status = data.u(5)
        // Bit 0x20 set => the left pod is the "primary" one that is broadcasting.
        // When it is clear, nibble order and in-ear bits are swapped ("flipped").
        val flipped = (status and 0x20) == 0

        val pods = data.u(6)
        val hi = pods shr 4
        val lo = pods and 0x0F
        val leftRaw = if (flipped) hi else lo
        val rightRaw = if (flipped) lo else hi

        val chargeAndCase = data.u(7)
        val chargeFlags = chargeAndCase shr 4
        val caseRaw = chargeAndCase and 0x0F

        val leftCharging = chargeFlags and (if (flipped) 0x02 else 0x01) != 0
        val rightCharging = chargeFlags and (if (flipped) 0x01 else 0x02) != 0
        val caseCharging = chargeFlags and 0x04 != 0

        // 0x02 = primary pod in ear, 0x08 = secondary pod in ear.
        val leftInEar = status and (if (flipped) 0x08 else 0x02) != 0
        val rightInEar = status and (if (flipped) 0x02 else 0x08) != 0

        // Best-effort: bit 0x08 of the lid byte is set while the lid is closed.
        val lidOpen = (data.u(8) and 0x08) == 0

        return ProximityInfo(
            modelId = modelId,
            leftBattery = level(leftRaw),
            rightBattery = level(rightRaw),
            caseBattery = level(caseRaw),
            leftCharging = leftCharging,
            rightCharging = rightCharging,
            caseCharging = caseCharging,
            leftInEar = leftInEar,
            rightInEar = rightInEar,
            lidOpen = lidOpen,
            rssi = rssi,
        )
    }

    /** Nibble 0..10 maps to 0..100 %, 15 means "not available". */
    private fun level(nibble: Int): Int? = if (nibble in 0..10) nibble * 10 else null

    private fun ByteArray.u(i: Int): Int = this[i].toInt() and 0xFF
}
