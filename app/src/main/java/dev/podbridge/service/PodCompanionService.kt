package dev.podbridge.service

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.companion.DevicePresenceEvent
import android.os.Build
import android.util.Log

/**
 * Android binds this when an associated AirPods device comes into range / connects. Being a
 * companion app also exempts PodBridge from background-start limits, so the service starts reliably.
 */
class PodCompanionService : CompanionDeviceService() {

    /** The system binds us while the AirPods are present — make sure the main service is running. */
    override fun onCreate() {
        super.onCreate()
        PodService.startIfAirPodsConnected(this, "companion bind")
    }

    /** Android 16+ reports presence here instead of onDeviceAppeared. */
    override fun onDevicePresenceEvent(event: DevicePresenceEvent) {
        if (Build.VERSION.SDK_INT >= 36 && event.event == DevicePresenceEvent.EVENT_BT_CONNECTED) {
            PodService.startIfAirPodsConnected(this, "presence: connected")
        }
    }

    @Deprecated("Superseded by onDevicePresenceEvent on API 36")
    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        val address = associationInfo.deviceMacAddress?.toString()?.uppercase() ?: return
        try {
            PodService.start(this, address)
        } catch (e: Exception) {
            Log.w("PodCompanionService", "Could not start PodService", e)
        }
    }
}
