package dev.podbridge.bt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.SystemClock
import android.util.Log
import dev.podbridge.protocol.LinkHealth
import dev.podbridge.protocol.LinkIssue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Watches whether Android actually connected audio (A2DP / headset) to the AirPods after the link
 * came up, and reports a [LinkIssue] when it didn't. Uses only public APIs.
 */
class AudioLinkMonitor(
    private val context: Context,
    private val device: BluetoothDevice,
    private val scope: CoroutineScope,
    private val podsInEar: () -> Int?,
    private val onIssue: (LinkIssue) -> Unit,
) {
    private val adapter = context.getSystemService(BluetoothManager::class.java).adapter
    private var a2dp: BluetoothProfile? = null
    private var headset: BluetoothProfile? = null
    private val linkUpAt = SystemClock.elapsedRealtime()
    private var timer: Job? = null
    private var registered = false

    private val listener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dp = proxy
                BluetoothProfile.HEADSET -> headset = proxy
            }
            check()
        }

        override fun onServiceDisconnected(profile: Int) {
            when (profile) {
                BluetoothProfile.A2DP -> a2dp = null
                BluetoothProfile.HEADSET -> headset = null
            }
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
            if (d?.address == device.address) check()
        }
    }

    fun start() {
        adapter.getProfileProxy(context, listener, BluetoothProfile.A2DP)
        adapter.getProfileProxy(context, listener, BluetoothProfile.HEADSET)
        val filter = IntentFilter().apply {
            addAction(BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothHeadset.ACTION_CONNECTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_UUID)
        }
        context.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        registered = true
        // Re-check once the grace period is over, and again a bit later in case the ear state arrives late.
        timer = scope.launch {
            delay(LinkHealth.GRACE_MS + 500)
            check()
            delay(10_000)
            check()
        }
    }

    /** Call when something that affects the verdict changes (e.g. ear detection). */
    @SuppressLint("MissingPermission")
    fun check() {
        val issue = try {
            val audio = a2dp?.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED ||
                headset?.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED
            // Until both proxies answer we can't tell, so don't raise a false alarm.
            if (a2dp == null || headset == null) LinkIssue.NONE
            else LinkHealth.evaluate(
                uuids = device.uuids?.map { it.uuid.toString() },
                audioConnected = audio,
                linkUpForMs = SystemClock.elapsedRealtime() - linkUpAt,
                podsInEar = podsInEar(),
            )
        } catch (e: SecurityException) {
            Log.w(TAG, "Missing Bluetooth permission", e)
            LinkIssue.NONE
        }
        onIssue(issue)
    }

    fun stop() {
        timer?.cancel()
        if (registered) try { context.unregisterReceiver(receiver) } catch (_: IllegalArgumentException) {}
        registered = false
        a2dp?.let { adapter.closeProfileProxy(BluetoothProfile.A2DP, it) }
        headset?.let { adapter.closeProfileProxy(BluetoothProfile.HEADSET, it) }
        a2dp = null
        headset = null
    }

    companion object {
        private const val TAG = "AudioLinkMonitor"
    }
}
