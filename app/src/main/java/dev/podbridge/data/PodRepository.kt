package dev.podbridge.data

import dev.podbridge.protocol.AirPodsModel
import dev.podbridge.bt.AapConnection
import dev.podbridge.protocol.Aap
import dev.podbridge.protocol.Control
import dev.podbridge.protocol.HeadGestureDetector
import dev.podbridge.protocol.ListeningMode
import dev.podbridge.protocol.ProximityInfo
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

data class Battery(val level: Int?, val charging: Boolean = false)

data class DeviceInfo(
    val modelNumber: String? = null,
    val manufacturer: String? = null,
    val serialNumber: String? = null,
    val firmware: String? = null,
    val leftSerial: String? = null,
    val rightSerial: String? = null,
)

data class PodState(
    val deviceName: String? = null,
    val deviceAddress: String? = null,
    val bluetoothConnected: Boolean = false,
    val controlChannelConnected: Boolean = false,
    val controlChannelError: String? = null,
    val bleModelName: String? = null,
    val info: DeviceInfo = DeviceInfo(),
    val left: Battery = Battery(null),
    val right: Battery = Battery(null),
    val case: Battery = Battery(null),
    /** True when battery came from the exact AAP report rather than the coarse BLE advert. */
    val batteryExact: Boolean = false,
    /** Latest value of every 0x09 control setting the AirPods reported, as (v1, v2). */
    val controls: Map<Int, Pair<Int, Int>> = emptyMap(),
    val podsInEar: Int? = null,
    /** Last ear-detection report (primary, secondary); both IN_CASE means the AirPods were put away. */
    val earStates: Pair<dev.podbridge.protocol.EarState, dev.podbridge.protocol.EarState>? = null,
    val headTracking: Boolean = false,
    val headAngles: HeadGestureDetector.Angles? = null,
    val lastProximity: ProximityInfo? = null,
    /** Hosts the AirPods are connected to (MACs, this phone included). */
    val hosts: List<String> = emptyList(),
    /** Host currently playing audio, and what kind. */
    val audioSource: Pair<String, dev.podbridge.protocol.SmartRouting.AudioType>? = null,
    /** Set when another device took the AirPods from us (shown as "Moved to …"). */
    val movedToMac: String? = null,
    val log: List<String> = emptyList(),
) {
    /** True when the AirPods report this phone as owning the connection. */
    val ownsConnection: Boolean? get() = controls[dev.podbridge.protocol.SmartRouting.CTL_OWNS_CONNECTION]?.first?.let { it == 0x01 }

    val listeningMode: ListeningMode? get() = controls[Control.LISTENING_MODE]?.first?.let(ListeningMode::of)
    val conversationalAwareness: Boolean? get() = flag(Control.CONVERSATIONAL_AWARENESS)
    fun flag(id: Int): Boolean? = controls[id]?.first?.let { it == 0x01 }
    fun value(id: Int): Int? = controls[id]?.first

    val modelName: String
        get() = exactModel
            ?: deviceName?.takeIf { it.contains("Pro", true) }?.let { "AirPods Pro" } ?: "AirPods"
}

object ModelNames {
    private val table = mapOf(
        "A3063" to "AirPods Pro 3", "A3064" to "AirPods Pro 3", "A3065" to "AirPods Pro 3",
        "A2698" to "AirPods Pro 2", "A2699" to "AirPods Pro 2", "A2931" to "AirPods Pro 2", "A3047" to "AirPods Pro 2",
        "A3048" to "AirPods Pro 2", "A3049" to "AirPods Pro 2",
        "A2083" to "AirPods Pro", "A2084" to "AirPods Pro",
        "A1523" to "AirPods (1st gen)", "A1722" to "AirPods (1st gen)",
        "A2031" to "AirPods (2nd gen)", "A2032" to "AirPods (2nd gen)",
        "A2564" to "AirPods (3rd gen)", "A2565" to "AirPods (3rd gen)",
        "A3050" to "AirPods 4", "A3053" to "AirPods 4", "A3054" to "AirPods 4",
        "A3055" to "AirPods 4 (ANC)", "A3056" to "AirPods 4 (ANC)", "A3057" to "AirPods 4 (ANC)",
        "A2096" to "AirPods Max", "A3184" to "AirPods Max (USB-C)",
    )
    fun fromModelNumber(n: String?): String? = n?.let { table[it.trim()] }

    private val ble = mapOf(
        "A3063" to AirPodsModel.AIRPODS_PRO_3, "A3064" to AirPodsModel.AIRPODS_PRO_3, "A3065" to AirPodsModel.AIRPODS_PRO_3,
        "A2698" to AirPodsModel.AIRPODS_PRO_2, "A2699" to AirPodsModel.AIRPODS_PRO_2, "A2931" to AirPodsModel.AIRPODS_PRO_2,
        "A3047" to AirPodsModel.AIRPODS_PRO_2_USBC, "A3048" to AirPodsModel.AIRPODS_PRO_2_USBC, "A3049" to AirPodsModel.AIRPODS_PRO_2_USBC,
        "A2083" to AirPodsModel.AIRPODS_PRO, "A2084" to AirPodsModel.AIRPODS_PRO,
        "A1523" to AirPodsModel.AIRPODS_1, "A1722" to AirPodsModel.AIRPODS_1,
        "A2031" to AirPodsModel.AIRPODS_2, "A2032" to AirPodsModel.AIRPODS_2,
        "A2564" to AirPodsModel.AIRPODS_3, "A2565" to AirPodsModel.AIRPODS_3,
        "A3050" to AirPodsModel.AIRPODS_4, "A3053" to AirPodsModel.AIRPODS_4, "A3054" to AirPodsModel.AIRPODS_4,
        "A3055" to AirPodsModel.AIRPODS_4_ANC, "A3056" to AirPodsModel.AIRPODS_4_ANC, "A3057" to AirPodsModel.AIRPODS_4_ANC,
        "A2096" to AirPodsModel.AIRPODS_MAX, "A3184" to AirPodsModel.AIRPODS_MAX_USBC,
    )
    /** AirPods with a heart-rate sensor (AirPods Pro 3). */
    fun hasHeartRate(n: String?): Boolean = n?.trim() in setOf("A3063", "A3064", "A3065")

    /** The model id these AirPods broadcast over BLE, from the model number they report. */
    fun bleModelFor(n: String?): AirPodsModel? = n?.let { ble[it.trim()] }
}

/** Process-wide single source of truth shared by the service, the UI, the tile and the widget. */
object PodRepository {
    private val _state = MutableStateFlow(PodState())
    val state: StateFlow<PodState> = _state

    private val _gestures = MutableSharedFlow<HeadGestureDetector.Gesture>(extraBufferCapacity = 4)
    val gestures: SharedFlow<HeadGestureDetector.Gesture> = _gestures

    @Volatile internal var connection: AapConnection? = null

    /** Number of screens / callers that currently want head tracking running. */
    private var headTrackingClients = 0

    fun update(block: (PodState) -> PodState) = _state.update(block)

    fun log(line: String) {
        android.util.Log.i("PodBridge", line)
        _state.update { it.copy(log = (listOf(line) + it.log).take(80)) }
    }

    fun reset() { _state.value = PodState(); HeartRateMonitor.onConnectionReset() }

    internal fun emitGesture(g: HeadGestureDetector.Gesture) { _gestures.tryEmit(g) }

    suspend fun setControl(id: Int, v1: Int, v2: Int = 0): Boolean {
        val ok = connection?.send(Aap.controlCommand(id, v1, v2)) == true
        if (ok) update { it.copy(controls = it.controls + (id to (v1 to v2))) }
        return ok
    }

    suspend fun setToggle(id: Int, on: Boolean) = setControl(id, if (on) 0x01 else 0x02)

    suspend fun setListeningMode(mode: ListeningMode): Boolean {
        // AirPods ignore "Off" unless the "allow Off" option is on (off by default on many pairs;
        // iPhone keeps it under Accessibility). Turn it on first, as iOS does when you enable Off.
        if (mode == ListeningMode.OFF && state.value.flag(Control.ALLOW_OFF_OPTION) != true) {
            log("Allowing the Off noise mode on these AirPods")
            setToggle(Control.ALLOW_OFF_OPTION, true)
            kotlinx.coroutines.delay(200)
        }
        return setControl(Control.LISTENING_MODE, mode.code)
    }

    suspend fun setConversationalAwareness(enabled: Boolean) = setToggle(Control.CONVERSATIONAL_AWARENESS, enabled)

    suspend fun rename(name: String): Boolean {
        val ok = connection?.send(Aap.rename(name)) == true
        if (ok) update { it.copy(deviceName = name) }
        return ok
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** Reference-counted: head tracking runs while at least one caller (test page, ringing call) wants it. */
    /** Set by the service whenever a real head-orientation sample arrives. */
    @Volatile var lastHeadSampleAt = 0L
    private var usedAltHeadTracking = false

    fun acquireHeadTracking() {
        headTrackingClients++
        if (headTrackingClients == 1) scope.launch {
            val started = android.os.SystemClock.elapsedRealtime()
            if (connection?.send(Aap.START_HEAD_TRACKING) != true) return@launch
            update { it.copy(headTracking = true) }
            // Some firmware only streams orientation after the alternate start command.
            kotlinx.coroutines.delay(1500)
            if (headTrackingClients > 0 && lastHeadSampleAt < started) {
                log("No head data yet; trying alternate start")
                usedAltHeadTracking = true
                connection?.send(Aap.START_HEAD_TRACKING_ALT)
            }
        }
    }

    fun releaseHeadTracking() {
        if (headTrackingClients == 0) return
        headTrackingClients--
        if (headTrackingClients == 0) scope.launch {
            connection?.send(Aap.STOP_HEAD_TRACKING)
            if (usedAltHeadTracking) connection?.send(Aap.STOP_HEAD_TRACKING_ALT)
            usedAltHeadTracking = false
            update { it.copy(headTracking = false, headAngles = null) }
        }
    }

    internal fun clearHeadTrackingClients() { headTrackingClients = 0 }

    /**
     * Take the AirPods to this phone: claim ownership and ask every other connected host to let go.
     * @param reverse true when undoing a takeover by another device ("Move back").
     */
    /**
     * Other devices (iPad, Mac) recently seen sharing these AirPods. Kept across reconnects: right after we
     * reconnect the AirPods may list only us, but the device we're taking them from still has to be told,
     * or it grabs them straight back.
     */
    @Volatile var recentOtherHosts: Set<String> = emptySet()

    suspend fun takeOver(selfMac: String?, reverse: Boolean = false): Boolean {
        val conn = connection ?: return false
        val ok = conn.send(dev.podbridge.protocol.SmartRouting.ownsConnection(true))
        val targets = (state.value.hosts + recentOtherHosts).filter { it != selfMac }.distinct()
        targets.forEach { mac ->
            conn.send(
                if (reverse) dev.podbridge.protocol.SmartRouting.reverseRequest(mac)
                else dev.podbridge.protocol.SmartRouting.hijackRequest(mac)
            )
        }
        log("Take over (reverse=$reverse) → ${targets.size} other device(s)")
        update { it.copy(movedToMac = null) }
        // Now that we're the active device again, ask for a fresh battery / ear / settings report.
        kotlinx.coroutines.delay(500)
        conn.send(dev.podbridge.protocol.Aap.REQUEST_NOTIFICATIONS)
        return ok
    }

    suspend fun releaseOwnership() {
        if (connection?.send(dev.podbridge.protocol.SmartRouting.ownsConnection(false)) == true) {
            update { it.copy(controls = it.controls + (dev.podbridge.protocol.SmartRouting.CTL_OWNS_CONNECTION to (0 to 0))) }
        }
    }

    /** Set when "Move back"/"Use on this phone" was requested while the AirPods weren't connected here. */
    @Volatile var pendingTakeover = false

    /** ANC → Transparency → Adaptive → ANC (used by the tile), skipping modes the model lacks. */
    fun nextMode(current: ListeningMode?, supported: List<ListeningMode> = state.value.features.modes): ListeningMode? {
        val cycle = listOf(ListeningMode.NOISE_CANCELLATION, ListeningMode.TRANSPARENCY, ListeningMode.ADAPTIVE).filter { it in supported }
        if (cycle.isEmpty()) return null
        val i = cycle.indexOf(current)
        return cycle[(i + 1) % cycle.size]
    }
}
