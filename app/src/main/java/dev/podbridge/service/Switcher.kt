package dev.podbridge.service

import android.bluetooth.BluetoothManager
import android.content.Context
import dev.podbridge.bt.AirPodsDetector
import dev.podbridge.bt.AudioConnector
import dev.podbridge.data.PodRepository
import dev.podbridge.data.SwitchSettings

/** One place for "bring my AirPods to this phone", used by the app, the tile and notifications. */
object Switcher {
    /**
     * Claims the AirPods if the control channel is open; otherwise asks Android to connect their audio
     * (the takeover is sent automatically once the control channel opens).
     * @return false if Android refused to connect, so the caller can fall back to Bluetooth settings.
     */
    suspend fun useOnThisPhone(context: Context): Boolean {
        val s = PodRepository.state.value
        val self = SwitchSettings.get(context).value.selfMac
        if (s.controlChannelConnected) {
            PodRepository.takeOver(self, reverse = s.movedToMac != null)
            if (s.movedToMac == null) return true
        } else {
            PodRepository.pendingTakeover = true
        }
        val device = s.deviceAddress?.let {
            context.getSystemService(BluetoothManager::class.java)?.adapter?.getRemoteDevice(it)
        } ?: AirPodsDetector.bondedAirPods(context) ?: return false
        PodRepository.log("Connecting audio to this phone")
        return AudioConnector.connect(context, device) || s.bluetoothConnected
    }
}
