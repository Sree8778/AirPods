package dev.podbridge.bt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.os.ParcelUuid
import android.util.Log
import dev.podbridge.protocol.Aap
import dev.podbridge.protocol.Aap.toHex
import dev.podbridge.protocol.AapEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lsposed.hiddenapibypass.HiddenApiBypass
import java.io.IOException

/**
 * Opens the AAP control channel (classic L2CAP, PSM 0x1001) to a connected pair of AirPods.
 *
 * Android has no public API for classic L2CAP sockets, so we call BluetoothSocket's hidden
 * constructor. Before Android 16 QPR3 the stack also refused the channel's negotiation, which is
 * why older phones need root; on a Pixel 9 with Android 16 QPR3+ it should connect without root.
 */
class AapConnection(
    private val device: BluetoothDevice,
    private val scope: CoroutineScope,
    private val onEvent: (AapEvent) -> Unit,
    private val onStateChange: (connected: Boolean, error: String?) -> Unit,
) {
    private var socket: BluetoothSocket? = null
    private var readJob: Job? = null

    @Volatile var isConnected = false
        private set

    /**
     * Opens the channel, retrying a few times. Once it has been open and the AirPods close it, we only
     * reconnect if [shouldReconnect] says this phone still has their audio — otherwise reopening the
     * control channel would pull the AirPods back for controls only (ear detection works, but sound
     * stays on the phone speaker).
     */
    fun start(shouldReconnect: () -> Boolean = { true }) {
        readJob = scope.launch(Dispatchers.IO) {
            var attempt = 0
            var opens = 0
            while (isActive && attempt < MAX_ATTEMPTS && opens < MAX_OPENS) {
                attempt++
                var opened = false
                try {
                    connectAndRead { opened = true; opens++ }
                } catch (e: Exception) {
                    Log.w(TAG, "AAP attempt $attempt failed", e)
                    isConnected = false
                    onStateChange(false, "${e.javaClass.simpleName}: ${e.message}")
                }
                closeSocket()
                if (opened) {
                    // It worked before, so failures from here on are fresh: count retries again.
                    attempt = 0
                    // Right after Bluetooth turns on (or a hand-over), the AirPods often close the channel
                    // before their audio has connected. Wait for the audio instead of giving up for good.
                    if (!shouldReconnect() && !awaitAudio(shouldReconnect)) {
                        Log.i(TAG, "Not reopening control channel: AirPods' audio isn't on this phone")
                        break
                    }
                }
                if (isActive) delay(1500L * maxOf(attempt, 1))
            }
        }
    }

    /** True while the channel is open or the connect/retry loop is still running. */
    val isRunning: Boolean get() = readJob?.isActive == true

    /** Waits up to [AUDIO_WAIT_MS] for this phone to get the AirPods' audio. */
    private suspend fun awaitAudio(shouldReconnect: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + AUDIO_WAIT_MS
        while (System.currentTimeMillis() < end) {
            delay(1_000)
            if (shouldReconnect()) return true
        }
        return false
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectAndRead(onOpen: () -> Unit) {
        val s = createL2capSocket(device)
        socket = s
        s.connect()
        isConnected = true
        onOpen()
        onStateChange(true, null)

        subscribe()

        val input = s.inputStream
        val buffer = ByteArray(1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) throw IOException("Control channel closed by AirPods")
            if (n == 0) continue
            val packet = buffer.copyOf(n)
            if (Log.isLoggable(TAG, Log.DEBUG)) Log.d(TAG, "<- ${packet.toHex()}")
            onEvent(Aap.parse(packet))
        }
    }

    /**
     * Handshake + feature flags + "send me notifications". AirPods answer with their current battery, ear
     * state and settings. Safe to repeat: after a hand-over from another device they sometimes ignore the
     * first request, so the service re-sends it if no battery report arrives.
     */
    suspend fun subscribe() {
        send(Aap.HANDSHAKE)
        delay(200)
        send(Aap.SET_FEATURE_FLAGS)
        delay(100)
        send(Aap.REQUEST_NOTIFICATIONS)
    }

    /** Sends a raw AAP packet. Returns false if the channel isn't open. */
    suspend fun send(packet: ByteArray): Boolean = withContext(Dispatchers.IO) {
        val s = socket ?: return@withContext false
        try {
            s.outputStream.write(packet)
            s.outputStream.flush()
            Log.d(TAG, "-> ${packet.toHex()}")
            true
        } catch (e: IOException) {
            Log.w(TAG, "send failed", e)
            false
        }
    }

    fun stop() {
        readJob?.cancel()
        closeSocket()
        isConnected = false
    }

    private fun closeSocket() {
        try { socket?.close() } catch (_: IOException) {}
        socket = null
    }

    companion object {
        private const val TAG = "AapConnection"
        private const val MAX_ATTEMPTS = 5
        /** Stops a channel that keeps opening and closing from looping forever. */
        private const val MAX_OPENS = 8
        private const val AUDIO_WAIT_MS = 30_000L
        private const val TYPE_L2CAP = 3

        /**
         * Builds a classic L2CAP socket through BluetoothSocket's hidden constructor. The public
         * BluetoothSocketSettings API (Android 16+) refuses classic L2CAP: on Android 17 (Pixel 9, Dec 2026)
         * `Builder().setSocketType(BluetoothSocket.TYPE_L2CAP).build()` throws
         * "IllegalArgumentException: invalid socketType - 3". Re-test on new Android versions; if it's ever
         * accepted, use `device.createUsingSocketSettings(...)` there and drop the hidden API.
         *
         * The signature changed over releases, so we accept either of:
         *   Android 17+: (BluetoothAdapter, BluetoothDevice, int type, boolean auth, boolean encrypt, int port, ParcelUuid, ...)
         *   older:       (int type, boolean auth, boolean encrypt, BluetoothDevice, int port, ParcelUuid, ...)
         * and fill any trailing parameters with defaults.
         */
        fun createL2capSocket(device: BluetoothDevice): BluetoothSocket {
            HiddenApiBypass.addHiddenApiExemptions("Landroid/bluetooth/BluetoothSocket;")
            val i = Int::class.javaPrimitiveType
            val b = Boolean::class.javaPrimitiveType
            val adapter = BluetoothAdapter.getDefaultAdapter()
            val shapes = listOf(
                listOf(BluetoothAdapter::class.java, BluetoothDevice::class.java, i, b, b, i, ParcelUuid::class.java) to
                    listOf<Any?>(adapter, device, TYPE_L2CAP, true, true, Aap.PSM, null),
                listOf(i, b, b, BluetoothDevice::class.java, i, ParcelUuid::class.java) to
                    listOf<Any?>(TYPE_L2CAP, true, true, device, Aap.PSM, null),
            )
            val all = HiddenApiBypass.getDeclaredMethods(BluetoothSocket::class.java)
                .filterIsInstance<java.lang.reflect.Constructor<*>>()
                .ifEmpty { BluetoothSocket::class.java.declaredConstructors.toList() }

            for ((prefix, prefixArgs) in shapes) {
                val ctor = all
                    .filter { c -> c.parameterTypes.size >= prefix.size && c.parameterTypes.take(prefix.size) == prefix }
                    .minByOrNull { it.parameterTypes.size } ?: continue
                ctor.isAccessible = true
                val extra = ctor.parameterTypes.drop(prefix.size).map { t ->
                    when (t) {
                        b -> false
                        i -> 0
                        Long::class.javaPrimitiveType -> 0L
                        else -> null
                    }
                }
                val args: Array<Any?> = (prefixArgs + extra).toTypedArray()
                Log.i(TAG, "Using BluetoothSocket" + ctor.parameterTypes.joinToString(",", "(", ")") { it.simpleName })
                return ctor.newInstance(*args) as BluetoothSocket
            }
            throw IOException(
                "No usable BluetoothSocket constructor; available: " +
                    all.joinToString("; ") { c -> c.parameterTypes.joinToString(",", "(", ")") { it.simpleName } }
            )
        }
    }
}
