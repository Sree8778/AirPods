package dev.podbridge.data

import dev.podbridge.protocol.ListeningMode

/**
 * What a model can do, so screens only show controls that work. Based on Apple's feature lists per
 * model. When the model isn't known yet everything is shown (as before), so nothing disappears
 * while the AirPods are still identifying themselves.
 */
data class ModelFeatures(
    /** Noise modes in display order; empty = no noise control (e.g. AirPods 4 without ANC). */
    val modes: List<ListeningMode>,
    val conversationAwareness: Boolean,
    val personalisedVolume: Boolean,
    val headGestures: Boolean,
    /** Press-and-hold can be set to noise control or the voice assistant. */
    val pressAndHold: Boolean,
    /** One battery (AirPods Max) instead of left, right and case. */
    val singleBattery: Boolean,
    val earTips: Boolean,
) {
    val noiseControl: Boolean get() = modes.isNotEmpty()

    companion object {
        private val ALL_MODES = listOf(ListeningMode.OFF, ListeningMode.TRANSPARENCY, ListeningMode.ADAPTIVE, ListeningMode.NOISE_CANCELLATION)
        private val CLASSIC_MODES = listOf(ListeningMode.OFF, ListeningMode.TRANSPARENCY, ListeningMode.NOISE_CANCELLATION)

        val EVERYTHING = ModelFeatures(ALL_MODES, true, true, true, true, singleBattery = false, earTips = true)
        private val BASIC = ModelFeatures(emptyList(), false, false, false, false, singleBattery = false, earTips = false)

        /** [model] is an exact model name (from the model number or the BLE broadcast), or null. */
        fun of(model: String?): ModelFeatures {
            val m = model?.lowercase() ?: return EVERYTHING
            return when {
                "max" in m -> ModelFeatures(CLASSIC_MODES, false, true, false, false, singleBattery = true, earTips = false)
                "pro 2" in m || "pro 3" in m -> EVERYTHING
                "pro" in m -> ModelFeatures(CLASSIC_MODES, false, true, false, true, singleBattery = false, earTips = true)
                "4" in m && "anc" in m -> EVERYTHING.copy(earTips = false)
                "4" in m -> BASIC.copy(headGestures = true)
                "3rd" in m || "1st" in m || "2nd" in m -> BASIC
                else -> EVERYTHING
            }
        }
    }
}

/** The model the AirPods identified themselves as: their model number, else their BLE broadcast. */
val PodState.detectedModel: String? get() = ModelNames.fromModelNumber(info.modelNumber) ?: bleModelName

/** The exact model, if known: the one you picked in My AirPods, else the detected one. */
val PodState.exactModel: String? get() = Profiles.userModelFor(deviceAddress) ?: detectedModel
val PodState.features: ModelFeatures get() = ModelFeatures.of(exactModel)
