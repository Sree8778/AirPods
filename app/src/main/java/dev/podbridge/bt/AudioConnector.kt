package dev.podbridge.bt

import android.bluetooth.BluetoothA2dp
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothHeadset
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.lsposed.hiddenapibypass.HiddenApiBypass
import kotlin.coroutines.resume

/**
 * Asks Android to connect the AirPods' audio (A2DP media + HFP calls) to this phone.
 *
 * `BluetoothA2dp.connect()` / `BluetoothHeadset.connect()` are hidden APIs that newer Android
 * restricts to system apps. We try them anyway; if Android refuses, the caller falls back to
 * opening Bluetooth settings so the user can connect with one tap.
 */
object AudioConnector {
    private const val TAG = "AudioConnector"

    suspend fun connect(context: Context, device: BluetoothDevice): Boolean {
        val a2dp = invokeConnect(context, device, BluetoothProfile.A2DP, BluetoothA2dp::class.java)
        val hfp = invokeConnect(context, device, BluetoothProfile.HEADSET, BluetoothHeadset::class.java)
        Log.i(TAG, "connect a2dp=$a2dp hfp=$hfp")
        return a2dp || hfp
    }

    private suspend fun invokeConnect(context: Context, device: BluetoothDevice, profile: Int, cls: Class<*>): Boolean {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return false
        val proxy = withTimeoutOrNull(3_000) {
            suspendCancellableCoroutine<BluetoothProfile?> { cont ->
                val ok = adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(p: Int, proxy: BluetoothProfile) { if (cont.isActive) cont.resume(proxy) }
                    override fun onServiceDisconnected(p: Int) {}
                }, profile)
                if (!ok && cont.isActive) cont.resume(null)
            }
        } ?: return false
        return try {
            HiddenApiBypass.invoke(cls, proxy, "connect", device) as? Boolean ?: false
        } catch (t: Throwable) {
            Log.w(TAG, "connect() refused for profile $profile: ${t.cause ?: t}")
            false
        } finally {
            adapter.closeProfileProxy(profile, proxy)
        }
    }
}
