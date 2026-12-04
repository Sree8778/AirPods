package dev.podbridge.protocol

/**
 * Decides whether the Bluetooth link to the AirPods is healthy enough to play audio.
 *
 * The failure this catches: the AirPods chime and Android lists them as "Connected", but neither
 * media audio (A2DP) nor call audio (HFP) ever comes up, so the user has to open Bluetooth settings
 * and tap Connect by hand. It usually means Android's saved pairing is stale, and forgetting and
 * re-pairing fixes it. Pure Kotlin so it can be unit-tested.
 */
object LinkHealth {
    const val A2DP_SINK = "0000110b-0000-1000-8000-00805f9b34fb"
    const val HANDSFREE = "0000111e-0000-1000-8000-00805f9b34fb"
    const val HEADSET = "00001108-0000-1000-8000-00805f9b34fb"

    /** How long Android normally needs to bring audio up after the link appears. */
    const val GRACE_MS = 8_000L

    /**
     * @param uuids service UUIDs Android has cached for the device; null or empty means "not known yet".
     * @param audioConnected true if A2DP or the headset profile is connected.
     * @param linkUpForMs how long the Bluetooth link has been up.
     * @param podsInEar number of AirPods in an ear, or null when the control channel hasn't reported it.
     */
    fun evaluate(
        uuids: Collection<String>?,
        audioConnected: Boolean,
        linkUpForMs: Long,
        podsInEar: Int?,
    ): LinkIssue {
        if (audioConnected) return LinkIssue.NONE
        val known = uuids?.map { it.lowercase() }?.toSet().orEmpty()
        if (known.isNotEmpty() && known.none { it == A2DP_SINK || it == HANDSFREE || it == HEADSET }) {
            return LinkIssue.NO_AUDIO_SERVICES
        }
        if (linkUpForMs < GRACE_MS) return LinkIssue.NONE
        // AirPods sitting in an open case can be linked without audio; that's normal.
        if (podsInEar == 0) return LinkIssue.NONE
        return LinkIssue.AUDIO_NOT_CONNECTED
    }
}

enum class LinkIssue(val title: String, val advice: String) {
    NONE("", ""),
    AUDIO_NOT_CONNECTED(
        "Linked, but no audio",
        "Your AirPods are linked but Android didn't connect media or call audio. Open Bluetooth settings and " +
            "tap Connect. If this keeps happening, forget the AirPods there, reset them (hold the case button " +
            "about 15 seconds until the light flashes amber, then white) and pair them again.",
    ),
    NO_AUDIO_SERVICES(
        "Pairing is incomplete",
        "Android's saved pairing has no audio services for these AirPods, so they can't connect automatically. " +
            "Forget them in Bluetooth settings, reset them (hold the case button about 15 seconds until the light " +
            "flashes amber, then white) and pair them again.",
    ),
}
