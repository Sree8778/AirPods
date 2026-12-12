package dev.podbridge.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * After an app update or a reboot the AirPods may already be connected, so no "connected" event
 * will arrive. Start the service ourselves in that case.
 */
class StartupReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_MY_PACKAGE_REPLACED, Intent.ACTION_BOOT_COMPLETED -> {
                PodService.startIfAirPodsConnected(context, intent.action ?: "startup")
                // Alarms don't survive reboots or updates: re-arm timed automations.
                dev.podbridge.automation.AutomationRunner.reschedule(context)
            }
        }
    }
}
