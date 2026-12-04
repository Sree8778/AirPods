package dev.podbridge.protocol

/**
 * Model IDs as they appear in bytes 3-4 of Apple's "proximity pairing" BLE advert (big-endian).
 * Sourced from community reverse-engineering (OpenPods / CAPod / LibrePods). Unknown IDs are shown
 * raw in the app's diagnostics so new models (e.g. AirPods Pro 3) can be added once seen.
 */
enum class AirPodsModel(val id: Int, val displayName: String, val hasAnc: Boolean) {
    AIRPODS_1(0x0220, "AirPods (1st gen)", false),
    AIRPODS_2(0x0F20, "AirPods (2nd gen)", false),
    AIRPODS_3(0x1320, "AirPods (3rd gen)", false),
    AIRPODS_4(0x1920, "AirPods 4", false),
    AIRPODS_4_ANC(0x1B20, "AirPods 4 (ANC)", true),
    AIRPODS_PRO(0x0E20, "AirPods Pro", true),
    AIRPODS_PRO_2(0x1420, "AirPods Pro 2", true),
    AIRPODS_PRO_2_USBC(0x2420, "AirPods Pro 2 (USB-C)", true),
    AIRPODS_PRO_3(0x2720, "AirPods Pro 3", true),
    AIRPODS_MAX(0x0A20, "AirPods Max", true),
    AIRPODS_MAX_USBC(0x1F20, "AirPods Max (USB-C)", true);

    companion object {
        fun fromId(id: Int): AirPodsModel? = entries.firstOrNull { it.id == id }
    }
}
