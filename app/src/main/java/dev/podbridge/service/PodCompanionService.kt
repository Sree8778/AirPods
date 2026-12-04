package dev.podbridge.service

import android.companion.AssociationInfo
import android.companion.CompanionDeviceService
import android.util.Log

/**
 * Android binds this when an associated AirPods device comes into range / connects. Being a
 * companion app also exempts PodBridge from background-start limits, so the service starts reliably.
 */
class PodCompanionService : CompanionDeviceService() {
    @Deprecated("Superseded by onDevicePresenceEvent on API 36, which still forwards here by default")
    override fun onDeviceAppeared(associationInfo: AssociationInfo) {
        val address = associationInfo.deviceMacAddress?.toString()?.uppercase() ?: return
        try {
            PodService.start(this, address)
        } catch (e: Exception) {
            Log.w("PodCompanionService", "Could not start PodService", e)
        }
    }
}
