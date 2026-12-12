package dev.podbridge.bt

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context

/**
 * Tells whether the AirPods' *audio* is routed to this phone (A2DP for media, HFP for calls).
 * The AAP control channel can be up without audio, which is how you end up with working ear
 * detection while sound plays from the phone speaker.
 */
class AudioLink(context: Context) {
    private val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
    @Volatile private var a2dp: BluetoothProfile? = null
    @Volatile private var headset: BluetoothProfile? = null

    private val listener = object : BluetoothProfile.ServiceListener {
        override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
            if (profile == BluetoothProfile.A2DP) a2dp = proxy else if (profile == BluetoothProfile.HEADSET) headset = proxy
        }
        override fun onServiceDisconnected(profile: Int) {
            if (profile == BluetoothProfile.A2DP) a2dp = null else if (profile == BluetoothProfile.HEADSET) headset = null
        }
    }

    init {
        adapter?.getProfileProxy(context, listener, BluetoothProfile.A2DP)
        adapter?.getProfileProxy(context, listener, BluetoothProfile.HEADSET)
    }

    /** Media audio connected to this phone. Null if Android hasn't given us the profile yet. */
    @SuppressLint("MissingPermission")
    fun mediaConnected(device: BluetoothDevice): Boolean? = try {
        a2dp?.getConnectionState(device)?.let { it == BluetoothProfile.STATE_CONNECTED }
    } catch (_: SecurityException) { null }

    @SuppressLint("MissingPermission")
    fun anyAudioConnected(device: BluetoothDevice): Boolean = try {
        a2dp?.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED ||
            headset?.getConnectionState(device) == BluetoothProfile.STATE_CONNECTED
    } catch (_: SecurityException) { false }

    fun close() {
        a2dp?.let { adapter?.closeProfileProxy(BluetoothProfile.A2DP, it) }
        headset?.let { adapter?.closeProfileProxy(BluetoothProfile.HEADSET, it) }
        a2dp = null
        headset = null
    }
}
