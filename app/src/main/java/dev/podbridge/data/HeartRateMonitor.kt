package dev.podbridge.data

import android.os.SystemClock
import dev.podbridge.protocol.HeartRate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HeartRateState(
    val status: HeartRateStatus = HeartRateStatus.IDLE,
    val bpm: Int? = null,
    /** Recent readings, oldest first, about one per second. */
    val samples: List<Int> = emptyList(),
    val lastReadingAt: Long = 0L,
) {
    val running: Boolean get() = status != HeartRateStatus.IDLE
}

enum class HeartRateStatus { IDLE, STARTING, MEASURING, NO_READING, NOT_CONNECTED, UNSUPPORTED }

/**
 * Live heart rate from AirPods Pro 3. Runs while something asks for it (the heart-rate screen,
 * the watch) and stops when the last one lets go, so the sensor isn't left running.
 */
object HeartRateMonitor {
    private val _state = MutableStateFlow(HeartRateState())
    val state: StateFlow<HeartRateState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val decoder = HeartRate.Decoder()
    private var sequence = FIRST_SEQUENCE
    private var clients = 0
    private var job: Job? = null
    private var activeService: Int? = null
    private var turnedSettingOn = false

    fun isSupported(modelNumber: String?): Boolean = ModelNames.hasHeartRate(modelNumber)

    /** Called for every RTBuddy sensor frame. Returns true if it was a heart-rate reading. */
    fun onSensorFrame(packet: ByteArray): Boolean {
        val bpm = decoder.feed(packet) ?: return false
        if (activeService == null) return true   // not asked for: ignore stray readings
        val now = SystemClock.elapsedRealtime()
        _state.update {
            it.copy(status = HeartRateStatus.MEASURING, bpm = bpm, lastReadingAt = now,
                samples = (it.samples + bpm).takeLast(MAX_SAMPLES))
        }
        return true
    }

    /** New or lost AAP connection: services and sequence numbers start over. */
    fun onConnectionReset() {
        decoder.reset()
        sequence = FIRST_SEQUENCE
        activeService = null
        turnedSettingOn = false
        if (clients > 0) {
            job?.cancel()
            job = null
            _state.update { it.copy(status = HeartRateStatus.NOT_CONNECTED, bpm = null) }
        }
    }

    fun acquire() {
        clients++
        if (clients == 1) { _state.value = HeartRateState(status = HeartRateStatus.STARTING); launchSession() }
    }

    fun release() {
        if (clients == 0) return
        clients--
        if (clients == 0) {
            job?.cancel()
            job = null
            scope.launch { stopStream() }
            _state.update { it.copy(status = HeartRateStatus.IDLE) }
        }
    }

    /** Try again after "no reading" or a reconnect. */
    fun retry() {
        if (clients == 0) return
        job?.cancel()
        _state.update { it.copy(status = HeartRateStatus.STARTING) }
        launchSession()
    }

    private fun launchSession() {
        job = scope.launch {
            var attempt = 0
            while (clients > 0) {
                val s = PodRepository.state.value
                if (PodRepository.connection == null || !s.controlChannelConnected) {
                    _state.update { it.copy(status = HeartRateStatus.NOT_CONNECTED, bpm = null) }
                    delay(2_000); continue
                }
                if (!isSupported(s.info.modelNumber)) {
                    if (s.info.modelNumber == null) { delay(1_000); continue }   // model not known yet
                    _state.update { it.copy(status = HeartRateStatus.UNSUPPORTED) }
                    return@launch
                }
                if (!startStream()) {
                    _state.update { it.copy(status = HeartRateStatus.UNSUPPORTED) }
                    PodRepository.log("Heart rate: these AirPods didn't offer a heart-rate service")
                    return@launch
                }
                // Wait for readings; restart the stream if they stop or never come.
                val startedAt = SystemClock.elapsedRealtime()
                while (clients > 0) {
                    delay(1_000)
                    val st = _state.value
                    val since = SystemClock.elapsedRealtime() - maxOf(st.lastReadingAt, startedAt)
                    if (st.lastReadingAt < startedAt && since > FIRST_READING_TIMEOUT) break
                    if (st.lastReadingAt >= startedAt && since > STALL_TIMEOUT) break
                }
                if (clients == 0) break
                attempt++
                PodRepository.log("Heart rate: no reading, restarting (attempt $attempt)")
                _state.update { it.copy(status = HeartRateStatus.NO_READING, bpm = null) }
                stopStream()
                delay(if (attempt < 3) 500 else 5_000)
            }
        }
    }

    private suspend fun startStream(): Boolean {
        // Open the sensor services the way the AirPods expect, then wait for the heart-rate service.
        for ((packet, wait) in listOf(
            HeartRate.CONNECT_SERVICE_0 to 180L, HeartRate.CAPABILITIES_SERVICE_0 to 220L,
            HeartRate.CONNECT_SERVICE_4 to 180L, HeartRate.CAPABILITIES_SERVICE_4 to 220L,
        )) {
            if (!send(packet)) return false
            delay(wait)
        }
        val deadline = SystemClock.elapsedRealtime() + 1_500
        while (!decoder.serviceAnnounced && SystemClock.elapsedRealtime() < deadline) delay(25)
        val service = decoder.targetService() ?: return false
        // The AirPods' own "heart rate monitoring" setting must be on; restore it when we stop.
        if (PodRepository.state.value.flag(HeartRate.CONTROL_HRM) != true) {
            PodRepository.setControl(HeartRate.CONTROL_HRM, 0x01)
            turnedSettingOn = true
        }
        delay(120)
        if (!send(HeartRate.control(service, sequence++, start = true))) return false
        activeService = service
        PodRepository.log("Heart rate: started (service $service${if (decoder.serviceAnnounced) "" else ", default"})")
        return true
    }

    private suspend fun stopStream() {
        val service = activeService ?: return
        activeService = null
        send(HeartRate.control(service, sequence++, start = false))
        if (turnedSettingOn) {
            PodRepository.setControl(HeartRate.CONTROL_HRM, 0x02)
            turnedSettingOn = false
        }
        PodRepository.log("Heart rate: stopped")
    }

    private suspend fun send(packet: ByteArray): Boolean = PodRepository.connection?.send(packet) == true

    private const val FIRST_SEQUENCE = 9_059
    private const val MAX_SAMPLES = 120
    private const val FIRST_READING_TIMEOUT = 8_000L
    private const val STALL_TIMEOUT = 4_000L
}
