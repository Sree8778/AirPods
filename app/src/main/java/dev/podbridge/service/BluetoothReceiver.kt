package dev.podbridge.service

import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.podbridge.bt.AirPodsDetector
import dev.podbridge.data.PodRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Starts the service when AirPods connect; records "last seen" when they disconnect. */
class BluetoothReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java) ?: return
        if (!AirPodsDetector.isAirPods(device)) return

        when (intent.action) {
            BluetoothDevice.ACTION_ACL_CONNECTED -> try {
                PodService.start(context, device.address)
            } catch (e: Exception) {
                // Android may refuse a background service start; the app will connect when opened.
                Log.w("BluetoothReceiver", "Could not start service", e)
            }

            BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                val serviceRunning = PodRepository.state.value.deviceAddress == device.address &&
                    PodRepository.state.value.bluetoothConnected
                if (serviceRunning) {
                    try {
                        context.startService(Intent(context, PodService::class.java).setAction(PodService.ACTION_DISCONNECTED))
                        return
                    } catch (_: Exception) { /* fall through and record here */ }
                }
                val name = try { device.name } catch (_: SecurityException) { null } ?: "AirPods"
                val pending = goAsync()
                CoroutineScope(Dispatchers.Main).launch {
                    try { LastSeenRecorder.record(context, name, dev.podbridge.data.SeenReason.DISCONNECTED) } finally { pending.finish() }
                }
            }
        }
    }
}
